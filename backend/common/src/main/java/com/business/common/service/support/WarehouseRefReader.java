package com.business.common.service.support;

import com.business.common.model.response.SyncUserResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Lookup tối giản {@code WAREHOUSE} bằng {@link NamedParameterJdbcTemplate} — bảng thuộc
 * {@code category-service}, không có entity ở {@code common} nên không dùng JPA repository.
 *
 * <p>Cùng schema {@code dtnn_business} với mọi service nghiệp vụ nên chỉ SELECT đọc, không
 * cần service bên ngoài. Nếu sau này {@code category-service} tách schema thì phải đổi sang
 * gọi REST.</p>
 *
 * <p>Chỉ lấy 2 cột phục vụ enrich ({@code CODE}, {@code NAME}); bỏ qua {@code STATUS},
 * {@code WH_LEVEL}, địa chỉ… — không cần cho {@link SyncUserResponse}.</p>
 *
 * @author system
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class WarehouseRefReader {

    /** Cột khả dụng. Khoá theo {@code WAREHOUSE_ID} (sequence) — bám {@code category-service}. */
    private static final String SELECT_BY_IDS =
            "SELECT WAREHOUSE_ID AS id, CODE AS code, NAME AS name " +
            "FROM WAREHOUSE WHERE WAREHOUSE_ID IN (:ids)";

    private static final String SELECT_BY_ID =
            "SELECT WAREHOUSE_ID AS id, CODE AS code, NAME AS name " +
            "FROM WAREHOUSE WHERE WAREHOUSE_ID = :id";

    private final NamedParameterJdbcTemplate jdbc;

    /**
     * Batch lookup nhiều kho trong 1 truy vấn — chống N+1 khi enrich danh sách user.
     *
     * @param warehouseIds tập id cần tra (đã lọc null trước)
     * @return map {@code id → RelatedRef}; id nào không thấy thì KHÔNG có trong map
     *         (caller tự quyết định trả null hay object rỗng)
     */
    public Map<Long, SyncUserResponse.RelatedRef> findByIds(Set<Long> warehouseIds) {
        if (warehouseIds == null || warehouseIds.isEmpty()) {
            return Collections.emptyMap();
        }
        try {
            List<SyncUserResponse.RelatedRef> rows = jdbc.query(
                    SELECT_BY_IDS,
                    new MapSqlParameterSource("ids", warehouseIds),
                    (rs, rowNum) -> SyncUserResponse.RelatedRef.builder()
                            .id(rs.getLong("id"))
                            .code(rs.getString("code"))
                            .name(rs.getString("name"))
                            .build());
            return rows.stream()
                    .filter(r -> r.getId() != null)
                    .collect(Collectors.toMap(SyncUserResponse.RelatedRef::getId, Function.identity()));
        } catch (DataAccessException ex) {
            log.warn("Không đọc được WAREHOUSE cho batch ids={}: {}", warehouseIds, ex.getMessage());
            return Collections.emptyMap();
        }
    }

    /**
     * Lookup 1 kho — dùng cho endpoint đơn lẻ.
     *
     * @return ref hoặc null nếu id null / không tìm thấy / lỗi đọc
     */
    public SyncUserResponse.RelatedRef findById(Long warehouseId) {
        if (warehouseId == null) {
            return null;
        }
        try {
            List<SyncUserResponse.RelatedRef> rows = jdbc.query(
                    SELECT_BY_ID,
                    new MapSqlParameterSource("id", warehouseId),
                    (rs, rowNum) -> SyncUserResponse.RelatedRef.builder()
                            .id(rs.getLong("id"))
                            .code(rs.getString("code"))
                            .name(rs.getString("name"))
                            .build());
            return rows.isEmpty() ? null : rows.get(0);
        } catch (DataAccessException ex) {
            log.warn("Không đọc được WAREHOUSE id={}: {}", warehouseId, ex.getMessage());
            return null;
        }
    }
}