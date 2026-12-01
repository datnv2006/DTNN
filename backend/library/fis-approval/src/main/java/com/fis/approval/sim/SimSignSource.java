package com.fis.approval.sim;

import java.text.Normalizer;
import java.util.Arrays;
import org.springframework.http.HttpStatus;

/**
 * Phần dựng từ chính hồ sơ trong hệ thống mà cả {@link SimSignService#document} (ĐT §8.1) lẫn
 * {@link SimSignTransactions#create} (ĐT §7.4) dùng chung: PDF đem ký, tên tệp, mô tả, lý do. Không nhận gì từ trình duyệt.
 */
final class SimSignSource {

    static final int MAX_PDF_BYTES = 20 * 1024 * 1024;
    /** Điện thoại hiện "Ky so tai lieu: {tên}" tối đa 100 ký tự ⇒ tên tệp ≤ 84 (ĐT §7.4). */
    private static final int MAX_FILE_NAME = 84;
    private static final int MAX_TEXT = 200;

    private SimSignSource() {
    }

    /** Đọc file hiện hành (CURRENT_FILE_KEY) của hồ sơ; không có / không phải PDF / quá 20 MB ⇒ 409. */
    static byte[] pdf(SimSignFiles files, SimSignContext ctx) {
        String fileKey = ctx.target().getFileKey();
        if (fileKey == null || fileKey.isBlank()) {
            throw new SimSignException(HttpStatus.CONFLICT, "SIM_NO_FILE", "approval.sim.noFile");
        }
        byte[] pdf = files.read(fileKey);
        if (!SimSignPdf.isPdf(pdf)) {
            throw new SimSignException(HttpStatus.CONFLICT, "SIM_NOT_PDF", "approval.sim.notPdf");
        }
        if (pdf.length > MAX_PDF_BYTES) {
            throw new SimSignException(HttpStatus.CONFLICT, "SIM_FILE_TOO_LARGE", "approval.sim.fileTooLarge");
        }
        return pdf;
    }

    /** {@code signed} bắt đầu bằng ĐÚNG các byte của {@code base} (ký nối tiếp không đụng phần đã có). */
    static boolean startsWith(byte[] signed, byte[] base) {
        return signed.length > base.length && Arrays.equals(signed, 0, base.length, base, 0, base.length);
    }

    /** Tên tệp hiện trên điện thoại: ASCII, mã chứng từ chứ không phải tên người; tối đa {@value #MAX_FILE_NAME} ký tự. */
    static String fileName(SimSignContext ctx) {
        String code = ctx.target().getDisplayCode();
        String base = ascii(code == null ? "" : code);
        if (base.isBlank()) {
            base = ascii(ctx.ownerTable()) + "-" + ctx.ownerId();
        }
        String ext = ".pdf";
        return (base.length() > MAX_FILE_NAME - ext.length() ? base.substring(0, MAX_FILE_NAME - ext.length()) : base)
                + ext;
    }

    /** ĐT §8.1 {@code moTa}: tên loại + mã chứng từ, không dữ liệu cá nhân. */
    static String description(SimSignContext ctx) {
        String code = ctx.target().getDisplayCode();
        String name = ctx.target().getDisplayName();
        return text("Ký " + (name == null ? code : name + " " + code));
    }

    /** ĐT §8.1 {@code lyDo}. */
    static String reason(SimSignContext ctx) {
        String step = ctx.stepName() == null || ctx.stepName().isBlank() ? ctx.stepKey() : ctx.stepName();
        return text("Ký " + step);
    }

    private static String ascii(String s) {
        String folded = Normalizer.normalize(s.replace('đ', 'd').replace('Đ', 'D'), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");
        return trimDashes(folded.replaceAll("[^A-Za-z0-9._-]+", "-"));
    }

    /** Bỏ mọi dấu {@code -} đầu/cuối chuỗi (thay cho regex {@code ^-+|-+$} dễ backtrack). */
    private static String trimDashes(String s) {
        int start = 0;
        int end = s.length();
        while (start < end && s.charAt(start) == '-') {
            start++;
        }
        while (end > start && s.charAt(end - 1) == '-') {
            end--;
        }
        return s.substring(start, end);
    }

    /** Tối đa {@value #MAX_TEXT} ký tự, bỏ ký tự điều khiển. */
    private static String text(String s) {
        String clean = s.replaceAll("\\p{Cntrl}+", " ").replaceAll("\\s+", " ").trim();
        return clean.length() > MAX_TEXT ? clean.substring(0, MAX_TEXT) : clean;
    }
}
