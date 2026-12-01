package com.fis.category.service.impl;

import com.fis.category.entity.Goods;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Đọc / sinh file Excel nhập bộ phận - phụ kiện. Chỉ lo phần file; luật nghiệp vụ nằm ở service.
 */
@Service
@RequiredArgsConstructor
class GoodsComponentExcelService {

    static final String H_GOODS_CODE = "Mã hàng hóa vật tư";
    static final String H_CODE = "Mã";
    static final String H_NAME = "Tên";
    private static final List<String> HEADERS = List.of(H_GOODS_CODE, H_CODE, H_NAME);

    private final MessageHelper messageHelper;

    /** Một dòng dữ liệu; {@code line} tính cả dòng tiêu đề (dòng dữ liệu đầu = 2). */
    record DataRow(int line, String goodsCode, String code, String name) {
    }

    /** Kết quả đọc file: lỗi định dạng (thiếu/lạ cột) hoặc các dòng dữ liệu. */
    record ParsedFile(List<String> headerErrors, List<DataRow> rows) {
    }

    byte[] buildTemplate(List<Goods> goods) {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sample = wb.createSheet("Mau");
            Row header = sample.createRow(0);
            for (int i = 0; i < HEADERS.size(); i++) {
                header.createCell(i).setCellValue(HEADERS.get(i) + " (*)");
                sample.setColumnWidth(i, 8000);
            }
            Sheet ref = wb.createSheet("Hang-hoa-vat-tu");
            Row refHeader = ref.createRow(0);
            refHeader.createCell(0).setCellValue("Mã");
            refHeader.createCell(1).setCellValue("Tên");
            ref.setColumnWidth(0, 6000);
            ref.setColumnWidth(1, 14000);
            int r = 1;
            for (Goods g : goods) {
                Row row = ref.createRow(r++);
                row.createCell(0).setCellValue(g.getGoodsCode());
                row.createCell(1).setCellValue(g.getGoodsName());
            }
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new ValidationException(messageHelper.getMessage("goodsComponent.import.readError"));
        }
    }

    ParsedFile read(MultipartFile file) {
        try (Workbook wb = WorkbookFactory.create(file.getInputStream())) {
            DataFormatter fmt = new DataFormatter();
            Sheet sheet = wb.getNumberOfSheets() == 0 ? null : wb.getSheetAt(0);
            Row headerRow = sheet == null ? null : sheet.getRow(sheet.getFirstRowNum());
            if (headerRow == null) {
                return new ParsedFile(List.of(), List.of());
            }
            Map<String, Integer> index = new LinkedHashMap<>();
            List<String> unknown = new ArrayList<>();
            mapHeader(headerRow, fmt, index, unknown);
            List<String> headerErrors = headerErrors(index, unknown);
            if (!headerErrors.isEmpty()) {
                return new ParsedFile(headerErrors, List.of());
            }
            return new ParsedFile(List.of(), readRows(sheet, headerRow, fmt, index));
        } catch (IOException | RuntimeException e) {
            if (e instanceof ValidationException ve) {
                throw ve;
            }
            throw new ValidationException(messageHelper.getMessage("goodsComponent.import.readError"));
        }
    }

    /** Chuẩn hóa tiêu đề → chỉ số cột; tiêu đề lạ hoặc trùng đưa vào {@code unknown}. */
    private static void mapHeader(Row headerRow, DataFormatter fmt, Map<String, Integer> index,
                                  List<String> unknown) {
        for (Cell c : headerRow) {
            String raw = fmt.formatCellValue(c).trim();
            if (!raw.isEmpty()) {
                String canonical = canonicalHeader(raw);
                if (canonical == null || index.containsKey(canonical)) {
                    unknown.add(raw);
                } else {
                    index.put(canonical, c.getColumnIndex());
                }
            }
        }
    }

    private static String canonicalHeader(String raw) {
        String key = normalize(raw);
        return HEADERS.stream().filter(h -> normalize(h).equals(key)).findFirst().orElse(null);
    }

    /** Lỗi định dạng tiêu đề (thiếu/lạ cột); rỗng nếu hợp lệ. */
    private List<String> headerErrors(Map<String, Integer> index, List<String> unknown) {
        List<String> missing = HEADERS.stream().filter(h -> !index.containsKey(h)).map(h -> h + " (*)").toList();
        List<String> errs = new ArrayList<>();
        if (missing.isEmpty() && unknown.isEmpty()) {
            return errs;
        }
        errs.add(messageHelper.getMessage("goodsComponent.import.header.invalid"));
        if (!missing.isEmpty()) {
            errs.add(messageHelper.getMessage("goodsComponent.import.header.missing", String.join(", ", missing)));
        }
        if (!unknown.isEmpty()) {
            errs.add(messageHelper.getMessage("goodsComponent.import.header.unknown", String.join(", ", unknown)));
        }
        return errs;
    }

    private static List<DataRow> readRows(Sheet sheet, Row headerRow, DataFormatter fmt, Map<String, Integer> index) {
        List<DataRow> rows = new ArrayList<>();
        for (int i = headerRow.getRowNum() + 1; i <= sheet.getLastRowNum(); i++) {
            DataRow dataRow = readDataRow(fmt, sheet.getRow(i), index, i - headerRow.getRowNum() + 1);
            if (dataRow != null) {
                rows.add(dataRow);
            }
        }
        return rows;
    }

    /** @return dòng dữ liệu, hoặc null nếu dòng không tồn tại / trống hoàn toàn (bỏ qua). */
    private static DataRow readDataRow(DataFormatter fmt, Row row, Map<String, Integer> index, int line) {
        if (row == null) {
            return null;
        }
        String goodsCode = cell(fmt, row, index.get(H_GOODS_CODE));
        String code = cell(fmt, row, index.get(H_CODE));
        String name = cell(fmt, row, index.get(H_NAME));
        if (goodsCode.isEmpty() && code.isEmpty() && name.isEmpty()) {
            return null;
        }
        return new DataRow(line, goodsCode, code, name);
    }

    private static String cell(DataFormatter fmt, Row row, Integer col) {
        return col == null ? "" : fmt.formatCellValue(row.getCell(col)).trim();
    }

    /** So tiêu đề không phân biệt hoa thường, bỏ dấu, bỏ " (*)". */
    static String normalize(String s) {
        String t = s.replace("(*)", "").replace("*", "");
        t = Normalizer.normalize(t, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        t = t.replace('đ', 'd').replace('Đ', 'D');
        return t.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }
}
