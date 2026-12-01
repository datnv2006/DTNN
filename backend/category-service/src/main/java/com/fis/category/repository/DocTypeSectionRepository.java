package com.fis.category.repository;

import com.fis.category.entity.DocTypeSection;
import com.fis.data.repository.BaseRepository;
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
public interface DocTypeSectionRepository extends BaseRepository<DocTypeSection, Long> {

    List<DocTypeSection> findByDocTypeIdOrderBySortOrderAsc(Long docTypeId);

    List<DocTypeSection> findByDocTypeIdInOrderByDocTypeIdAscSortOrderAsc(Collection<Long> docTypeIds);

    void deleteByDocTypeId(Long docTypeId);

    /** Đếm số khối theo lô — dùng cho badge "Cấu hình" ở màn danh sách, tránh N+1. */
    @Query("select s.docTypeId, count(s) from DocTypeSection s where s.docTypeId in :docTypeIds group by s.docTypeId")
    List<Object[]> countGroupByDocTypeId(@Param("docTypeIds") Collection<Long> docTypeIds);
}
