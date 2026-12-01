package com.fis.inventory.service.impl;

import com.fis.core.helper.MessageHelper;
import com.fis.inventory.dto.StockInventoryDto;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;

/**
 * Kết xuất Excel màn Tra cứu hàng tồn kho — cùng thứ tự 11 cột của vùng E (tra-cuu-hang-ton-kho.md §7.2).
 */
@Component
@RequiredArgsConstructor
public class StockInventoryExcelHelper {

    private static final List<String> HEADER_KEYS = List.of("stt", "goodsCategory", "goodsName", "branch", "site",
            "building", "compartment", "lot", "totalQty", "availableQty", "holdQty", "uom");

    private final MessageHelper messageHelper;

    public byte[] build(List<StockInventoryDto> rows) {
        try (XSSFWorkbook book = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = book.createSheet(messageHelper.getMessage("stockInventory.export.sheet"));
            sheet.createFreezePane(0, 1);
            writeHeader(book, sheet);
            CellStyle quantity = book.createCellStyle();
            quantity.setDataFormat(book.createDataFormat().getFormat("#,##0.###"));
            for (int i = 0; i < rows.size(); i++) {
                writeRow(sheet.createRow(i + 1), i + 1, rows.get(i), quantity);
            }
            sheet.setAutoFilter(new CellRangeAddress(0, rows.size(), 0, HEADER_KEYS.size() - 1));
            book.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(messageHelper.getMessage("stockInventory.export.failed"), e);
        }
    }

    private void writeHeader(XSSFWorkbook book, Sheet sheet) {
        Font font = book.createFont();
        font.setBold(true);
        CellStyle heading = book.createCellStyle();
        heading.setFont(font);
        Row header = sheet.createRow(0);
        for (int i = 0; i < HEADER_KEYS.size(); i++) {
            Cell cell = header.createCell(i);
            cell.setCellValue(messageHelper.getMessage("stockInventory.export.header." + HEADER_KEYS.get(i)));
            cell.setCellStyle(heading);
            sheet.setColumnWidth(i, (i == 0 ? 7 : 25) * 256);
        }
    }

    private static void writeRow(Row row, int index, StockInventoryDto r, CellStyle quantity) {
        row.createCell(0).setCellValue(index);
        List<String> texts = List.of(text(r.goodsCategoryName()), text(r.goodsName()), text(r.branchName()),
                text(r.siteName()), text(r.buildingName()), text(r.compartmentName()), text(r.lotName()));
        for (int i = 0; i < texts.size(); i++) {
            row.createCell(i + 1).setCellValue(texts.get(i));
        }
        number(row, 8, r.totalQty(), quantity);
        number(row, 9, r.availableQty(), quantity);
        number(row, 10, r.holdQty(), quantity);
        row.createCell(11).setCellValue(text(r.uom()));
    }

    private static void number(Row row, int col, BigDecimal value, CellStyle style) {
        Cell cell = row.createCell(col);
        cell.setCellValue(value == null ? 0 : value.doubleValue());
        cell.setCellStyle(style);
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }
}
