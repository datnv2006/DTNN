package com.fis.category.repository;

import com.fis.category.entity.PreservationCriteria;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Repository danh mục chỉ tiêu sổ bảo quản (PRESERVATION_CRITERIA).
 *
 * @author system
 * @since 2026-09-08
 */
@Repository
public interface PreservationCriteriaRepository extends BaseRepository<PreservationCriteria, Long> {

    /**
     * Kiểm tra trùng mã chỉ tiêu khi tạo mới.
     */
    boolean existsByCriteriaCode(String criteriaCode);

    /**
     * Kiểm tra trùng mã chỉ tiêu khi cập nhật (loại trừ ID hiện tại).
     */
    boolean existsByCriteriaCodeAndIdNot(String criteriaCode, Long id);

    /**
     * Tìm chỉ tiêu theo mã (dùng cho luồng import Excel / tra cứu).
     */
    Optional<PreservationCriteria> findByCriteriaCode(String criteriaCode);
}
