package com.fis.inventory.service.impl;

import com.fis.core.helper.MessageHelper;
import com.fis.inventory.dto.QualityMonthlyImportResultDto;
import com.fis.inventory.dto.QualityMonthlyListDto;
import com.fis.inventory.dto.QualityMonthlyPeriodsDto;
import com.fis.inventory.dto.QualityMonthlyResultDto;
import com.fis.inventory.dto.QualityMonthlyTreeDto;
import com.fis.inventory.entity.Goods;
import com.fis.inventory.entity.GoodsCategory;
import com.fis.inventory.entity.QualityCriteriaItem;
import com.fis.inventory.entity.QualityCriteriaSet;
import com.fis.inventory.entity.QualityMonthlyResult;
import com.fis.inventory.entity.QualityMonthlyResultValue;
import com.fis.inventory.entity.Warehouse;
import com.fis.inventory.model.QualityMonthlyTemplate;
import com.fis.inventory.model.request.QualityMonthlyResultFilterRequest;
import com.fis.inventory.repository.GoodsCategoryMinistryRepository;
import com.fis.inventory.repository.GoodsCategoryRepository;
import com.fis.inventory.repository.GoodsRepository;
import com.fis.inventory.repository.QualityCriteriaItemRepository;
import com.fis.inventory.repository.QualityCriteriaSetRepository;
import com.fis.inventory.repository.QualityMonthlyResultRepository;
import com.fis.inventory.repository.QualityMonthlyResultValueRepository;
import com.fis.inventory.repository.QualityMonthlyStockRepository;
import com.fis.inventory.repository.WarehouseRepository;
import jakarta.validation.ValidationException;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Nghiệp vụ màn Import báo cáo chất lượng theo tháng, ghép service thật + file Excel thật + thông báo tiếng Việt thật
 * (chỉ repository và cây kho được giả) để kiểm NGUYÊN VĂN câu BA quy định và hợp đồng "nhập tất cả hoặc không".
 */
@SuppressWarnings("unchecked")
class QualityMonthlyResultServiceImplTest {

    private static final QualityMonthlyTemplate GAO = QualityMonthlyTemplate.GAO.resolve(key -> null);
    private static final LocalDate FILE_DATE = LocalDate.of(2026, 10, 30);
    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final Long N1 = 4L;

    private QualityMonthlyResultRepository resultRepository;
    private QualityMonthlyResultValueRepository valueRepository;
    private QualityMonthlyStockRepository stockRepository;
    private GoodsRepository goodsRepository;
    private GoodsCategoryRepository goodsCategoryRepository;
    private GoodsCategoryMinistryRepository categoryMinistryRepository;
    private QualityCriteriaSetRepository criteriaSetRepository;
    private QualityCriteriaItemRepository criteriaItemRepository;
    private WarehouseRepository warehouseRepository;
    private QualityMonthlyLocations locations;
    private QualityMonthlyExcelHelper excelHelper;
    private QualityMonthlyResultServiceImpl service;

