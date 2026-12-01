package com.fis.inventory.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Danh mục hàng hóa (bảng GOODS) — bản CHỈ ĐỌC của {@code control-quality}.
 *
 * <p>Dùng để tra TÊN mặt hàng cho {@code QUALITY_CRITERIA_SET.GOODS_ID} (ô "Tên hàng hóa", cascade
 * từ Loại hàng). CRUD thuộc {@code category-service} — CLAUDE.md §1b đã liệt kê GOODS là bảng mà
 * control-quality được phép giữ thêm một bản entity chỉ để đọc.</p>
 *
 * <p>KHÔNG map {@code GOODS_CLASS}: cột đã bị bỏ khỏi DB 2026-09-09, bản của category-service chỉ
 * còn giữ một {@code @Formula} phục vụ hợp đồng REST cũ của màn danh mục — phân hệ chất lượng không
 * dùng tới.</p>
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "GOODS")
@AllArgsConstructor
@NoArgsConstructor
public class Goods {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_GOODS")
    @SequenceGenerator(sequenceName = "SEQ_GOODS", name = "SEQ_GOODS", allocationSize = 1)
    @Column(name = "GOODS_ID")
    private Long goodsId;

    @Column(name = "GOODS_CODE", length = 30, nullable = false, unique = true)
    private String goodsCode;

    @Column(name = "GOODS_NAME", length = 255, nullable = false)
    private String goodsName;

    @Lob
    @Column(name = "DESCRIPTION")
    private String description;

    /** Loại hàng cha -> GOODS_CATEGORY.GOODS_CATEGORY_ID. */
    @Column(name = "GOODS_CATEGORY_ID")
    private Long goodsCategoryId;

    /** Hàng hóa cấp trên; cấp 2 có parentId null, cấp 3 trỏ đến hàng cấp 2. */
    @Column(name = "PARENT_ID")
    private Long parentId;

    @Column(name = "SYMBOL", length = 50)
    private String symbol;

    @Column(name = "UOM", length = 30)
    private String uom;

    @Column(name = "MANAGING_LEVEL", length = 20)
    private String managingLevel;

    /** Quy chuẩn, tiêu chuẩn -> REGULATION_TYPES (đổi 2026-09-13 từ STANDARD_SPEC CLOB). */
    @Column(name = "REGULATION_TYPE_ID")
    private Long regulationTypeId;

    @Column(name = "INSURANCE_GROUP", length = 20)
    private String insuranceGroup;

    @Column(name = "SCOPE", length = 20)
    private String scope;

    @Column(name = "SORT_ORDER")
    private Integer sortOrder;

    @Column(name = "STATUS", length = 1)
    private Integer status;

    /** Loại hạt (Hạt ngắn / Hạt dài) - chỉ Lương thực. AP_DOMAIN TYPE=RICE_TYPE. Thêm 12/10 */
    @Column(name = "RICE_TYPE", length = 30)
    private String riceType;

    /** Tỷ lệ tấm - chỉ Lương thực. AP_DOMAIN TYPE=BROKEN_RATE. Thêm 12/10 */
    @Column(name = "BROKEN_RATE", length = 10)
    private String brokenRate;

    /** Thời gian lưu kho (tháng). Khai lại 12/10. Long cho khớp DTO category (GoodsDto...) */
    @Column(name = "STORAGE_DURATION")
    private Long storageDuration;

    /** Phương pháp bảo quản - chọn 1, AP_DOMAIN TYPE=PRESERVATION_METHOD. Thêm 12/10 */
    @Column(name = "PRESERVATION_METHOD", length = 30)
    private String preservationMethod;

    /** Quản lý theo số serial theo từng mặt hàng: 1 có / 0 không. Thêm 12/10 */
    @Column(name = "MANAGE_SERIAL")
    private Integer manageSerial;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}
