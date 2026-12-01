package com.fis.configengine.repository;

import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.dto.MyWorkItemDto;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Đọc thông tin hiển thị cho màn "Việc của tôi" bằng JDBC: một màn trộn 2 họ bảng (chứng từ + báo cáo, cùng schema
 * {@code dtnn_business}) nên không đi qua entity. {@code REPORT_INSTANCE} do report-service sở hữu — ở đây CHỈ ĐỌC.
 *
 * <p>Không qua Hibernate nên phân quyền dữ liệu row-level (CLAUDE.md §16b) không chèn {@code WHERE}: đúng ý, vì chỉ
 * đọc các hồ sơ mà người dùng đang được giao bước / đã ký — không lọc mất việc của chính họ.</p>
 */
@Repository
@RequiredArgsConstructor
public class MyWorkJdbcRepository {

    private static final String DOC_SQL = """
            SELECT h.DOC_HEADER_ID, h.DOC_NO, h.DOC_TYPE_CODE, h.DIRECTION, h.APPROVAL_STATUS,
                   NVL(t.NAME, h.DOC_TYPE_CODE) TYPE_NAME, o.NAME ORG_NAME, NVL(u.FULL_NAME, h.CREATED_BY) CREATOR_NAME
              FROM DOC_HEADER h
              LEFT JOIN DOC_TYPE t ON UPPER(t.DOC_TYPE_CODE) = UPPER(h.DOC_TYPE_CODE)
              LEFT JOIN SYNC_ORG_UNIT o ON o.ORG_UNIT_ID = h.ORG_UNIT_ID
              LEFT JOIN SYNC_USER u ON LOWER(u.USERNAME) = LOWER(h.CREATED_BY)
             WHERE h.DOC_HEADER_ID IN (:ids)
               AND NVL(h.STATUS, 1) <> 0""";

    private static final String REPORT_SQL = """
            SELECT i.REPORT_INSTANCE_ID, i.REPORT_CODE, i.APPROVAL_STATUS, i.ORG_NAME,
                   NVL(i.CREATED_USER_NAME, i.CREATED_BY) CREATOR_NAME, c.CODE CONFIG_CODE, c.NAME CONFIG_NAME
              FROM REPORT_INSTANCE i
              LEFT JOIN REPORT_CONFIG c ON c.REPORT_CONFIG_ID = i.REPORT_CONFIG_ID
             WHERE i.REPORT_INSTANCE_ID IN (:ids)""";

    /**
     * Hồ sơ người dùng đã ký / từ chối, MỖI HỒ SƠ 1 DÒNG (lần gần nhất) + {@code TOTAL} = tổng số hồ sơ trước khi cắt
     * {@code :limit} (hàm phân tích tính trước {@code FETCH FIRST}). Gộp trong SQL chứ không gộp sau khi cắt: ký nhiều
     * bước trên cùng hồ sơ thì 50 dòng ký đầu chỉ còn vài hồ sơ, số KPI sai mà không báo gì.
     *
     * <ul>
     *   <li>Người ký hiện hành = {@code NVL(UPDATED_BY, CREATED_BY)}: mỗi vai 1 dòng, vòng sau ghi ĐÈ và đặt
     *   {@code UPDATED_BY} ({@code SignatureStore#record}).</li>
     *   <li>Chỉ {@code SIGN_SIDE = 'INTERNAL'} có {@code SIGNED_AT}: dòng khối chữ ký nhập tay trên bản nháp
     *   ({@code DocSignatureServiceImpl#replaceSignatures}) để trống 2 cột này (đo DEV 12/10), EXTERNAL là duyệt bên
     *   ngoài — đều không phải việc người dùng làm.</li>
     *   <li>Bỏ chứng từ đã xoá mềm ({@code STATUS = 0}) / bản ghi không còn.</li>
     * </ul>
     * Không dùng {@code WITH}: giữ một câu SELECT phẳng như mọi câu SQL khác của service.
     */
    private static final String DONE_SQL = """
            SELECT OWNER_TABLE, OWNER_ID, SIGN_RESULT, SIGNED_AT, COUNT(*) OVER () TOTAL
              FROM (SELECT s.OWNER_TABLE, s.OWNER_ID, s.SIGN_RESULT, s.SIGNED_AT,
                           ROW_NUMBER() OVER (PARTITION BY s.OWNER_TABLE, s.OWNER_ID ORDER BY s.SIGNED_AT DESC) RN
                      FROM DOC_SIGNATURE s
                     WHERE s.SIGN_SIDE = 'INTERNAL'
                       AND LOWER(NVL(s.UPDATED_BY, s.CREATED_BY)) = LOWER(:username)
                       AND s.SIGNED_AT >= :since
                       AND ((s.OWNER_TABLE = 'DOC_HEADER' AND EXISTS (SELECT 1 FROM DOC_HEADER h
                                 WHERE h.DOC_HEADER_ID = s.OWNER_ID AND NVL(h.STATUS, 1) <> 0))
                         OR (s.OWNER_TABLE = 'REPORT_INSTANCE' AND EXISTS (SELECT 1 FROM REPORT_INSTANCE i
                                 WHERE i.REPORT_INSTANCE_ID = s.OWNER_ID))))
             WHERE RN = 1
             ORDER BY SIGNED_AT DESC
             FETCH FIRST :limit ROWS ONLY""";

