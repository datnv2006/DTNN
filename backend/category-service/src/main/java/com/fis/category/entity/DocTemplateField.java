package com.fis.category.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Ánh xạ placeholder trong tệp {@code .docx} sang trường — ánh xạ bảng
 * {@code DOC_TEMPLATE_FIELD}. {@code GRID_KEY} khác NULL = placeholder nằm trong vùng LẶP theo
 * dòng lưới.
 *
 * @author system
 * @since 2026-09-22
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "DOC_TEMPLATE_FIELD")
@AllArgsConstructor
@NoArgsConstructor
public class DocTemplateField {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_DOC_TEMPLATE_FIELD")
    @SequenceGenerator(sequenceName = "SEQ_DOC_TEMPLATE_FIELD", name = "SEQ_DOC_TEMPLATE_FIELD", allocationSize = 1)
    @Column(name = "DOC_TEMPLATE_FIELD_ID")
    private Long docTemplateFieldId;

    @Column(name = "DOC_TYPE_ID", nullable = false)
    private Long docTypeId;

    /** Chuỗi trong tệp .docx, vd ${SO_HOP_DONG}. UNIQUE trong một chứng từ. */
    @Column(name = "PLACEHOLDER", length = 100, nullable = false)
    private String placeholder;

    /** HEADER|ATTR|SIGNATURE|SYSTEM. */
    @Column(name = "SOURCE_KIND", length = 20, nullable = false)
    private String sourceKind;

    /** DOC_FIELD_KEY.FIELD_KEY (ATTR) hoặc tên cột (HEADER). */
    @Column(name = "FIELD_KEY", length = 60)
    private String fieldKey;

    /** Khác NULL = placeholder nằm trong VÙNG LẶP của lưới này — DOC_TYPE_GRID.GRID_KEY. */
    @Column(name = "GRID_KEY", length = 60)
    private String gridKey;

    /** 'dd/MM/yyyy' · '#,##0.00'. */
    @Column(name = "FORMAT_PATTERN", length = 50)
    private String formatPattern;

    /** UPPER|NUMBER_TO_WORDS|DATE_VI|ROW_INDEX|OPTION_LABEL; ghép bằng "+" (vd OPTION_LABEL+UPPER). */
    @Column(name = "TRANSFORM", length = 30)
    private String transform;

    /** In gì khi NULL — tránh in chữ 'null'. */
    @Column(name = "DEFAULT_TEXT", length = 255)
    private String defaultText;

    @Column(name = "SORT_ORDER")
    private Integer sortOrder;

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