    @BeforeEach
    void setUp() {
        resultRepository = mock(QualityMonthlyResultRepository.class);
        valueRepository = mock(QualityMonthlyResultValueRepository.class);
        stockRepository = mock(QualityMonthlyStockRepository.class);
        goodsRepository = mock(GoodsRepository.class);
        goodsCategoryRepository = mock(GoodsCategoryRepository.class);
        categoryMinistryRepository = mock(GoodsCategoryMinistryRepository.class);
        criteriaSetRepository = mock(QualityCriteriaSetRepository.class);
        criteriaItemRepository = mock(QualityCriteriaItemRepository.class);
        warehouseRepository = mock(WarehouseRepository.class);
        locations = mock(QualityMonthlyLocations.class);
        excelHelper = new QualityMonthlyExcelHelper();
        QualityMonthlyCatalog catalog = mock(QualityMonthlyCatalog.class);
        when(catalog.snapshot()).thenReturn(new QualityMonthlyCatalog.Snapshot(Map.of()));
        MessageHelper messages = TestMessages.vi();

        QualityMonthlyAssembler assembler = new QualityMonthlyAssembler(valueRepository, stockRepository, goodsRepository,
                locations);
        service = new QualityMonthlyResultServiceImpl(resultRepository, valueRepository, stockRepository, goodsRepository,
                goodsCategoryRepository, categoryMinistryRepository, criteriaSetRepository, criteriaItemRepository,
                warehouseRepository, catalog, locations, assembler, new QualityMonthlyImporter(messages), excelHelper,
                messages);

        when(goodsRepository.findById(1L)).thenReturn(Optional.of(goods(1L, "Gạo tẻ", 10L, null)));
        when(goodsCategoryRepository.findById(10L)).thenReturn(Optional.of(category(10L, "LT", "Lương thực")));
        when(stockRepository.warehouseIdsWithGoods(any())).thenReturn(List.<Number>of(N1));
        when(locations.importLookup(anyCollection())).thenReturn(lookup());
        when(resultRepository.saveAll(anyList())).thenAnswer(invocation -> {
            List<QualityMonthlyResult> rows = invocation.getArgument(0);
            long id = 1000;
            for (QualityMonthlyResult row : rows) {
                row.setId(++id);
            }
            return rows;
        });
        when(valueRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    // -------------------------------------------------------------------------------------------- dữ liệu dựng tay

    private static Goods goods(Long id, String name, Long categoryId, Long parentId) {
        return Goods.builder().goodsId(id).goodsCode("G" + id).goodsName(name).goodsCategoryId(categoryId).parentId(parentId)
                .status(1).build();
    }

    private static GoodsCategory category(Long id, String code, String name) {
        return GoodsCategory.builder().id(id).categoryCode(code).categoryName(name).status(1).build();
    }

    private static Warehouse node(Long id, String code, Long parentId, String level) {
        return Warehouse.builder().id(id).code(code).name("Tên " + code).parentId(parentId).whLevel(level).status(1).build();
    }

    private static QualityMonthlyLocations.ImportLookup lookup() {
        Map<Long, Warehouse> chain = new HashMap<>();
        for (Warehouse w : List.of(
                node(1L, "CC1", null, WarehouseTreeHelper.BRANCH), node(2L, "DK1", 1L, WarehouseTreeHelper.SITE),
                node(3L, "K1", 2L, WarehouseTreeHelper.BUILDING), node(N1, "N1", 3L, WarehouseTreeHelper.COMPARTMENT))) {
            chain.put(w.getId(), w);
        }
        Map<String, List<Warehouse>> byCode = new HashMap<>();
        chain.values().forEach(w -> byCode.computeIfAbsent(w.getCode().toUpperCase(Locale.ROOT), k -> new ArrayList<>()).add(w));
        return new QualityMonthlyLocations.ImportLookup(byCode, chain, Set.of());
    }

    private byte[] templateFile() {
        return excelHelper.buildTemplate(GAO, List.of(new QualityMonthlyLocations.LeafRow(N1, "CC1", "Chi cục Hà Nội", "DK1",
                        "Điểm kho 1", "K1", "Kho 1", "N1", "Ngăn 1", false)), Map.of(), List.of(), List.of(), "Lô", "Ngăn",
                FILE_DATE);
    }

    private static MockMultipartFile xlsx(String name, byte[] bytes) {
        return new MockMultipartFile("file", name, XLSX, bytes);
    }

    private static Workbook open(byte[] bytes) throws IOException {
        return WorkbookFactory.create(new ByteArrayInputStream(bytes));
    }

    private static byte[] write(Workbook workbook) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        workbook.write(out);
        workbook.close();
        return out.toByteArray();
    }

    /** File mẫu với một ô sửa tay: {@code (dòng 0-based, cột)} → chữ. */
    private byte[] templateWith(int row, int column, String value) throws IOException {
        try (Workbook workbook = open(templateFile())) {
            workbook.getSheet("Gạo").getRow(row).getCell(column).setCellValue(value);
            return write(workbook);
        }
    }

    private static ValidationException failure(Runnable action) {
        return assertThrows(ValidationException.class, action::run);
    }

    // =================================================================================================================
    // Nhập từ file
    // =================================================================================================================

    @Test
    void importFile_fileHopLe_ghiTatCaVaBaoThanhCong() {
        when(resultRepository.findMaxSeqNo("GAO", 2026, 10)).thenReturn(7);

        QualityMonthlyImportResultDto result = service.importFile(xlsx("du-lieu.xlsx", templateFile()), 1L, 10, 2026);

        assertTrue(result.isSuccess());
        assertEquals(1, result.getTotal());
        assertEquals(1, result.getImported());
        assertEquals(0, result.getErrorRows());
        assertEquals("Đã nhập 1 Ngăn/lô kỳ 10/2026.", result.getMessage());
        assertEquals(10, result.getPeriodMonth());
        assertEquals(2026, result.getPeriodYear());
        assertNull(result.getResultFileBase64());

        ArgumentCaptor<List<QualityMonthlyResult>> rows = ArgumentCaptor.forClass(List.class);
        verify(resultRepository).saveAll(rows.capture());
        QualityMonthlyResult entity = rows.getValue().get(0);
        assertEquals("GAO", entity.getTemplateCode());
        assertEquals(1L, entity.getGoodsId());
        assertEquals(2026, entity.getPeriodYear());
        assertEquals(10, entity.getPeriodMonth());
        assertEquals(N1, entity.getWarehouseId());
        assertEquals(8, entity.getSeqNo(), "nhập tiếp thứ tự của kỳ");
        assertEquals(FILE_DATE, entity.getCheckDate());
        assertEquals("Nhập freetext", entity.getNote());
        assertNotNull(entity.getCreatedAt());

        ArgumentCaptor<List<QualityMonthlyResultValue>> values = ArgumentCaptor.forClass(List.class);
        verify(valueRepository).saveAll(values.capture());
        Map<String, String> byCode = values.getValue().stream()
                .collect(Collectors.toMap(QualityMonthlyResultValue::getColCode, QualityMonthlyResultValue::getValue));
        assertEquals("140", byCode.get("QTY_N2"));
        assertEquals("99.8", byCode.get("N2_CONC"));
        assertEquals("13.9", byCode.get("MOISTURE"));
        assertEquals("0", byCode.get("COLOR_TASTE_CODE"));
        assertEquals("0", byCode.get("CONCLUSION_CODE"));
        assertFalse(byCode.containsKey("NOTE"));
        assertFalse(byCode.containsKey("CHECK_DATE"));
        assertTrue(values.getValue().stream().allMatch(v -> Long.valueOf(1001L).equals(v.getResultId())));
        verify(resultRepository).flush();
    }

    @Test
    void importFile_coDongLoi_khongGhiGiVaTraFileKetQua() throws IOException {
        byte[] file = templateWith(3, 8, "5");

        QualityMonthlyImportResultDto result = service.importFile(xlsx("du-lieu.xlsx", file), 1L, 10, 2026);

        assertFalse(result.isSuccess());
        assertEquals(0, result.getImported());
        assertEquals(1, result.getTotal());
        assertEquals(1, result.getErrorRows());
        assertEquals("File có 1/1 dòng lỗi — chưa nhập dòng nào. Sửa các dòng dưới đây rồi nhập lại cả file:",
                result.getMessage());
        assertEquals(List.of("Dòng 4: Mã Màu sắc, mùi vị \"5\" không có trong DM kết luận (CONC_OF_IND: 0, 1)"),
                result.getErrors());
        assertEquals("Ket-qua-nhap-du-lieu.xlsx", result.getResultFileName());
        verify(resultRepository, never()).saveAll(any());
        verify(valueRepository, never()).saveAll(any());

        try (Workbook workbook = open(Base64.getDecoder().decode(result.getResultFileBase64()))) {
            Sheet sheet = workbook.getSheet("Gạo");
            assertEquals("Ghi chú lỗi", sheet.getRow(0).getCell(GAO.inputs().size()).getStringCellValue());
            assertEquals("Mã Màu sắc, mùi vị \"5\" không có trong DM kết luận (CONC_OF_IND: 0, 1)",
                    sheet.getRow(3).getCell(GAO.inputs().size()).getStringCellValue());
        }
    }

    @Test
    void importFile_nhieuHon50DongLoi_cat50DongVaNoiConBaoNhieu() throws IOException {
        byte[] file;
        try (Workbook workbook = open(templateFile())) {
            Sheet sheet = workbook.getSheet("Gạo");
            Row source = sheet.getRow(3);
            for (int r = 4; r < 64; r++) {
                Row row = sheet.createRow(r);
                for (int c = 0; c < GAO.inputs().size(); c++) {
                    Cell from = source.getCell(c);
                    if (from == null) {
                        continue;
                    }
                    Cell to = row.createCell(c);
                    if (from.getCellType() == CellType.NUMERIC) {
                        to.setCellValue(from.getNumericCellValue());
                    } else {
                        to.setCellValue(from.getStringCellValue());
                    }
                }
                row.getCell(8).setCellValue("");
            }
            file = write(workbook);
        }

        QualityMonthlyImportResultDto result = service.importFile(xlsx("lon.xlsx", file), 1L, 10, 2026);

        assertEquals(60, result.getErrorRows());
        assertEquals(61, result.getTotal());
        assertEquals("File có 60/61 dòng lỗi — chưa nhập dòng nào. Sửa các dòng dưới đây rồi nhập lại cả file:",
                result.getMessage());
        assertEquals(51, result.getErrors().size());
        assertEquals("Dòng 5: Thiếu Mã Màu sắc, mùi vị", result.getErrors().get(0));
        assertEquals("… còn 10 dòng lỗi (xem file kết quả).", result.getErrors().get(50));
        verify(resultRepository, never()).saveAll(any());
    }

    @Test
    void importFile_saiTieuDe_listKeCotSaiVaKhongGhi() throws IOException {
        byte[] file = templateWith(0, 2, "Lượng sai");

        QualityMonthlyImportResultDto result = service.importFile(xlsx("sai.xlsx", file), 1L, 10, 2026);

        assertFalse(result.isSuccess());
        assertEquals("File chưa đúng mẫu — sai tiêu đề cột (sửa theo file mẫu rồi nhập lại):", result.getMessage());
        assertEquals(List.of("Dòng 1: Cột C phải là \"Lượng (tấn)\", đang là \"Lượng sai\""), result.getErrors());
        assertNull(result.getResultFileBase64(), "sai tiêu đề thì không có file kết quả");
        verify(resultRepository, never()).saveAll(any());
    }

    @Test
    void importFile_tieuDeTrong_baoDangTrong() throws IOException {
        byte[] file = templateWith(0, 13, "");
        QualityMonthlyImportResultDto result = service.importFile(xlsx("sai.xlsx", file), 1L, 10, 2026);
        assertEquals(List.of("Dòng 1: Cột N phải là \"Ghi chú\", đang trống"), result.getErrors());
    }

    @Test
    void importFile_khongPhaiExcel_hoacKhongChonFile() {
        QualityMonthlyImportResultDto csv = service.importFile(
                new MockMultipartFile("file", "a.csv", "text/csv", "x".getBytes()), 1L, 10, 2026);
        assertFalse(csv.isSuccess());
        assertEquals("Chỉ nhận file Excel (.xlsx, .xls).", csv.getMessage());

        assertEquals("Vui lòng chọn file Excel.", service.importFile(null, 1L, 10, 2026).getMessage());
        assertEquals("Vui lòng chọn file Excel.",
                service.importFile(new MockMultipartFile("file", "a.xlsx", XLSX, new byte[0]), 1L, 10, 2026).getMessage());
        verify(resultRepository, never()).saveAll(any());
    }

    @Test
    void importFile_fileHongKhongDocDuoc() {
        QualityMonthlyImportResultDto result = service.importFile(xlsx("hong.xlsx", "khong phai excel".getBytes()), 1L, 10, 2026);
        assertFalse(result.isSuccess());
        assertTrue(result.getMessage().startsWith("Không đọc được file: "), result.getMessage());
    }

    @Test
    void importFile_khongCoSheetMaKho() throws IOException {
        byte[] file;
        try (Workbook workbook = new org.apache.poi.xssf.usermodel.XSSFWorkbook()) {
            workbook.createSheet("Khác").createRow(0).createCell(0).setCellValue("Cột A");
            file = write(workbook);
        }
        assertEquals("File chưa đúng mẫu: không tìm thấy sheet có cột \"Mã Kho\" (bấm Tải file mẫu).",
                service.importFile(xlsx("khac.xlsx", file), 1L, 10, 2026).getMessage());
    }

    @Test
    void importFile_fileKhongCoDongNganLo() throws IOException {
        byte[] file;
        try (Workbook workbook = open(templateFile())) {
            Sheet sheet = workbook.getSheet("Gạo");
            sheet.removeRow(sheet.getRow(3));
            file = write(workbook);
        }
        assertEquals("File không có dòng Ngăn/lô nào để nhập.",
                service.importFile(xlsx("rong.xlsx", file), 1L, 10, 2026).getMessage());
    }

    @Test
    void importFile_nganLoDaCoTrongKy_batKeMau() {
        when(resultRepository.findWarehouseIdsByPeriod(2026, 10)).thenReturn(List.of(N1));
        QualityMonthlyImportResultDto result = service.importFile(xlsx("trung.xlsx", templateFile()), 1L, 10, 2026);
        assertEquals(List.of("Dòng 4: Ngăn/lô \"N1\" kỳ 10/2026 đã có trên màn"), result.getErrors());
        verify(resultRepository, never()).saveAll(any());
    }

    @Test
    void importFile_nganLoKhongChuaHangCuaMau() {
        when(stockRepository.warehouseIdsWithGoods(any())).thenReturn(List.of());
        QualityMonthlyImportResultDto result = service.importFile(xlsx("khong-hang.xlsx", templateFile()), 1L, 10, 2026);
        assertEquals(List.of("Dòng 4: Ngăn/lô \"N1\" không chứa hàng Gạo tẻ (theo tồn kho)"), result.getErrors());
        verify(resultRepository, never()).saveAll(any());
    }

    @Test
    void importFile_haiNguoiNhapCungLuc_voKhoaThiBaoNhapLai() {
        doThrow(new DataIntegrityViolationException("UK_QUALITY_MONTHLY_RESULT")).when(resultRepository).flush();
        ValidationException e = failure(() -> service.importFile(xlsx("du-lieu.xlsx", templateFile()), 1L, 10, 2026));
        assertEquals("Có người vừa nhập cùng Ngăn/lô trong kỳ này. Tải lại màn hình rồi nhập lại.", e.getMessage());
    }

    @Test
    void importFile_kyVaTenHangSai() {
        MockMultipartFile file = xlsx("du-lieu.xlsx", templateFile());
        assertEquals("Kỳ báo cáo không hợp lệ: tháng từ 1 đến 12, năm từ 2000 đến 2100.",
                failure(() -> service.importFile(file, 1L, 13, 2026)).getMessage());
        assertEquals("Kỳ báo cáo không hợp lệ: tháng từ 1 đến 12, năm từ 2000 đến 2100.",
                failure(() -> service.importFile(file, 1L, 10, null)).getMessage());
        assertEquals("Vui lòng chọn tên hàng.", failure(() -> service.importFile(file, null, 10, 2026)).getMessage());
        assertEquals("Không tìm thấy tên hàng.", failure(() -> service.importFile(file, 77L, 10, 2026)).getMessage());
        when(goodsRepository.findById(9L)).thenReturn(Optional.of(goods(9L, "Ngô", 10L, null)));
        assertEquals("Tên hàng \"Ngô\" chưa có mẫu import báo cáo chất lượng.",
                failure(() -> service.importFile(file, 9L, 10, 2026)).getMessage());
        verify(resultRepository, never()).saveAll(any());
    }

    // =================================================================================================================
    // Sửa / Xóa
    // =================================================================================================================

    private QualityMonthlyResult storedRow() {
        QualityMonthlyResult row = new QualityMonthlyResult();
        row.setId(100L);
        row.setTemplateCode("GAO");
        row.setGoodsId(1L);
        row.setPeriodYear(2026);
        row.setPeriodMonth(10);
        row.setWarehouseId(N1);
        row.setSeqNo(1);
        when(resultRepository.findById(100L)).thenReturn(Optional.of(row));
        when(warehouseRepository.findById(N1)).thenReturn(Optional.of(node(N1, "N1", 3L, WarehouseTreeHelper.COMPARTMENT)));
        when(warehouseRepository.findByParentIdIn(List.of(N1))).thenReturn(List.of());
        return row;
    }

    private static QualityMonthlyResultValue stored(String code, String value) {
        QualityMonthlyResultValue v = new QualityMonthlyResultValue();
        v.setResultId(100L);
        v.setColCode(code);
        v.setValue(value);
        return v;
    }

    private static QualityMonthlyResultDto editDto() {
        QualityMonthlyResultDto dto = new QualityMonthlyResultDto();
        dto.setId(100L);
        dto.setWarehouseId(N1);
        dto.setValues(new HashMap<>(Map.of("QTY_N2", "150", "COLOR_TASTE_CODE", "0", "MOLD_CODE", "0")));
        dto.setCheckDate(LocalDate.of(2026, 10, 9));
        dto.setNote("sửa");
        return dto;
    }

    @Test
    void update_ghiGiaTriTaiCho_capNhatCuThemMoiXoaCotBoTrong() {
        QualityMonthlyResult row = storedRow();
        QualityMonthlyResultValue qty = stored("QTY_N2", "140");
        QualityMonthlyResultValue ast = stored("QTY_AST", "60");
        when(valueRepository.findByResultId(100L)).thenReturn(List.of(qty, ast));

        QualityMonthlyResultDto saved = service.update(editDto());

        assertNotNull(saved);
        assertEquals(LocalDate.of(2026, 10, 9), row.getCheckDate());
        assertEquals("sửa", row.getNote());
        assertNotNull(row.getUpdatedAt());
        verify(resultRepository).save(row);

        ArgumentCaptor<List<QualityMonthlyResultValue>> toSave = ArgumentCaptor.forClass(List.class);
        verify(valueRepository).saveAll(toSave.capture());
        assertTrue(toSave.getValue().contains(qty), "dòng cũ được cập nhật tại chỗ, không tạo mới");
        assertEquals("150", qty.getValue());
        assertEquals(3, toSave.getValue().size());
        assertTrue(toSave.getValue().stream().anyMatch(v -> "COLOR_TASTE_CODE".equals(v.getColCode())
                && Long.valueOf(100L).equals(v.getResultId())));

        ArgumentCaptor<Iterable<QualityMonthlyResultValue>> toDelete = ArgumentCaptor.forClass(Iterable.class);
        verify(valueRepository).deleteAll(toDelete.capture());
        List<QualityMonthlyResultValue> deleted = new ArrayList<>();
        toDelete.getValue().forEach(deleted::add);
        assertEquals(List.of(ast), deleted, "cột đã bỏ trống thì xóa");
    }

    @Test
    void update_khongChonViTri_hoacChonCapCaoHonLo() {
        storedRow();
        QualityMonthlyResultDto none = editDto();
        none.setWarehouseId(null);
        assertEquals("Vui lòng chọn Đơn vị/vị trí lưu kho tới Lô (hoặc Ngăn không chia lô).",
                failure(() -> service.update(none)).getMessage());

        // Nhà kho (cấp cao hơn Ngăn/Lô).
        when(warehouseRepository.findById(3L)).thenReturn(Optional.of(node(3L, "K1", 2L, WarehouseTreeHelper.BUILDING)));
        QualityMonthlyResultDto building = editDto();
        building.setWarehouseId(3L);
        assertEquals("Vui lòng chọn Đơn vị/vị trí lưu kho tới Lô (hoặc Ngăn không chia lô).",
                failure(() -> service.update(building)).getMessage());

        // Ngăn đã chia lô.
        when(warehouseRepository.findByParentIdIn(List.of(N1)))
                .thenReturn(List.of(node(6L, "L1", N1, WarehouseTreeHelper.LOT)));
        assertEquals("Vui lòng chọn Đơn vị/vị trí lưu kho tới Lô (hoặc Ngăn không chia lô).",
                failure(() -> service.update(editDto())).getMessage());

        // Vị trí không tồn tại.
        QualityMonthlyResultDto ghost = editDto();
        ghost.setWarehouseId(999L);
        assertEquals("Vui lòng chọn Đơn vị/vị trí lưu kho tới Lô (hoặc Ngăn không chia lô).",
                failure(() -> service.update(ghost)).getMessage());
        verify(resultRepository, never()).save(any());
    }

    @Test
    void update_trungNganLoCungKyODongKhac() {
        storedRow();
        when(resultRepository.existsByWarehouseIdAndPeriodYearAndPeriodMonthAndIdNot(N1, 2026, 10, 100L)).thenReturn(true);
        // md dòng 55 (Sửa) có dấu chấm cuối; câu của nhập file (md dòng 101) thì không — hai key riêng.
        assertEquals("Ngăn/lô \"N1\" kỳ 10/2026 đã có trên màn.", failure(() -> service.update(editDto())).getMessage());
        verify(resultRepository, never()).save(any());
    }

    @Test
    void update_doiViTriSangNganLoKhongChuaHang_biChan_giuNguyenViTriThiKhong() {
        QualityMonthlyResult row = storedRow();
        when(valueRepository.findByResultId(100L)).thenReturn(List.of());
        when(warehouseRepository.findById(8L)).thenReturn(Optional.of(node(8L, "N9", 7L, WarehouseTreeHelper.COMPARTMENT)));
        when(warehouseRepository.findByParentIdIn(List.of(8L))).thenReturn(List.of());

        QualityMonthlyResultDto move = editDto();
        move.setWarehouseId(8L);
        assertEquals("Ngăn/lô \"N9\" không chứa hàng Gạo tẻ (theo tồn kho).", failure(() -> service.update(move)).getMessage());

        // Giữ nguyên vị trí cũ: hết tồn cũng vẫn sửa được (md: vị trí cũ luôn hiện).
        when(stockRepository.warehouseIdsWithGoods(any())).thenReturn(List.of());
        service.update(editDto());
        assertEquals(N1, row.getWarehouseId());
    }

    @Test
    void update_giaTriSai_baoTatCaLoiNganBangDauChamPhay() {
        storedRow();
        QualityMonthlyResultDto dto = editDto();
        dto.setValues(new HashMap<>());
        assertEquals("Thiếu Mã Màu sắc, mùi vị; Thiếu Mã Tình trạng nấm mốc",
                failure(() -> service.update(dto)).getMessage());

        QualityMonthlyResultDto bad = editDto();
        bad.getValues().put("QTY_N2", "abc");
        bad.getValues().put("MOLD_CODE", "7");
        assertEquals("BQ N2 không phải số; Mã Tình trạng nấm mốc \"7\" không có trong DM kết luận (CONC_OF_IND: 0, 1)",
                failure(() -> service.update(bad)).getMessage());
        verify(resultRepository, never()).save(any());
    }

    @Test
    void update_khongCoIdHoacKhongTimThay() {
        QualityMonthlyResultDto noId = editDto();
        noId.setId(null);
        assertEquals("Thiếu mã bản ghi.", failure(() -> service.update(noId)).getMessage());
        assertEquals("Thiếu mã bản ghi.", failure(() -> service.update(null)).getMessage());
        QualityMonthlyResultDto ghost = editDto();
        ghost.setId(999L);
        assertEquals("Không tìm thấy bản ghi báo cáo chất lượng.", failure(() -> service.update(ghost)).getMessage());
    }

    @Test
    void delete_xoaCungGiaTriRoiToiDong() {
        QualityMonthlyResult row = storedRow();
        service.delete(100L);
        InOrder order = inOrder(valueRepository, resultRepository);
        order.verify(valueRepository).deleteByResultId(100L);
        order.verify(resultRepository).delete(row);
        assertEquals("Không tìm thấy bản ghi báo cáo chất lượng.", failure(() -> service.delete(999L)).getMessage());
    }

    // =================================================================================================================
    // Cây, kỳ, tìm kiếm, xuất
    // =================================================================================================================

    @Test
    void getTree_chiLoaiBtcCoTenHangDaCoMau() {
        List<Long> categoryIds = List.of(10L, 12L, 13L);
        when(categoryMinistryRepository.findDistinctGoodsCategoryIdsByMinistryCode("BTC")).thenReturn(categoryIds);
        when(goodsCategoryRepository.findByIdInAndStatusOrderByCategoryNameAsc(categoryIds, 1)).thenReturn(List.of(
                category(13L, "VT", "Vật tư"), category(12L, "MUOI", "Muối trắng"), category(10L, "LT", "Lương thực")));
        when(goodsRepository.findByGoodsCategoryIdInAndStatusOrderByGoodsNameAsc(categoryIds, 1)).thenReturn(List.of(
                goods(5L, "Muối ăn", 12L, null), goods(3L, "Thóc tẻ", 10L, null), goods(1L, "Gạo tẻ", 10L, null),
                goods(2L, "Gạo tẻ hạt dài 10% tấm", 10L, 1L), goods(8L, "Bình gas", 13L, null)));

        QualityMonthlyTreeDto tree = service.getTree();

        assertEquals(List.of("Lương thực", "Muối trắng"),
                tree.getCategories().stream().map(QualityMonthlyTreeDto.CategoryNode::getName).toList(),
                "loại không có tên hàng nào có mẫu bị bỏ, còn lại xếp theo tên");
        QualityMonthlyTreeDto.CategoryNode food = tree.getCategories().get(0);
        assertEquals(List.of("Gạo tẻ", "Thóc tẻ"), food.getGoods().stream().map(QualityMonthlyTreeDto.GoodsNode::getName).toList(),
                "cấp quy cách không lên cây");
        assertEquals(List.of("GAO", "THOC"), food.getGoods().stream().map(QualityMonthlyTreeDto.GoodsNode::getTemplateCode).toList());
        assertEquals("MUOI", tree.getCategories().get(1).getGoods().get(0).getTemplateCode());
    }

    @Test
    void getTree_haiBanGhiCungTen_xepOnDinhTheoMaHang() {
        // DEV thật có 2 bản ghi "Gạo tẻ" cùng loại hàng (mã 6968 và TESTPROTO-LT-002).
        List<Long> categoryIds = List.of(10L);
        when(categoryMinistryRepository.findDistinctGoodsCategoryIdsByMinistryCode("BTC")).thenReturn(categoryIds);
        when(goodsCategoryRepository.findByIdInAndStatusOrderByCategoryNameAsc(categoryIds, 1))
                .thenReturn(List.of(category(10L, "LT", "Lương thực")));
        Goods test = Goods.builder().goodsId(22L).goodsCode("TESTPROTO-LT-002").goodsName("Gạo tẻ").goodsCategoryId(10L)
                .status(1).build();
        Goods real = Goods.builder().goodsId(8L).goodsCode("6968").goodsName("Gạo tẻ").goodsCategoryId(10L).status(1).build();

        // Oracle trả các dòng hòa nhau theo thứ tự tùy ý: thứ tự cây không được phụ thuộc vào đó.
        for (List<Goods> returned : List.of(List.of(test, real), List.of(real, test))) {
            when(goodsRepository.findByGoodsCategoryIdInAndStatusOrderByGoodsNameAsc(categoryIds, 1)).thenReturn(returned);

            List<Long> ids = service.getTree().getCategories().get(0).getGoods().stream()
                    .map(QualityMonthlyTreeDto.GoodsNode::getId).toList();

            assertEquals(List.of(8L, 22L), ids, "mã số đứng trước chữ, nên nút chọn sẵn luôn là bản 6968");
        }
    }

    @Test
    void getTree_khongCoLoaiBtc_rong() {
        when(categoryMinistryRepository.findDistinctGoodsCategoryIdsByMinistryCode("BTC")).thenReturn(List.of());
        assertTrue(service.getTree().getCategories().isEmpty());
    }

    @Test
    void getPeriods_gopNamHienTaiVaKyMoiNhat() {
        int thisYear = LocalDate.now().getYear();
        QualityMonthlyResult latest = new QualityMonthlyResult();
        latest.setPeriodYear(2025);
        latest.setPeriodMonth(9);
        when(resultRepository.findDistinctYears(1L)).thenReturn(List.of(2024, 2025));
        when(resultRepository.findFirstByGoodsIdOrderByPeriodYearDescPeriodMonthDesc(1L)).thenReturn(Optional.of(latest));

        QualityMonthlyPeriodsDto periods = service.getPeriods(1L);

        List<Integer> expected = new ArrayList<>(List.of(thisYear, 2025, 2024));
        expected = expected.stream().distinct().sorted(java.util.Comparator.reverseOrder()).toList();
        assertEquals(expected, periods.getYears(), "năm giảm dần, có năm hiện tại");
        assertEquals(2025, periods.getLatestYear());
        assertEquals(9, periods.getLatestMonth());
    }

    @Test
    void getPeriods_chuaCoDuLieu_chiCoNamHienTai() {
        when(resultRepository.findDistinctYears(1L)).thenReturn(List.of());
        when(resultRepository.findFirstByGoodsIdOrderByPeriodYearDescPeriodMonthDesc(1L)).thenReturn(Optional.empty());
        QualityMonthlyPeriodsDto periods = service.getPeriods(1L);
        assertEquals(List.of(LocalDate.now().getYear()), periods.getYears());
        assertNull(periods.getLatestYear());
        assertNull(periods.getLatestMonth());
    }

    private List<QualityMonthlyResult> twoRows() {
        QualityMonthlyResult first = new QualityMonthlyResult();
        first.setId(100L);
        first.setTemplateCode("GAO");
        first.setGoodsId(1L);
        first.setPeriodYear(2026);
        first.setPeriodMonth(10);
        first.setWarehouseId(4L);
        first.setSeqNo(1);
        QualityMonthlyResult second = new QualityMonthlyResult();
        second.setId(101L);
        second.setTemplateCode("GAO");
        second.setGoodsId(1L);
        second.setPeriodYear(2026);
        second.setPeriodMonth(10);
        second.setWarehouseId(5L);
        second.setSeqNo(2);
        second.setCreatedAt(LocalDateTime.of(2026, 10, 30, 9, 0, 0));
        List<QualityMonthlyResult> rows = List.of(first, second);
        when(resultRepository.findByGoodsIdAndPeriodYearAndPeriodMonthOrderBySeqNoAscIdAsc(1L, 2026, 10)).thenReturn(rows);
        when(locations.describe(anyCollection())).thenReturn(Map.of(
                4L, new QualityMonthlyLocations.Info(4L, "N1", "Ngăn 1", "K1", "Kho 1", "DK1 - Điểm kho Thanh Xuân", "Chi cục Hà Nội"),
                5L, new QualityMonthlyLocations.Info(5L, "N2", "Ngăn 2", "K2", "Kho 2", "DK2 - Điểm kho Cầu Giấy", "Chi cục Hải Phòng")));
        return rows;
    }

    private static QualityMonthlyResultFilterRequest filter() {
        QualityMonthlyResultFilterRequest filter = new QualityMonthlyResultFilterRequest();
        filter.setGoodsId(1L);
        filter.setPeriodYear(2026);
        filter.setPeriodMonth(10);
        return filter;
    }

    @Test
    void search_khongLoc_traCaKyTheoThuTuNhap() {
        twoRows();
        QualityMonthlyListDto list = service.search(filter());
        assertEquals(2, list.getTotal());
        assertEquals(List.of(100L, 101L), list.getRows().stream().map(QualityMonthlyResultDto::getId).toList());
        assertEquals("Gạo", list.getRows().get(0).getTemplateName());
        assertEquals("Lương thực", list.getRows().get(0).getGoodsCategoryName());
    }

    @Test
    void search_oTimNhanhBoDau_vaLocNangCaoGhepAnd() {
        twoRows();
        QualityMonthlyResultFilterRequest byKeyword = filter();
        byKeyword.setKeyword("cau giay");
        assertEquals(List.of(101L), service.search(byKeyword).getRows().stream().map(QualityMonthlyResultDto::getId).toList());

        QualityMonthlyResultFilterRequest byBin = filter();
        byBin.setKeyword("NGAN 1");
        assertEquals(List.of(100L), service.search(byBin).getRows().stream().map(QualityMonthlyResultDto::getId).toList());

        QualityMonthlyResultFilterRequest byBranch = filter();
        byBranch.setBranchName("Chi cục Hà Nội");
        assertEquals(1, service.search(byBranch).getTotal());

        QualityMonthlyResultFilterRequest and = filter();
        and.setBranchName("Chi cục Hà Nội");
        and.setSiteLabel("DK2 - Điểm kho Cầu Giấy");
        assertEquals(0, service.search(and).getTotal(), "Chi cục và Điểm kho ghép AND");

        QualityMonthlyResultFilterRequest byGoods = filter();
        byGoods.setGoodsName("gao te");
        assertEquals(2, service.search(byGoods).getTotal());
        byGoods.setGoodsName("thoc te");
        assertEquals(0, service.search(byGoods).getTotal());
    }

    @Test
    void search_thieuTenHangHoacKy_nem() {
        QualityMonthlyResultFilterRequest noGoods = filter();
        noGoods.setGoodsId(null);
        assertEquals("Vui lòng chọn tên hàng.", failure(() -> service.search(noGoods)).getMessage());
        QualityMonthlyResultFilterRequest noMonth = filter();
        noMonth.setPeriodMonth(null);
        assertTrue(failure(() -> service.search(noMonth)).getMessage().startsWith("Kỳ báo cáo không hợp lệ"));
        assertTrue(failure(() -> service.search(null)).getMessage().startsWith("Vui lòng chọn tên hàng"));
    }

    @Test
    void matches_khongCoViTri_vanKhopTheoTenHang() {
        QualityMonthlyResultFilterRequest request = new QualityMonthlyResultFilterRequest();
        request.setKeyword("gao");
        assertTrue(QualityMonthlyResultServiceImpl.matches(request, null, "Gạo tẻ"));
        request.setKeyword("thoc");
        assertFalse(QualityMonthlyResultServiceImpl.matches(request, null, "Gạo tẻ"));
        request.setKeyword(null);
        request.setBranchName("Chi cục Hà Nội");
        assertFalse(QualityMonthlyResultServiceImpl.matches(request, null, "Gạo tẻ"), "lọc Chi cục cần có vị trí");
    }

    @Test
    void getFilterOptions_giaTriCoTrongDuLieu() {
        List<QualityMonthlyResult> rows = twoRows();
        when(resultRepository.findByGoodsId(1L)).thenReturn(rows);
        var options = service.getFilterOptions(1L);
        // Thứ tự do Collator tiếng Việt quyết định (cùng cách xếp với các màn khác) — ở đây chỉ kiểm tập giá trị.
        assertEquals(Set.of("Chi cục Hà Nội", "Chi cục Hải Phòng"), Set.copyOf(options.getBranches()));
        assertEquals(2, options.getBranches().size());
        assertEquals(Set.of("DK1 - Điểm kho Thanh Xuân", "DK2 - Điểm kho Cầu Giấy"), Set.copyOf(options.getSites()));
        assertEquals(2, options.getSites().size());
        assertEquals(List.of("Gạo tẻ"), options.getGoodsNames());
    }

    @Test
    void exportList_kyKhongCoDuLieu_nemKhongCoDuLieuDeXuat() {
        when(resultRepository.findByGoodsIdAndPeriodYearAndPeriodMonthOrderBySeqNoAscIdAsc(1L, 2026, 10)).thenReturn(List.of());
        assertEquals("Không có dữ liệu để xuất.", failure(() -> service.exportList(filter())).getMessage());
    }

    @Test
    void exportList_theoDungBoLoc_vaTenFile() throws IOException {
        twoRows();
        QualityMonthlyResultFilterRequest request = filter();
        request.setKeyword("cau giay");
        try (Workbook workbook = open(service.exportList(request))) {
            Sheet sheet = workbook.getSheet("Gạo T10-2026");
            assertNotNull(sheet);
            assertEquals(1d, sheet.getRow(3).getCell(0).getNumericCellValue());
            assertEquals("Ngăn 2 (N2)", sheet.getRow(3).getCell(4).getStringCellValue());
            assertNull(sheet.getRow(4), "chỉ 1 dòng khớp bộ lọc");
        }
        assertEquals("Import-bao-cao-chat-luong-Gao-te-T10-2026.xlsx", service.exportFileName(filter()));
    }

    // =================================================================================================================
    // Cây vị trí + file mẫu
    // =================================================================================================================

    @Test
    void getLocations_ganNganLoDangChuaHangVaViTriDangLuu() {
        service.getLocations(1L, 77L);
        verify(locations).tree(List.of(N1), 77L);
    }

    @Test
    void importTemplate_sheetChiTieuLayBoChiTieuHangConHieuLuc() throws IOException {
        QualityCriteriaSet valid = QualityCriteriaSet.builder().criteriaSetId(7L).criteriaCode("CTH-0001")
                .criteriaSetName("Bộ chỉ tiêu Gạo").goodsId(2L).criteriaGroup("HANG").status(1).build();
        QualityCriteriaSet expired = QualityCriteriaSet.builder().criteriaSetId(8L).criteriaCode("CTH-0002")
                .criteriaSetName("Bộ cũ").goodsId(2L).criteriaGroup("HANG").status(1)
                .expiryDate(LocalDate.now().minusDays(1)).build();
        when(criteriaSetRepository.findByCriteriaGroupAndStatusAndGoodsIdIn(eq("HANG"), eq(1), any()))
                .thenReturn(List.of(valid, expired));
        when(goodsRepository.findByGoodsIdIn(List.of(2L))).thenReturn(List.of(goods(2L, "Gạo tẻ hạt dài", 10L, 1L)));
        when(criteriaItemRepository.findByCriteriaSetIdInOrderByCriteriaSetIdAscItemIdAsc(anyCollection())).thenReturn(List.of(
                QualityCriteriaItem.builder().criteriaSetId(7L).itemCode("G2-01").name("Độ ẩm").sectionType("KY_THUAT")
                        .requirement("≤ 14").uom("%").build()));
        when(locations.allLeaves()).thenReturn(List.of(new QualityMonthlyLocations.LeafRow(N1, "CC1", "Chi cục Hà Nội", "DK1",
                "Điểm kho 1", "K1", "Kho 1", "N1", "Ngăn 1", false)));
        when(stockRepository.storedGoods()).thenReturn(List.<Object[]>of(new Object[]{N1, "Gạo tẻ hạt dài"},
                new Object[]{N1, "Thóc tẻ"}));

        byte[] file = service.importTemplate(1L);

        try (Workbook workbook = open(file)) {
            Sheet criteria = workbook.getSheet("DM chỉ tiêu chất lượng");
            assertEquals("G2", criteria.getRow(1).getCell(1).getStringCellValue(), "Mã bộ = Mã hàng DTQG");
            assertEquals("Bộ chỉ tiêu Gạo", criteria.getRow(1).getCell(2).getStringCellValue());
            assertEquals("KY_THUAT", criteria.getRow(1).getCell(3).getStringCellValue());
            assertEquals("G2-01", criteria.getRow(1).getCell(4).getStringCellValue());
            assertEquals("Độ ẩm", criteria.getRow(1).getCell(5).getStringCellValue());
            assertEquals("≤ 14", criteria.getRow(1).getCell(6).getStringCellValue());
            assertEquals("%", criteria.getRow(1).getCell(7).getStringCellValue());
            assertNull(criteria.getRow(2), "bộ hết hiệu lực không in");
            assertEquals("Gạo tẻ hạt dài, Thóc tẻ", workbook.getSheet("DM kho").getRow(1).getCell(10).getStringCellValue());
        }
        // File mẫu tải về nhập lại được: cùng một khai báo cột cho cả ghi lẫn đọc.
        QualityMonthlyImportResultDto result = service.importFile(xlsx("mau.xlsx", file), 1L, 10, 2026);
        assertTrue(result.isSuccess(), result.getMessage() + " " + result.getErrors());
        assertEquals("Mau-import-ket-qua-kiem-tra-gao.xlsx", service.importTemplateFileName(1L));
    }

    @Test
    void getById_traDongKemOTinhSan() {
        QualityMonthlyResult row = storedRow();
        when(valueRepository.findByResultIdIn(anyCollection())).thenReturn(List.of(stored("QTY_N2", "140")));
        when(locations.describe(anyCollection())).thenReturn(Map.of(
                N1, new QualityMonthlyLocations.Info(N1, "N1", "Ngăn 1", "K1", "Kho 1", "DK1 - Điểm kho 1", "Chi cục Hà Nội")));
        QualityMonthlyResultDto dto = service.getById(100L);
        assertEquals(row.getId(), dto.getId());
        assertEquals(Map.of("QTY_N2", "140"), dto.getValues());
        assertEquals("Ngăn 1", dto.getCells().get("tenNganLo"));
    }

    @Test
    void getMeta_baMauVaHaiMaKetLuan() {
        var meta = service.getMeta();
        assertEquals(List.of("GAO", "THOC", "MUOI"), meta.getTemplates().stream().map(t -> t.getCode()).toList());
        assertEquals(List.of("0", "1"), meta.getConclusions().stream().map(c -> c.getCode()).toList());
        assertEquals("ĐVT: tấn", meta.getTemplates().get(0).getUnitLabel());
        assertEquals("BQ AST - Đổ rời", meta.getTemplates().get(1).getInputs().get(2).getLabel());
        assertEquals(24, meta.getTemplates().get(0).getTableColumns().size());
        assertEquals(3, meta.getTemplates().get(0).getTableHeader().size());
        Collection<String> kinds = meta.getTemplates().get(0).getTableColumns().stream().map(c -> c.getKind()).toList();
        assertTrue(kinds.contains("NUMBER") && kinds.contains("TEXT") && kinds.contains("DATE") && kinds.contains("CENTER"));
    }
}
