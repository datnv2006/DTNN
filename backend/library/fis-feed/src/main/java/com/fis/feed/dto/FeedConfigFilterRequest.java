package com.fis.feed.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Bộ lọc tìm kiếm: sourceKind/status khớp đúng; sourceRef/targetTable/topic chứa chuỗi (không phân biệt hoa thường). */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class FeedConfigFilterRequest {
    private String sourceKind;
    private String sourceRef;
    private String targetTable;
    private String topic;
    private Integer status;
}
