package com.fis.inventory.service.impl;

import com.fis.inventory.dto.PreservationDiaryFlatRow;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.PrintSetup;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.util.List;

/**
 * Ghi file Excel "Xuất danh sách" màn Tra cứu nhật ký bảo quản (tra-cuu-nhat-ky-bao-quan.md:145).
 * Dữ liệu 2 cấp đã ghép phẳng — 15 cột nghiệp vụ chuẩn.
 */
@Slf4j
@Component
public class PreservationDiaryExcelHelper {

    static final String[] HEADERS = {
            "STT",
            "Điểm kho",
            "Nhà kho",
            "Ngăn / Lô",
            "Loại hàng DTQG",
            "Tên hàng hóa",
            "Loại kiểm tra",
            "Loại biên bản / phiếu",
            "Số biên bản / phiếu",
            "Kỳ ghi chép",
            "Phân hệ",
            "Ngày lập",
            "Người lập",
            "Nội dung",
            "Kết quả",
            "Trạng thái"
    };

    public byte[] export(List<PreservationDiaryFlatRow> rows) {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("NhatKyBaoQuan");

            CellStyle headerStyle = createHeaderStyle(workbook);
            CellStyle dataStyle = createDataStyle(workbook);
            CellStyle centerStyle = createCenterStyle(workbook);

            // Ghi dòng Header
            Row headerRow = sheet.createRow(0);
            headerRow.setHeightInPoints(24);
            for (int i = 0; i < HEADERS.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(HEADERS[i]);
                cell.setCellStyle(headerStyle);
            }

            // Ghi dữ liệu
            int rowIndex = 1;
            for (PreservationDiaryFlatRow r : rows) {
                Row row = sheet.createRow(rowIndex);

                createCell(row, 0, String.valueOf(rowIndex), centerStyle);
                createCell(row, 1, nullToDash(r.getSiteName()), dataStyle);
                createCell(row, 2, nullToDash(r.getBuildingName()), dataStyle);
                createCell(row, 3, nullToDash(r.getLotName()), dataStyle);
                createCell(row, 4, nullToDash(r.getGoodsCategoryName()), dataStyle);
                createCell(row, 5, nullToDash(r.getGoodsName()), dataStyle);
                createCell(row, 6, nullToDash(r.getInspectionKind()), dataStyle);
                createCell(row, 7, nullToDash(r.getDocType()), dataStyle);
                createCell(row, 8, nullToDash(r.getDocNo()), dataStyle);
                createCell(row, 9, nullToDash(r.getLogPeriod()), centerStyle);
                createCell(row, 10, nullToDash(r.getSubsystem()), dataStyle);
                createCell(row, 11, nullToDash(r.getDocDate()), centerStyle);
                createCell(row, 12, nullToDash(r.getCreator()), dataStyle);
                createCell(row, 13, nullToDash(r.getContent()), dataStyle);
                createCell(row, 14, nullToDash(r.getResult()), centerStyle);
                createCell(row, 15, nullToDash(r.getApprovalStatus()), centerStyle);

                rowIndex++;
            }

            // Cấu hình in ấn / chuyển đổi PDF: Khổ ngang A4, gom vừa 1 trang ngang
            PrintSetup printSetup = sheet.getPrintSetup();
            printSetup.setLandscape(true);
            printSetup.setPaperSize(PrintSetup.A4_PAPERSIZE);
            sheet.setFitToPage(true);
            printSetup.setFitWidth((short) 1);
            printSetup.setFitHeight((short) 0);
            sheet.setAutobreaks(true);

            // Căn lề hẹp để bảng rộng rãi
            sheet.setMargin(Sheet.LeftMargin, 0.2);
            sheet.setMargin(Sheet.RightMargin, 0.2);
            sheet.setMargin(Sheet.TopMargin, 0.4);
            sheet.setMargin(Sheet.BottomMargin, 0.4);

            // Lặp lại dòng tiêu đề (Header row) ở mỗi trang
            sheet.setRepeatingRows(new CellRangeAddress(0, 0, 0, HEADERS.length - 1));

            // Tự động căn độ rộng cột tối ưu cho khổ ngang A4
            for (int i = 0; i < HEADERS.length; i++) {
                sheet.autoSizeColumn(i);
                int currentWidth = sheet.getColumnWidth(i);
                int width = switch (i) {
                    case 0 -> 1600; // STT
                    case 9, 11, 14, 15 -> (int) Math.clamp((long) currentWidth + 600, 2600L, 4500L); // Kỳ ghi chép, Ngày lập, Kết quả, Trạng thái
                    default -> (int) Math.clamp((long) currentWidth + 600, 3000L, 7500L);
                };
                sheet.setColumnWidth(i, width);
            }

            workbook.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            log.error("Lỗi xuất file Excel Nhật ký bảo quản: {}", e.getMessage(), e);
            throw new IllegalStateException("Không thể xuất file Excel: " + e.getMessage(), e);
        }
    }

    private void createCell(Row row, int colIndex, String value, CellStyle style) {
        Cell cell = row.createCell(colIndex);
        cell.setCellValue(value);
        cell.setCellStyle(style);
    }

    private CellStyle createHeaderStyle(Workbook workbook) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        font.setColor(IndexedColors.WHITE.getIndex());
        font.setFontHeightInPoints((short) 11);
        style.setFont(font);

        style.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setAlignment(HorizontalAlignment.CENTER);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        style.setWrapText(true);
        setBorders(style);
        return style;
    }

    private CellStyle createDataStyle(Workbook workbook) {
        CellStyle style = workbook.createCellStyle();
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        style.setWrapText(true);
        setBorders(style);
        return style;
    }

    private CellStyle createCenterStyle(Workbook workbook) {
        CellStyle style = workbook.createCellStyle();
        style.setAlignment(HorizontalAlignment.CENTER);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        style.setWrapText(true);
        setBorders(style);
        return style;
    }

    private void setBorders(CellStyle style) {
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
    }

    private String nullToDash(String value) {
        return (value == null || value.trim().isEmpty()) ? "—" : value.trim();
    }
}
