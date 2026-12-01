package com.fis.category.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Điều kiện lọc khi nạp dòng cho một lưới — ánh xạ bảng {@code DOC_TYPE_GRID_PARAM}.
 * Chỉ dùng khi {@code DOC_TYPE_GRID.SOURCE_KIND} là {@code API} hoặc {@code STOCK}.
 *
 * @author system
 * @since 2026-09-22
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "DOC_TYPE_GRID_PARAM")
@AllArgsConstructor
@NoArgsConstructor
public class DocTypeGridParam {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_DOC_TYPE_GRID_PARAM")
    @SequenceGenerator(sequenceName = "SEQ_DOC_TYPE_GRID_PARAM", name = "SEQ_DOC_TYPE_GRID_PARAM", allocationSize = 1)
    @Column(name = "DOC_TYPE_GRID_PARAM_ID")
    private Long docTypeGridParamId;

    /** Lưới được lọc — DOC_TYPE_GRID.DOC_TYPE_GRID_ID. */
    @Column(name = "DOC_TYPE_GRID_ID", nullable = false)
    private Long docTypeGridId;

    /** Tên tham số gửi đi: warehouseId · contractNo. */
    @Column(name = "PARAM_NAME", length = 60, nullable = false)
    private String paramName;

    /** Lấy giá trị ô đang chọn trên form làm tham số. Rỗng khi dùng FIXED_VALUE. */
    @Column(name = "FROM_FIELD_KEY", length = 60)
    private String fromFieldKey;

    /** Hằng số, dùng khi điều kiện không phụ thuộc form. Rỗng khi dùng FROM_FIELD_KEY. */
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
