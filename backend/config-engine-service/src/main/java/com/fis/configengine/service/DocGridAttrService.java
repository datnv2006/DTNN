package com.fis.configengine.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Nghiệp vụ giá trị dòng lưới của chứng từ động (DOC_GRID_ATTR).
 *
 * <p>NGƯỢC LẠI với {@code DocAttrService}: dùng cơ chế "thay-thế-toàn-bộ theo (docHeaderId,
 * gridKey)" giống {@code DocSignatureService}, vì lưới luôn được FE resend đủ toàn bộ dòng (thêm/
 * xoá/sắp lại dòng là thao tác bình thường của lưới, không có khái niệm "dòng đang ẩn" như field
 * đơn lẻ). {@code gridKey} vắng mặt trong map submit thì lưới đó giữ nguyên dữ liệu cũ.
 */
public interface DocGridAttrService {

    /** Toàn bộ dữ liệu lưới của 1 chứng từ, key = GRID_KEY, mỗi phần tử list là 1 dòng (thứ tự = ROW_NO). */
    Map<String, List<Map<String, String>>> getGridAttrs(Long docHeaderId);

    /** Như {@link #getGridAttrs} nhưng cho NHIỀU chứng từ trong 1 lần đọc (tránh N+1 khi liệt kê). */
    Map<Long, Map<String, List<Map<String, String>>>> getGridAttrsByDocHeaderIds(List<Long> docHeaderIds);

    /**
     * Thay thế toàn bộ dòng của TỪNG {@code gridKey} có mặt trong {@code gridAttrs}. Lưới không có
     * mặt trong map thì giữ nguyên; lưới có mặt nhưng list rỗng thì xoá sạch dòng của lưới đó.
     */
    void replaceGridAttrs(Long docHeaderId, Map<String, List<Map<String, String>>> gridAttrs);

    /** Stamp {@code UPDATED_*} khi xoá mềm chứng từ cha — không xoá dòng. */
    void touchByDocHeaderId(Long docHeaderId, String updatedBy, LocalDateTime updatedAt);
}
