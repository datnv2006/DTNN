package com.fis.category.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Tham số truyền khi gọi API nạp danh sách chọn của một trường — ánh xạ bảng
 * {@code DOC_TYPE_FIELD_PARAM}.
 *
 * @author system
 * @since 2026-09-22
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "DOC_TYPE_FIELD_PARAM")
@AllArgsConstructor
@NoArgsConstructor
public class DocTypeFieldParam {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_DOC_TYPE_FIELD_PARAM")
    @SequenceGenerator(sequenceName = "SEQ_DOC_TYPE_FIELD_PARAM", name = "SEQ_DOC_TYPE_FIELD_PARAM", allocationSize = 1)
    @Column(name = "DOC_TYPE_FIELD_PARAM_ID")
    private Long docTypeFieldParamId;

    /** Trường có danh sách chọn cần tham số — DOC_TYPE_FIELD. */
    @Column(name = "DOC_TYPE_FIELD_ID", nullable = false)
    private Long docTypeFieldId;

    /** Tên tham số API, vd parentId. */
    @Column(name = "PARAM_NAME", length = 60, nullable = false)
    private String paramName;

    /** Lấy giá trị đang chọn của trường này làm tham số. */
    @Column(name = "FROM_FIELD_KEY", length = 60)
    private String fromFieldKey;

    /** Hoặc dùng giá trị cố định. */
    @Column(name = "FIXED_VALUE", length = 200)
    private String fixedValue;

    @Column(name = "SORT_ORDER")
    private Integer sortOrder;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}
