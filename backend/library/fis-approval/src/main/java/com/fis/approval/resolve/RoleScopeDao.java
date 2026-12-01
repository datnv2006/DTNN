package com.fis.approval.resolve;

import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Người giữ <b>vai ký × cấp đơn vị</b> của một bước, đọc thẳng DB bằng JDBC (không chịu bộ lọc phân quyền dữ liệu:
 * đây là tra cấu hình duyệt, phải thấy người của MỌI kho).
 *
 * <p><b>Ai giữ vai ở kho W</b> (hanx chốt 12/10): cán bộ ({@code SYNC_USER}) có chức vụ mang vai
 * ({@code SYNC_POSITION.SIGN_ROLE}) VÀ được phân quyền <b>Tác động</b> ({@code WAREHOUSE_PERMISSION.CAN_EDIT = 1},
 * màn Hệ thống › Phân quyền kho) ở W hoặc ở kho tổ tiên của W — quyền gán ở cấp trên kế thừa xuống kho con. Nối user
 * qua {@code WAREHOUSE_PERMISSION.USER_ID = SYNC_USER.KEYCLOAK_ID} ⇒ cán bộ chưa có {@code KEYCLOAK_ID} không được giao.
 *
 * <p><b>Nơi gán quyền GẦN NHẤT thắng</b>: chỉ lấy người có quyền gán ở nút gần W nhất; nút đó không ai giữ vai mới
 * lên cấp trên. Vd vai {@code QUALITY_HEAD} gán cho cả Trưởng phòng KTBQ (Chi cục) lẫn Trưởng ban KHCN (Cục): bước
 * {@code QUALITY_HEAD@BRANCH} chỉ ra Trưởng phòng KTBQ, Chi cục chưa có ai mới tới Trưởng ban KHCN.
 *
 * <ul>
 *   <li>{@code scopeLevel} có giá trị: leo từ kho xuất phát tới kho cấp đó (W), rồi tìm như trên;</li>
 *   <li>{@code scopeLevel} trống: W = chính kho xuất phát ⇒ ra người có quyền ở kho gần nhất có người giữ vai.</li>
 * </ul>
 *
 * <p>Trước 12/10 gọi category-service {@code /wf-user-role/resolve} (người "thuộc kho" theo kho chính / đơn vị công
 * tác); endpoint đó cùng bảng gán tay {@code TEMP_WF_USER_ROLE} đã xoá khỏi category 12/10. ⚠️ Không viết CTE {@code WITH}: giữ cùng kiểu
 * {@code CONNECT BY} với các truy vấn cây kho khác của dự án.
 */
@Slf4j
@Repository
public class RoleScopeDao {

    /** Nhóm ứng viên (vd {@code CHIEF_ACCOUNTANT@BRANCH:6}) + tên đăng nhập những người giữ vai. */
    public record Resolution(String candidateGroup, List<String> usernames) {
    }

    /** Kho tổ tiên của :wh (kể cả chính nó), {@code LV} = 1 tại :wh, tăng dần khi lên cấp trên. */
    private static final String ANCESTORS = "SELECT WAREHOUSE_ID, WH_LEVEL, NAME AS WH_NAME, LEVEL AS LV FROM WAREHOUSE"
            + " START WITH WAREHOUSE_ID = :wh CONNECT BY NOCYCLE PRIOR PARENT_ID = WAREHOUSE_ID";

    static final String CLIMB_TO_LEVEL = "SELECT WAREHOUSE_ID FROM (" + ANCESTORS + ")"
            + " WHERE WH_LEVEL = :level ORDER BY LV FETCH FIRST 1 ROWS ONLY";

    /** Mỗi người 1 dòng: nút gán quyền gần :wh nhất của họ (DIST) — người có quyền ở nhiều kho tổ tiên không lặp. */
    static final String HOLDERS = "SELECT u.USERNAME, MIN(a.LV) AS DIST,"
            + " MIN(a.WAREHOUSE_ID) KEEP (DENSE_RANK FIRST ORDER BY a.LV) AS GRANT_WH,"
            + " MIN(a.WH_LEVEL) KEEP (DENSE_RANK FIRST ORDER BY a.LV) AS GRANT_LEVEL"
            + " FROM SYNC_USER u"
            + " JOIN SYNC_POSITION p ON p.POSITION_ID = u.POSITION_ID"
            + " JOIN WAREHOUSE_PERMISSION wp ON wp.USER_ID = u.KEYCLOAK_ID AND wp.STATUS = 1 AND wp.CAN_EDIT = 1"
            + " JOIN (" + ANCESTORS + ") a ON a.WAREHOUSE_ID = wp.WAREHOUSE_ID"
            + " WHERE p.SIGN_ROLE = :role AND p.STATUS = 1 AND u.STATUS = 1"
            + " GROUP BY u.USERNAME ORDER BY DIST, u.USERNAME";

    record Holder(String username, int dist, Long grantWarehouseId, String grantLevel) {
    }

