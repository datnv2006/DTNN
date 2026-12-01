package com.fis.category.model.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Một dòng trong danh sách quy trình. CỐ Ý không kèm {@code bpmnXml}: nội dung nằm trên MinIO,
 * kéo về cho mỗi dòng là N lượt đọc object cho một trang danh sách.
 *
 * @author system
 * @since 2026-08-20
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WfDraftSummaryRes {

    private Long id;

    private String processKey;

    private String name;

    private String description;

    /** DRAFT / MODIFIED / PUBLISHED. */
    private String draftStatus;

    private Integer status;

    private String createdBy;

    private LocalDateTime createdAt;

    private String updatedBy;

    private LocalDateTime updatedAt;
}
