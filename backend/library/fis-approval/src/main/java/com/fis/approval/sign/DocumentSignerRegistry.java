package com.fis.approval.sign;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Chọn cách ký theo {@link SignMode}: kiểu PDF + có dòng {@code ITG_ENDPOINT} ký số đang hoạt động ⇒ gọi API ký
 * ({@link SignApiClient}); còn lại ⇒ {@link DocumentSigner} service tự cài. Hai phân hệ dùng chung MỘT API ký
 * (hanx 08/10), cấu hình ở bảng {@code ITG_ENDPOINT} chứ không ở file cấu hình.
 */
@Slf4j
@Component
public class DocumentSignerRegistry {

    private final Map<SignMode, DocumentSigner> signers = new EnumMap<>(SignMode.class);
    private final SignMode defaultMode;
    private final SignApiClient signApi;

    public DocumentSignerRegistry(List<DocumentSigner> all, SignApiClient signApi,
                                  @Value("${approval.sign.default-mode:PDF}") String defaultMode) {
        for (DocumentSigner s : all) {
            DocumentSigner old = signers.put(s.mode(), s);
            if (old != null) {
                throw new IllegalStateException("Có 2 cài đặt DocumentSigner cho cùng kiểu " + s.mode()
                        + ": " + old.getClass().getName() + " và " + s.getClass().getName());
            }
        }
        this.signApi = signApi;
        this.defaultMode = SignMode.valueOf(defaultMode.trim().toUpperCase());
        log.info("Ký số: cài đặt {} · mặc định {} · kiểu PDF gọi API theo ITG_ENDPOINT {} (nếu có dòng ACTIVE)",
                signers.keySet(), this.defaultMode, signApi.endpointCode());
    }

    public SignMode defaultMode() {
        return defaultMode;
    }

    public SignResult sign(String mode, SignRequest request) {
        SignMode m = (mode == null || mode.isBlank()) ? defaultMode : SignMode.valueOf(mode.trim().toUpperCase());
        if (m == SignMode.PDF && signApi.isConfiguredStrict()) {
            return SignResult.builder().objectKey(signApi.sign(request)).certType(request.getCertType()).build();
        }
        DocumentSigner signer = signers.get(m);
        if (signer == null) {
            throw new IllegalStateException("Không có cách ký kiểu " + m + ": chưa khai ITG_ENDPOINT "
                    + signApi.endpointCode() + " (ACTIVE=1) và service không cài DocumentSigner kiểu này");
        }
        return signer.sign(request);
    }
}
