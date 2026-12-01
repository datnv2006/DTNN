package com.fis.category.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Danh mục kho phân cấp 5 cấp trên 1 bảng tự tham chiếu.
 * Cục (DEPT) -> Chi cục (BRANCH) -> Điểm kho (SITE) -> Nhà kho (BUILDING) ->
 * Ngăn/lô (LOT).
 *
 * @author system
 * @since 2026-07-21
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "WAREHOUSE")
@AllArgsConstructor
@NoArgsConstructor
public class Warehouse {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_WAREHOUSE")
    @SequenceGenerator(sequenceName = "SEQ_WAREHOUSE", name = "SEQ_WAREHOUSE", allocationSize = 1)
    @Column(name = "WAREHOUSE_ID")
    private Long id;

    @Column(name = "CODE", nullable = false, length = 30)
    private String code;

    @Column(name = "PARENT_ID")
    private Long parentId;

    @Column(name = "NAME", nullable = false, length = 255)
    private String name;

    /** Cấp: DEPT/BRANCH/SITE/BUILDING/LOT */
    @Column(name = "WH_LEVEL", nullable = false)
    private String whLevel;

    @Column(name = "ADDRESS", length = 500)
    private String address;

    @Column(name = "GPS_LONGITUDE", precision = 12, scale = 6)
    private BigDecimal gpsLongitude;

    @Column(name = "GPS_LATITUDE", precision = 12, scale = 6)
    private BigDecimal gpsLatitude;

    /** SITE: Đang sử dụng/Tạm ngừng/Đã đóng */
    @Column(name = "USAGE_STATE", length = 30)
    private String usageState;

    /** BUILDING: lưu nhãn tiếng Việt của loại kiến trúc/kết cấu kho */
    @Column(name = "STRUCTURE_TYPE", length = 50)
    private String structureType;

    @Column(name = "BUILD_AREA", precision = 12, scale = 2)
    private BigDecimal buildArea;

    /** BUILDING/COMPARTMENT/LOT: tích lượng kho theo hồ sơ thiết kế, đơn vị tấn. */
    @Column(name = "DESIGN_CAPACITY", precision = 18, scale = 3)
    private BigDecimal designCapacity;

    /** BUILDING/COMPARTMENT/LOT: tích lượng còn sử dụng được trên thực tế, đơn vị tấn. */
    @Column(name = "USABLE_CAPACITY", precision = 18, scale = 3)
    private BigDecimal usableCapacity;

    /** BUILDING/COMPARTMENT/LOT: tích lượng kho thiết kế theo diện tích, đơn vị m² (BA vòng 8 Q21). */
    @Column(name = "DESIGN_CAPACITY_AREA", precision = 18, scale = 2)
    private BigDecimal designCapacityArea;

    /** BUILDING/COMPARTMENT/LOT: tích lượng kho thực tế sử dụng được theo diện tích, đơn vị m² — nguồn ô Tích lượng kho còn lại của PNK vật tư. */
    @Column(name = "USABLE_CAPACITY_AREA", precision = 18, scale = 2)
    private BigDecimal usableCapacityArea;

    /** Loại kho theo thiết kế CSDL; ánh xạ cho đủ cột, màn Danh mục kho chưa dùng. */
    @Column(name = "WAREHOUSE_TYPE_ID")
    private Long warehouseTypeId;

    /** Tích lượng kho còn lại (tấn) - Nhà kho/Ngăn/Lô. Thêm 12/10 */
    @Column(name = "REMAINING_CAPACITY", precision = 18, scale = 3)
    private BigDecimal remainingCapacity;

    /** Legacy text field; retained for existing data/API compatibility. */
    @Column(name = "CAPACITY", length = 50)
    private String capacity;

    @Column(name = "COMPLETION_YEAR")
    private Integer completionYear;

    /** BUILDING: tình trạng kỹ thuật */
    @Column(name = "TECH_CONDITION", length = 20)
    private String techCondition;

    @Column(name = "KEEPER", length = 100)
    private String keeper;

    /** COMPARTMENT: Dãy */
    @Column(name = "ROW_NO", length = 50)
    private String rowNo;

    @Column(name = "AREA", precision = 12, scale = 2)
    private BigDecimal area;

    /** COMPARTMENT/LOT: Trống/Đang chứa hàng */
    @Column(name = "LOT_OCCUPANCY", length = 30)
    private String lotOccupancy;

    @Lob
    @Column(name = "PRESERVATION_CONDITION")
    private String preservationCondition;

    /**
     * BRANCH: tỉnh/thành đặt trụ sở Chi cục (34 đơn vị hành chính cấp tỉnh sau sáp
     * nhập 2025).
     */
    @Column(name = "PROVINCE", length = 100)
    private String province;

    @Lob
    @Column(name = "NOTE")
    private String note;

    @Column(name = "SORT_ORDER")
    private Integer sortOrder;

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
