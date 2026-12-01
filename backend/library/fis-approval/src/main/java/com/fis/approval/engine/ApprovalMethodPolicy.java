package com.fis.approval.engine;

import com.fis.approval.sim.SimSignEndpoint;
import com.fis.approval.sim.SimSignException;
import com.fis.approval.store.SignatureRow;
import org.springframework.http.HttpStatus;

/**
 * Quyết định hình thức ký THEO LẦN GỌI của {@link ApprovalEngine}. Mặc định {@link #global} = công tắc toàn hệ thống
 * (dòng {@code ITG_ENDPOINT} {@code SIGN_SIM}) — report-service và inventory-service giữ nguyên hành vi. Chứng từ động
 * (config-engine) cấp bản theo từng loại chứng từ.
 *
 * @param deferSubmitSigning   true ⇒ Gửi duyệt KHÔNG tự ký bước người gửi (họ ký SIM ngay sau đó)
 * @param legacyApproveRefusal lỗi ném khi {@code approve} (ký phía máy chủ + PIN) không được phép; null = cho phép
 * @param remoteCertType       {@code CERT_TYPE} ghi cho chữ ký do MÁY CHỦ ký (SIGN_PDF) — do đường ký máy chủ chọn, KHÔNG lấy
 *                             giá trị bên ký trả về; null ⇒ {@code REMOTE}
 */
public record ApprovalMethodPolicy(boolean deferSubmitSigning, SimSignException legacyApproveRefusal,
                                   String remoteCertType) {

    public ApprovalMethodPolicy {
        if (remoteCertType == null || remoteCertType.isBlank()) {
            remoteCertType = SignatureRow.CERT_REMOTE;
        }
    }

    /** Công tắc toàn hệ thống: SIM bật ⇒ hoãn ký lúc Gửi duyệt và chặn đường Phê duyệt cũ (409 {@code SIM_ENABLED}). */
    public static ApprovalMethodPolicy global(SimSignEndpoint simEndpoint) {
        return global(simEndpoint.enabled());
    }

    /** Như {@link #global(SimSignEndpoint)} nhưng người gọi đã đọc công tắc đúng 1 lần và dùng chung quyết định đó. */
    public static ApprovalMethodPolicy global(boolean simEnabled) {
        return new ApprovalMethodPolicy(simEnabled,
                simEnabled ? new SimSignException(HttpStatus.CONFLICT, "SIM_ENABLED", "approval.sim.legacyBlocked") : null,
                null);
    }

    /** Loại chứng từ chỉ còn đường ký trong hệ thống nhưng không có hình thức nội bộ nào khả dụng — 400. */
    public static SimSignException noInternalMethod() {
        return new SimSignException(HttpStatus.BAD_REQUEST, "APPROVAL_METHOD_NOT_ALLOWED", "approval.method.noInternal");
    }

    /** Lỗi chuẩn "hình thức ký/duyệt không được phép" — 400 {@code APPROVAL_METHOD_NOT_ALLOWED}. */
    public static SimSignException methodNotAllowed() {
        return new SimSignException(HttpStatus.BAD_REQUEST, "APPROVAL_METHOD_NOT_ALLOWED",
                "approval.method.notAllowed");
    }

    /** Thiếu lựa chọn khi có nhiều hình thức — 400 {@code APPROVAL_METHOD_REQUIRED}. */
    public static SimSignException methodRequired() {
        return new SimSignException(HttpStatus.BAD_REQUEST, "APPROVAL_METHOD_REQUIRED", "approval.method.required");
    }

    void requireLegacyApproveAllowed() {
        if (legacyApproveRefusal != null) {
            throw legacyApproveRefusal;
        }
    }
}
