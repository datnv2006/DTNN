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
 * ĐỒNG BỘ từ hệ thống admin - Người dùng (bảng {@code SYNC_USER}).
 *
 * <p>Nối với các hệ thống/bảng qua {@code USERNAME} (khớp {@code preferred_username} Keycloak
 * và {@code CREATED_BY}/{@code UPDATED_BY} chứng từ), KHÔNG qua {@code USER_ID}.</p>
 *
 * @author system
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "SYNC_USER")
@AllArgsConstructor
@NoArgsConstructor
public class SyncUser {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_SYNC_USER")
    @SequenceGenerator(sequenceName = "SEQ_SYNC_USER", name = "SEQ_SYNC_USER", allocationSize = 1)
    @Column(name = "USER_ID")
    private Long userId;

    /** {@code preferred_username} của Keycloak. Giá trị nằm ở {@code CREATED_BY}/{@code UPDATED_BY}. */
    @Column(name = "USERNAME", length = 100, nullable = false, unique = true)
    private String username;

    /** {@code sub} (UUID) bên Keycloak. */
    @Column(name = "KEYCLOAK_ID", length = 64)
    private String keycloakId;

    /** Họ tên, in trên chứng từ. */
    @Column(name = "FULL_NAME", length = 255)
    private String fullName;

    /** Mã cán bộ. */
    @Column(name = "EMPLOYEE_CODE", length = 30)
    private String employeeCode;

    /** Chức vụ -> {@code SYNC_POSITION.POSITION_ID}. */
    @Column(name = "POSITION_ID")
    private Long positionId;

    /** Đơn vị công tác -> {@code SYNC_ORG_UNIT.ORG_UNIT_ID}. */
    @Column(name = "ORG_UNIT_ID")
    private Long orgUnitId;

    /** Kho chính phụ trách -> {@code WAREHOUSE.WAREHOUSE_ID}. */
    @Column(name = "WAREHOUSE_ID")
    private Long warehouseId;

    @Column(name = "EMAIL", length = 255)
    private String email;

    @Column(name = "PHONE", length = 20)
    private String phone;

    /** Hoạt động 1 / Khóa 0. */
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
