package com.fis.category.repository;

import com.fis.category.entity.PreservationCriteriaValue;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Repository giá trị chỉ tiêu kiểu danh sách (PRESERVATION_CRITERIA_VALUE).
 *
 * @author system
 * @since 2026-09-08
 */
@Repository
public interface PreservationCriteriaValueRepository extends BaseRepository<PreservationCriteriaValue, Long> {

    List<PreservationCriteriaValue> findByCriteriaIdOrderBySortOrderAsc(Long criteriaId);

    List<PreservationCriteriaValue> findByCriteriaIdAndStatusOrderBySortOrderAsc(Long criteriaId, Integer status);

    List<PreservationCriteriaValue> findByCriteriaIdIn(List<Long> criteriaIds);

    List<PreservationCriteriaValue> findByCriteriaIdInAndStatusOrderBySortOrderAsc(List<Long> criteriaIds, Integer status);

    void deleteByCriteriaId(Long criteriaId);
}
