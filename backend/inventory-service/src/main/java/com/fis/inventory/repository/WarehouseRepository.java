package com.fis.inventory.repository;

import com.fis.inventory.entity.Warehouse;
import com.fis.data.repository.BaseRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Repository CHỈ ĐỌC danh mục kho (WAREHOUSE) — chỉ phục vụ tra tên và lọc theo cây.
 *
 * <p>CRUD nằm ở {@code category-service}; ở đây không có service/controller đi kèm.</p>
 */
@Repository
public interface WarehouseRepository extends BaseRepository<Warehouse, Long> {

    /** Tra theo LÔ để danh sách phân trang chỉ tốn 1 query, không phải N+1. */
    List<Warehouse> findByIdIn(List<Long> ids);

    /** Tra theo MÃ kho một lượt — file nhập báo cáo chất lượng theo tháng ghi Mã Kho / Mã ngăn-lô (khớp đúng mã). */
    List<Warehouse> findByCodeIn(List<String> codes);

    /** Các node con trực tiếp — dùng để đổi "Điểm kho" thành danh sách Kho khi lọc. */
    List<Warehouse> findByParentId(Long parentId);

    /** Con trực tiếp của nhiều node một lượt — duyệt cây theo từng tầng thay vì từng node. */
    List<Warehouse> findByParentIdIn(List<Long> parentIds);

    /** Con trực tiếp của nhiều node, ổn định theo mã khi dựng danh sách phẳng. */
    List<Warehouse> findByParentIdInOrderByCodeAsc(List<Long> parentIds);

    /** Kho Bộ/ngành: mã kho trùng mã Bộ/ngành, không có kho cha và WH_LEVEL chưa khai báo. */
    Optional<Warehouse> findFirstByCodeAndWhLevelIsNullAndParentIdIsNull(String code);

    /** Kho gốc của các Bộ/ngành DTQG còn hiệu lực trong AP_DOMAIN. */
    @Query(value = """
            SELECT w.*
            FROM WAREHOUSE w
            WHERE w.PARENT_ID IS NULL
              AND w.WH_LEVEL IS NULL
              AND EXISTS (
                SELECT 1
                FROM AP_DOMAIN ad
                WHERE ad.TYPE = 'MINISTRY'
                  AND ad.VALUE = 'DTQG'
                  AND ad.STATUS = 1
                  AND ad.CODE = w.CODE
              )
            ORDER BY w.CODE
            """, nativeQuery = true)
    List<Warehouse> findDtqgMinistryRoots();

    /** Nút kho theo cấp + trạng thái, xếp theo mã — nguồn combobox Điểm kho (cấp SITE) của màn Quản lý chứng thư. */
    List<Warehouse> findByWhLevelAndStatusOrderByCodeAsc(String whLevel, Integer status);

    /** Nút kho con trực tiếp theo cấp + trạng thái — các Điểm kho (SITE) dưới một Chi cục (BRANCH). */
    List<Warehouse> findByParentIdAndWhLevelAndStatusOrderByCodeAsc(Long parentId, String whLevel, Integer status);
}
