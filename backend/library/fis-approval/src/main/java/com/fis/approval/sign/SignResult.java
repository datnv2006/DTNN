package com.fis.approval.sign;

import lombok.Builder;
import lombok.Data;

/**
 * Kết quả một lượt ký.
 *
 * <p>Trả về {@code objectKey} chứ không phải {@code void} chính là chỗ khiến hai kiểu ký dùng chung
 * được một luồng: ký PDF trả khoá MỚI, ký HASH trả lại khoá cũ — {@code ApprovalEngine} không cần biết
 * nó đang chạy kiểu nào.</p>
 */
@Data
@Builder
public class SignResult {

    /** Khoá object chứa bản đã ký (đầy đủ, đã kèm base-path). */
    private String objectKey;

    private String hashAlgorithm;
    private String signedHash;
    private String signatureValue;
    private String certificateNo;
    private String certType;
}
