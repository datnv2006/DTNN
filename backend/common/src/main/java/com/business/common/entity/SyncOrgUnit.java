package com.business.common.entity;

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
 * ĐỒNG BỘ đơn vị công tác (bảng {@code SYNC_ORG_UNIT}).
 *
 * @author system
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "SYNC_ORG_UNIT")
@AllArgsConstructor
@NoArgsConstructor
public class SyncOrgUnit {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_SYNC_ORG_UNIT")
    @SequenceGenerator(sequenceName = "SEQ_SYNC_ORG_UNIT", name = "SEQ_SYNC_ORG_UNIT", allocationSize = 1)
    @Column(name = "ORG_UNIT_ID")
    private Long orgUnitId;

    @Column(name = "CODE", length = 30, nullable = false, unique = true)
    private String code;

    @Column(name = "NAME", length = 255, nullable = false)
    private String name;

    /** Đơn vị cha -> {@code SYNC_ORG_UNIT.ORG_UNIT_ID} (tự tham chiếu). {@code NULL} = gốc cây bộ máy. */
    @Column(name = "PARENT_ID")
    private Long parentId;

    /** Cấp đơn vị (tạm: TONG_CUC / CUC / CHI_CUC / PHONG / BAN / TO). */
    @Column(name = "ORG_LEVEL", length = 20)
    private String orgLevel;

    /** Kho vật lý (WAREHOUSE) gắn với đơn vị này — nối cây "bộ máy" sang cây "cơ sở vật chất". */
    @Column(name = "WAREHOUSE_ID")
    private Long warehouseId;

    @Column(name = "ADDRESS", length = 500)
    private String address;

    @Column(name = "PHONE", length = 20)
    private String phone;

    /** Mã quan hệ ngân sách (Mã QHNS). */
    @Column(name = "BUDGET_REL_CODE", length = 20)
    private String budgetRelCode;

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
