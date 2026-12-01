package com.fis.category.repository;

import com.fis.category.entity.DocTypeGrid;
import com.fis.data.repository.BaseRepository;
import jakarta.persistence.Tuple;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/**
 * @author system
 * @since 2026-09-22
 */
@Repository
public interface DocTypeGridRepository extends BaseRepository<DocTypeGrid, Long> {

    List<DocTypeGrid> findByDocTypeIdOrderByDocTypeGridIdAsc(Long docTypeId);

    List<DocTypeGrid> findByDocTypeIdInOrderByDocTypeIdAsc(Collection<Long> docTypeIds);

    void deleteByDocTypeId(Long docTypeId);

    @Query("select g.docTypeId, count(g) from DocTypeGrid g where g.docTypeId in :docTypeIds group by g.docTypeId")
    List<Object[]> countGroupByDocTypeId(@Param("docTypeIds") Collection<Long> docTypeIds);

    /** Gộp DOC_TYPE_GRID + DOC_TYPE_GRID_PARAM thành 1 round trip (thay vì 2) khi đọc chi tiết chứng từ. */
    @Query("""
            select g as grid, p.docTypeGridParamId as paramId, p.paramName as paramName,
                   p.fromFieldKey as fromFieldKey, p.fixedValue as fixedValue, p.sortOrder as paramSortOrder
            from DocTypeGrid g
            left join DocTypeGridParam p on p.docTypeGridId = g.docTypeGridId
            where g.docTypeId = :docTypeId
            order by g.docTypeGridId asc, p.sortOrder asc
            """)
    List<Tuple> findWithParamsByDocTypeId(@Param("docTypeId") Long docTypeId);
}
