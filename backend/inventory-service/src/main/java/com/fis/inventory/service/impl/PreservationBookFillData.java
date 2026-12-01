package com.fis.inventory.service.impl;

import com.fis.file.document.model.DocxFillData;
import com.fis.inventory.dto.PreservationBookDto;
import com.fis.inventory.dto.PreservationLogDto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Dữ liệu điền mẫu in Sổ theo dõi bảo quản M05-HD ({@code DOC_TYPE STD.TEMPLATE_PATH}) — cùng nội dung popup in trên
 * web ({@code preservation-book-print-dialog}): trang bìa 8 thông tin + bảng ký 4 vai, trang 2 nhật ký.
 *
 * <p>Nhật ký điền qua LƯỚI {@link #LOG_GRID}: bảng bìa cũng chứa {@code ${...}} nên {@code addRow} thường sẽ nhân nhầm
 * dòng đầu của bảng bìa (DocxTemplateFiller nhân "bảng đầu tiên có placeholder").</p>
 */
final class PreservationBookFillData {

    static final String LOG_GRID = "NHAT_KY";
    static final List<String> LOG_KEYS = List.of(
            "NK_STT", "NK_NGAY", "NK_NGUOI_THUC_HIEN", "NK_NOI_DUNG", "NK_GHI_CHU", "NK_KY_TEN");

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final String EMPTY = "—";
    /** Ô bìa trống in "……" như mẫu giấy (So-bao-quan.md dòng 129: "ô trống in '……'"); dòng nhật ký giữ "—". */
    private static final String BLANK = "……";
    private static final String SIGNED_MARK = " ✓ Đã ký số";

    private PreservationBookFillData() {
    }

    static DocxFillData of(PreservationBookDto book, List<PreservationLogDto> logs) {
        DocxFillData data = DocxFillData.create()
                .put("CHI_CUC", orgHeader(book.getBranchName()))
                .put("SO_SO", cover(book.getBookNo()))
                .put("DIEM_KHO", cover(book.getSiteName()))
                .put("VI_TRI", location(book))
                .put("LOAI_HANG", cover(book.getGoodsCategoryName()))
                .put("THU_KHO", cover(book.getKeeper()))
                .put("SO_LUONG", quantity(book.getQty(), book.getUomName()))
                .put("THOI_GIAN_NHAP", importPeriod(book.getImportFromDate(), book.getImportToDate()))
                // Đặc tả 30/09: ô "Quy cách phẩm chất" của M05-HD điền = Tên hàng.
                .put("TEN_HANG", cover(book.getGoodsName()))
                .put("PHUONG_THUC_BQ", cover(book.getPreservationMethod()))
                // So-bao-quan.md (Trang bìa): Ngày đóng sổ / Ngày mở lại CHỈ in khi đã phát sinh — chưa có thì cả nhãn
                // lẫn giá trị để trống (dòng bìa còn lại là dòng trắng).
                .put("NHAN_NGAY_DONG", book.getClosedAt() == null ? "" : "Ngày đóng sổ")
                .put("NGAY_DONG_SO", book.getClosedAt() == null ? "" : book.getClosedAt().toLocalDate().format(DATE))
                .put("NHAN_NGAY_MO_LAI", book.getReopenedAt() == null ? "" : "Ngày mở lại")
                .put("NGAY_MO_LAI", book.getReopenedAt() == null ? "" : book.getReopenedAt().toLocalDate().format(DATE));
        data.declareGrid(LOG_GRID, LOG_KEYS);
        int order = 1;
        for (PreservationLogDto log : logs == null ? List.<PreservationLogDto>of() : logs) {
            data.addGridRow(LOG_GRID, logRow(order++, log));
        }
        return data;
    }

    /**
     * Một dòng nhật ký. Người thực hiện / cột ký = NGƯỜI KIỂM TRA của chính lần đó (hanx 17/10), không phải thủ kho:
     * cột ký lấy tên người ký số dòng ({@code DOC_SIGNATURE.SIGNER_NAME}) — dòng chưa ký để trống cho ký tay.
     */
    private static Map<String, String> logRow(int order, PreservationLogDto log) {
        Map<String, String> row = new LinkedHashMap<>();
        row.put("NK_STT", String.valueOf(order));
        row.put("NK_NGAY", log.getLogDate() == null ? EMPTY : log.getLogDate().format(DATE_TIME));
        row.put("NK_NGUOI_THUC_HIEN", text(log.getPerformer()));
        row.put("NK_NOI_DUNG", text(log.getContent()));
        row.put("NK_GHI_CHU", text(log.getNote()));
        boolean signed = Boolean.TRUE.equals(log.getSigned()) && !isBlank(log.getSignerName());
        row.put("NK_KY_TEN", signed ? log.getSignerName().trim() + SIGNED_MARK : "");
        return row;
    }

    /** "CHI CỤC DỰ TRỮ NHÀ NƯỚC KHU VỰC …" — cùng quy tắc {@code preservationBookOrgHeader} của FE. */
    static String orgHeader(String branchName) {
        if (isBlank(branchName)) {
            return "CHI CỤC DỰ TRỮ NHÀ NƯỚC KHU VỰC ……";
        }
        String upper = branchName.trim().toUpperCase(Locale.forLanguageTag("vi"));
        return upper.startsWith("CHI CỤC") ? upper : "CHI CỤC DỰ TRỮ NHÀ NƯỚC " + upper;
    }

    /** "Lô … / Ngăn … / Kho …" — đúng cách bản in M05-HD ghép vị trí kho. */
    static String location(PreservationBookDto book) {
        List<String> parts = new ArrayList<>();
        Stream.of(book.getLotName(), book.getCompartmentName(), book.getBuildingName())
                .filter(p -> !isBlank(p)).forEach(parts::add);
        if (!parts.isEmpty()) {
            return String.join(" / ", parts);
        }
        return cover(book.getBinName());
    }

    static String quantity(BigDecimal qty, String uom) {
        if (qty == null) {
            return BLANK;
        }
        String number = trimTrailingZeros(String.format(Locale.forLanguageTag("vi"), "%,.3f", qty));
        return isBlank(uom) ? number : number + " " + uom.trim();
    }

    /** Bỏ dãy số 0 cuối chuỗi và dấu phẩy đứng ngay trước nó (tuyến tính, không dùng regex lùi). */
    private static String trimTrailingZeros(String text) {
        int end = text.length();
        while (end > 0 && text.charAt(end - 1) == '0') {
            end--;
        }
        if (end < text.length() && end > 0 && text.charAt(end - 1) == ',') {
            end--;
        }
        return text.substring(0, end);
    }

    static String importPeriod(LocalDate from, LocalDate to) {
        if (from == null && to == null) {
            return BLANK;
        }
        // So-bao-quan.md (Trang bìa): "Thời gian nhập hàng (từ ngày … đến ngày …)".
        return Stream.of(from == null ? null : "từ ngày " + from.format(DATE), to == null ? null : "đến ngày " + to.format(DATE))
                .filter(s -> s != null).collect(Collectors.joining(" "));
    }

    private static String text(String value) {
        return isBlank(value) ? EMPTY : value.trim();
    }

    /** Ô của trang bìa: trống thì in "……" để điền tay. */
    private static String cover(String value) {
        return isBlank(value) ? BLANK : value.trim();
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
