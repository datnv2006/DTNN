package com.fis.inventory.service.impl;

import com.fis.core.exception.BadRequestException;
import com.fis.core.helper.MessageHelper;
import com.fis.inventory.dto.MinistryExportDto;
import com.fis.inventory.dto.MinistryImportDto;
import com.fis.inventory.dto.MinistryOptionDto;
import com.fis.inventory.dto.QualityOptionDto;
import com.fis.inventory.entity.Goods;
import com.fis.inventory.entity.GoodsCategory;
import com.fis.inventory.entity.Warehouse;
import com.fis.inventory.repository.GoodsCategoryRepository;
import com.fis.inventory.repository.GoodsRepository;
import com.fis.inventory.repository.WarehouseRepository;
import com.fis.inventory.service.MinistryCatalogService;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * File Excel của hai màn Nhập / Xuất hàng Bộ/Ngành: xuất danh sách, file mẫu (sheet {@code Mau} + 5 sheet tham chiếu
 * Mã · Tên), ghép cột "Ghi chú lỗi" vào file kết quả nhập.
 */
@Component
@RequiredArgsConstructor
class MinistryExcelHelper {

    /** Số cột mẫu: 8 cột bắt buộc (*) + Ghi chú. */
    static final int TEMPLATE_COLUMNS = 9;
    /** Số cột bắt buộc (đủ để nhận ra đúng file mẫu). */
    static final int REQUIRED_COLUMNS = 8;
    private static final String ERROR_COLUMN = "Ghi chú lỗi";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

    private final MinistryCatalogService catalog;
    private final GoodsCategoryRepository categoryRepository;
    private final GoodsRepository goodsRepository;
    private final WarehouseRepository warehouseRepository;
    private final MessageHelper messageHelper;

    /** Một dòng của lưới danh sách, dùng chung cho Nhập và Xuất. */
    record ListRow(String ministry, LocalDate date, String method, String category, String goods, String uom,
                   BigDecimal qty, BigDecimal unitPrice, BigDecimal amount, String warehouse, String note,
                   LocalDateTime createdAt, String createdBy, LocalDateTime updatedAt, String updatedBy) {

        static ListRow of(MinistryImportDto d) {
            return new ListRow(d.getMinistryName(), d.getImportDate(), d.getMethodName(), d.getGoodsCategoryName(),
                    d.getGoodsName(), d.getUom(), d.getQty(), d.getUnitPrice(), d.getAmount(), d.getWarehouseName(),
                    d.getNote(), d.getCreatedAt(), d.getCreatedBy(), d.getUpdatedAt(), d.getUpdatedBy());
        }

        static ListRow of(MinistryExportDto d) {
            return new ListRow(d.getMinistryName(), d.getMovementDate(), d.getMethodName(), d.getGoodsCategoryLabel(),
                    d.getGoodsLabel(), d.getUom(), d.getQty(), d.getUnitPrice(), d.getAmount(), d.getWarehouseLabel(),
                    d.getDescription(), d.getCreatedAt(), d.getCreatedBy(), d.getUpdatedAt(), d.getUpdatedBy());
        }
    }

    /**
     * Tiêu đề cột của file mẫu theo chiều (cột bắt buộc có dấu (*)). Đây là định dạng file do md quy định, không theo
     * ngôn ngữ người dùng nên là hằng, không đi qua messages*.properties.
     */
    List<String> templateHeaders(MinistryDirection direction) {
        boolean in = direction.isImport();
        return List.of("Bộ/Ngành (*)", in ? "Ngày nhập (*)" : "Ngày xuất (*)", in ? "Loại nhập (*)" : "Loại xuất (*)",
                "Mã Danh mục hàng (*)", "Mã hàng (*)", "Số lượng (*)", "Đơn giá (đồng) (*)", "Mã Kho dự trữ (*)",
                "Ghi chú");
    }

