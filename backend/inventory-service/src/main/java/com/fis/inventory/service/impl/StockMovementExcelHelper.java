package com.fis.inventory.service.impl;

import com.fis.inventory.dto.StockMovementDto;
import com.fis.inventory.dto.StockMovementDocumentDto;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.format.DateTimeFormatter;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;

@Component
public class StockMovementExcelHelper {
    public byte[] movements(List<StockMovementDto> rows) {
        List<List<Object>> data = new ArrayList<>();
        int index = 0;
        for (StockMovementDto r : rows) data.add(Arrays.asList(++index, r.goodsCategoryName(), r.goodsCode(), r.goodsName(),
                r.siteName(), r.buildingName(), String.join(" / ", java.util.stream.Stream.of(r.compartmentName(), r.lotName())
                        .filter(s -> s != null && !s.isBlank()).toList()), r.quantity(), r.uomName(),
                "IMPORT".equals(r.movementType()) ? "Nhập" : "Xuất",
                r.movementDate() == null ? null : r.movementDate().format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))));
        return workbook("Lịch sử biến động hàng", List.of("STT", "Loại hàng", "Mã hàng", "Tên hàng", "Điểm kho", "Nhà kho",
                "Ngăn/Lô", "Số lượng", "ĐVT", "Loại biến động", "Ngày biến động"), data);
    }

    public byte[] documents(List<StockMovementDocumentDto> rows) {
        List<List<Object>> data = new ArrayList<>();
        int index = 0;
        for (StockMovementDocumentDto r : rows)
            data.add(Arrays.asList(++index, r.docTypeName(), r.docNo(), documentDate(r.docDate()), r.creator()));
        return workbook("Bộ chứng từ", List.of("STT", "Loại chứng từ", "Số chứng từ", "Ngày lập", "Người lập"), data);
    }

    private String documentDate(String value) {
        if (value == null) return null;
        try { return LocalDate.parse(value).format(DateTimeFormatter.ofPattern("dd/MM/yyyy")); }
        catch (DateTimeParseException ignored) { return value; }
    }

    private byte[] workbook(String title, List<String> headers, List<List<Object>> data) {
        try (XSSFWorkbook book = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = book.createSheet(title); sheet.createFreezePane(0, 1);
            Font font = book.createFont(); font.setBold(true);
            CellStyle heading = book.createCellStyle(); heading.setFont(font);
            CellStyle quantity = book.createCellStyle(); quantity.setDataFormat(book.createDataFormat().getFormat("#,##0.###"));
            Row header = sheet.createRow(0);
            for (int i = 0; i < headers.size(); i++) {
                Cell cell = header.createCell(i); cell.setCellValue(headers.get(i)); cell.setCellStyle(heading);
                sheet.setColumnWidth(i, (i == 0 ? 7 : 25) * 256);
            }
            for (int i = 0; i < data.size(); i++) {
                Row row = sheet.createRow(i + 1);
                for (int j = 0; j < data.get(i).size(); j++) {
                    Object value = data.get(i).get(j);
                    Cell cell = row.createCell(j);
                    if (value instanceof Number n) { cell.setCellValue(n.doubleValue()); cell.setCellStyle(quantity); }
                    else cell.setCellValue(value == null ? "" : value.toString());
                }
            }
            sheet.setAutoFilter(new org.apache.poi.ss.util.CellRangeAddress(0, data.size(), 0, headers.size() - 1));
            book.write(out); return out.toByteArray();
        } catch (IOException e) { throw new IllegalStateException("Không thể xuất danh sách Excel.", e); }
    }
}
