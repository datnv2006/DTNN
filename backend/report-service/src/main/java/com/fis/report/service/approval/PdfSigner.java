package com.fis.report.service.approval;

import com.fis.approval.sign.DocumentSigner;
import com.fis.approval.sign.PlaceholderSignerGuard;
import com.fis.approval.sign.SignMode;
import com.fis.approval.sign.SignRequest;
import com.fis.approval.sign.SignResult;
import com.fis.report.service.execution.ReportFileStorage;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.PdfStamper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Ký kiểu {@link SignMode#PDF}: ghi dấu ký lên chính file PDF và trả về một object <b>mới</b>.
 *
 * <p>Object cũ giữ nguyên, không ghi đè — có ghi đè thì mất khả năng chứng minh ai ký lên nội dung
 * nào, mà đây là báo cáo theo Thông tư 130/2018/TT-BTC. Chuỗi 3 bước ký sẽ để lại 4 object:
 * bản chưa ký + 3 bản sau từng lượt ký.</p>
 *
 * <p><b>Ruột ký còn tạm.</b> Bản này dùng {@code PdfStamper} của OpenPDF ghi thông tin người ký vào
 * <i>Info dictionary</i> của PDF — file thật sự đổi và version hoá đúng như thiết kế, nhưng
 * <b>chưa có chữ ký mật mã</b>. Khi SA chốt API thì thay đúng phần đánh dấu {@code ĐIỂM THAY API KÝ THẬT} bằng
 * lời gọi ký gia tăng (PAdES) — luồng duyệt và cách lưu trữ không phải đổi.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PdfSigner implements DocumentSigner {

    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

    private final ReportFileStorage fileStorage;
    private final Environment environment;

    @Override
    public SignMode mode() {
        return SignMode.PDF;
    }

    @Override
    public SignResult sign(SignRequest request) {
        PlaceholderSignerGuard.check(environment, "PdfSigner");

        // Có dòng ITG_ENDPOINT SIGN_PDF (ACTIVE=1) thì DocumentSignerRegistry (fis-approval) gọi API ký, không tới
        // đây — đây là ruột ký TẠM khi chưa cấu hình API.
        byte[] signed = stampSignature(fileStorage.get(request.getObjectKey()), request);

        // Khoá tương đối; kho lưu trữ ghép base-path và trả khoá ĐẦY ĐỦ — phải lưu khoá đầy đủ đó.
        String relativeKey = "signed/" + request.getOwnerId()
                + "/s" + request.getSignOrder() + "-" + UUID.randomUUID() + ".pdf";
        String fullKey = fileStorage.put(relativeKey, signed, "application/pdf");

        log.info("Ký PDF bản báo cáo {} bước {} — object mới {} ({} byte, chưa gọi API ký thật)",
                request.getDisplayCode(), request.getSignOrder(), fullKey, signed.length);

        return SignResult.builder()
                .objectKey(fullKey)
                .certType(request.getCertType())
                .build();
    }

    private byte[] stampSignature(byte[] pdf, SignRequest request) {
        try {
            PdfReader reader = new PdfReader(pdf);
            ByteArrayOutputStream out = new ByteArrayOutputStream(pdf.length + 4096);
            // append=true: ghi bổ sung vào cuối file, giữ nguyên phần đã có. Đây cũng là cơ chế mà
            // chữ ký gia tăng (PAdES) cần — chọn sẵn để lúc thay ruột thật không phải đổi cách ghi.
            PdfStamper stamper = new PdfStamper(reader, out, '\0', true);

            HashMap<String, String> info = new HashMap<>(reader.getInfo());
            String key = "FIS-Sign-" + request.getSignOrder();
            info.put(key, String.format("%s | %s | %s | %s",
                    request.getSignRole(),
                    request.getSignerName() == null ? request.getUsername() : request.getSignerName(),
                    request.getPosition() == null ? "" : request.getPosition(),
                    LocalDateTime.now(ZoneId.systemDefault()).format(TS)));
            // ĐIỂM THAY API KÝ THẬT: thay khối dưới bằng lời gọi ký PAdES khi có API nhà cung cấp
            // (chờ SA chốt; PlaceholderSignerGuard chặn ruột tạm ở PROD).
            stamper.setMoreInfo(info);

            stamper.close();
            reader.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Không ghi được dấu ký lên PDF: " + e.getMessage(), e);
        }
    }
}
