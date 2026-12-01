package com.fis.category.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

/**
 * Danh mục thuộc tính động của hàng hóa/VTTB — ánh xạ bảng GOODS_ATTRIBUTE.
 * DATA_TYPE = NUMBER/TEXT/DATE/BOOL/DROPDOWN/MULTISELECT/CHECKLIST (hoặc So, Chu, Ngay, Bool, Dropdown, Multiselect, Checklist);
 * 3 kiểu danh sách khai giá trị ở {@link GoodsAttributeValue}.
 *
 * @author system
 * @since 2026-09-03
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

    /** Mã thuộc tính — DB VARCHAR2(50) sau DTNN_2026_PM-153 (trước là 30). */
    @Column(name = "ATTRIBUTE_CODE", length = 50)
    private String attributeCode;

    @Column(name = "ATTRIBUTE_NAME")
    private String attributeName;

    @Column(name = "DATA_TYPE")
    private String dataType;

    @Column(name = "MEASURE_UNIT")
    private String measureUnit;

    @Column(name = "GOODS_CATEGORY_ID")
    private Long goodsCategoryId;

    /** Tên hàng áp dụng -> GOODS, cascade theo loại hàng; NULL = mọi mặt hàng (lựa chọn "Tất cả"). */
    @Column(name = "GOODS_ID")
    private Long goodsId;

    @Lob
    @Column(name = "DESCRIPTION")
    private String description;

    @Column(name = "IS_REQUIRED")
    private Integer isRequired;

    // Chỉ còn giữ vì GoodsServiceImpl vẫn đọc getManageSerial(); API không còn ghi/trả trường này
    // (BA chốt 12/10: serial chỉ nằm ở Danh mục hàng DTQG). Bỏ cột khi GoodsServiceImpl chuyển sang GOODS.MANAGE_SERIAL.
    @Column(name = "MANAGE_SERIAL")
    private Integer manageSerial;

    @Column(name = "IS_SYSTEM")
    private Integer isSystem;

    @Column(name = "STATUS")
    private Integer status;

    @Column(name = "CREATED_BY")
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY")
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}
