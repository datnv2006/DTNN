package com.fis.category.repository;

import com.fis.category.entity.DocTypeLookup;
import com.fis.data.repository.BaseRepository;
import jakarta.persistence.Tuple;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * @author system
 * @since 2026-09-22
 */
@Repository
public interface DocTypeLookupRepository extends BaseRepository<DocTypeLookup, Long> {

    List<DocTypeLookup> findByDocTypeIdOrderByDocTypeLookupIdAsc(Long docTypeId);

    void deleteByDocTypeId(Long docTypeId);

    /** Gộp DOC_TYPE_LOOKUP + DOC_TYPE_LOOKUP_MAP thành 1 round trip (thay vì 2) khi đọc chi tiết chứng từ. */
    @Query("""
            select lk as lookup, m.docTypeLookupMapId as mapId, m.jsonPath as jsonPath,
                   m.fieldKey as fieldKey, m.transform as transform, m.sortOrder as mapSortOrder,
                   m.status as mapStatus
            from DocTypeLookup lk
            left join DocTypeLookupMap m on m.docTypeLookupId = lk.docTypeLookupId
            where lk.docTypeId = :docTypeId
            order by lk.docTypeLookupId asc, m.sortOrder asc
            """)
    List<Tuple> findWithMapsByDocTypeId(@Param("docTypeId") Long docTypeId);
}
