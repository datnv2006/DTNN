package com.fis.category.repository;

import com.fis.category.entity.DocTypeField;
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
public interface DocTypeFieldRepository extends BaseRepository<DocTypeField, Long> {

    List<DocTypeField> findByDocTypeIdOrderByGridKeyAscSortOrderAsc(Long docTypeId);

    void deleteByDocTypeId(Long docTypeId);

    /** Badge "trường" ở màn danh sách đếm CHỈ trường đầu form (GRID_KEY IS NULL) — khớp mảng {@code fields} của draft FE. */
    @Query("select f.docTypeId, count(f) from DocTypeField f where f.docTypeId in :docTypeIds and f.gridKey is null group by f.docTypeId")
    List<Object[]> countHeaderFieldsGroupByDocTypeId(@Param("docTypeIds") Collection<Long> docTypeIds);

    /**
     * Mọi dòng (đầu form + cột lưới, ở MỌI chứng từ) đang dùng một khoá — nguồn cho popup
     * "Dùng ở" và điều kiện chặn xoá của màn Từ điển trường.
     */
    List<DocTypeField> findByFieldKeyOrderByDocTypeIdAscGridKeyAsc(String fieldKey);

    @Query("select count(distinct f.docTypeId) from DocTypeField f where f.fieldKey = :fieldKey")
    long countDistinctDocTypeByFieldKey(@Param("fieldKey") String fieldKey);

    /** Bản đếm theo lô — dùng cho cột "Dùng ở" của màn danh sách Từ điển trường, tránh N+1. */
    @Query("select f.fieldKey, count(distinct f.docTypeId) from DocTypeField f where f.fieldKey in :fieldKeys group by f.fieldKey")
    List<Object[]> countDistinctDocTypeByFieldKeyIn(@Param("fieldKeys") Collection<String> fieldKeys);

    /** Gộp DOC_TYPE_FIELD + DOC_TYPE_FIELD_PARAM thành 1 round trip (thay vì 2) khi đọc chi tiết chứng từ. */
    @Query("""
            select f as field, p.docTypeFieldParamId as paramId, p.paramName as paramName,
                   p.fromFieldKey as fromFieldKey, p.fixedValue as fixedValue, p.sortOrder as paramSortOrder
            from DocTypeField f
            left join DocTypeFieldParam p on p.docTypeFieldId = f.docTypeFieldId
            where f.docTypeId = :docTypeId
            order by f.gridKey asc, f.sortOrder asc, p.sortOrder asc
            """)
    List<Tuple> findWithParamsByDocTypeId(@Param("docTypeId") Long docTypeId);
}