    byte[] exportList(MinistryDirection direction, List<ListRow> rows) {
        boolean in = direction.isImport();
        List<String> headers = List.of("STT", "Bộ/Ngành", in ? "Ngày nhập" : "Ngày xuất", in ? "Loại nhập" : "Loại xuất",
                "Danh mục hàng DTQG", "Tên hàng", "Đơn vị tính", "Số lượng", "Đơn giá (đồng)", "Giá trị (đồng)",
                "Kho dự trữ", "Ghi chú", "Ngày tạo", "Người tạo", "Ngày cập nhật", "Người cập nhật");
        // SXSSF: ghi streaming, chỉ giữ 100 dòng trong bộ nhớ.
        try (SXSSFWorkbook book = new SXSSFWorkbook(100)) {
            Sheet sheet = book.createSheet(in ? "Nhap-hang-Bo-Nganh" : "Xuat-hang-Bo-Nganh");
            header(book, sheet, headers);
            int i = 0;
            for (ListRow r : rows) {
                Row row = sheet.createRow(++i);
                put(row, 0, i);
                put(row, 1, r.ministry());
                put(row, 2, r.date() == null ? null : r.date().format(DATE));
                put(row, 3, r.method());
                put(row, 4, r.category());
                put(row, 5, r.goods());
                put(row, 6, r.uom());
                put(row, 7, r.qty());
                put(row, 8, r.unitPrice());
                put(row, 9, r.amount());
                put(row, 10, r.warehouse());
                put(row, 11, r.note());
                put(row, 12, r.createdAt() == null ? null : r.createdAt().format(DATE_TIME));
                put(row, 13, r.createdBy());
                put(row, 14, r.updatedAt() == null ? null : r.updatedAt().format(DATE_TIME));
                put(row, 15, r.updatedBy());
            }
            return toBytes(book);
        } catch (IOException e) {
            throw new BadRequestException(text("ministry.excel.export.failed"));
        }
    }

    /** File mẫu {@code bn-nhap-hang_mau.xlsx} / {@code bn-xuat-hang_mau.xlsx}. */
    byte[] template(MinistryDirection direction) {
        try (Workbook book = new XSSFWorkbook()) {
            header(book, book.createSheet("Mau"), templateHeaders(direction));
            List<MinistryOptionDto> ministries = catalog.getMinistries();
            reference(book, "Bo-Nganh", List.of("Mã", "Tên"), ministries, m -> new Object[]{m.getCode(), m.getName()});
            reference(book, direction.isImport() ? "Loai-Nhap" : "Loai-Xuat", List.of("Mã", "Tên"),
                    catalog.getMethods(direction.methodDirection()), m -> new Object[]{m.getCode(), m.getName()});
            List<MinistryOptionDto> categories = ministries.stream()
                    .flatMap(m -> catalog.getCategories(m.getCode()).stream()).distinct().toList();
            reference(book, "Danh-muc-hang-DTQG", List.of("Mã", "Tên"), categories,
                    c -> new Object[]{c.getCode(), c.getName()});
            goodsSheet(book, categories);
            warehouseSheet(book, ministries);
            return toBytes(book);
        } catch (IOException e) {
            throw new BadRequestException(text("ministry.excel.template.failed"));
        }
    }

    /** Ghép cột "Ghi chú lỗi" vào bản sao của file gốc; dòng không có lỗi để trống. */
    byte[] withErrors(Workbook source, Map<Integer, String> errorsByRow) throws IOException {
        formulasToText(source);
        Sheet sheet = source.getSheetAt(0);
        Row header = sheet.getRow(0);
        int col = Math.max(header.getLastCellNum(), TEMPLATE_COLUMNS);
        header.createCell(col).setCellValue(ERROR_COLUMN);
        sheet.setColumnWidth(col, 60 * 256);
        errorsByRow.forEach((index, message) -> {
            Row row = sheet.getRow(index);
            if (row != null) {
                row.createCell(col).setCellValue(message);
            }
        });
        return toBytes(source);
    }

