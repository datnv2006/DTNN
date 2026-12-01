package com.fis.configengine.repository;

import com.fis.configengine.dto.DataPermissionRuleDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.sql.Clob;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Đọc cấu hình phân quyền dữ liệu bằng JDBC thuần, trên connection LẤY TRỰC TIẾP từ DataSource.
 *
 * <p><b>Tại sao không dùng JPA repository ở đây:</b> các truy vấn này chạy trên đường enforcement —
 * bên trong {@code StatementInspector.inspect()}, tức là lúc Hibernate ĐANG chuẩn bị một statement
 * khác. Gọi repository ở thời điểm đó là tái nhập (re-entrant) vào chính Hibernate session đang dở:
 * có thể kích hoạt flush -> lại chuẩn bị statement -> lồng nhau, hoặc tranh chấp connection của
 * session. Dùng connection riêng thì hoàn toàn tách khỏi session/transaction hiện tại.
 *
 * <p>Kết quả được cache (in-process + Redis) nên đường này rất ít khi chạy — chỉ khi cache miss.
 *
 * <p>Repository JPA vẫn dùng cho CRUD từ controller (không nằm trên đường enforcement).
 *
 * @author system
 * @since 2026-08-04
 */
@Slf4j
@Repository
@RequiredArgsConstructor
public class DataPermissionJdbcReader {

    private static final String SQL_ACTIVE_ENTITIES =
            "SELECT DISTINCT UPPER(ENTITY_NAME) FROM DATA_PERMISSION_RULE WHERE STATUS = 1";

    /** GLOBAL + USER (v1 không xử lý GROUP); sắp theo priority để giữ thứ tự ưu tiên. */
    private static final String SQL_EFFECTIVE_RULES = """
            SELECT r.ID, r.ENTITY_NAME, r.RULE_CODE, r.RULE_NAME, r.RULE_JSON
            FROM   DATA_PERMISSION_ASSIGNMENT a
            JOIN   DATA_PERMISSION_RULE r ON r.ID = a.RULE_ID
            WHERE  a.STATUS = 1
              AND  r.STATUS = 1
              AND  UPPER(a.ENTITY_NAME) = ?
              AND  (a.SUBJECT_TYPE = 'GLOBAL' OR (a.SUBJECT_TYPE = 'USER' AND a.SUBJECT_ID = ?))
            ORDER  BY a.PRIORITY ASC, a.ID ASC
            """;

    private final DataSource dataSource;

    /** Tập bảng đang bị enforce. Rỗng = không enforce gì. */
    public Set<String> findActiveEntityNames() {
        Set<String> names = new LinkedHashSet<>();
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(SQL_ACTIVE_ENTITIES);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                String name = rs.getString(1);
                if (name != null && !name.isBlank()) {
                    names.add(name.trim().toUpperCase());
                }
            }
        } catch (Exception e) {
            log.warn("Không đọc được danh sách bảng cần phân quyền: {}", e.getMessage());
            throw new IllegalStateException(e);
        }
        return names;
    }

    /** Rule hiệu lực (GLOBAL + USER) của 1 user cho 1 bảng, đã bỏ rule trùng, giữ thứ tự priority. */
    public List<DataPermissionRuleDto> findEffectiveRules(String entityName, String userId) {
        List<DataPermissionRuleDto> rules = new ArrayList<>();
        Set<Long> seen = new LinkedHashSet<>();
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(SQL_EFFECTIVE_RULES)) {
            ps.setString(1, entityName == null ? "" : entityName.trim().toUpperCase());
            ps.setString(2, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    long id = rs.getLong("ID");
                    if (!seen.add(id)) {
                        continue;               // 1 rule gán nhiều lần (GLOBAL + USER) -> lấy 1
                    }
                    rules.add(DataPermissionRuleDto.builder()
                            .id(id)
                            .entityName(rs.getString("ENTITY_NAME"))
                            .ruleCode(rs.getString("RULE_CODE"))
                            .ruleName(rs.getString("RULE_NAME"))
                            .ruleJson(readClob(rs, "RULE_JSON"))
                            .status(1)
                            .build());
                }
            }
        } catch (Exception e) {
            log.warn("Không đọc được rule hiệu lực cho bảng {}: {}", entityName, e.getMessage());
            throw new IllegalStateException(e);
        }
        return rules;
    }

    /** RULE_JSON là CLOB — đọc qua getClob để tránh giới hạn getString của driver. */
    private String readClob(ResultSet rs, String column) throws SQLException {
        Clob clob = rs.getClob(column);
        if (clob == null) {
            return null;
        }
        try {
            return clob.getSubString(1, (int) clob.length());
        } finally {
            clob.free();
        }
    }
}
