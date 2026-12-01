package com.fis.approval.store;

import java.time.LocalDateTime;
import lombok.Builder;
import lombok.Value;

/** Một dòng {@code DOC_SIGNATURE} do luồng duyệt ghi (ký đồng ý hoặc từ chối một bước). */
@Value
@Builder
public class SignatureRow {

    /** Đồng ý. */
    public static final String RESULT_SIGNED = "SIGNED";
    /** Từ chối — kèm {@link #rejectReason}. */
    public static final String RESULT_REJECTED = "REJECTED";
    /** {@code CERT_TYPE} của chữ ký ký qua SIM PKI (sign-service). */
    public static final String CERT_SIM = "SIM";
    /** {@code CERT_TYPE} của chữ ký do máy chủ ký qua hệ thống ký số (SIGN_PDF), chọn theo cấu hình chứng từ. */
    public static final String CERT_REMOTE = "REMOTE";
    /** Ký trong hệ thống (khác {@code EXTERNAL} — ký ngoài, tải văn bản đã ký lên). */
    public static final String SIDE_INTERNAL = "INTERNAL";

    /** Khoá bước BPMN ({@code taskDefinitionKey}) — 2 service đều lưu khoá bước vào cột này. */
    String signRole;
    String signSide;
    String signResult;
    String rejectReason;
    String signerName;
    String position;
    LocalDateTime signedAt;
    String signMode;
    String hashAlgorithm;
    String signedHash;
    String signatureValue;
    String certType;
    String certificateNo;

    /** Mã giao dịch ký SIM ({@code EXT_REF}) — chống lưu 2 lần cùng một giao dịch; null với luồng ký cũ. */
    String extRef;
}
