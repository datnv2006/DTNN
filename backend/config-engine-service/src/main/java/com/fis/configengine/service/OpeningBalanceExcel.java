package com.fis.configengine.service;

import com.fis.configengine.model.request.OpeningBalanceLine;
import com.fis.configengine.model.response.OpeningBalanceDto.Goods;
import com.fis.configengine.model.response.OpeningBalanceDto.Location;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * File Excel của màn Số dư khởi tạo: file mẫu (cột theo khoá vị trí của sổ + Số lượng + Tích lượng m², kèm 2 sheet tra
 * mã) và đọc file nhập. Chỉ đổi MÃ thành id và báo lỗi mã/cấp; luật nghiệp vụ kiểm chung với nhập tay ở service.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OpeningBalanceExcel {

    static final String[] HEADERS = {"Mã điểm kho", "Mã nhà kho", "Mã ngăn", "Mã lô", "Mã mặt hàng", "Đơn giá",
            "Số lượng", "Tích lượng kho sử dụng (m²)"};
    private static final int SITE = 0;
    private static final int BUILDING = 1;
    private static final int COMPARTMENT = 2;
    private static final int LOT = 3;
    private static final int GOODS = 4;
    private static final int PRICE = 5;
    private static final int QTY = 6;
    private static final int AREA = 7;

    /** Kết quả đọc file: dòng đã đổi mã thành id ({@code rowNo} = số dòng Excel) + lỗi mã. */
    public record Parsed(List<OpeningBalanceLine> lines, List<String> errors) {
    }

    private final MessageHelper messageHelper;

    public byte[] template(List<Location> locations, List<Goods> goods) {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            header(wb.createSheet("So-du"), HEADERS);
            Sheet loc = wb.createSheet("DM-Vi-tri-kho");
            header(loc, new String[]{"Mã", "Tên", "Cấp", "Mã cấp trên"});
            Map<Long, String> codeById = new java.util.HashMap<>();
            locations.forEach(l -> codeById.put(l.id(), l.code()));
            int r = 1;
            for (Location l : locations) {
                Row row = loc.createRow(r++);
                row.createCell(0).setCellValue(l.code());
                row.createCell(1).setCellValue(l.name());
                row.createCell(2).setCellValue(l.level());
                row.createCell(3).setCellValue(l.parentId() == null ? "" : codeById.getOrDefault(l.parentId(), ""));
            }
            Sheet gs = wb.createSheet("DM-Mat-hang");
            header(gs, new String[]{"Mã mặt hàng", "Tên", "ĐVT", "Bắt buộc tích lượng (m²)"});
            r = 1;
            for (Goods g : goods) {
                Row row = gs.createRow(r++);
                row.createCell(0).setCellValue(g.code());
                row.createCell(1).setCellValue(g.name());
                String uomText = g.uom() == null ? "" : g.uom();
                row.createCell(2).setCellValue(g.uomName() == null ? uomText : g.uomName());
                row.createCell(3).setCellValue(g.requireArea() ? "x" : "");
            }
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Không tạo được file mẫu số dư khởi tạo", e);
        }
    }

    public Parsed read(MultipartFile file, Map<String, Location> locationsByCode, Map<String, Goods> goodsByCode) {
        checkFile(file);
        try (InputStream in = file.getInputStream(); Workbook wb = WorkbookFactory.create(in)) {
            Sheet sheet = wb.getSheetAt(0);
            FormulaEvaluator evaluator = wb.getCreationHelper().createFormulaEvaluator();
            return readRows(sheet, evaluator, locationsByCode, goodsByCode);
        } catch (IOException | RuntimeException e) {
            if (e instanceof ValidationException ve) {
                throw ve;
            }
            log.warn("Không đọc được tệp Excel số dư khởi tạo: {}", e.getMessage());
            throw new ValidationException(messageHelper.getMessage("docGridImport.file.unreadable"));
        }
    }

    private Parsed readRows(Sheet sheet, FormulaEvaluator ev, Map<String, Location> locByCode, Map<String, Goods> goodsByCode) {
        int headerNo = sheet.getFirstRowNum();
        int[] cols = columns(sheet.getRow(headerNo), ev);
        List<OpeningBalanceLine> lines = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        for (int r = headerNo + 1; r <= sheet.getLastRowNum(); r++) {
            Row row = sheet.getRow(r);
            String[] v = cellValues(row, cols, ev);
            if (java.util.Arrays.stream(v).allMatch(String::isEmpty)) {
                continue;
            }
            if (lines.size() >= DocGridImportService.MAX_ROWS) {
                throw new ValidationException(messageHelper.getMessage("docGridImport.tooManyRows", DocGridImportService.MAX_ROWS));
            }
            int rowNo = r + 1;
            Long node = resolveLocation(rowNo, v, locByCode, errors);
            Goods goods = v[GOODS].isEmpty() ? null : goodsByCode.get(v[GOODS]);
            if (!v[GOODS].isEmpty() && goods == null) {
                errors.add(messageHelper.getMessage("openingBalance.import.goodsCode", rowNo, v[GOODS]));
            }
            lines.add(OpeningBalanceLine.builder().rowNo(rowNo).warehouseId(node)
                    .goodsId(goods == null ? null : goods.id())
                    .unitPrice(number(rowNo, HEADERS[PRICE], v[PRICE], errors))
                    .qty(number(rowNo, HEADERS[QTY], v[QTY], errors))
                    .usedArea(number(rowNo, HEADERS[AREA], v[AREA], errors)).build());
        }
        if (lines.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("docGridImport.empty"));
        }
        return new Parsed(lines, errors);
    }

    private static String[] cellValues(Row row, int[] cols, FormulaEvaluator ev) {
        String[] v = new String[HEADERS.length];
        for (int c = 0; c < HEADERS.length; c++) {
            v[c] = row == null || cols[c] < 0 ? "" : DocGridImportService.cellText(row.getCell(cols[c]), ev).trim();
        }
        return v;
    }

    /**
     * Nút sâu nhất có mã (Lô, không thì Ngăn). Mỗi mã ghi trong file phải có trong Danh mục kho và nằm dưới mã cấp trên
     * ghi cùng dòng — Nhà kho có thể lồng nhiều cấp nên so theo chuỗi cha, không so cha trực tiếp.
     */
    private Long resolveLocation(int rowNo, String[] v, Map<String, Location> byCode, List<String> errors) {
        Location deepest = null;
        Location below = null;
        for (int c = LOT; c >= SITE; c--) {
            if (v[c].isEmpty()) {
                continue;
            }
            Location node = byCode.get(v[c]);
            if (node == null) {
                errors.add(messageHelper.getMessage("openingBalance.import.code", rowNo, v[c]));
                return null;
            }
            if (below != null && !isAncestor(node, below, byCode)) {
                errors.add(messageHelper.getMessage("openingBalance.import.hierarchy", rowNo, below.code(), node.code()));
                return null;
            }
            deepest = deepest == null && c >= COMPARTMENT ? node : deepest;
            below = node;
        }
        return deepest == null ? null : deepest.id();
    }

    private static boolean isAncestor(Location ancestor, Location node, Map<String, Location> byCode) {
        Map<Long, Location> byId = new java.util.HashMap<>();
        byCode.values().forEach(l -> byId.put(l.id(), l));
        Location p = node.parentId() == null ? null : byId.get(node.parentId());
        int guard = 0;
        while (p != null && guard++ < 50) {
            if (p.id().equals(ancestor.id())) {
                return true;
            }
            p = p.parentId() == null ? null : byId.get(p.parentId());
        }
        return false;
    }

    private BigDecimal number(int rowNo, String title, String text, List<String> errors) {
        if (text.isEmpty()) {
            return null;
        }
        try {
            return new BigDecimal(text.replace(" ", ""));
        } catch (NumberFormatException e) {
            errors.add(messageHelper.getMessage("openingBalance.import.number", rowNo, title));
            return null;
        }
    }

    /** Chỉ số cột theo tiêu đề (bỏ dấu, không phân biệt hoa thường); thiếu cột bắt buộc ⇒ báo lỗi tên cột thiếu. */
    private int[] columns(Row header, FormulaEvaluator ev) {
        int[] cols = new int[HEADERS.length];
        java.util.Arrays.fill(cols, -1);
        if (header != null) {
            matchHeaderColumns(header, cols, ev);
        }
        List<String> missing = new ArrayList<>();
        for (int k : new int[]{COMPARTMENT, GOODS, PRICE, QTY}) {
            if (cols[k] < 0) {
                missing.add(HEADERS[k]);
            }
        }
        if (!missing.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("openingBalance.import.noColumn", String.join(", ", missing)));
        }
        return cols;
    }

    private static void matchHeaderColumns(Row header, int[] cols, FormulaEvaluator ev) {
        for (int c = Math.max(0, header.getFirstCellNum()); c < header.getLastCellNum(); c++) {
            String title = DocGridImportService.normalize(DocGridImportService.cellText(header.getCell(c), ev));
            for (int k = 0; k < HEADERS.length; k++) {
                String want = DocGridImportService.normalize(HEADERS[k]);
                if (cols[k] < 0 && (title.equals(want) || (k == AREA && title.startsWith("tich luong")))) {
                    cols[k] = c;
                }
            }
        }
    }

    private void checkFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("docGridImport.file.required"));
        }
        String original = file.getOriginalFilename();
        String name = original == null ? "" : original.toLowerCase(Locale.ROOT);
        if (!(name.endsWith(".xlsx") || name.endsWith(".xls"))) {
            throw new ValidationException(messageHelper.getMessage("docGridImport.file.type"));
        }
        if (file.getSize() > DocGridImportService.MAX_BYTES) {
            throw new ValidationException(messageHelper.getMessage("docGridImport.file.tooLarge",
                    DocGridImportService.MAX_BYTES / (1024 * 1024)));
        }
    }

    private static void header(Sheet sheet, String[] titles) {
        Row row = sheet.createRow(0);
        for (int i = 0; i < titles.length; i++) {
            row.createCell(i).setCellValue(titles[i]);
            sheet.setColumnWidth(i, 6000);
        }
    }
}
