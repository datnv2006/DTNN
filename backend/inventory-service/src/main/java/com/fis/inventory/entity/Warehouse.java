package com.fis.inventory.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Danh mục kho (bảng WAREHOUSE) — bản CHỈ ĐỌC của {@code control-quality}.
 *
 * <p>Cây tự tham chiếu qua {@code PARENT_ID}, phân cấp bằng {@code WH_LEVEL}:
 * DEPT → BRANCH (Chi cục) → SITE (Điểm kho) → BUILDING (Kho) → COMPARTMENT (Ngăn) / LOT (Lô).</p>
 *
 * <p>Dùng để bơm tên Chi cục / Điểm kho / Kho vào danh sách biên bản và để lọc theo Điểm kho.
 * CRUD thuộc {@code category-service} — CLAUDE.md §1b liệt kê WAREHOUSE là bảng mà control-quality
 * được phép giữ thêm một bản entity chỉ để đọc.</p>
 *
 * <p>⚠️ Bản sao của {@code category-service/.../entity/Warehouse.java}: đổi cột ở đó thì phải đổi
 * cả file này (và 2 bản ở import/export), không có compiler nào nhắc.</p>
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

    @Column(name = "CODE", nullable = false)
    private String code;

    @Column(name = "PARENT_ID")
    private Long parentId;

    @Column(name = "NAME", nullable = false)
    private String name;

    /** Cấp: DEPT/BRANCH/SITE/BUILDING/LOT */
    @Column(name = "WH_LEVEL", nullable = false)
    private String whLevel;

    @Column(name = "ADDRESS")
    private String address;

    @Column(name = "GPS_LONGITUDE", precision = 12, scale = 6)
    private BigDecimal gpsLongitude;

    @Column(name = "GPS_LATITUDE", precision = 12, scale = 6)
    private BigDecimal gpsLatitude;

    /** SITE: Đang sử dụng/Tạm ngừng/Đã đóng */
    @Column(name = "USAGE_STATE")
    private String usageState;

    /** BUILDING: lưu nhãn tiếng Việt của loại kiến trúc/kết cấu kho */
    @Column(name = "STRUCTURE_TYPE")
    private String structureType;

    @Column(name = "BUILD_AREA", precision = 12, scale = 2)
    private BigDecimal buildArea;

    /** BUILDING/COMPARTMENT/LOT: tích lượng kho thiết kế theo diện tích (m²) - danh-muc-kho.md, BA vòng 8 Q21. Thêm 29/10 (chỉ DB, màn chưa nhập). */
    @Column(name = "DESIGN_CAPACITY_AREA", precision = 18, scale = 2)
    private BigDecimal designCapacityArea;

    /** BUILDING/COMPARTMENT/LOT: tích lượng kho thực tế sử dụng được theo diện tích (m²) - nguồn ô Tích lượng kho còn lại của PNK vật tư. Thêm 29/10. */
    @Column(name = "USABLE_CAPACITY_AREA", precision = 18, scale = 2)
    private BigDecimal usableCapacityArea;

    @Column(name = "CAPACITY")
    private String capacity;

    @Column(name = "COMPLETION_YEAR")
    private Integer completionYear;

    /** BUILDING: tình trạng kỹ thuật */
    @Column(name = "TECH_CONDITION")
    private String techCondition;

    @Column(name = "KEEPER")
    private String keeper;

    @Column(name = "AREA", precision = 12, scale = 2)
    private BigDecimal area;

    /** COMPARTMENT/LOT: Trống/Đang chứa hàng */
    @Column(name = "LOT_OCCUPANCY")
    private String lotOccupancy;

    @Lob
    @Column(name = "PRESERVATION_CONDITION")
    private String preservationCondition;

    /**
     * BRANCH: tỉnh/thành đặt trụ sở Chi cục (34 đơn vị hành chính cấp tỉnh sau sáp
     * nhập 2025).
     */
    @Column(name = "PROVINCE")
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
