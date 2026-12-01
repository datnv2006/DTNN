package com.fis.report.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Chữ ký số của một vai trò trên một chứng từ. Bảng dùng chung, đa hình qua
 * {@code OWNER_TABLE}/{@code OWNER_ID} — phân hệ báo cáo ghi {@code OWNER_TABLE='REPORT_INSTANCE'}.
 *
 * <p><b>Bản sao thứ ba của entity này.</b> {@code import-service} và {@code export-service} đã có
 * bản riêng (xem CLAUDE.md §1b — không có entity dùng chung giữa các service). Đổi cột ở đây thì
 * phải đổi cả 3, không compiler nào nhắc — grep tên class trên toàn bộ thư mục src/main.</p>
 *
 * <p>4 cột {@code SIGN_MODE}/{@code HASH_ALGORITHM}/{@code SIGNED_HASH}/{@code SIGNATURE_VALUE} thêm
 * 2026-08-24 cho kiểu ký {@code HASH} (ký lên hash thay vì ký chồng lên file PDF). Nullable hết nên
 * chữ ký kiểu {@code PDF} và dữ liệu cũ không phải điền gì.</p>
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

    /** Bên ký: INTERNAL | EXTERNAL (CK_DOC_SIGNATURE_1). */
    @Column(name = "SIGN_SIDE", length = 20)
    private String signSide;

    /** Kết quả ký: SIGNED | REJECTED (CK_DOC_SIGNATURE_2). */
    @Column(name = "SIGN_RESULT", length = 20)
    private String signResult;

    /** Lý do từ chối ký — đi cặp với SIGN_RESULT=REJECTED. */
    @Column(name = "REJECT_REASON", length = 1000)
    private String rejectReason;

    /** Tham chiếu ngoài (mã giao dịch của hệ ký số bên thứ 3). */
    @Column(name = "EXT_REF", length = 200)
    private String extRef;

    @Column(name = "SIGN_ROLE", length = 30)
    private String signRole;

    @Column(name = "SIGN_ORDER")
    private Integer signOrder;

    @Column(name = "SIGNER_NAME", length = 150)
    private String signerName;

    @Column(name = "POSITION", length = 150)
    private String position;

    @Column(name = "SIGNED_AT")
    private LocalDateTime signedAt;

    @Column(name = "CERT_TYPE", length = 10)
    private String certType;

    @Column(name = "CERTIFICATE_NO", length = 255)
    private String certificateNo;

    @Column(name = "SIGN_MODE", length = 10)
    private String signMode;

    @Column(name = "HASH_ALGORITHM", length = 20)
    private String hashAlgorithm;

    @Column(name = "SIGNED_HASH", length = 128)
    private String signedHash;

    /** Chữ ký base64 khi {@code SIGN_MODE=HASH}. CLOB vì bao PKCS#7/CAdES có thể vài KB. */
    @Lob
    @Column(name = "SIGNATURE_VALUE")
    private String signatureValue;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}
