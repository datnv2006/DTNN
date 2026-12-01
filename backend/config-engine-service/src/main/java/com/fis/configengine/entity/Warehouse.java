package com.fis.configengine.entity;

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

    @Column(name = "CODE", length = 30, nullable = false)
    private String code;

    @Column(name = "PARENT_ID")
    private Long parentId;

    @Column(name = "NAME", length = 255, nullable = false)
    private String name;

    /** Cấp: DEPT/BRANCH/SITE/BUILDING/LOT */
    @Column(name = "WH_LEVEL", length = 10, nullable = false)
    private String whLevel;

    @Column(name = "ADDRESS", length = 500)
    private String address;

    @Column(name = "GPS_LONGITUDE", precision = 12, scale = 6)
    private BigDecimal gpsLongitude;

    @Column(name = "GPS_LATITUDE", precision = 12, scale = 6)
    private BigDecimal gpsLatitude;

    /** SITE: IN_USE/SUSPENDED/CLOSED */
    @Column(name = "USAGE_STATE", length = 20)
    private String usageState;

    /** BUILDING: loại kiến trúc/kết cấu kho */
    @Column(name = "STRUCTURE_TYPE", length = 20)
    private String structureType;

    @Column(name = "BUILD_AREA", precision = 12, scale = 2)
    private BigDecimal buildArea;

    /** BUILDING/COMPARTMENT/LOT: tích lượng kho thiết kế theo diện tích (m²) - danh-muc-kho.md, BA vòng 8 Q21. Thêm 29/10 (chỉ DB, màn chưa nhập). */
    @Column(name = "DESIGN_CAPACITY_AREA", precision = 18, scale = 2)
    private BigDecimal designCapacityArea;

    /** BUILDING/COMPARTMENT/LOT: tích lượng kho thực tế sử dụng được theo diện tích (m²) - nguồn ô Tích lượng kho còn lại của PNK vật tư. Thêm 29/10. */
    @Column(name = "USABLE_CAPACITY_AREA", precision = 18, scale = 2)
    private BigDecimal usableCapacityArea;

    @Column(name = "CAPACITY", length = 50)
    private String capacity;

    @Column(name = "COMPLETION_YEAR")
    private Integer completionYear;

    /** BUILDING: tình trạng kỹ thuật */
    @Column(name = "TECH_CONDITION", length = 20)
    private String techCondition;

    @Column(name = "KEEPER", length = 100)
    private String keeper;

    @Column(name = "AREA", precision = 12, scale = 2)
    private BigDecimal area;

    /** LOT: EMPTY/OCCUPIED/MAINTENANCE */
    @Column(name = "LOT_OCCUPANCY", length = 20)
    private String lotOccupancy;

    @Lob
    @Column(name = "PRESERVATION_CONDITION")
    private String preservationCondition;

    @Lob
    @Column(name = "NOTE")
    private String note;

    @Column(name = "SORT_ORDER")
    private Integer sortOrder;

    @Column(name = "STATUS", length = 1)
    private Integer status;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;

    // ==== Cột bổ sung 2026-08-11: entity phải mô tả ĐỦ cột của bảng, kể cả cột
    // luồng nghiệp vụ của service này chưa dùng (tránh lệch entity ↔ DB). ====
    /**
     * BRANCH: tỉnh/thành đặt trụ sở Chi cục (34 đơn vị hành chính cấp tỉnh sau sáp
     * nhập 2025).
     */
    @Column(name = "PROVINCE", length = 100)
    private String province;
}
