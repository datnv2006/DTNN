package com.fis.configengine.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.configengine.entity.DocGridAttr;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

/**
 * Repository giá trị dòng lưới của chứng từ động (DOC_GRID_ATTR). Cơ chế thay-thế-toàn-bộ theo
 * {@code (docHeaderId, gridKey)}, giống {@code DocSignatureRepository} — lưới luôn resend đủ dòng.
 */
@Repository
public interface DocGridAttrRepository extends BaseRepository<DocGridAttr, Long>, DocGridAttrRepositoryCustom {

    List<DocGridAttr> findByDocHeaderIdOrderByGridKeyAscRowNoAsc(Long docHeaderId);

    /** Đọc lưới của NHIỀU chứng từ trong 1 lần (vd. dropdown "Chọn phiếu" thẻ kho — tránh N+1). */
    List<DocGridAttr> findByDocHeaderIdInOrderByDocHeaderIdAscGridKeyAscRowNoAsc(Collection<Long> docHeaderIds);

    /** Chỉ vài cột (vd Chi cục / kho) của lưới nhiều chứng từ — cây tiến trình xếp chứng từ vào nhánh ({@code DocReadCache}). */
    List<DocGridAttr> findByDocHeaderIdInAndFieldKeyInOrderByDocHeaderIdAscGridKeyAscRowNoAsc(Collection<Long> docHeaderIds,
                                                                                              Collection<String> fieldKeys);

    void deleteByDocHeaderIdAndGridKey(Long docHeaderId, String gridKey);

    void deleteByDocHeaderId(Long docHeaderId);

    /** Stamp audit khi xoá mềm chứng từ cha — không xoá dòng. */
    @Modifying(clearAutomatically = true)
    @Query("update DocGridAttr g set g.updatedBy = :updatedBy, g.updatedAt = :updatedAt where g.docHeaderId = :docHeaderId")
    int touchByDocHeaderId(@Param("docHeaderId") Long docHeaderId, @Param("updatedBy") String updatedBy,
                           @Param("updatedAt") LocalDateTime updatedAt);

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

    /**
     * Có chứng từ cùng loại + cùng chiều, CÙNG PHẠM VI ({@code DOC_ATTR[scopeKey] = scopeValue}), đã lưu giá trị
     * này ở cột {@code fieldKey} của lưới {@code gridKey} không (luật {@code RULE_KIND=UNIQUE_SCOPED}, vd cùng
     * hợp đồng + cùng hàng ở lệnh nhập kho). Chứng từ ở một trong {@code excludedStatuses} (Đã hủy, Từ chối) và
     * chứng từ đã xoá mềm không tính.
     */
    @Query("""
            SELECT CASE WHEN COUNT(g) > 0 THEN true ELSE false END
            FROM DocGridAttr g, DocHeader h, DocAttr s
            WHERE h.docHeaderId = g.docHeaderId
              AND s.docHeaderId = h.docHeaderId
              AND g.gridKey = :gridKey
              AND g.fieldKey = :fieldKey
              AND TRIM(g.value) = :value
              AND s.fieldKey = :scopeKey
              AND TRIM(s.value) = :scopeValue
              AND h.docTypeCode = :docTypeCode
              AND h.direction = :direction
              AND (h.approvalStatus IS NULL OR h.approvalStatus NOT IN (:excludedStatuses))
              AND (h.status IS NULL OR h.status <> 0)
            """)
    boolean existsValueInScope(@Param("gridKey") String gridKey, @Param("fieldKey") String fieldKey,
                               @Param("value") String value, @Param("scopeKey") String scopeKey,
                               @Param("scopeValue") String scopeValue, @Param("docTypeCode") String docTypeCode,
                               @Param("direction") String direction,
                               @Param("excludedStatuses") Collection<String> excludedStatuses);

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
