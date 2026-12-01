package com.fis.configengine.repository;

import com.fis.configengine.entity.Warehouse;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * @author system
 * @since 2026-07-21
 */
@Repository
public interface WarehouseRepository extends BaseRepository<Warehouse, Long> {

    boolean existsByCode(String code);

    boolean existsByCodeAndIdNot(String code, Long id);

    long countByParentId(Long parentId);

    List<Warehouse> findAllByOrderBySortOrderAscIdAsc();

    /**
     * Id các Điểm kho / Kho / Ngăn / Lô còn hoạt động có tên chứa {@code keyword} (không phân biệt hoa/thường) — tìm nhanh
     * của danh sách chứng từ lưu các cột này dưới dạng ID nên phải tra ngược từ tên.
     */
    @org.springframework.data.jpa.repository.Query("""
            select w.id from Warehouse w
            where (w.status is null or w.status <> 0) and lower(w.name) like lower(concat('%', :keyword, '%'))""")
    List<Long> findActiveIdsByNameContaining(@org.springframework.data.repository.query.Param("keyword") String keyword);
}
