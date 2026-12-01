package com.fis.category.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Cấu hình "nhập MỘT trường thì gọi API rồi điền NHIỀU trường khác" — ánh xạ bảng
 * {@code DOC_TYPE_LOOKUP}. Khác danh sách chọn (một vào một ra) khai ở {@link DocTypeField}.
 *
 * @author system
 * @since 2026-09-22
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "DOC_TYPE_LOOKUP")
@AllArgsConstructor
@NoArgsConstructor
public class DocTypeLookup {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_DOC_TYPE_LOOKUP")
    @SequenceGenerator(sequenceName = "SEQ_DOC_TYPE_LOOKUP", name = "SEQ_DOC_TYPE_LOOKUP", allocationSize = 1)
    @Column(name = "DOC_TYPE_LOOKUP_ID")
    private Long docTypeLookupId;

    @Column(name = "DOC_TYPE_ID", nullable = false)
    private Long docTypeId;

    /** Nhập/đổi trường NÀY thì gọi API, vd CONTRACT_NO. */
    @Column(name = "TRIGGER_FIELD", length = 60, nullable = false)
    private String triggerField;

    /** ITG_ENDPOINT.CODE, loại INTERNAL_LOOKUP hoặc EXTERNAL_LOOKUP (nội bộ hay bên ngoài do ENDPOINT_TYPE quyết). */
    @Column(name = "ENDPOINT_CODE", length = 100, nullable = false)
    private String endpointCode;

    /** KEEP_SNAPSHOT|REFETCH|ASK. */
    @Column(name = "ON_EDIT_MODE", length = 20, nullable = false)
    private String onEditMode;

    /** OVERWRITE|FILL_IF_EMPTY. */
    @Column(name = "FILL_MODE", length = 20, nullable = false)
    private String fillMode;

    @Column(name = "STATUS")
    private Integer status;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}
