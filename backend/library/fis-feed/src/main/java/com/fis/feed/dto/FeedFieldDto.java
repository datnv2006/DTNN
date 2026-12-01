package com.fis.feed.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Một trường/mảng của bản tin (JSON camelCase theo hợp đồng với FE). */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class FeedFieldDto {
    private String gridKey;
    private String sourceRef;
    private String targetName;
    private String targetSlot;
    private Integer sortOrder;
}
