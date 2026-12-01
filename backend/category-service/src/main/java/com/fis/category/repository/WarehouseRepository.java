package com.fis.category.repository;

import com.fis.category.entity.Warehouse;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * @author system
 * @since 2026-07-21
 */
@Repository
public interface WarehouseRepository extends BaseRepository<Warehouse, Long> {

    boolean existsByCode(String code);

    Optional<Warehouse> findByCode(String code);

    long countByParentId(Long parentId);

    long countByParentIdAndStatus(Long parentId, Integer status);

    List<Warehouse> findAllByOrderBySortOrderAscIdAsc();

    List<Warehouse> findAllByStatusOrderBySortOrderAscIdAsc(Integer status);

    /** Nút Bộ/ngành: gốc cây (không cha), không có cấp, mã = mã Bộ trong AP_DOMAIN MINISTRY. */
    Optional<Warehouse> findFirstByCodeAndParentIdIsNullAndWhLevelIsNull(String code);
}
