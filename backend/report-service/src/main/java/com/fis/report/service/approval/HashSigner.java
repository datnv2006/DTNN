package com.fis.report.service.approval;

import com.fis.approval.sign.DocumentSigner;
import com.fis.approval.sign.PlaceholderSignerGuard;
import com.fis.approval.sign.SignMode;
import com.fis.approval.sign.SignRequest;
import com.fis.approval.sign.SignResult;
import com.fis.report.service.execution.ReportFileStorage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Ký kiểu {@link SignMode#HASH}: băm nội dung file rồi ký lên hash. File <b>không đổi</b> — vẫn đúng
 * một object từ lúc đóng băng; chữ ký và hash nằm ở {@code DOC_SIGNATURE}.
 *
 * <p><b>Ruột ký còn tạm.</b> Chỗ này lẽ ra gọi API ký của nhà cung cấp; SA chưa chốt nên tạm sinh một
 * chuỗi tất định từ hash + người ký. Hash thì <b>tính thật</b>, nên phần xác minh "file có bị đổi
 * sau khi ký không" đã dùng được ngay; chỉ phần "chữ ký này có phải của đúng người không" là chưa.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class HashSigner implements DocumentSigner {

    private static final String ALGORITHM = "SHA-256";

    private final ReportFileStorage fileStorage;
    private final Environment environment;

    @Override
    public SignMode mode() {
        return SignMode.HASH;
    }

    @Override
    public SignResult sign(SignRequest request) {
        PlaceholderSignerGuard.check(environment, "HashSigner");

        byte[] content = fileStorage.get(request.getObjectKey());
        String hash = sha256Hex(content);

        // ĐIỂM THAY API KÝ THẬT (chờ SA chốt; PlaceholderSignerGuard chặn ruột tạm ở PROD).
        // Đầu vào đúng là `hash` dưới đây.
        String signature = Base64.getEncoder().encodeToString(
                ("PLACEHOLDER:" + hash + ':' + request.getUsername() + ':' + request.getSignOrder())
                        .getBytes(StandardCharsets.UTF_8));

        log.info("Ký HASH bản báo cáo {} bước {} — hash {} (chưa gọi API ký thật)",
                request.getDisplayCode(), request.getSignOrder(), hash.substring(0, 16) + "...");

        return SignResult.builder()
                // Khoá KHÔNG đổi — đó là điểm khác cốt lõi so với PdfSigner.
                .objectKey(request.getObjectKey())
                .hashAlgorithm(ALGORITHM)
                .signedHash(hash)
                .signatureValue(signature)
                .certType(request.getCertType())
                .build();
    }

    /** Hash của nội dung một object — dùng lại khi xác minh file có bị đổi sau khi ký không. */
    public String hashOf(String objectKey) {
        return sha256Hex(fileStorage.get(objectKey));
    }

    private static String sha256Hex(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance(ALGORITHM).digest(content));
        } catch (Exception e) {
            throw new IllegalStateException("Không băm được nội dung file: " + e.getMessage(), e);
        }
    }
}
