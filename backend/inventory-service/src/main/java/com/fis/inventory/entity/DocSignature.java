package com.fis.inventory.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Chữ ký số theo vai trên một bản ghi — bảng dùng chung {@code DOC_SIGNATURE}, đa hình qua
 * {@code OWNER_TABLE}/{@code OWNER_ID} (UK_DOC_SIGNATURE_1 = OWNER_TABLE + OWNER_ID + SIGN_ROLE).
 *
 * <p>inventory-service ghi {@code OWNER_TABLE='PRESERVATION_LOG'}: ký số từng dòng nhật ký Sổ bảo quản
 * (anh Hà 05/10: "có bảng DOC_SIGNATURE để lưu từng dòng chi tiết sổ bảo quản ký"), và
 * {@code OWNER_TABLE='PRESERVATION_BOOK'} vai {@code APPROVER}: kết quả Từ chối bìa sổ kèm lý do. Bản sao của entity
 * cùng tên ở report/import/export-service (CLAUDE.md §1b — không chia sẻ entity giữa service); đổi cột thì
 * đổi cả các bản kia. Chỉ khai các cột service này dùng.</p>
 */
@Getter
@Setter
@Entity
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Table(name = "DOC_SIGNATURE")
public class DocSignature {

    @Id
    @Column(name = "SIGNATURE_ID")
    @SequenceGenerator(name = "SEQ_DOC_SIGNATURE", sequenceName = "SEQ_DOC_SIGNATURE", allocationSize = 1)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_DOC_SIGNATURE")
    private Long signatureId;

    @Column(name = "OWNER_TABLE", length = 30, nullable = false)
    private String ownerTable;

    @Column(name = "OWNER_ID", nullable = false)
    private Long ownerId;

    @Column(name = "SIGN_ROLE", length = 30)
    private String signRole;

    @Column(name = "SIGN_ORDER")
    private Integer signOrder;

    /** Bên ký: INTERNAL | EXTERNAL (CK_DOC_SIGNATURE_1). */
    @Column(name = "SIGN_SIDE", length = 20)
    private String signSide;

    /** Kết quả ký: SIGNED | REJECTED (CK_DOC_SIGNATURE_2). */
    @Column(name = "SIGN_RESULT", length = 20)
    private String signResult;

    /** Lý do khi {@code SIGN_RESULT='REJECTED'} — Sổ bảo quản lưu lý do từ chối ở đây (anh Hà 06/10). */
    @Column(name = "REJECT_REASON", length = 1000)
    private String rejectReason;

    @Column(name = "SIGNER_NAME", length = 150)
    private String signerName;

    @Column(name = "POSITION", length = 150)
    private String position;

    @Column(name = "SIGNED_AT")
    private LocalDateTime signedAt;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;
}
