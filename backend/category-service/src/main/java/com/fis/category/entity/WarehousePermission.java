package com.fis.category.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

/** Quyền gán trực tiếp; quyền kế thừa được tính theo WAREHOUSE.PARENT_ID. */
@Entity
@Table(name = "WAREHOUSE_PERMISSION", uniqueConstraints =
        @UniqueConstraint(name = "UK_WAREHOUSE_PERMISSION_1", columnNames = {"USER_ID", "WAREHOUSE_ID"}))
@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor
public class WarehousePermission {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_WAREHOUSE_PERMISSION")
    @SequenceGenerator(name = "SEQ_WAREHOUSE_PERMISSION", sequenceName = "SEQ_WAREHOUSE_PERMISSION", allocationSize = 1)
    @Column(name = "WH_PERMISSION_ID")
    private Long id;
    @Column(name = "USER_ID", nullable = false, length = 64)
    private String userId;
    @Column(name = "WAREHOUSE_ID", nullable = false)
    private Long warehouseId;
    @Column(name = "CAN_VIEW")
    private Integer canView;
    @Column(name = "CAN_EDIT")
    private Integer canEdit;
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
