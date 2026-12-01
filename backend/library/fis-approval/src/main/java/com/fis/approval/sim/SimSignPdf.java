package com.fis.approval.sim;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;

/**
 * Việc về nội dung PDF của luồng ký SIM: đề xuất khung chữ ký (ĐT §8.1 {@code viTri}) và kiểm tra magic bytes / chữ ký
 * của bản đã ký (ĐT §8.2).
 *
 * <p>Khung = {@value #FRAME_W}×{@value #FRAME_H} pt ngay DƯỚI lần xuất hiện CUỐI của tên bước (khối ký luôn nằm cuối tài
 * liệu), dò theo bậc ưu tiên ở {@link #patterns}; không thấy thì góc dưới phải trang cuối. Toạ độ trả về theo hệ GỐC của trang (ĐT
 * §10: point, gốc dưới-trái, trước khi áp {@code /Rotate}), làm tròn xuống — đúng cách pdf.js
 * {@code convertToPdfPoint} + floor mà FE dùng. Báo cáo Jasper khổ ngang là trang dọc + {@code /Rotate 90}: vị trí chữ
 * tính ở hệ HIỂN THỊ rồi mới quy về hệ gốc.</p>
 */
public final class SimSignPdf {

    /** Khung chữ ký đề xuất, toạ độ point của hệ gốc; {@code page} từ 1. */
    public record Placement(int page, int x1, int y1, int x2, int y2) {
    }

    static final int FRAME_W = 200;
    static final int FRAME_H = 56;
    private static final float GAP = 4;
    private static final float MARGIN = 24;
    private static final byte[] MAGIC = "%PDF-".getBytes(StandardCharsets.US_ASCII);

    private SimSignPdf() {
    }

    public static boolean isPdf(byte[] content) {
        return content != null && content.length > MAGIC.length && startsWith(content, MAGIC);
    }

    /** Có ít nhất một từ điển chữ ký số (PDFBox) — dùng cho {@code kyNoiTiep} của tài liệu cấp cho FE. */
    public static boolean hasSignature(byte[] content) {
        return SimSignPdfSignature.inspect(content).count() > 0;
    }

    /**
     * Bản ký tải về hợp lệ về cấu trúc (ĐT §8.2 "có chữ ký"): ≥ 1 chữ ký và chữ ký cuối phủ tới hết tệp, tức không bị
     * nối thêm nội dung sau khi ký.
     */
    public static boolean endsWithSignature(byte[] content) {
        SimSignPdfSignature.Info info = SimSignPdfSignature.inspect(content);
        return info.count() > 0 && info.lastCoversEnd();
    }

    /** @throws IOException PDF hỏng / có mật khẩu — bên gọi đổi thành lỗi 409 */
    public static Placement locate(byte[] pdf, String anchorText) throws IOException {
        try (PDDocument doc = PDDocument.load(pdf)) {
            int pages = doc.getNumberOfPages();
            if (pages == 0) {
                throw new IOException("PDF không có trang");
            }
            Anchor anchor = findLast(doc, anchorText);
            int pageIndex = anchor == null ? pages - 1 : anchor.pageIndex();
            PDPage page = doc.getPage(pageIndex);
            PDRectangle crop = page.getCropBox();
            boolean swap = rotation(page) % 180 != 0;
            float dispW = swap ? crop.getHeight() : crop.getWidth();
            float dispH = swap ? crop.getWidth() : crop.getHeight();

            float x1;
            float y1;
            if (anchor == null) {
                x1 = dispW - MARGIN - FRAME_W;
                y1 = MARGIN;
            } else {
                x1 = anchor.centerX() - FRAME_W / 2f;
                y1 = anchor.bottom() - GAP - FRAME_H;
            }
            // Trang hẹp hơn khung ⇒ cận trên âm: kẹp về 0 như cũ (Math.clamp ném lỗi khi min > max).
            x1 = Math.clamp(x1, 0f, Math.max(0f, dispW - FRAME_W));
            y1 = Math.clamp(y1, 0f, Math.max(0f, dispH - FRAME_H));
            float x2 = Math.min(dispW, x1 + FRAME_W);
            float y2 = Math.min(dispH, y1 + FRAME_H);
            return toUserSpace(page, pageIndex + 1, x1, y1, x2, y2);
        }
    }

    /** Hai góc khung ở hệ hiển thị (gốc dưới-trái, đã xoay) → hệ gốc của trang, min/max, làm tròn xuống. */
    private static Placement toUserSpace(PDPage page, int pageNo, float x1, float y1, float x2, float y2) {
        PDRectangle crop = page.getCropBox();
        float[] a = toUser(page, crop, x1, y1);
        float[] b = toUser(page, crop, x2, y2);
        return new Placement(pageNo, floor(Math.min(a[0], b[0])), floor(Math.min(a[1], b[1])),
                floor(Math.max(a[0], b[0])), floor(Math.max(a[1], b[1])));
    }

    private static float[] toUser(PDPage page, PDRectangle crop, float dx, float dy) {
        float ox = crop.getLowerLeftX();
        float oy = crop.getLowerLeftY();
        float w = crop.getWidth();
        float h = crop.getHeight();
        return switch (rotation(page)) {
            case 90 -> new float[] {ox + w - dy, oy + dx};
            case 180 -> new float[] {ox + w - dx, oy + h - dy};
            case 270 -> new float[] {ox + dy, oy + h - dx};
            default -> new float[] {ox + dx, oy + dy};
        };
    }

    private static int floor(float v) {
        return (int) Math.floor(v + 1e-3);
    }

    private static int rotation(PDPage page) {
        return ((page.getRotation() % 360) + 360) % 360;
    }

