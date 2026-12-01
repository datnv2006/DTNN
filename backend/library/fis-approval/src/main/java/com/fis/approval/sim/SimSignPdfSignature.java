package com.fis.approval.sim;

import java.io.IOException;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.PDSignature;

/**
 * Đọc chữ ký số của PDF bằng PDFBox (không dò chuỗi {@code /ByteRange}, vốn đánh lừa được bằng một dòng chú thích).
 *
 * <p>Bản đã ký tải từ sign-service chỉ được nhận khi có ≥ 1 từ điển chữ ký và chữ ký CUỐI CÙNG (đứng sau cùng trong
 * tệp) phủ tới hết tệp: {@code ByteRange = [0 a b c]} với {@code b + c} = độ dài tệp (chỉ chấp nhận thêm khoảng trắng
 * ở đuôi). Nội dung nối thêm sau chữ ký cuối là PDF đã bị sửa sau khi ký. Không kiểm mật mã (chứng thư/độ toàn vẹn
 * do sign-service lo).</p>
 */
@Slf4j
final class SimSignPdfSignature {

    private SimSignPdfSignature() {
    }

    /** Kết quả đọc: số chữ ký và chữ ký cuối có phủ hết tệp không. */
    record Info(int count, boolean lastCoversEnd) {
    }

    static Info inspect(byte[] pdf) {
        if (pdf == null) {
            return new Info(0, false);
        }
        try (PDDocument doc = PDDocument.load(pdf)) {
            List<PDSignature> signatures = doc.getSignatureDictionaries();
            long lastEnd = -1;
            for (PDSignature s : signatures) {
                lastEnd = Math.max(lastEnd, endOf(s.getByteRange()));
            }
            return new Info(signatures.size(), lastEnd >= 0 && coversToEnd(pdf, lastEnd));
        } catch (IOException | RuntimeException e) {
            log.debug("Không đọc được chữ ký của PDF: {}", e.getClass().getSimpleName());
            return new Info(0, false);
        }
    }

    /** Điểm cuối của vùng được ký, hoặc -1 khi {@code ByteRange} sai khuôn {@code [0 a b c]}. */
    private static long endOf(int[] range) {
        if (range == null || range.length != 4 || range[0] != 0 || range[1] < 0 || range[2] < range[1] || range[3] < 0) {
            return -1;
        }
        return (long) range[2] + range[3];
    }

    private static boolean coversToEnd(byte[] pdf, long end) {
        if (end > pdf.length) {
            return false;
        }
        for (long i = end; i < pdf.length; i++) {
            if ((pdf[(int) i] & 0xFF) > 0x20) {
                return false;
            }
        }
        return true;
    }
}
