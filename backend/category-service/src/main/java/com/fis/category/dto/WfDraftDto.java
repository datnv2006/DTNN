package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * DTO quy trình BPMN. Dùng cho cả create/update (client gửi {@code bpmnXml}) và get chi tiết
 * (service đọc {@code bpmnXml} từ MinIO trả về).
 *
 * <p>{@code bpmnXml} KHÔNG có trong kết quả tìm kiếm — xem
 * {@link com.fis.category.model.response.WfDraftSummaryRes}.
 *
 * @author system
 * @since 2026-08-20
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WfDraftDto {

    private Long id;

    private String processKey;

    private String name;

    private String description;

    /** Nội dung BPMN 2.0 XML. Bắt buộc khi create/update; được trả lại khi get chi tiết. */
    private String bpmnXml;

    /** DRAFT / MODIFIED / PUBLISHED. Read-only với client — service tự quyết. */
    private String draftStatus;

    private Integer status;

    private String createdBy;

    private LocalDateTime createdAt;

    private String updatedBy;

    private LocalDateTime updatedAt;
}
