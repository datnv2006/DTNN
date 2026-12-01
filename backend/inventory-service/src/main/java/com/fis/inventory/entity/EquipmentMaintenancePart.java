package com.fis.inventory.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Bộ phận thiết bị của hồ sơ bảo hành (bảng EQUIPMENT_MAINTENANCE_PART).
 *
 * <p>Chỉ có dòng khi {@code EQUIPMENT_MAINTENANCE.SERIAL_TYPE = 3} (quản lý serial theo thiết bị và bộ phận):
 * mỗi bộ phận một serial riêng (VD máy phát điện 4 bộ phận → 4 dòng). Hồ sơ cha tham chiếu bằng cột id thuần,
 * không {@code @ManyToOne} (backend/CLAUDE.md §6).</p>
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "EQUIPMENT_MAINTENANCE_PART")
@AllArgsConstructor
@NoArgsConstructor
public class EquipmentMaintenancePart {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_EQUIPMENT_MAINTENANCE_PART")
    @SequenceGenerator(
            sequenceName = "SEQ_EQUIPMENT_MAINTENANCE_PART",
            name = "SEQ_EQUIPMENT_MAINTENANCE_PART",
            allocationSize = 1)
    @Column(name = "EQUIPMENT_MAINTENANCE_PART_ID")
    private Long equipmentMaintenancePartId;

    @Column(name = "EQUIPMENT_MAINTENANCE_ID", nullable = false)
    private Long equipmentMaintenanceId;

    /** STT dòng trên bảng (1..n) — service đánh lại khi lưu. */
    @Column(name = "ROW_NO")
    private Integer rowNo;

    @Column(name = "PART_NAME", length = 100)
    private String partName;

    @Column(name = "PART_SERIAL_NO", length = 100, nullable = false)
    private String partSerialNo;

    // ----- Audit (§6: 4 cột, set thủ công) -----

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}
