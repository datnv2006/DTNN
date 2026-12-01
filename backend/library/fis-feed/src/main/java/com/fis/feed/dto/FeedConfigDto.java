package com.fis.feed.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Cấu hình feed + toàn bộ fields. POST/PUT: body không cần id/audit; PUT thay cả bộ {@code fields}. */
@Data
public class FeedConfigDto {
    private Long id;
    private String sourceKind;
    private String sourceRef;
    private String filterColumn;
    private String filterValues;
    private String targetTable;
    private String sourceCode;
    private String schemaVersion;
    private String connectionName;
    /** EN_CAMEL (mặc định khi bỏ trống) | SNAKE | CAMEL. */
    private String keyStyle;
    private String topic;
    private String note;
    private Integer status;
    private String createdBy;
    private LocalDateTime createdAt;
    private String updatedBy;
    private LocalDateTime updatedAt;
    private List<FeedFieldDto> fields = new ArrayList<>();
}
