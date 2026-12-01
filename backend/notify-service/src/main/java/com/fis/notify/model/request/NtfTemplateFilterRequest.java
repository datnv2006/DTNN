package com.fis.notify.model.request;

import lombok.Data;

/**
 * Bộ lọc màn danh sách template. Chỉ chứa field lọc — không dùng Bean Validation ở đây
 * (validate check-tay trong service, CLAUDE.md §12).
 */
@Data
public class NtfTemplateFilterRequest {

    /** Tìm nhanh: phủ eventCode + titleTemplate. */
    private String keyword;

    private String orgUnitCode;
    private String moduleCode;
    private String channelCode;
    private String eventCode;
    private Integer status;
}