    /** Một hồ sơ người dùng đã ký — khoá hồ sơ + kết quả + thời điểm của lần gần nhất. */
    public record SignedRow(String ownerTable, Long ownerId, String signResult, LocalDateTime signedAt) {
    }

    /** {@code rows} đã cắt theo {@code limit}; {@code total} = tổng số hồ sơ trong khoảng thời gian. */
    public record SignedPage(List<SignedRow> rows, int total) {
    }

    private final NamedParameterJdbcTemplate jdbc;

    /** Thông tin hiển thị của các chứng từ, khoá theo {@code DOC_HEADER_ID}. Id không còn trong DB thì không có. */
    public Map<Long, MyWorkItemDto> findDocs(Collection<Long> ids) {
        Map<Long, MyWorkItemDto> out = new HashMap<>();
        if (ids == null || ids.isEmpty()) {
            return out;
        }
        jdbc.query(DOC_SQL, Map.of("ids", ids), (ResultSet rs) -> {
            long id = rs.getLong("DOC_HEADER_ID");
            out.put(id, MyWorkItemDto.builder()
                    .ownerTable(AppConstants.DocOwnerTable.DOC_HEADER)
                    .ownerId(id)
                    .code(rs.getString("DOC_NO"))
                    .typeName(rs.getString("TYPE_NAME"))
                    .docTypeCode(rs.getString("DOC_TYPE_CODE"))
                    .direction(rs.getString("DIRECTION"))
                    .approvalStatus(rs.getString("APPROVAL_STATUS"))
                    .orgName(rs.getString("ORG_NAME"))
                    .creatorName(rs.getString("CREATOR_NAME"))
                    .build());
        });
        return out;
    }

    /** Thông tin hiển thị của các bản báo cáo, khoá theo {@code REPORT_INSTANCE_ID}. */
    public Map<Long, MyWorkItemDto> findReports(Collection<Long> ids) {
        Map<Long, MyWorkItemDto> out = new HashMap<>();
        if (ids == null || ids.isEmpty()) {
            return out;
        }
        jdbc.query(REPORT_SQL, Map.of("ids", ids), (ResultSet rs) -> {
            long id = rs.getLong("REPORT_INSTANCE_ID");
            out.put(id, MyWorkItemDto.builder()
                    .ownerTable(AppConstants.DocOwnerTable.REPORT_INSTANCE)
                    .ownerId(id)
                    .code(rs.getString("REPORT_CODE"))
                    .typeName(rs.getString("CONFIG_NAME"))
                    .reportConfigCode(rs.getString("CONFIG_CODE"))
                    .approvalStatus(rs.getString("APPROVAL_STATUS"))
                    .orgName(rs.getString("ORG_NAME"))
                    .creatorName(rs.getString("CREATOR_NAME"))
                    .build());
        });
        return out;
    }

    /** Hồ sơ {@code username} đã ký / từ chối từ {@code since}, mới nhất trước, tối đa {@code limit} hồ sơ. */
    public SignedPage findSignedBy(String username, LocalDateTime since, int limit) {
        MapSqlParameterSource p = new MapSqlParameterSource()
                .addValue("username", username)
                .addValue("since", Timestamp.valueOf(since))
                .addValue("limit", limit);
        int[] total = {0};
        List<SignedRow> rows = jdbc.query(DONE_SQL, p, (rs, i) -> {
            total[0] = rs.getInt("TOTAL");
            return new SignedRow(rs.getString("OWNER_TABLE"), rs.getLong("OWNER_ID"), rs.getString("SIGN_RESULT"),
                    toLocal(rs, "SIGNED_AT"));
        });
        return new SignedPage(rows, total[0]);
    }

    private static LocalDateTime toLocal(ResultSet rs, String column) throws SQLException {
        Timestamp ts = rs.getTimestamp(column);
        return ts == null ? null : ts.toLocalDateTime();
    }
}
