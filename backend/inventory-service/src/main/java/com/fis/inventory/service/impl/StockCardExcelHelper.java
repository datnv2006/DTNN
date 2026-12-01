package com.fis.inventory.service.impl;

import com.fis.inventory.dto.StockCardDto;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Dựng file Excel "Xuất danh sách" Thẻ kiểm kê — cột = cột bảng danh sách của prototype, bỏ Thao tác.
 */
@Component
public class StockCardExcelHelper {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATE_TIME_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private static final String[] HEADERS = {
            "STT",
            "Thời điểm kiểm kê",
            "Tên hàng",
            "Chi cục",
            "Điểm kho",
            "Nhà kho",
            "Ngăn",
            "Lô",
            "Đơn giá",
            "Số lượng tồn (hệ thống tính)",
            "Số lượng tồn (thực tế kiểm kê)",
            "ĐVT",
            "Ngày lập thẻ",
            "Trạng thái",
    };

    /** Cột chỉ có ở màn vật tư (the-kiem-ke.md, BA chốt vòng 9) — chèn ngay sau cột ĐVT, như danh sách. */
    private static final String USED_AREA_HEADER = "Tích lượng kho sử dụng (m²)";
    private static final int USED_AREA_AFTER = 11;

    private static final Map<String, String> APPROVAL_LABELS = Map.of(
            "DuThao", "Dự thảo",
            "ChoDuyet", "Chờ duyệt",
            "DaDuyet", "Đã duyệt",
            "TuChoi", "Từ chối",
            "DaHuy", "Đã hủy");

    /** @param showUsedArea loại hàng có tích lượng (tham số AREA_CATEGORY_CODES) — thêm cột Tích lượng kho sử dụng (m²) */
    public byte[] export(List<StockCardDto> rows, boolean showUsedArea) {
        List<String> headers = new ArrayList<>(List.of(HEADERS));
        if (showUsedArea) {
            headers.add(USED_AREA_AFTER + 1, USED_AREA_HEADER);
        }
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("The kiem ke");

            CellStyle headerStyle = workbook.createCellStyle();
            Font bold = workbook.createFont();
            bold.setBold(true);
            headerStyle.setFont(bold);

            Row header = sheet.createRow(0);
            for (int i = 0; i < headers.size(); i++) {
                Cell cell = header.createCell(i);
                cell.setCellValue(headers.get(i));
                cell.setCellStyle(headerStyle);
            }

            int rowIndex = 1;
            for (StockCardDto dto : rows) {
                Row row = sheet.createRow(rowIndex);
                row.createCell(0).setCellValue(rowIndex);
                row.createCell(1).setCellValue(dto.getCutoffTime() == null ? "" : dto.getCutoffTime().format(DATE_TIME_FORMAT));
                row.createCell(2).setCellValue(nullToEmpty(dto.getGoodsName()));
                row.createCell(3).setCellValue(nullToEmpty(dto.getBranchName()));
                row.createCell(4).setCellValue(nullToEmpty(dto.getSiteName()));
                row.createCell(5).setCellValue(nullToEmpty(dto.getBuildingName()));
                row.createCell(6).setCellValue(nullToEmpty(dto.getCompartmentName()));
                row.createCell(7).setCellValue(nullToEmpty(dto.getLotName()));
                setNumber(row.createCell(8), dto.getUnitPrice());
                setNumber(row.createCell(9), dto.getTotalBookQty());
                setNumber(row.createCell(10), dto.getTotalQty());
                row.createCell(11).setCellValue(nullToEmpty(dto.getUomName()));
                int column = USED_AREA_AFTER + 1;
                if (showUsedArea) {
                    setNumber(row.createCell(column++), dto.getUsedArea());
                }
                row.createCell(column++).setCellValue(dto.getCardDate() == null ? "" : dto.getCardDate().format(DATE_FORMAT));
                row.createCell(column).setCellValue(APPROVAL_LABELS.getOrDefault(
                        nullToEmpty(dto.getApprovalStatus()), nullToEmpty(dto.getApprovalStatus())));
                rowIndex++;
            }
            for (int i = 0; i < headers.size(); i++) {
                sheet.autoSizeColumn(i);
            }

            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("Không tạo được file Excel thẻ kiểm kê", e);
        }
    }

    private static void setNumber(Cell cell, BigDecimal value) {
        if (value != null) {
            cell.setCellValue(value.doubleValue());
        } else {
            cell.setCellValue("");
        }
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