    /**
     * Người được chọn ký THAY (popup Gửi duyệt, hanx 12/10): mọi cán bộ có quyền Tác động ở :wh hoặc kho tổ tiên tới Cục,
     * KHÔNG lọc vai. Mỗi người 1 dòng ở nơi gán gần nhất; gần trước, cùng khoảng cách theo họ tên.
     */
    static final String EDITORS = "SELECT u.USERNAME, MAX(NVL(u.FULL_NAME, u.USERNAME)) AS FULL_NAME,"
            + " MAX(p.NAME) AS POSITION_NAME, MAX(p.SIGN_ROLE) AS SIGN_ROLE, MIN(a.LV) AS DIST,"
            + " MIN(a.WAREHOUSE_ID) KEEP (DENSE_RANK FIRST ORDER BY a.LV) AS GRANT_WH,"
            + " MIN(a.WH_NAME) KEEP (DENSE_RANK FIRST ORDER BY a.LV) AS GRANT_WH_NAME"
            + " FROM SYNC_USER u"
            + " LEFT JOIN SYNC_POSITION p ON p.POSITION_ID = u.POSITION_ID AND p.STATUS = 1"
            + " JOIN WAREHOUSE_PERMISSION wp ON wp.USER_ID = u.KEYCLOAK_ID AND wp.STATUS = 1 AND wp.CAN_EDIT = 1"
            + " JOIN (" + ANCESTORS + ") a ON a.WAREHOUSE_ID = wp.WAREHOUSE_ID"
            + " WHERE u.STATUS = 1"
            + " GROUP BY u.USERNAME ORDER BY DIST, FULL_NAME";

    /** Một người chọn được: {@code signRole} = vai của chức vụ (có thể null), {@code warehouseName} = nơi gán quyền. */
    public record Editor(String username, String fullName, String positionName, String signRole,
                         Long warehouseId, String warehouseName) {
    }

    private final NamedParameterJdbcTemplate jdbc;
    private final boolean enabled;

    public RoleScopeDao(NamedParameterJdbcTemplate jdbc,
                        @Value("${approval.role-resolve-enabled:true}") boolean enabled) {
        this.jdbc = jdbc;
        this.enabled = enabled;
    }

    /** @return null nếu tắt; kết quả rỗng nếu không ai giữ vai — bên gọi biến thành lỗi có thông điệp. */
    public Resolution resolve(Long warehouseId, String scopeLevel, String signRole) {
        if (!enabled) {
            log.warn("Tra người ký theo vai đang tắt (approval.role-resolve-enabled=false) — bỏ qua {}", signRole);
            return null;
        }
        if (warehouseId == null || signRole == null || signRole.isBlank()) {
            return new Resolution(null, List.of());
        }
        boolean hasLevel = scopeLevel != null && !scopeLevel.isBlank();
        Long unitId = hasLevel ? climbTo(warehouseId, scopeLevel) : warehouseId;
        if (unitId == null) {
            // Ca hay gặp: chứng từ ở Điểm kho nhưng bước khai cấp Nhà kho/Ngăn-lô (sâu hơn) — leo lên không bao giờ tới.
            log.warn("Không có kho cấp {} khi leo từ kho {} (bước khai cấp sâu hơn kho của hồ sơ?)", scopeLevel, warehouseId);
            return new Resolution(null, List.of());
        }
        List<Holder> holders = jdbc.query(HOLDERS, Map.of("wh", unitId, "role", signRole),
                (rs, i) -> new Holder(rs.getString(1), rs.getInt(2), rs.getLong(3), rs.getString(4)));
        if (holders.isEmpty()) {
            log.warn("Không cán bộ nào giữ vai {} được quyền Tác động ở kho {} hoặc cấp trên", signRole, unitId);
            return new Resolution(null, List.of());
        }
        Holder nearest = holders.get(0);
        List<String> usernames = holders.stream()
                .filter(h -> h.dist() == nearest.dist())
                .map(Holder::username)
                .toList();
        String group = hasLevel
                ? signRole + "@" + scopeLevel + ":" + unitId
                : signRole + "@" + nearest.grantLevel() + ":" + nearest.grantWarehouseId();
        return new Resolution(group, usernames);
    }

    /** Danh sách chọn người ký thay — rỗng nếu tắt hoặc không có kho. */
    public List<Editor> editors(Long warehouseId) {
        if (!enabled || warehouseId == null) {
            return List.of();
        }
        return jdbc.query(EDITORS, Map.of("wh", warehouseId), (rs, i) -> new Editor(rs.getString("USERNAME"),
                rs.getString("FULL_NAME"), rs.getString("POSITION_NAME"), rs.getString("SIGN_ROLE"),
                rs.getLong("GRANT_WH"), rs.getString("GRANT_WH_NAME")));
    }

    private Long climbTo(Long warehouseId, String level) {
        List<Long> ids = jdbc.queryForList(CLIMB_TO_LEVEL, Map.of("wh", warehouseId, "level", level), Long.class);
        return ids.isEmpty() ? null : ids.get(0);
    }
}
