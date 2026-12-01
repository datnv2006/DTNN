package com.fis.configengine.service;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Map;
import java.util.Set;

/**
 * Nội dung soạn thảo dài của chứng từ động (DOC_CONTENT) — khoá có {@code DOC_FIELD_KEY.STORAGE='CONTENT'}.
 *
 * <p>Không gọi trực tiếp từ luồng chứng từ: {@code DocAttrService} tự tách khoá CONTENT ra ghi vào đây và gộp
 * lại khi đọc, nên mọi chỗ đang dùng {@code attrs} (form, sao chép) nhận giá trị như trường thường. Riêng bản in
 * đọc qua {@link #getContentsAsText}/{@link #contentsToText} vì mẫu DOCX/Jasper điền CHỮ, không hiểu HTML.
 */
public interface DocContentService {

    /** {@code DOC_FIELD_KEY.STORAGE} của khoá lưu ở DOC_CONTENT. */
    String STORAGE_CONTENT = "CONTENT";

    /** Trong {@code fieldKeys}, những khoá nào khai {@code STORAGE=CONTENT}. */
    Set<String> contentKeys(Collection<String> fieldKeys);

    /**
     * Nội dung (HTML) của 1 chứng từ, key = FIELD_KEY. Chỉ trả khoá HIỆN đang khai STORAGE=CONTENT — khoá đã
     * chuyển về ATTR thì dòng cũ bị bỏ qua để không đè giá trị mới ở DOC_ATTR.
     */
    Map<String, String> getContents(Long docHeaderId);

    /** Như {@link #getContents} nhưng đã chuyển HTML sang văn bản thuần (xuống dòng theo đoạn) để điền mẫu in. */
    Map<String, String> getContentsAsText(Long docHeaderId);

    /**
     * Chỉ các khoá STORAGE=CONTENT có trong {@code attrs}, đã lọc + đổi HTML sang văn bản thuần (in thẳng từ form).
     * Trả map RIÊNG để người gọi {@code putAll} đè lên — không có khoá CONTENT nào thì map rỗng.
     */
    Map<String, String> contentsToText(Map<String, String> attrs);

    /**
     * Upsert từng key có mặt trong {@code contents} (cùng luật DOC_ATTR: key vắng mặt giữ nguyên). HTML được
     * lọc trước khi lưu; không còn chữ/ảnh nào thì lưu NULL.
     */
    void upsertContents(Long docHeaderId, Map<String, String> contents);

    /** Stamp {@code UPDATED_*} khi xoá mềm chứng từ cha — không xoá dòng. */
    void touchByDocHeaderId(Long docHeaderId, String updatedBy, LocalDateTime updatedAt);
}
