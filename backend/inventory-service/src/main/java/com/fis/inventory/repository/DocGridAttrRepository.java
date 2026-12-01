package com.fis.inventory.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.inventory.entity.DocGridAttr;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/**
 * Repository giá trị dòng lưới của chứng từ động (DOC_GRID_ATTR). Cơ chế thay-thế-toàn-bộ theo
 * {@code (docHeaderId, gridKey)}, giống {@code DocSignatureRepository} — lưới luôn resend đủ dòng.
 */
@Repository
public interface DocGridAttrRepository extends BaseRepository<DocGridAttr, Long> {

    List<DocGridAttr> findByDocHeaderIdOrderByGridKeyAscRowNoAsc(Long docHeaderId);

    /** Đọc lưới của NHIỀU chứng từ trong 1 lần (vd. dropdown "Chọn phiếu" thẻ kho — tránh N+1). */
    List<DocGridAttr> findByDocHeaderIdInOrderByDocHeaderIdAscGridKeyAscRowNoAsc(Collection<Long> docHeaderIds);

    void deleteByDocHeaderIdAndGridKey(Long docHeaderId, String gridKey);

    void deleteByDocHeaderId(Long docHeaderId);

    /**
     * Có chứng từ KHÁC cùng loại + cùng chiều đã lưu giá trị này ở cột {@code fieldKey} của lưới
     * {@code gridKey} không (luật {@code RULE_KIND=UNIQUE}, vd cùng serial đã xuất ở phiếu khác).
     * Chứng từ Đã hủy không tính. {@code selfId = null} khi tạo mới.
     */
    @Query("""
            SELECT CASE WHEN COUNT(g) > 0 THEN true ELSE false END
            FROM DocGridAttr g, DocHeader h
            WHERE h.docHeaderId = g.docHeaderId
              AND g.gridKey = :gridKey
              AND g.fieldKey = :fieldKey
              AND TRIM(g.value) = :value
              AND h.docTypeCode = :docTypeCode
              AND h.direction = :direction
              AND (h.approvalStatus IS NULL OR h.approvalStatus <> :excludedStatus)
              AND (h.status IS NULL OR h.status <> 0)
              AND (:selfId IS NULL OR h.docHeaderId <> :selfId)
            """)
    boolean existsValueInOtherDoc(@Param("gridKey") String gridKey, @Param("fieldKey") String fieldKey,
                                  @Param("value") String value, @Param("docTypeCode") String docTypeCode,
                                  @Param("direction") String direction, @Param("excludedStatus") String excludedStatus,
                                  @Param("selfId") Long selfId);

    /** Như {@code DocAttrRepository#existsValueOnVisibleDoc}, cho ô lưới (vd lưới đính kèm). */
    @Query("""
            SELECT CASE WHEN COUNT(g) > 0 THEN true ELSE false END
            FROM DocGridAttr g, DocHeader h
            WHERE h.docHeaderId = g.docHeaderId
              AND g.value = :value
              AND (h.status IS NULL OR h.status <> 0)
            """)
    boolean existsValueOnVisibleDoc(@Param("value") String value);
}
