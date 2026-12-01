package com.fis.approval.sim;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.PDSignature;

/** PDF có chữ ký THẬT về cấu trúc (từ điển chữ ký + ByteRange do PDFBox ghi) cho test, nội dung chữ ký là giả. */
final class SignedPdfs {

    private SignedPdfs() {
    }

    /** Ký nối tiếp một lần (PDFBox {@code saveIncremental}); gọi lại trên kết quả = ký nối tiếp lần 2. */
    static byte[] sign(byte[] pdf) {
        try (PDDocument doc = PDDocument.load(pdf); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDSignature sig = new PDSignature();
            sig.setFilter(PDSignature.FILTER_ADOBE_PPKLITE);
            sig.setSubFilter(PDSignature.SUBFILTER_ADBE_PKCS7_DETACHED);
            sig.setName("test");
            doc.addSignature(sig, (InputStream content) -> {
                content.readAllBytes();
                return new byte[] {1, 2, 3, 4};
            });
            doc.saveIncremental(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Nối thêm nội dung sau chữ ký cuối (PDF bị sửa sau khi ký). */
    static byte[] appendAfterSignature(byte[] signed) {
        byte[] extra = "\n% noi them sau khi ky\n1 0 obj<<>>endobj\n".getBytes(StandardCharsets.US_ASCII);
        byte[] out = new byte[signed.length + extra.length];
        System.arraycopy(signed, 0, out, 0, signed.length);
        System.arraycopy(extra, 0, out, signed.length, extra.length);
        return out;
    }
}
