package com.fis.inventory.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.inventory.entity.DocAttr;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/**
 * Repository giá trị trường đầu form của chứng từ động (DOC_ATTR). Ghi theo kiểu upsert-theo-key
 * (không replace-all) — xem {@code DocAttrService}.
 */
@Repository
public interface DocAttrRepository extends BaseRepository<DocAttr, Long> {

    List<DocAttr> findByDocHeaderId(Long docHeaderId);

    /** Trường đầu form của cả một trang danh sách trong một lần đọc. */
    List<DocAttr> findByDocHeaderIdIn(List<Long> docHeaderIds);

    DocAttr findByDocHeaderIdAndFieldKey(Long docHeaderId, String fieldKey);

    /** Chỉ các trường cần đọc của một nhóm chứng từ (không kéo cả bộ trường đầu form). */
    List<DocAttr> findByDocHeaderIdInAndFieldKeyIn(Collection<Long> docHeaderIds, Collection<String> fieldKeys);

    /**
     * Id các chứng từ loại thuộc {@code docTypeCodes} (không được rỗng) đã lưu {@code LOT_ID = lotId}, mới nhất trước (id giảm dần). Bỏ bản xoá mềm và bản
     * Từ chối / Đã hủy ({@code excludedStatuses}) — cùng cách chọn "Biên bản nhập đầy kho mới nhất của lô" của nguồn Khối lượng
     * lô hàng ở Bảng kê số lượng mẫu.
     */
    @Query("""
            SELECT h.docHeaderId
            FROM DocHeader h, DocAttr a
            WHERE a.docHeaderId = h.docHeaderId
              AND a.fieldKey = 'LOT_ID'
              AND a.value = :lotId
              AND h.docTypeCode IN :docTypeCodes
              AND (h.status IS NULL OR h.status <> 0)
              AND (h.approvalStatus IS NULL OR h.approvalStatus NOT IN :excludedStatuses)
            ORDER BY h.docHeaderId DESC
            """)
    List<Long> findLatestDocIdsByLot(@Param("docTypeCodes") Collection<String> docTypeCodes, @Param("lotId") String lotId,
                                     @Param("excludedStatuses") Collection<String> excludedStatuses, Pageable pageable);

    void deleteByDocHeaderId(Long docHeaderId);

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
}
