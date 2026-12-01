package com.fis.configengine.dto;

import java.util.List;

/** Nội dung cho phép chỉnh riêng trong popup; không nhận các cột/luồng của chứng từ. */
public record DocPreviewContentDto(Long docHeaderId, String revision, boolean editable,
                                   String readOnlyReason, List<Field> fields) {
    public record Field(String fieldKey, String label, String html) { }
}
