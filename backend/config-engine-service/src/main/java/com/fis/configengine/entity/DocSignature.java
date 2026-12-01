package com.fis.configengine.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

/**
 * Chữ ký đa vai trò của một chứng từ (bảng DOC_SIGNATURE).
 *
 * <p>Khoá cha là ĐA HÌNH {@code (OWNER_TABLE, OWNER_ID)} — {@code OWNER_TABLE} ∈
 * {@code DOC_HEADER} | {@code REPORT_INSTANCE}. Bản báo cáo động cũng đi qua chuỗi ký số nhưng
 * KHÔNG phải một {@code DOC_HEADER}.</p>
 *
 * <p>⚠ 2026-09-22 đã THỬ gắn thẳng {@code DOC_HEADER_ID} rồi <b>phải trả lại</b> ngay trong ngày
 * (DDL {@code 61d9240}). Đừng bỏ khoá đa hình lần nữa mà không xử lý luồng ký của
 * {@code report-service} trước. {@code DOC_CROSS_REF} thì ngược lại — nó chỉ liên kết chứng từ
 * với chứng từ nên giữ {@code DOC_HEADER_ID}; <b>đừng sửa cả cặp cùng lúc</b>.</p>
 * SIGN_ROLE = KEEPER / PRESERV_TECH (KTV bảo quản) / CHIEF_ACCOUNTANT / BRANCH_LEADER ...
 *
 * @author system
 * @since 2026-07-29
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "DOC_SIGNATURE")
@AllArgsConstructor
@NoArgsConstructor
public class DocSignature {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_DOC_SIGNATURE")
    @SequenceGenerator(sequenceName = "SEQ_DOC_SIGNATURE", name = "SEQ_DOC_SIGNATURE", allocationSize = 1)
    @Column(name = "SIGNATURE_ID")
    private Long id;

    /** Bảng cha: DOC_HEADER (chứng từ nghiệp vụ) | REPORT_INSTANCE (bản báo cáo động). */
    @Column(name = "OWNER_TABLE", length = 30, nullable = false)
    private String ownerTable;

    @Column(name = "OWNER_ID", nullable = false)
    private Long ownerId;

    @Column(name = "SIGN_ROLE", length = 30)
    private String signRole;

    /** Bên ký: INTERNAL (trong hệ thống) | EXTERNAL (đối tác ký ngoài). */
    @Column(name = "SIGN_SIDE", length = 20)
    private String signSide;

    /** Kết quả: SIGNED | REJECTED | PENDING. */
    @Column(name = "SIGN_RESULT", length = 20)
    private String signResult;

    /** Lý do từ chối ký — bắt buộc khi SIGN_RESULT=REJECTED. */
    @Column(name = "REJECT_REASON", length = 1000)
    private String rejectReason;

    /** Tham chiếu ngoài (mã giao dịch của hệ ký số bên thứ 3). */
    @Column(name = "EXT_REF", length = 200)
    private String extRef;

    @Column(name = "SIGN_ORDER")
    private Integer signOrder;

    @Column(name = "SIGNER_NAME", length = 255)
    private String signerName;

    @Column(name = "POSITION", length = 255)
    private String position;

    // ==== Cột bổ sung 2026-08-11: entity phải mô tả ĐỦ cột của bảng, kể cả cột
    // luồng nghiệp vụ của service này chưa dùng (tránh lệch entity ↔ DB). ====
    @Column(name = "CERTIFICATE_NO", length = 255)
    private String certificateNo;

    @Column(name = "CERT_TYPE", length = 10)
    private String certType;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "SIGNED_AT")
    private LocalDateTime signedAt;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    /**
     * 4 cột dưới thêm 2026-08-24 cho kiểu ký {@code HASH} (ký lên hash thay vì ký chồng lên file
     * PDF). Chứng từ nhập/xuất hiện chưa dùng, nhưng entity phải map ĐỦ MỌI CỘT của bảng
     * (CLAUDE.md §6) — bỏ trống là lệch entity ↔ DB.
     */
    @Column(name = "SIGN_MODE", length = 10)
    private String signMode;

    @Column(name = "HASH_ALGORITHM", length = 20)
    private String hashAlgorithm;

    @Column(name = "SIGNED_HASH", length = 128)
    private String signedHash;

    @Lob
    @Column(name = "SIGNATURE_VALUE")
    private String signatureValue;
}
