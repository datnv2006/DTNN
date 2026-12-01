package com.fis.category.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * @author system
 * @since 2026-07-21
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class WarehouseDto {

    private Long id;

    @NotBlank(message = "{warehouse.validation.code.required}")
    @Pattern(regexp = "^[A-Z0-9_-]+$", message = "{warehouse.validation.code.pattern}")
    @Size(max = 100, message = "{warehouse.validation.code.maxLength}")
    private String code;
    private Long parentId;
    /** Tên cha (hiển thị readonly) — không map từ entity. */
    private String parentName;
    /** Mã cha (hiển thị readonly) — không map từ entity. */
    private String parentCode;
    /**
     * Bộ/ngành quản lý (mã AP_DOMAIN MINISTRY) — không map từ entity: backend tính theo gốc cây khi trả về;
     * là đầu vào khi tạo/sửa Cục để đặt cha (spec 004).
     */
    private String ministryCode;
    private String name;
    private String whLevel;
    private String address;
    private BigDecimal gpsLongitude;
    private BigDecimal gpsLatitude;
    private String usageState;
    private String structureType;
    private BigDecimal buildArea;
    private BigDecimal designCapacity;
    private BigDecimal usableCapacity;
    private BigDecimal designCapacityArea;
    private BigDecimal usableCapacityArea;
    private Long warehouseTypeId;
    /** Legacy text field; retained for existing data/API compatibility. */
    private String capacity;
    private Integer completionYear;
    private String techCondition;
    private String keeper;
    private String rowNo;
    private BigDecimal area;
    private String lotOccupancy;
    private String preservationCondition;
    /** BRANCH: tỉnh/thành đặt trụ sở Chi cục. */
    private String province;
    private String note;
    private Integer sortOrder;
    private Integer status;
    private LocalDateTime createdAt;
    private String createdBy;
    private LocalDateTime updatedAt;
    private String updatedBy;
}
