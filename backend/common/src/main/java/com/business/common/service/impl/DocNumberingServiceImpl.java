package com.business.common.service.impl;

import com.business.common.dto.DocNumberingRequest;
import com.business.common.service.DocNumberingService;
import com.business.common.util.DocNumberFormat;
import com.fis.common.constants.ZoneIdConstants;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Cấp số chứng từ theo bảng cấu hình — xem {@link DocNumberingService}.
 *
 * <p>Dùng {@link NamedParameterJdbcTemplate} chứ không khai entity: {@code inventory-service} đã có entity
 * {@code DocNoCounter} cho cùng bảng, khai thêm ở {@code common} là trùng tên entity, service không boot.</p>
 *
 * <p>Bộ đếm chạy trong transaction RIÊNG ({@code REQUIRES_NEW}) để nhả khóa dòng đếm ngay khi cấp xong —
 * lưu chứng từ thất bại thì số đã cấp bỏ trống, chấp nhận được (số chỉ cần duy nhất, tăng dần).</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocNumberingServiceImpl implements DocNumberingService {

    static final String OBJECT_TYPE_DOC_TYPE = "DOC_TYPE";
    /** Đơn vị trục đếm khi view chưa nối được người lập về kho — mọi đơn vị chung một dãy (vẫn duy nhất). */
    static final long UNKNOWN_COUNTER_UNIT = 0L;
    private static final int SEQ_WIDTH = 4;
    private static final String TOKEN_CHI_CUC = "ChiCuc";

    private static final String SELECT_DOC_TYPE =
            "SELECT DOC_TYPE_ID, DOC_TYPE_CODE, SYMBOL, NUMBERING_RULE FROM DOC_TYPE WHERE DOC_TYPE_CODE = :code";

    /** Cột của view do anh Hà/DB chốt — thiếu cột nào thì view tạm trả giá trị giữ chỗ (alias). */
    private static final String SELECT_USER_CONTEXT =
            "SELECT COUNTER_UNIT_ID, CHI_CUC_CODE, PHONG_CODE, CUC_CODE, DIEM_KHO_CODE, NGAN_CODE, LO_CODE"
                    + " FROM V_DOC_NO_USER_CONTEXT"
                    + " WHERE UPPER(USERNAME) = UPPER(:username)";

    private static final String MERGE_COUNTER = """
            MERGE INTO DOC_NO_COUNTER t
            USING (SELECT :objectType AS OBJECT_TYPE, :objectId AS OBJECT_ID, :unitId AS WAREHOUSE_ID FROM dual) s
            ON (t.OBJECT_TYPE = s.OBJECT_TYPE AND t.OBJECT_ID = s.OBJECT_ID AND t.WAREHOUSE_ID = s.WAREHOUSE_ID)
            WHEN NOT MATCHED THEN
                INSERT (COUNTER_ID, OBJECT_TYPE, OBJECT_ID, WAREHOUSE_ID, LAST_SEQ)
                VALUES (SEQ_DOC_NO_COUNTER.NEXTVAL, s.OBJECT_TYPE, s.OBJECT_ID, s.WAREHOUSE_ID, 0)
            """;

    private static final String LOCK_COUNTER = """
            SELECT LAST_SEQ FROM DOC_NO_COUNTER
            WHERE OBJECT_TYPE = :objectType AND OBJECT_ID = :objectId AND WAREHOUSE_ID = :unitId
            FOR UPDATE
            """;

    private static final String UPDATE_COUNTER = """
            UPDATE DOC_NO_COUNTER SET LAST_SEQ = :nextSeq
            WHERE OBJECT_TYPE = :objectType AND OBJECT_ID = :objectId AND WAREHOUSE_ID = :unitId
            """;

    private final NamedParameterJdbcTemplate jdbc;

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public String next(DocNumberingRequest request) {
        if (request == null || request.getDocTypeCode() == null || request.getDocTypeCode().isBlank()) {
            log.warn("Không cấp được số chứng từ: thiếu mã loại chứng từ");
            return null;
        }
        List<Map<String, Object>> docTypes = jdbc.queryForList(SELECT_DOC_TYPE,
                new MapSqlParameterSource("code", request.getDocTypeCode().trim()));
        if (docTypes.isEmpty()) {
            log.warn("Không cấp được số chứng từ: DOC_TYPE không có mã {}", request.getDocTypeCode());
            return null;
        }
        Map<String, Object> docType = docTypes.get(0);
        long docTypeId = ((Number) docType.get("DOC_TYPE_ID")).longValue();

        Map<String, Object> context = userContext(request.getUsername());
        Map<String, String> values = new HashMap<>();
        values.put("MaChungTu", firstNonBlank(text(docType.get("SYMBOL")), text(docType.get("DOC_TYPE_CODE"))));
        values.put("Nam", String.valueOf(LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH).getYear()));
        values.put(TOKEN_CHI_CUC, text(context.get("CHI_CUC_CODE")));
        values.put("Phong", text(context.get("PHONG_CODE")));
        values.put("Cuc", text(context.get("CUC_CODE")));
        // 3 cột view đang để rỗng (alias) — chưa có nguồn theo người lập; anh Hà sửa view khi có bảng đồng bộ.
        values.put("DiemKho", text(context.get("DIEM_KHO_CODE")));
        values.put("Ngan", text(context.get("NGAN_CODE")));
        values.put("Lo", text(context.get("LO_CODE")));
        // Nơi gọi ghi đè sau cùng: Chi cục theo vị trí kho của chứng từ, Điểm kho/Ngăn/Lô theo chứng từ.
        request.getTokens().forEach((key, value) -> {
            if (value != null && !value.isBlank()) {
                values.put(key, value);
            }
        });

        String rule = text(docType.get("NUMBERING_RULE"));
        long unitId = counterUnit(request, context, rule, values.get(TOKEN_CHI_CUC));
        values.put("So", String.format("%0" + SEQ_WIDTH + "d", nextSeq(docTypeId, unitId)));

        String docNo = DocNumberFormat.format(rule, values);
        log.info("Cấp số chứng từ {} (đơn vị đếm {}, người lập {}): {}",
                request.getDocTypeCode(), unitId, request.getUsername(), docNo);
        return docNo;
    }

    /**
     * Đơn vị trục đếm. Mỗi đơn vị một dãy CHỈ KHI số có chứa Chi cục — nếu nguyên tắc không có {@code {ChiCuc}}
     * hoặc không xác định được Chi cục thì 2 đơn vị đếm riêng sẽ cùng ra {@code …/0001/…} và vỡ UNIQUE số chứng
     * từ; khi đó cả loại chứng từ dùng chung dãy {@link #UNKNOWN_COUNTER_UNIT}.
     */
    private static long counterUnit(DocNumberingRequest request, Map<String, Object> context, String rule, String chiCuc) {
        if (chiCuc == null || chiCuc.isBlank() || !DocNumberFormat.usesToken(rule, TOKEN_CHI_CUC)) {
            return UNKNOWN_COUNTER_UNIT;
        }
        if (request.getCounterUnitId() != null) {
            return request.getCounterUnitId();
        }
        return context.get("COUNTER_UNIT_ID") instanceof Number number ? number.longValue() : UNKNOWN_COUNTER_UNIT;
    }

    /**
     * Ngữ cảnh người lập từ view. View chưa tạo (DEV chưa chạy script) hoặc user không có dòng thì trả rỗng —
     * KHÔNG chặn việc lưu chứng từ, các thành phần thiếu bị bỏ khỏi số.
     */
    private Map<String, Object> userContext(String username) {
        if (username == null || username.isBlank()) {
            return Map.of();
        }
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(SELECT_USER_CONTEXT,
                    new MapSqlParameterSource("username", username.trim()));
            return rows.isEmpty() ? Map.of() : rows.get(0);
        } catch (DataAccessException ex) {
            log.warn("Không đọc được V_DOC_NO_USER_CONTEXT cho {}: {}", username, ex.getMessage());
            return Map.of();
        }
    }

    /** Tạo dòng đếm nếu chưa có (MERGE), khóa dòng (FOR UPDATE), tăng 1. */
    private int nextSeq(long docTypeId, long unitId) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("objectType", OBJECT_TYPE_DOC_TYPE)
                .addValue("objectId", docTypeId)
                .addValue("unitId", unitId);
        jdbc.update(MERGE_COUNTER, params);
        Number current = jdbc.queryForObject(LOCK_COUNTER, params, Number.class);
        int nextSeq = (current == null ? 0 : current.intValue()) + 1;
        jdbc.update(UPDATE_COUNTER, new MapSqlParameterSource(params.getValues()).addValue("nextSeq", nextSeq));
        return nextSeq;
    }

    private static String text(Object value) {
        return value == null ? null : value.toString();
    }

    private static String firstNonBlank(String first, String second) {
        return first != null && !first.isBlank() ? first : second;
    }
}
