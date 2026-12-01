package com.fis.inventory.service.impl;

import com.fis.core.helper.MessageHelper;
import com.fis.inventory.entity.Goods;
import com.fis.inventory.entity.GoodsCategory;
import com.fis.inventory.entity.GoodsCategoryMinistry;
import com.fis.inventory.entity.MinistryQualityCheck;
import com.fis.inventory.entity.Warehouse;
import com.fis.inventory.model.mapper.MinistryQualityCheckMapper;
import com.fis.inventory.model.repo.MinistryNameProjection;
import com.fis.inventory.repository.GoodsCategoryMinistryRepository;
import com.fis.inventory.repository.GoodsCategoryRepository;
import com.fis.inventory.repository.GoodsRepository;
import com.fis.inventory.repository.MinistryQualityCheckRepository;
import com.fis.inventory.repository.WarehouseRepository;
import com.fis.inventory.service.DocumentService;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MinistryQualityCheckImportTest {

    private MinistryQualityCheckRepository repository;
    private GoodsRepository goodsRepository;
    private GoodsCategoryRepository goodsCategoryRepository;
    private GoodsCategoryMinistryRepository categoryMinistryRepository;
    private WarehouseRepository warehouseRepository;
    private PlatformTransactionManager transactionManager;
    private MinistryQualityCheckServiceImpl service;

    @BeforeEach
    void setUp() {
        repository = mock(MinistryQualityCheckRepository.class);
        goodsRepository = mock(GoodsRepository.class);
        goodsCategoryRepository = mock(GoodsCategoryRepository.class);
        categoryMinistryRepository = mock(GoodsCategoryMinistryRepository.class);
        warehouseRepository = mock(WarehouseRepository.class);
        transactionManager = mock(PlatformTransactionManager.class);

        MinistryNameProjection ministry = projection("BCA", "Bộ Công an");
        MinistryNameProjection inspectionKind = projection("0", "Kiểm tra định kỳ");
        when(categoryMinistryRepository.findActiveDtqgMinistries()).thenReturn(List.of(ministry));
        when(categoryMinistryRepository.findByMinistryCodeIn(List.of("BCA")))
                .thenReturn(List.of(GoodsCategoryMinistry.builder()
                        .ministryCode("BCA")
                        .goodsCategoryId(10L)
                        .build()));
        when(categoryMinistryRepository.findActiveInspectionKinds()).thenReturn(List.of(inspectionKind));
        when(goodsCategoryRepository.findByIdInAndStatusOrderByCategoryNameAsc(List.of(10L), 1))
                .thenReturn(List.of(GoodsCategory.builder()
                        .id(10L)
                        .categoryCode("CAT-01")
                        .categoryName("Lương thực")
                        .status(1)
                        .build()));
        when(goodsRepository.findByGoodsCategoryIdInAndScopeAndStatusOrderByGoodsNameAsc(
                List.of(10L), "BO_NGANH", 1))
                .thenReturn(List.of(Goods.builder()
                        .goodsId(20L)
                        .goodsCode("G-01")
                        .goodsName("Gạo")
                        .goodsCategoryId(10L)
                        .scope("BO_NGANH")
                        .status(1)
                        .build()));
        when(warehouseRepository.findAll()).thenReturn(List.of(
                Warehouse.builder().id(1L).code("BCA").parentId(null).whLevel(null).status(1).build(),
                Warehouse.builder().id(2L).code("WH-01").parentId(1L).whLevel("BUILDING").status(1).build()));
        when(repository.countByMinutesNoAndMinistryCode(any(), any(), any())).thenReturn(0L);
        when(transactionManager.getTransaction(any(TransactionDefinition.class)))
                .thenReturn(new SimpleTransactionStatus());
        when(repository.save(any(MinistryQualityCheck.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        service = new MinistryQualityCheckServiceImpl(
                repository,
                mock(MinistryQualityCheckMapper.class),
                goodsRepository,
                goodsCategoryRepository,
                categoryMinistryRepository,
                warehouseRepository,
                mock(MessageHelper.class),
                mock(DocumentService.class),
                new MinistryQualityCheckExcelHelper(),
                transactionManager);
    }

    @Test
    void importsValidRowsAndReturnsOriginalWorkbookWithErrorsForInvalidRows() throws Exception {
        MockMultipartFile file = inputFile();

        var outcome = service.importFile(file);

        assertThat(outcome.result().getImported()).isEqualTo(1);
        assertThat(outcome.result().getTotal()).isEqualTo(3);
        assertThat(outcome.result().getErrorCount()).isEqualTo(2);
        assertThat(outcome.result().getMessage()).contains("Đã nhập 1/3 bản ghi");
        verify(repository).save(any(MinistryQualityCheck.class));
        try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(outcome.errorWorkbook()))) {
            Sheet sheet = workbook.getSheet("Mau");
            assertThat(sheet.getRow(1).getCell(11).getStringCellValue())
                    .contains("Dòng 2: Thiếu Người kiểm tra");
            assertThat(sheet.getRow(2).getCell(11).getStringCellValue())
                    .contains("Dòng 3: Số biên bản kiểm tra \"BB-01\" đã tồn tại");
            assertThat(sheet.getRow(3).getCell(11).getStringCellValue()).isEmpty();
        }
    }

    private MockMultipartFile inputFile() throws Exception {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Mau");
            String[] headers = {
                    "Bộ/Ngành (*)", "Mã Danh mục hàng (*)", "Mã hàng (*)", "Mã Kho dự trữ (*)",
                    "Loại kiểm tra chất lượng (*)", "Ngày kiểm tra (*)", "Người kiểm tra (*)",
                    "Số biên bản kiểm tra (*)", "Kết quả kiểm tra (*)", "Mô tả trạng thái", "Ghi chú"
            };
            Row header = sheet.createRow(0);
            for (int index = 0; index < headers.length; index++) {
                header.createCell(index).setCellValue(headers[index]);
            }
            addRow(sheet.createRow(1), "BB-01", "");
            addRow(sheet.createRow(2), "BB-01", "Nguyễn Văn A");
            addRow(sheet.createRow(3), "BB-03", "Nguyễn Văn B");
            workbook.write(output);
            return new MockMultipartFile(
                    "file",
                    "input.xlsx",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    output.toByteArray());
        }
    }

    private void addRow(Row row, String minutesNo, String inspector) {
        String[] values = {
                "BCA", "CAT-01", "G-01", "WH-01", "0", LocalDate.now().toString(),
                inspector, minutesNo, "Đạt", "", ""
        };
        for (int index = 0; index < values.length; index++) {
            row.createCell(index).setCellValue(values[index]);
        }
    }

    private MinistryNameProjection projection(String code, String name) {
        MinistryNameProjection projection = mock(MinistryNameProjection.class);
        when(projection.getCode()).thenReturn(code);
        when(projection.getName()).thenReturn(name);
        return projection;
    }
}
