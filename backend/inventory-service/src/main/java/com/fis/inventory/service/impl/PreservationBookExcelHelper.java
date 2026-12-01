package com.fis.inventory.service.impl;

import com.fis.inventory.constants.PreservationCodes;
import com.fis.inventory.dto.PreservationBookDto;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

/**
 * Ghi file Excel "Xuất danh sách" của màn Sổ theo dõi bảo quản.
 *
 * <p>Bộ cột bám đúng cột danh sách của đặc tả {@code So-bao-quan.md}: Số lô/ngăn/kho · Số sổ · Điểm
 * kho dự trữ · Loại hàng · Số lượng · Thời gian nhập · Quy cách phẩm chất · Phương thức bảo quản ·
 * Họ và tên thủ kho · Trạng thái.</p>
 *
 * <p>Tách khỏi service vì đây là chuyện ĐỊNH DẠNG FILE, cùng cách
 * {@link EquipmentMaintenanceExcelHelper} và {@code QualityCriteriaExcelHelper}.</p>
 */
@Slf4j
@Component
public class PreservationBookExcelHelper {

    /** Đúng thứ tự cột của màn danh sách (đặc tả 30/09): Kho · Lô · Ngăn tách riêng, thêm Tên hàng và Trạng thái sổ. */
    static final String[] HEADERS = {
            "STT",
            "Số sổ",
            "Điểm kho dự trữ",
            "Kho",
            "Lô",
            "Ngăn",
            "Loại hàng",
            "Tên hàng",
            "Số lượng",
            "Thời gian nhập",
            "Phương thức bảo quản",
            "Họ và tên thủ kho",
            "Trạng thái sổ",
            "Trạng thái",
    };

    private static final Map<String, String> APPROVAL_STATUS_LABELS = Map.of(
            "DuThao", "Dự thảo",
            "ChoDuyet", "Chờ duyệt",
            "DaDuyet", "Đã duyệt",
            "TuChoi", "Từ chối");

    /** Nhãn theo mã LOG_STATUS MỚI (0 Đã đóng · 1 Đang mở · 2 Chưa mở); mã cũ được quy về mã mới trước khi tra. */
    private static final Map<String, String> LOG_STATUS_LABELS = Map.of(
            PreservationCodes.LogStatus.NOT_OPEN, "Chưa mở",
            PreservationCodes.LogStatus.OPEN, "Đang mở",
            PreservationCodes.LogStatus.CLOSED, "Đã đóng");

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public byte[] export(List<PreservationBookDto> rows) {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("SoBaoQuan");
            writeHeader(workbook, sheet);

            int rowIndex = 1;
            for (PreservationBookDto dto : rows) {
                Row row = sheet.createRow(rowIndex);
                row.createCell(0).setCellValue(rowIndex);
                row.createCell(1).setCellValue(nullToEmpty(dto.getBookNo()));
                row.createCell(2).setCellValue(nullToEmpty(dto.getSiteName()));
                row.createCell(3).setCellValue(nullToEmpty(dto.getBuildingName()));
                row.createCell(4).setCellValue(nullToEmpty(dto.getLotName()));
                row.createCell(5).setCellValue(nullToEmpty(dto.getCompartmentName()));
                row.createCell(6).setCellValue(nullToEmpty(dto.getGoodsCategoryName()));
                row.createCell(7).setCellValue(nullToEmpty(dto.getGoodsName()));
                row.createCell(8).setCellValue(qty(dto.getQty(), dto.getUomName()));
                row.createCell(9).setCellValue(importPeriod(dto.getImportFromDate(), dto.getImportToDate()));
                row.createCell(10).setCellValue(nullToEmpty(dto.getPreservationMethod()));
                row.createCell(11).setCellValue(nullToEmpty(dto.getKeeper()));
                row.createCell(12).setCellValue(LOG_STATUS_LABELS.getOrDefault(
                    nullToEmpty(PreservationCodes.LogStatus.ALIAS.normalize(dto.getLogStatus())), ""));
                row.createCell(13).setCellValue(labelOf(dto.getApprovalStatus()));
                rowIndex++;
            }
            for (int i = 0; i < HEADERS.length; i++) {
                sheet.autoSizeColumn(i);
            }
            workbook.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            log.error("Lỗi xuất file danh sách sổ theo dõi bảo quản: {}", e.getMessage(), e);
            throw new IllegalStateException("Không thể xuất file Excel: " + e.getMessage(), e);
        }
    }

    private void writeHeader(Workbook workbook, Sheet sheet) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        style.setFont(font);

        Row header = sheet.createRow(0);
        for (int i = 0; i < HEADERS.length; i++) {
            Cell cell = header.createCell(i);
            cell.setCellValue(HEADERS[i]);
            cell.setCellStyle(style);
        }
    }

    /** Số lượng kèm đơn vị; rỗng in "—" đúng như cột trên lưới. */
    private String qty(BigDecimal qty, String uom) {
        if (qty == null) {
            return "—";
        }
        return uom == null || uom.isBlank()
                ? qty.stripTrailingZeros().toPlainString()
                : qty.stripTrailingZeros().toPlainString() + " " + uom;
    }

    /** "từ dd/MM/yyyy đến dd/MM/yyyy" theo đúng cột Thời gian nhập; thiếu cả hai đầu thì "—". */
    private String importPeriod(LocalDate from, LocalDate to) {
        if (from == null && to == null) {
            return "—";
        }
        if (from == null) {
            return "đến " + to.format(DATE_FORMATTER);
        }
        if (to == null) {
            return "từ " + from.format(DATE_FORMATTER);
        }
        return "từ " + from.format(DATE_FORMATTER) + " đến " + to.format(DATE_FORMATTER);
    }

    /** Mã lạ (dữ liệu cũ) thì in nguyên mã thay vì để trống — nhìn file còn biết bản ghi có giá trị. */
    private String labelOf(String code) {
        return code == null ? "" : APPROVAL_STATUS_LABELS.getOrDefault(code, code);
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
