package com.fis.configengine.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.configengine.entity.DocAttr;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Repository giá trị trường đầu form của chứng từ động (DOC_ATTR). Ghi theo kiểu upsert-theo-key
 * (không replace-all) — xem {@code DocAttrService}.
 */
@Repository
public interface DocAttrRepository extends BaseRepository<DocAttr, Long>, DocAttrRepositoryCustom {

    List<DocAttr> findByDocHeaderId(Long docHeaderId);

    /** Trường đầu form của cả một trang danh sách trong một lần đọc. */
    List<DocAttr> findByDocHeaderIdIn(List<Long> docHeaderIds);

    /** Chỉ vài khoá của nhiều chứng từ (vd ô kho) — {@code DocReadCache}. */
    List<DocAttr> findByDocHeaderIdInAndFieldKeyIn(java.util.Collection<Long> docHeaderIds, java.util.Collection<String> fieldKeys);

    DocAttr findByDocHeaderIdAndFieldKey(Long docHeaderId, String fieldKey);

    void deleteByDocHeaderId(Long docHeaderId);

    /** Stamp audit khi xoá mềm chứng từ cha — không xoá dòng. */
    @Modifying(clearAutomatically = true)
    @Query("update DocAttr a set a.updatedBy = :updatedBy, a.updatedAt = :updatedAt where a.docHeaderId = :docHeaderId")
    int touchByDocHeaderId(@Param("docHeaderId") Long docHeaderId, @Param("updatedBy") String updatedBy,
                           @Param("updatedAt") LocalDateTime updatedAt);

    /**
     * Có chứng từ KHÁC cùng loại + cùng chiều đã lưu giá trị này cho trường {@code fieldKey} không
     * (luật {@code RULE_KIND=UNIQUE}). Chứng từ ở trạng thái {@code excludedStatus} (Đã hủy) không
     * còn hiệu lực nên không tính là trùng. {@code selfId = null} khi tạo mới.
     */
    @Query("""
            SELECT CASE WHEN COUNT(a) > 0 THEN true ELSE false END
            FROM DocAttr a, DocHeader h
            WHERE h.docHeaderId = a.docHeaderId
              AND a.fieldKey = :fieldKey
              AND TRIM(a.value) = :value
              AND h.docTypeCode = :docTypeCode
              AND h.direction = :direction
              AND (h.approvalStatus IS NULL OR h.approvalStatus <> :excludedStatus)
              AND (h.status IS NULL OR h.status <> 0)
              AND (:selfId IS NULL OR h.docHeaderId <> :selfId)
            """)
    boolean existsValueInOtherDoc(@Param("fieldKey") String fieldKey, @Param("value") String value,
                                  @Param("docTypeCode") String docTypeCode, @Param("direction") String direction,
                                  @Param("excludedStatus") String excludedStatus, @Param("selfId") Long selfId);

    /** Số chứng từ khác cùng loại + chiều, ở một trong các trạng thái {@code statuses}, có đủ 2 giá trị trường đầu form. */
    @Query("""
            SELECT h.docNo
            FROM DocHeader h
            WHERE h.docTypeCode = :docTypeCode
              AND h.direction = :direction
              AND h.approvalStatus IN :statuses
              AND (h.status IS NULL OR h.status <> 0)
              AND (:selfId IS NULL OR h.docHeaderId <> :selfId)
              AND EXISTS (SELECT 1 FROM DocAttr a WHERE a.docHeaderId = h.docHeaderId
                          AND a.fieldKey = :firstKey AND TRIM(a.value) = :firstValue)
              AND EXISTS (SELECT 1 FROM DocAttr b WHERE b.docHeaderId = h.docHeaderId
                          AND b.fieldKey = :secondKey AND TRIM(b.value) = :secondValue)
            ORDER BY h.docHeaderId
            """)
    List<String> findDocNosByTwoAttrs(@Param("docTypeCode") String docTypeCode, @Param("direction") String direction,
                                      @Param("statuses") java.util.Collection<String> statuses,
                                      @Param("selfId") Long selfId,
                                      @Param("firstKey") String firstKey, @Param("firstValue") String firstValue,
                                      @Param("secondKey") String secondKey, @Param("secondValue") String secondValue);

    /**
     * Có chứng từ nào lưu đúng giá trị này ở trường đầu form không (tải tệp theo đường dẫn). Có JOIN
     * {@code DOC_HEADER} để phân quyền dữ liệu áp lên chứng từ — người dùng không thấy chứng từ thì
     * cũng không tải được tệp của nó.
     */
    @Query("""
            SELECT CASE WHEN COUNT(a) > 0 THEN true ELSE false END
            FROM DocAttr a, DocHeader h
            WHERE h.docHeaderId = a.docHeaderId
              AND a.value = :value
              AND (h.status IS NULL OR h.status <> 0)
            """)
    boolean existsValueOnVisibleDoc(@Param("value") String value);

    /**
     * Các giá trị khác nhau của một trường trên chứng từ còn hiệu lực thuộc các loại cho trước, sắp theo chữ cái —
     * gợi ý cho ô nhập tự do (vd Đơn vị ban hành của văn bản). Chạy qua phân quyền dữ liệu như mọi SELECT khác.
     */
    @Query("""
            SELECT DISTINCT a.value
            FROM DocAttr a, DocHeader h
            WHERE h.docHeaderId = a.docHeaderId
              AND a.fieldKey = :fieldKey
              AND h.docTypeCode IN :docTypeCodes
              AND (h.status IS NULL OR h.status <> 0)
              AND a.value IS NOT NULL
            ORDER BY a.value
            """)
    List<String> findDistinctValues(@Param("fieldKey") String fieldKey,
                                    @Param("docTypeCodes") java.util.Collection<String> docTypeCodes);
}
