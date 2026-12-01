package com.fis.configengine.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

/**
 * Danh mục thuộc tính động của hàng hóa/VTTB (bảng GOODS_ATTRIBUTE).
 * DATA_TYPE = NUMBER/TEXT/DATE/BOOL/DROPDOWN/MULTISELECT/CHECKLIST;
 * 3 kiểu danh sách khai giá trị ở {@link GoodsAttributeValue}.
 *
 * @author system
 * @since 2026-08-03
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "GOODS_ATTRIBUTE")
@AllArgsConstructor
@NoArgsConstructor
public class GoodsAttribute {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_GOODS_ATTRIBUTE")
    @SequenceGenerator(sequenceName = "SEQ_GOODS_ATTRIBUTE", name = "SEQ_GOODS_ATTRIBUTE", allocationSize = 1)
    @Column(name = "ATTRIBUTE_ID")
    private Long id;

    @Column(name = "ATTRIBUTE_CODE", length = 30, nullable = false)
    private String attributeCode;

    @Column(name = "ATTRIBUTE_NAME", length = 255, nullable = false)
    private String attributeName;

    @Column(name = "DATA_TYPE", length = 20, nullable = false)
    private String dataType;

    @Column(name = "MEASURE_UNIT", length = 30)
    private String measureUnit;

    @Column(name = "GOODS_CATEGORY_ID")
    private Long goodsCategoryId;

    @Column(name = "IS_REQUIRED")
    private Integer isRequired;

    @Column(name = "IS_SYSTEM")
    private Integer isSystem;

    @Column(name = "STATUS")
    private Integer status;

    // ==== Cột bổ sung 2026-08-11: entity phải mô tả ĐỦ cột của bảng, kể cả cột
    // luồng nghiệp vụ của service này chưa dùng (tránh lệch entity ↔ DB). ====
    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "DESCRIPTION", length = 500)
    private String description;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;
}
