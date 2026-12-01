package com.fis.category.repository;

import com.fis.category.dto.WarehousePermissionDto.User;
import com.fis.category.dto.WarehousePermissionDto.UserPage;
import com.fis.core.exception.BadRequestException;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/** Danh bạ chỉ đọc từ dữ liệu đã đồng bộ, USER_ID của phân quyền là UUID Keycloak. */
@Repository
@RequiredArgsConstructor
public class WarehousePermissionUserReader {
    private final NamedParameterJdbcTemplate jdbc;
    private static final String FROM = """
            FROM SYNC_USER u
            LEFT JOIN SYNC_ORG_UNIT o ON o.ORG_UNIT_ID = u.ORG_UNIT_ID
            LEFT JOIN SYNC_POSITION p ON p.POSITION_ID = u.POSITION_ID
            """;
    private static final String SELECT = """
            SELECT u.KEYCLOAK_ID, u.EMPLOYEE_CODE, u.USERNAME, u.FULL_NAME,
                   o.NAME AS ORG_NAME, p.NAME AS POSITION_NAME, u.STATUS
            """;
    // All SQL fragments are constants; user input is supplied exclusively through named parameters.
    // Chỉ so trên đúng chữ FE hiện (họ tên/mã CB rơi về USERNAME khi trống, kèm đơn vị) — so cả
    // USERNAME ẩn thì "01" khớp "ketoan01" mà dòng hiện ra không có "01" nào.
    private static final String SEARCH_WHERE = """
            WHERE u.STATUS = 1 AND u.KEYCLOAK_ID IS NOT NULL
              AND (LOWER(NVL(u.EMPLOYEE_CODE, u.USERNAME)) LIKE :q ESCAPE '!'
              OR LOWER(NVL(u.FULL_NAME, u.USERNAME)) LIKE :q ESCAPE '!' OR LOWER(o.NAME) LIKE :q ESCAPE '!')
            """;
    private static final String COUNT_USERS = "SELECT COUNT(*) " + FROM + SEARCH_WHERE;
    private static final String SEARCH_USERS = SELECT + FROM + SEARCH_WHERE
            + " ORDER BY u.FULL_NAME, u.USERNAME, u.USER_ID OFFSET :offset ROWS FETCH NEXT :size ROWS ONLY";
    private static final RowMapper<User> MAPPER = (rs, row) -> new User(rs.getString("KEYCLOAK_ID"),
            rs.getString("EMPLOYEE_CODE"), rs.getString("USERNAME"), rs.getString("FULL_NAME"),
            rs.getString("ORG_NAME"), rs.getString("POSITION_NAME"), rs.getInt("STATUS") == 1);

    public UserPage search(String keyword, int page, int size) {
        if (page < 1 || size < 1 || size > 100 || (long) (page - 1) * size > Integer.MAX_VALUE) {
            throw new BadRequestException("Phân trang không hợp lệ (kích thước 1–100).");
        }
        String q = keyword == null ? "" : keyword.trim().toLowerCase(java.util.Locale.ROOT);
        if (q.length() > 255) throw new BadRequestException("Từ khóa tìm kiếm tối đa 255 ký tự.");
        q = "%" + q.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
        var params = Map.of("q", q, "offset", (page - 1) * size, "size", size);
        Long total = jdbc.queryForObject(COUNT_USERS, params, Long.class);
        List<User> users = jdbc.query(SEARCH_USERS, params, MAPPER);
        return new UserPage(users, total == null ? 0 : total, page, size);
    }

    public List<User> findByIds(Collection<String> ids) {
        return ids.isEmpty() ? List.of() : jdbc.query(SELECT + FROM +
                " WHERE u.KEYCLOAK_ID IN (:ids)", Map.of("ids", ids), MAPPER);
    }
}
