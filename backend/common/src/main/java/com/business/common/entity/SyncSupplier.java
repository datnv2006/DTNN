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
 * ĐỒNG BỘ nhà thầu / nhà cung cấp (bảng {@code SYNC_SUPPLIER}).
 *
 * <p>Bảng này <b>CHỈ ĐỌC</b> — ghi do hệ thống hợp đồng phụ trách;
 * {@code SUPPLIER_CODE} là khoá đối soát khi đồng bộ lại. Chứng từ vẫn giữ
 * {@code PARTNER_ORG} dạng chuỗi để IN (bên kia sửa tên thì bản đã ký không đổi
 * theo), cột {@code SUPPLIER_ID} chỉ để tra.</p>
 *
 * @author system
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "SYNC_SUPPLIER")
@AllArgsConstructor
@NoArgsConstructor
public class SyncSupplier {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_SYNC_SUPPLIER")
    @SequenceGenerator(sequenceName = "SEQ_SYNC_SUPPLIER", name = "SEQ_SYNC_SUPPLIER", allocationSize = 1)
    @Column(name = "SUPPLIER_ID")
    private Long supplierId;

    /** Mã nhà thầu/NCC bên hệ thống hợp đồng — khoá đối soát khi đồng bộ lại (UNIQUE). */
    @Column(name = "SUPPLIER_CODE", length = 50, nullable = false, unique = true)
    private String supplierCode;

    /** Tên nhà thầu / nhà cung cấp. */
    @Column(name = "SUPPLIER_NAME", length = 255, nullable = false)
    private String supplierName;

    /** Mã số thuế. */
    @Column(name = "TAX_CODE", length = 20)
    private String taxCode;

    /** Địa chỉ. */
    @Column(name = "ADDRESS", length = 255)
    private String address;

    /** Người đại diện. */
    @Column(name = "REPRESENTATIVE", length = 150)
    private String representative;

    /** Điện thoại. */
    @Column(name = "PHONE", length = 20)
    private String phone;

    /** Số tài khoản. */
    @Column(name = "BANK_ACCOUNT", length = 30)
    private String bankAccount;

    /** Ngân hàng. */
    @Column(name = "BANK_NAME", length = 150)
    private String bankName;

    /** Lần đồng bộ gần nhất. */
    @Column(name = "SYNCED_AT")
    private LocalDateTime syncedAt;

    /** Hoạt động 1 / Ngừng 0 (CHECK IN (0,1)). */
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