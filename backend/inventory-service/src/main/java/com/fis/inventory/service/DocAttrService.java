package com.fis.inventory.service;

import java.util.List;
import java.util.Map;

/**
 * Nghiệp vụ giá trị trường đầu form của chứng từ động (DOC_ATTR).
 *
 * <p>⚠ KHÔNG dùng cơ chế "thay-thế-toàn-bộ" như {@code DocSignatureService} — field có thể đang
 * ẩn theo {@code DOC_TYPE_FIELD.VISIBLE_WHEN} nên client không gửi lên, xoá sạch rồi ghi lại sẽ
 * mất giá trị đã lưu của field đang ẩn (đúng bug đã vá thật ở {@code DocDecisionServiceImpl}/
 * {@code DocOrderServiceImpl} bên import-service — ghi đè vô điều kiện làm mất
 * {@code goodsCategoryId}/{@code method} khi client không gửi field đó). {@link #upsertAttrs}
 * chỉ đụng tới đúng những key có mặt trong map, giữ nguyên mọi key vắng mặt.
 */
public interface DocAttrService {

    /** Toàn bộ giá trị trường đầu form của 1 chứng từ, key = FIELD_KEY. */
    Map<String, String> getAttrs(Long docHeaderId);

    /** Như {@link #getAttrs} cho nhiều chứng từ một lần (màn danh sách), key ngoài = DOC_HEADER_ID. */
    Map<Long, Map<String, String>> getAttrsByDocHeaderIds(List<Long> docHeaderIds);

    /**
     * Upsert từng key có mặt trong {@code attrs}. Muốn xoá 1 field thì client gửi key đó kèm giá
     * trị rỗng/null — KHÔNG xoá được bằng cách không gửi key.
     */
    void upsertAttrs(Long docHeaderId, Map<String, String> attrs);

    /** Xoá sạch — chỉ dùng khi xoá cả chứng từ cha. */
    void deleteByDocHeaderId(Long docHeaderId);
}