    // ------------------------------------------------------------------ dò mốc

    /** Khung bao chuỗi mốc ở hệ hiển thị (gốc dưới-trái). */
    private record Anchor(int pageIndex, float left, float right, float bottom) {
        float centerX() {
            return (left + right) / 2;
        }
    }

    /**
     * Trang = trang sau cùng có mốc theo cách dò cũ (không phân biệt hoa thường) — khối ký luôn ở đó. Trên CHÍNH trang đó,
     * tên bước viết hoa ưu tiên chỗ khớp đúng hoa thường ({@link #patterns}); không có thì lấy chỗ khớp cuối như cũ. Không
     * xét trang trước: chữ in hoa trùng tên bước ở trang đầu (tiêu đề cột bảng) không được kéo khung ký đi.
     */
    private static Anchor findLast(PDDocument doc, String anchorText) throws IOException {
        if (anchorText == null || anchorText.isBlank()) {
            return null;
        }
        List<Pattern> tiers = patterns(anchorText);
        Pattern anyCase = tiers.get(tiers.size() - 1);
        for (int i = doc.getNumberOfPages() - 1; i >= 0; i--) {
            PageText page = PageText.of(doc, i);
            Anchor hit = lastMatch(doc, i, page, anyCase);
            if (hit != null) {
                Anchor exact = tiers.size() > 1 ? lastMatch(doc, i, page, tiers.get(0)) : null;
                return exact != null ? exact : hit;
            }
        }
        return null;
    }

    private static Anchor lastMatch(PDDocument doc, int pageIndex, PageText collector, Pattern pattern) {
        Matcher m = pattern.matcher(collector.text);
        int start = -1;
        int end = -1;
        while (m.find()) {
            start = m.start();
            end = m.end();
        }
        if (start < 0) {
            return null;
        }
        PDPage page = doc.getPage(pageIndex);
        PDRectangle crop = page.getCropBox();
        float dispH = rotation(page) % 180 != 0 ? crop.getWidth() : crop.getHeight();
        float left = Float.MAX_VALUE;
        float right = -Float.MAX_VALUE;
        float bottom = Float.MAX_VALUE;
        for (int k = start; k < end; k++) {
            TextPosition tp = collector.positions.get(k);
            if (tp != null) {
                // yDirAdj = đường chân chữ đo từ mép TRÊN trang hiển thị ⇒ đổi sang gốc dưới-trái.
                left = Math.min(left, tp.getXDirAdj());
                right = Math.max(right, tp.getXDirAdj() + tp.getWidthDirAdj());
                bottom = Math.min(bottom, dispH - tp.getYDirAdj());
            }
        }
        return left > right ? null : new Anchor(pageIndex, left, right, bottom);
    }

    /**
     * Mẫu dò theo thứ tự ưu tiên, phần tử cuối luôn là mẫu không phân biệt hoa thường. Tên bước VIẾT HOA (vd {@code THỦ KHO}) ưu tiên khớp ĐÚNG hoa thường: tiêu đề khung ký in
     * hoa, còn họ tên / chức danh in thường cuối trang (vd "Demo - Thủ kho Phúc Lý" ở cột Trưởng điểm kho) không được cướp
     * mốc — BBKTDK 02/11. Bậc sau là cách dò cũ, không phân biệt hoa thường: tên bước viết thường ({@code Thủ kho} của
     * pktcl, sổ BQ) vẫn khớp khung in hoa như trước, nên không mốc nào trước đây tìm được lại mất.
     */
    static List<Pattern> patterns(String anchorText) {
        String text = Normalizer.normalize(anchorText.trim(), Normalizer.Form.NFC);
        List<String> quoted = new ArrayList<>();
        for (String w : text.split("\\s+")) {
            quoted.add(Pattern.quote(w));
        }
        String phrase = String.join("\\s+", quoted);
        Pattern anyCase = Pattern.compile(phrase, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        return allCaps(text) ? List.of(Pattern.compile(phrase), anyCase) : List.of(anyCase);
    }

    /** Có ít nhất một chữ cái và không có chữ thường. */
    private static boolean allCaps(String text) {
        return text.codePoints().anyMatch(Character::isLetter) && text.codePoints().noneMatch(Character::isLowerCase);
    }

    /** Gom chữ 1 trang thành chuỗi + danh sách {@link TextPosition} song song; ký tự phân cách ứng với {@code null}. */
    private static final class PageText extends PDFTextStripper {
        private final StringBuilder text = new StringBuilder();
        private final List<TextPosition> positions = new ArrayList<>();

        PageText() throws IOException {
            setSortByPosition(true);
        }

        static PageText of(PDDocument doc, int pageIndex) throws IOException {
            PageText collector = new PageText();
            collector.setStartPage(pageIndex + 1);
            collector.setEndPage(pageIndex + 1);
            collector.getText(doc);
            return collector;
        }

        @Override
        protected void writeString(String ignored, List<TextPosition> textPositions) {
            for (TextPosition tp : textPositions) {
                String unicode = Normalizer.normalize(tp.getUnicode(), Normalizer.Form.NFC);
                for (int i = 0; i < unicode.length(); i++) {
                    text.append(unicode.charAt(i));
                    positions.add(tp);
                }
            }
        }

        @Override
        protected void writeWordSeparator() {
            separator();
        }

        @Override
        protected void writeLineSeparator() {
            separator();
        }

        private void separator() {
            text.append(' ');
            positions.add(null);
        }
    }

    // ------------------------------------------------------------------ byte

    private static boolean startsWith(byte[] content, byte[] prefix) {
        for (int i = 0; i < prefix.length; i++) {
            if (content[i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }
}
