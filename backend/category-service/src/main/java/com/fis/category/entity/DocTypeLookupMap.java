package com.fis.category.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Ánh xạ khoá trong JSON API trả về sang trường trên form — ánh xạ bảng
 * {@code DOC_TYPE_LOOKUP_MAP}. API trả về NHIỀU trường → điền vào nhiều ô trên form, mỗi dòng
 * là một ánh xạ.
 *
 * @author system
 * @since 2026-09-22
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "DOC_TYPE_LOOKUP_MAP")
@AllArgsConstructor
@NoArgsConstructor
public class DocTypeLookupMap {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_DOC_TYPE_LOOKUP_MAP")
    @SequenceGenerator(sequenceName = "SEQ_DOC_TYPE_LOOKUP_MAP", name = "SEQ_DOC_TYPE_LOOKUP_MAP", allocationSize = 1)
    @Column(name = "DOC_TYPE_LOOKUP_MAP_ID")
    private Long docTypeLookupMapId;

    /** Cấu hình lấy dữ liệu — DOC_TYPE_LOOKUP. */
    @Column(name = "DOC_TYPE_LOOKUP_ID", nullable = false)
    private Long docTypeLookupId;

    /** Đường dẫn trong JSON API trả về, vd $.contract.goodsName. */
    @Column(name = "JSON_PATH", length = 500, nullable = false)
    private String jsonPath;

    /** Ô trên form được điền — DOC_FIELD_KEY.FIELD_KEY. */
    @Column(name = "FIELD_KEY", length = 60, nullable = false)
    private String fieldKey;

    /** UPPER/DATE_VI/NUMBER — đổi dạng trước khi điền. */
    @Column(name = "TRANSFORM", length = 30)
    private String transform;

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