    /**
     * File kết quả chứa lại dữ liệu người dùng tải lên: mọi ô công thức thành ô CHUỖI (nội dung công thức dạng chữ, không
     * được đánh giá) để mở file kết quả không chạy công thức/liên kết ngoài do người khác cài.
     */
    private static void formulasToText(Workbook book) {
        for (Sheet sheet : book) {
            for (Row row : sheet) {
                for (Cell cell : row) {
                    if (cell.getCellType() == CellType.FORMULA) {
                        String formula;
                        try {
                            formula = "=" + cell.getCellFormula();
                        } catch (RuntimeException e) {
                            formula = "";
                        }
                        cell.setBlank();
                        cell.setCellValue(formula);
                    }
                }
            }
        }
    }

    private void goodsSheet(Workbook book, List<MinistryOptionDto> categories) {
        Map<Long, GoodsCategory> cats = categoryRepository
                .findByIdIn(categories.stream().map(MinistryOptionDto::getId).toList()).stream()
                .collect(Collectors.toMap(GoodsCategory::getId, Function.identity(), (a, b) -> a));
        List<Goods> goods = goodsRepository.findByScope("BO_NGANH").stream()
                .filter(g -> cats.containsKey(g.getGoodsCategoryId())).toList();
        reference(book, "Ten-hang", List.of("Mã hàng", "Tên hàng", "Mã loại hàng", "Tên loại hàng"), goods, g -> {
            GoodsCategory c = cats.get(g.getGoodsCategoryId());
            return new Object[]{g.getGoodsCode(), g.getGoodsName(), c.getCategoryCode(), c.getCategoryName()};
        });
    }

    private void warehouseSheet(Workbook book, List<MinistryOptionDto> ministries) {
        Map<Long, Warehouse> all = warehouseRepository.findAll().stream()
                .collect(Collectors.toMap(Warehouse::getId, Function.identity(), (a, b) -> a));
        List<QualityOptionDto> warehouses = ministries.stream()
                .flatMap(m -> catalog.getWarehouses(m.getCode()).stream()).distinct().toList();
        reference(book, "Kho-du-tru", List.of("Mã", "Tên", "Kho cha"), warehouses, w -> {
            Warehouse self = all.get(w.getValue());
            Warehouse parent = self == null || self.getParentId() == null ? null : all.get(self.getParentId());
            return new Object[]{w.getCode(), w.getLabel(), parent == null ? null : parent.getName()};
        });
    }

    private static <T> void reference(Workbook book, String name, List<String> headers, List<T> items,
                                      Function<T, Object[]> mapper) {
        Sheet sheet = book.createSheet(name);
        header(book, sheet, headers);
        int i = 0;
        for (T item : items) {
            Row row = sheet.createRow(++i);
            Object[] values = mapper.apply(item);
            for (int c = 0; c < values.length; c++) {
                put(row, c, values[c]);
            }
        }
    }

    private static void header(Workbook book, Sheet sheet, List<String> headers) {
        Font font = book.createFont();
        font.setBold(true);
        CellStyle style = book.createCellStyle();
        style.setFont(font);
        Row row = sheet.createRow(0);
        for (int i = 0; i < headers.size(); i++) {
            Cell cell = row.createCell(i);
            cell.setCellValue(headers.get(i));
            cell.setCellStyle(style);
            sheet.setColumnWidth(i, 24 * 256);
        }
        sheet.createFreezePane(0, 1);
    }

    private static void put(Row row, int col, Object value) {
        Cell cell = row.createCell(col);
        if (value instanceof Number n) {
            cell.setCellValue(n.doubleValue());
        } else if (value != null) {
            // setCellValue(String) luôn là ô chuỗi, không bao giờ là công thức: giữ dữ liệu nguyên văn.
            cell.setCellValue(value.toString());
        }
    }

    private static byte[] toBytes(Workbook book) throws IOException {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            book.write(out);
            return out.toByteArray();
        }
    }

    private String text(String key) {
        return messageHelper.getMessage(key);
    }
}
