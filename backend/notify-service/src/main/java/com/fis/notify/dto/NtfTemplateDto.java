package com.fis.notify.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** DTO của {@code NTF_TEMPLATE}. Controller/service KHÔNG trả entity trực tiếp (CLAUDE.md §3). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NtfTemplateDto {

    private Long id;
    private String orgUnitCode;
    private String moduleCode;
    private String channelCode;
    private String eventCode;
    private String senderCode;
    private String titleTemplate;
    private String bodyTemplate;
    private String linkTemplate;
    private String contentType;
    private Integer retryNumber;
    private Integer retryIntervalSec;
    private String sampleVariables;
    private Integer status;

    private String createdBy;
    private LocalDateTime createdAt;
    private String updatedBy;
    private LocalDateTime updatedAt;
}
