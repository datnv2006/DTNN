package com.fis.category.repository;

import com.fis.category.entity.InspectionOrgType;
import com.fis.data.repository.BaseRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;

/**
 * Repository bảng con Loại tổ chức (INSPECTION_ORG_TYPE).
 */
@Repository
public interface InspectionOrgTypeRepository extends BaseRepository<InspectionOrgType, Long> {

    List<InspectionOrgType> findByInspectionOrgIdOrderBySortOrderAsc(Long inspectionOrgId);

    List<InspectionOrgType> findByInspectionOrgIdIn(Collection<Long> inspectionOrgIds);

    @Transactional
    @Modifying
    @Query("DELETE FROM InspectionOrgType t WHERE t.inspectionOrgId = :inspectionOrgId")
    void deleteByInspectionOrgId(@Param("inspectionOrgId") Long inspectionOrgId);
}
