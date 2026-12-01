package com.fis.configengine.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Bản đọc CHỈ ĐỌC của {@code DOC_FIELD_KEY} (category-service sở hữu CRUD) — từ điển trường toàn
 * hệ thống, nguồn thật của {@code DATA_TYPE} cho mọi field key (kể cả cột lưới —
 * {@code DOC_TYPE_FIELD} không tự mang cột này). Xem javadoc {@link DocType} về lý do có bản đọc
 * riêng (không gọi HTTP).
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "DOC_FIELD_KEY")
@AllArgsConstructor
@NoArgsConstructor
public class DocFieldKey {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_DOC_FIELD_KEY")
    @SequenceGenerator(sequenceName = "SEQ_DOC_FIELD_KEY", name = "SEQ_DOC_FIELD_KEY", allocationSize = 1)
    @Column(name = "DOC_FIELD_KEY_ID")
    private Long docFieldKeyId;

    @Column(name = "FIELD_KEY", length = 60, nullable = false)
    private String fieldKey;

    @Column(name = "LABEL_VI", length = 255, nullable = false)
    private String labelVi;

    /** STRING|NUMBER|DATE|BOOLEAN|CODE. */
    @Column(name = "DATA_TYPE", length = 20, nullable = false)
    private String dataType;

    /** HEADER|ATTR|CONTENT|XREF (CONTENT = DOC_CONTENT, xem DocContentService). */
    @Column(name = "STORAGE", length = 20, nullable = false)
    private String storage;

    @Column(name = "LINK_TYPE", length = 30)
    private String linkType;

    @Column(name = "SOURCE_KIND", length = 20)
    private String sourceKind;

    @Column(name = "SOURCE_REF", length = 2000)
    private String sourceRef;

    @Column(name = "SHOW_IN_LIST", nullable = false)
    private Integer showInList;

    @Column(name = "CLICK_ACTION", length = 30)
    private String clickAction;

    @Column(name = "CLICK_TARGET", length = 200)
    private String clickTarget;

    @Column(name = "DESCRIPTION", length = 1000)
    private String description;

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
