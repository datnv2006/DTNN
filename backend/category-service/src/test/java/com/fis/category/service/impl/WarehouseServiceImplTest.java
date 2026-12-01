package com.fis.category.service.impl;

import com.business.common.entity.SyncArea;
import com.business.common.repository.ApDomainRepository;
import com.business.common.repository.SyncAreaRepository;
import com.fis.category.dto.WarehouseDto;
import com.fis.category.dto.WarehouseImportResult;
import com.fis.category.entity.Warehouse;
import com.fis.category.model.mapper.WarehouseMapper;
import com.fis.category.repository.WarehouseRepository;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WarehouseServiceImplTest {
    @Mock WarehouseRepository repository;
    @Mock ApDomainRepository apDomainRepository;
    @Mock WarehouseMapper mapper;
    @Mock MessageHelper messageHelper;
    @Mock PlatformTransactionManager transactionManager;
    @Mock SyncAreaRepository syncAreaRepository;
    WarehouseValidator validator;
    WarehouseMinistryResolver ministryResolver;
    WarehouseServiceImpl service;

    @BeforeEach
    void setUp() {
        validator = new WarehouseValidator(repository, messageHelper);
        ministryResolver = new WarehouseMinistryResolver(repository, apDomainRepository, messageHelper);
        WarehouseExcelService excelService = new WarehouseExcelService(
                repository, apDomainRepository, mapper, validator, transactionManager, messageHelper, ministryResolver,
                new SyncAreaLookup(syncAreaRepository, messageHelper));
        service = new WarehouseServiceImpl(messageHelper, mapper, validator, excelService, ministryResolver);
        ReflectionTestUtils.setField(service, "repo", repository);
        lenient().when(messageHelper.getMessage(anyString())).thenAnswer(i -> i.getArgument(0));
        lenient().when(syncAreaRepository.findByAreaLevelAndStatusOrderBySortOrderAscCodeAsc("TINH", 1)).thenReturn(List.of(
                SyncArea.builder().areaId(1L).code("01").name("Hà Nội").areaLevel("TINH").status(1).build(),
                SyncArea.builder().areaId(5L).code("79").name("TP. Hồ Chí Minh").areaLevel("TINH").status(1).build()));
    }

    @Test
    void addNewWarehouseTest_acceptsCompartmentWithBuildingParent() {
        Warehouse parent = Warehouse.builder().id(10L).code("B01").whLevel("BUILDING").status(1).build();
        WarehouseDto dto = WarehouseDto.builder().code("C01").name("Ngăn 01")
                .whLevel("COMPARTMENT").parentId(10L).area(BigDecimal.TEN)
                .designCapacity(BigDecimal.TEN)
                .usableCapacity(BigDecimal.ONE).designCapacityArea(BigDecimal.TEN).usableCapacityArea(BigDecimal.ONE)
                .capacity("20 tấn").lotOccupancy("Trống").build();
        Warehouse entity = Warehouse.builder().code("C01").name("Ngăn 01").build();
        Warehouse saved = Warehouse.builder().id(11L).code("C01").name("Ngăn 01").build();
        when(repository.findById(10L)).thenReturn(Optional.of(parent));
        when(repository.existsByCode("C01")).thenReturn(false);
        when(mapper.toWarehouseEntity(dto)).thenReturn(entity);
        when(repository.save(entity)).thenReturn(saved);
        when(mapper.toWarehouseDto(saved)).thenReturn(WarehouseDto.builder().id(11L).code("C01").build());

        WarehouseDto result = service.addNewWarehouse(dto);

        assertThat(result.getId()).isEqualTo(11L);
        assertThat(dto.getLotOccupancy()).isEqualTo("Trống");
        verify(repository).save(entity);
    }

    @Test
    void addNewWarehouse_normalizesCodeToUppercaseAndTrimmed() {
        Warehouse parent = Warehouse.builder().id(10L).code("B01").whLevel("BUILDING").status(1).build();
        WarehouseDto dto = WarehouseDto.builder().code("  c_01-a  ").name("Ngăn 01")
                .whLevel("COMPARTMENT").parentId(10L).area(BigDecimal.TEN)
                .designCapacity(BigDecimal.TEN)
                .usableCapacity(BigDecimal.ONE).designCapacityArea(BigDecimal.TEN).usableCapacityArea(BigDecimal.ONE)
                .capacity("20 tấn").lotOccupancy("Trống").build();
        Warehouse entity = Warehouse.builder().code("C_01-A").name("Ngăn 01").build();
        Warehouse saved = Warehouse.builder().id(12L).code("C_01-A").name("Ngăn 01").build();
        when(repository.findById(10L)).thenReturn(Optional.of(parent));
        when(repository.existsByCode("C_01-A")).thenReturn(false);
        when(mapper.toWarehouseEntity(dto)).thenReturn(entity);
        when(repository.save(entity)).thenReturn(saved);
        when(mapper.toWarehouseDto(saved)).thenReturn(WarehouseDto.builder().id(12L).code("C_01-A").build());

        WarehouseDto result = service.addNewWarehouse(dto);

        assertThat(dto.getCode()).isEqualTo("C_01-A");
        assertThat(result.getId()).isEqualTo(12L);
        verify(repository).save(entity);
    }

    @Test
    void addNewWarehouse_rejectsInvalidCodeCharacters() {
        WarehouseDto dto = WarehouseDto.builder().code("C01@#").name("Ngăn 01")
                .whLevel("COMPARTMENT").parentId(10L).area(BigDecimal.TEN)
                .capacity("20 tấn").lotOccupancy("Trống").build();

        assertThatThrownBy(() -> service.addNewWarehouse(dto))
                .isInstanceOf(ValidationException.class)
                .hasMessage("warehouse.validation.code.pattern");
    }

    @Test
    void addNewWarehouse_rejectsCodeWithSpacesInside() {
        WarehouseDto dto = WarehouseDto.builder().code("C 01").name("Ngăn 01")
                .whLevel("COMPARTMENT").parentId(10L).area(BigDecimal.TEN)
                .capacity("20 tấn").lotOccupancy("Trống").build();

        assertThatThrownBy(() -> service.addNewWarehouse(dto))
                .isInstanceOf(ValidationException.class)
                .hasMessage("warehouse.validation.code.pattern");
    }

    @Test
    void addNewWarehouse_rejectsNameOverDatabaseLength() {
        String message = "warehouse.validation.name.maxLength";
        when(messageHelper.getMessage(message, 255)).thenReturn(message);
        WarehouseDto dto = WarehouseDto.builder()
                .code("CUC-01")
                .name("A".repeat(256))
                .whLevel("DEPT")
                .status(1)
                .build();

        assertThatThrownBy(() -> service.addNewWarehouse(dto))
                .isInstanceOf(ValidationException.class)
                .hasMessage(message);
        verify(repository, never()).save(any());
    }

    @Test
    void updateWarehouse_rejectsNoteOverUiLimitWithoutTruncating() {
        String message = "warehouse.validation.note.maxLength";
        when(messageHelper.getMessage(message, 2000)).thenReturn(message);
        Warehouse existing = Warehouse.builder()
                .id(1L).code("CUC-01").name("Cục 01")
                .whLevel("DEPT").status(1).build();
        String overlongNote = "A".repeat(2001);
        WarehouseDto dto = WarehouseDto.builder()
                .id(1L).code("CUC-01").name("Cục 01")
                .whLevel("DEPT").status(1).note(overlongNote).build();
        when(repository.findById(1L)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.updateWarehouse(dto))
                .isInstanceOf(ValidationException.class)
                .hasMessage(message);
        assertThat(dto.getNote()).isEqualTo(overlongNote);
        verify(repository, never()).save(any());
    }

    @Test
    void validateCommon_rejectsAreaExceedingNumberPrecision() {
        String message = "warehouse.validation.area.precision";
        when(messageHelper.getMessage(message, 10, 2)).thenReturn(message);
        WarehouseDto dto = WarehouseDto.builder()
                .code("NGAN-01").name("Ngăn 01").whLevel("COMPARTMENT")
                .area(new BigDecimal("10000000000.00"))
                .build();

        assertThatThrownBy(() -> validator.validateCommon(dto))
                .isInstanceOf(ValidationException.class)
                .hasMessage(message);
    }

    @Test
    void updateWarehouseTest_savesVietnameseOccupancyLabel() {
        Warehouse existing = Warehouse.builder().id(1L).code("L01").name("Lô 01")
                .whLevel("LOT").parentId(10L).status(1).build();
        WarehouseDto dto = WarehouseDto.builder().id(1L).code("L01").name("Lô 01")
                .whLevel("LOT").parentId(10L).capacity("20 tấn")
                .designCapacity(BigDecimal.TEN)
                .usableCapacity(BigDecimal.ONE).designCapacityArea(BigDecimal.TEN).usableCapacityArea(BigDecimal.ONE)
                .lotOccupancy("Đang chứa hàng").status(1).build();
        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        when(repository.save(existing)).thenReturn(existing);
        when(mapper.toWarehouseDto(existing)).thenReturn(dto);

        service.updateWarehouse(dto);

        assertThat(existing.getLotOccupancy()).isEqualTo("Đang chứa hàng");
        verify(repository).save(existing);
    }

    @Test
    void normalize_convertsLegacyLotOccupancyCodeToVietnameseLabel() {
        WarehouseDto dto = WarehouseDto.builder().id(1L).code("L01").name("Lô 01")
                .whLevel("LOT").parentId(10L).capacity("20 tấn")
                .lotOccupancy("OCCUPIED").status(1).build();

        // Sửa 2026-09-17: mã cũ KHÔNG còn bị từ chối mà được ĐỔI NHÃN, đúng cách đã áp cho
        // usageState/structureType (xem normalize_convertsLegacyCodesToVietnameseLabels).
        // Trước đó `lotOccupancy` là trường duy nhất thiếu bộ đổi nhãn nên DB lẫn 3 hệ giá trị.
        validator.normalize(dto);

        assertThat(dto.getLotOccupancy()).isEqualTo("Đang chứa hàng");
    }

    @Test
    void normalize_convertsLegacyCodesToVietnameseLabels() {
        WarehouseDto dto = WarehouseDto.builder()
                .usageState("IN_USE")
                .structureType("KHO_KHUNG_THEP")
                .build();

        validator.normalize(dto);

        assertThat(dto.getUsageState()).isEqualTo("Đang sử dụng");
        assertThat(dto.getStructureType()).isEqualTo("Kho khung thép mái tôn");
    }

    @Test
    void validateFieldsByLevel_acceptsDynamicStructureType() {
        WarehouseDto dto = WarehouseDto.builder()
                .whLevel("BUILDING")
                .structureType("LÔ XI MĂNG")
                .buildArea(BigDecimal.TEN)
                .designCapacity(BigDecimal.TEN)
                .usableCapacity(BigDecimal.ONE).designCapacityArea(BigDecimal.TEN).usableCapacityArea(BigDecimal.ONE)
                .capacity("20 tấn")
                .techCondition("Tốt")
                .build();
        validator.normalize(dto);

        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> validator.validateFieldsByLevel(dto));
        assertThat(dto.getStructureType()).isEqualTo("LÔ XI MĂNG");
    }

    @Test
    void updateWarehouseTest_rejectsChangingCode() {
        Warehouse existing = Warehouse.builder().id(1L).code("OLD").name("Kho")
                .whLevel("DEPT").status(1).build();
        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        WarehouseDto dto = WarehouseDto.builder().id(1L).code("NEW").name("Kho")
                .whLevel("DEPT").status(1).build();

        assertThatThrownBy(() -> service.updateWarehouse(dto))
                .isInstanceOf(ValidationException.class)
                .hasMessage("warehouse.validation.code.immutable");
        verify(repository, never()).save(any());
    }

    @Test
    void deleteWarehouseTest_softDeletesWhenNoActiveChild() {
        Warehouse existing = Warehouse.builder().id(1L).code("D01").name("Cục")
                .whLevel("DEPT").status(1).build();
        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        when(repository.countByParentIdAndStatus(1L, 1)).thenReturn(0L);

        service.deleteWarehouse(1L);

        assertThat(existing.getStatus()).isZero();
        verify(repository).save(existing);
        verify(repository, never()).delete(any(Warehouse.class));
    }

    @Test
    void deleteWarehouseTest_rejectsWhenActiveChildExists() {
        // Có cấp DEPT: bản ghi không cấp, không cha nay là nút Bộ và bị chặn xóa sớm hơn (spec 004 E-05)
        Warehouse existing = Warehouse.builder().id(1L).whLevel("DEPT").status(1).build();
        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        when(repository.countByParentIdAndStatus(1L, 1)).thenReturn(1L);

        assertThatThrownBy(() -> service.deleteWarehouse(1L)).isInstanceOf(ValidationException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void importExcel_commitFailureOnOneRow_commitsOtherRowsAndReturnsRowError() throws Exception {
        String dataTooLongMessage = "Dữ liệu vượt quá độ dài cho phép của cột trong cơ sở dữ liệu";
        when(messageHelper.getMessage("warehouse.import.data.tooLong"))
                .thenReturn(dataTooLongMessage);
        when(messageHelper.getMessage("warehouse.import.row.error", 3, dataTooLongMessage))
                .thenReturn("Dòng 3: " + dataTooLongMessage);
        when(mapper.toWarehouseEntity(any(WarehouseDto.class))).thenAnswer(invocation -> {
            WarehouseDto dto = invocation.getArgument(0);
            return Warehouse.builder()
                    .code(dto.getCode())
                    .name(dto.getName())
                    .whLevel(dto.getWhLevel())
                    .status(dto.getStatus())
                    .build();
        });
        when(repository.save(any(Warehouse.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(transactionManager.getTransaction(any(TransactionDefinition.class)))
                .thenAnswer(invocation -> new SimpleTransactionStatus());

        AtomicInteger commitCount = new AtomicInteger();
        doAnswer(invocation -> {
            if (commitCount.incrementAndGet() == 2) {
                throw new DataIntegrityViolationException(
                        "could not execute statement",
                        new SQLException("ORA-12899: value too large for column WAREHOUSE.NAME"));
            }
            return null;
        }).when(transactionManager).commit(any(TransactionStatus.class));

        WarehouseImportResult result = service.importExcel(
                "DEPT", deptImportFile("CUC-01", "CUC-LOI", "CUC-03"), true);

        assertThat(result.getTotalRows()).isEqualTo(3);
        assertThat(result.getAdded()).isEqualTo(2);
        assertThat(result.getSkipped()).isEqualTo(1);
        assertThat(result.getErrors()).containsExactly(
                "Dòng 3: Dữ liệu vượt quá độ dài cho phép của cột trong cơ sở dữ liệu");
        assertThat(result.getFileContent()).isNotBlank();
        assertThat(result.getFileName()).startsWith("log_import_kho_DEPT_").endsWith(".xlsx");

        byte[] logBytes = Base64.getDecoder().decode(result.getFileContent());
        try (var workbook = WorkbookFactory.create(new ByteArrayInputStream(logBytes))) {
            var sheet = workbook.getSheetAt(0);
            var header = sheet.getRow(0);
            assertThat(header.getCell(3).getStringCellValue()).isEqualTo("warehouse.import.log.statusHeader");
            assertThat(header.getCell(4).getStringCellValue()).isEqualTo("warehouse.import.log.detailHeader");

            var row1 = sheet.getRow(1);
            assertThat(row1.getCell(3).getStringCellValue()).isEqualTo("warehouse.import.log.statusSuccess");
            assertThat(row1.getCell(4).getStringCellValue()).isEmpty();

            var row2 = sheet.getRow(2);
            assertThat(row2.getCell(3).getStringCellValue()).isEqualTo("warehouse.import.log.statusFailed");
            assertThat(row2.getCell(4).getStringCellValue()).isEqualTo(dataTooLongMessage);

            var row3 = sheet.getRow(3);
            assertThat(row3.getCell(3).getStringCellValue()).isEqualTo("warehouse.import.log.statusSuccess");
            assertThat(row3.getCell(4).getStringCellValue()).isEmpty();
        }

        verify(repository, times(3)).save(any(Warehouse.class));
        verify(transactionManager, times(3)).commit(any(TransactionStatus.class));
    }

    @Test
    void importExcel_withPreExistingLogColumns_ignoresLogDataAndAddsRow() throws Exception {
        // saveImported() dựng entity qua mapper; mock chưa stub thì trả null -> NPE và dòng bị
        // bỏ (added = 0). Stub trả về đúng entity của dòng trong file.
        when(mapper.toWarehouseEntity(any(WarehouseDto.class))).thenAnswer(i -> {
            WarehouseDto d = i.getArgument(0);
            return Warehouse.builder().code(d.getCode()).name(d.getName())
                    .whLevel(d.getWhLevel()).status(1).build();
        });
        when(repository.save(any(Warehouse.class))).thenAnswer(i -> {
            Warehouse w = i.getArgument(0);
            w.setId(99L);
            return w;
        });

        MockMultipartFile fileWithLog;
        try (var workbook = new XSSFWorkbook(); var output = new ByteArrayOutputStream()) {
            var sheet = workbook.createSheet("Cục");
            var header = sheet.createRow(0);
            header.createCell(0).setCellValue("WH_LEVEL");
            header.createCell(1).setCellValue("CODE");
            header.createCell(2).setCellValue("NAME");
            header.createCell(3).setCellValue("Trạng thái");
            header.createCell(4).setCellValue("Chi tiết lỗi");

            var row1 = sheet.createRow(1);
            row1.createCell(0).setCellValue("DEPT");
            row1.createCell(1).setCellValue("CUC-FIXED-01");
            row1.createCell(2).setCellValue("Cục đã sửa 1");
            row1.createCell(3).setCellValue("Thất bại");
            row1.createCell(4).setCellValue("Lỗi cũ");

            workbook.write(output);
            fileWithLog = new MockMultipartFile(
                    "file", "log_import_kho_DEPT_20260910.xlsx",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    output.toByteArray());
        }

        // Sửa 2026-09-17: readImportRow() nay CHẶN dòng có WH_LEVEL lệch với cấp đang import
        // (warehouse.import.level.mismatch). File mẫu ở trên ghi WH_LEVEL=DEPT nên phải import
        // đúng cấp DEPT; bản cũ truyền "SITE" nên dòng bị bỏ, added = 0.
        WarehouseImportResult result = service.importExcel("DEPT", fileWithLog, true);

        assertThat(result.getTotalRows()).isEqualTo(1);
        assertThat(result.getAdded()).isEqualTo(1);
        assertThat(result.getSkipped()).isZero();
        assertThat(result.getErrors()).isEmpty();

        byte[] logBytes = Base64.getDecoder().decode(result.getFileContent());
        try (var workbook = WorkbookFactory.create(new ByteArrayInputStream(logBytes))) {
            var sheet = workbook.getSheetAt(0);
            var header = sheet.getRow(0);
            assertThat(header.getLastCellNum()).isEqualTo((short) 5);

            var row1 = sheet.getRow(1);
            assertThat(row1.getCell(3).getStringCellValue()).isEqualTo("warehouse.import.log.statusSuccess");
            assertThat(row1.getCell(4).getStringCellValue()).isEmpty();
        }
    }

    @Test
    void importExcel_levelMismatch_reportsSelectedLevelInVietnamese() throws Exception {
        MockMultipartFile file;
        try (var workbook = new XSSFWorkbook(); var output = new ByteArrayOutputStream()) {
            var sheet = workbook.createSheet("Điểm kho");
            var header = sheet.createRow(0);
            header.createCell(0).setCellValue("WH_LEVEL");
            header.createCell(1).setCellValue("CODE");
            header.createCell(2).setCellValue("NAME");
            header.createCell(3).setCellValue("PARENT_CODE");
            var row = sheet.createRow(1);
            row.createCell(0).setCellValue("Chi cục");
            row.createCell(1).setCellValue("CC-01");
            row.createCell(2).setCellValue("Chi cục 1");
            row.createCell(3).setCellValue("CUC-01");
            workbook.write(output);
            file = new MockMultipartFile("file", "warehouse.xlsx",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", output.toByteArray());
        }

        service.importExcel("SITE", file, false);

        verify(messageHelper).getMessage("warehouse.import.level.mismatch", "Điểm kho");
        verify(messageHelper, never()).getMessage("warehouse.import.level.mismatch", "SITE");
    }

    @Test
    void exportToExcel_includesParentNameWithoutAttachments() throws Exception {
        Warehouse dept = Warehouse.builder().id(1L).code("CUC-01").name("Cục Dự trữ").whLevel("DEPT").status(1).build();
        Warehouse branch = Warehouse.builder().id(2L).parentId(1L).code("CC-01").name("Chi cục 1")
                .whLevel("BRANCH").status(1).note("Ghi chú kho").build();
        when(repository.findAllByOrderBySortOrderAscIdAsc()).thenReturn(List.of(dept, branch));

        byte[] bytes = service.exportToExcel(null, false, "BTC");

        try (var workbook = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            assertThat(workbook.getNumberOfSheets()).isEqualTo(1);
            var sheet = workbook.getSheetAt(0);
            var header = sheet.getRow(0);
            int parentNameCol = -1;
            for (int col = 0; col < header.getLastCellNum(); col++) {
                String title = header.getCell(col).getStringCellValue();
                assertThat(title).isNotEqualTo("File đính kèm");
                if ("Tên cấp trên".equals(title)) parentNameCol = col;
            }
            assertThat(parentNameCol).isNotNegative();
            assertThat(header.getCell(header.getLastCellNum() - 1).getStringCellValue()).isEqualTo("Ghi chú");

            var branchRow = sheet.getRow(2);
            assertThat(branchRow.getCell(parentNameCol).getStringCellValue()).isEqualTo("Cục Dự trữ");
            assertThat(branchRow.getCell(header.getLastCellNum() - 1).getStringCellValue()).isEqualTo("Ghi chú kho");
        }
    }

    @Test
    void downloadImportTemplate_hasNoAttachmentColumnForAnyLevel() throws Exception {
        for (String level : List.of("DEPT", "BRANCH", "SITE", "BUILDING", "COMPARTMENT", "LOT")) {
            byte[] bytes = service.downloadImportTemplate(level);

            try (var workbook = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
                var header = workbook.getSheetAt(0).getRow(0);
                List<String> titles = new java.util.ArrayList<>();
                for (int col = 0; col < header.getLastCellNum(); col++) {
                    titles.add(header.getCell(col).getStringCellValue());
                }
                assertThat(titles).as(level).contains("Ghi chú").doesNotContain("File đính kèm");
            }
        }
    }

    @Test
    void getTree_attachesMinistryCodeByRoot() {
        Warehouse bca = Warehouse.builder().id(253L).code("BCA").name("Bộ Công an").status(1).build();
        Warehouse cucBca = Warehouse.builder().id(300L).code("CUC_BCA_1").parentId(253L).whLevel("DEPT").status(1).build();
        Warehouse ccBca = Warehouse.builder().id(301L).code("CC_BCA").parentId(300L).whLevel("BRANCH").status(1).build();
        Warehouse cucBtc = Warehouse.builder().id(120L).code("WH_CUC_01").whLevel("DEPT").status(1).build();
        when(repository.findAllByOrderBySortOrderAscIdAsc()).thenReturn(List.of(bca, cucBca, ccBca, cucBtc));

        var roots = service.getTree();

        assertThat(roots).extracting("code").containsExactly("BCA", "WH_CUC_01");
        assertThat(roots.get(0).getMinistryCode()).isEqualTo("BCA");
        assertThat(roots.get(0).getChildren().get(0).getMinistryCode()).isEqualTo("BCA");
        assertThat(roots.get(0).getChildren().get(0).getChildren().get(0).getMinistryCode()).isEqualTo("BCA");
        assertThat(roots.get(1).getMinistryCode()).isEqualTo("BTC");
    }

    @Test
    void getWarehouseById_attachesMinistryCodeOfAncestorMinistry() {
        Warehouse bca = Warehouse.builder().id(253L).code("BCA").name("Bộ Công an").status(1).build();
        Warehouse cucBca = Warehouse.builder().id(300L).code("CUC_BCA_1").parentId(253L).whLevel("DEPT").status(1).build();
        Warehouse ccBca = Warehouse.builder().id(301L).code("CC_BCA").parentId(300L).whLevel("BRANCH").status(1).build();
        when(repository.findById(301L)).thenReturn(Optional.of(ccBca));
        when(repository.findById(300L)).thenReturn(Optional.of(cucBca));
        when(repository.findById(253L)).thenReturn(Optional.of(bca));
        when(mapper.toWarehouseDto(ccBca)).thenReturn(WarehouseDto.builder().id(301L).code("CC_BCA").parentId(300L).build());

        WarehouseDto result = service.getWarehouseById(301L);

        assertThat(result.getMinistryCode()).isEqualTo("BCA");
        assertThat(result.getParentCode()).isEqualTo("CUC_BCA_1");
    }

    // ===================== US2 — Bộ/ngành khi thêm/sửa/xóa (spec 004) =====================

    private final Warehouse bcaNode = Warehouse.builder().id(253L).code("BCA").name("Bộ Công an").status(1).build();
    private final Warehouse bytNode = Warehouse.builder().id(258L).code("BYT").name("Bộ Y tế").status(1).build();

    /** Danh mục MINISTRY như CSDL DEV 29/10/2026 (+ BTN giả định có cờ DTQG nhưng chưa có nút). */
    private void stubMinistries() {
        lenient().when(apDomainRepository.findByTypeActive("MINISTRY")).thenReturn(List.of(
                ministry("BCA", "DTQG"), ministry("BTC", "BTC"), ministry("BYT", "DTQG"),
                ministry("BTN", "DTQG"), ministry("BGTVT", "BGTVT")));
        lenient().when(repository.findFirstByCodeAndParentIdIsNullAndWhLevelIsNull("BCA")).thenReturn(Optional.of(bcaNode));
        lenient().when(repository.findFirstByCodeAndParentIdIsNullAndWhLevelIsNull("BYT")).thenReturn(Optional.of(bytNode));
        lenient().when(repository.findFirstByCodeAndParentIdIsNullAndWhLevelIsNull("BTN")).thenReturn(Optional.empty());
        lenient().when(repository.findById(253L)).thenReturn(Optional.of(bcaNode));
        lenient().when(repository.findById(258L)).thenReturn(Optional.of(bytNode));
        lenient().when(messageHelper.getMessage(anyString(), any())).thenAnswer(i -> i.getArgument(0));
    }

    private static com.business.common.entity.ApDomain ministry(String code, String value) {
        return com.business.common.entity.ApDomain.builder().type("MINISTRY").code(code).name(code).value(value).status(1).build();
    }

    /** Lưu thật qua mapper mock: entity giữ parentId của DTO, DTO trả về có id + parentId. */
    private void stubSaveEcho(long newId) {
        lenient().when(mapper.toWarehouseEntity(any())).thenAnswer(i -> {
            WarehouseDto d = i.getArgument(0);
            return Warehouse.builder().code(d.getCode()).name(d.getName()).whLevel(d.getWhLevel()).parentId(d.getParentId()).build();
        });
        lenient().when(repository.save(any())).thenAnswer(i -> {
            Warehouse w = i.getArgument(0);
            if (w.getId() == null) w.setId(newId);
            return w;
        });
        when(mapper.toWarehouseDto(any())).thenAnswer(i -> {
            Warehouse w = i.getArgument(0);
            return WarehouseDto.builder().id(w.getId()).code(w.getCode()).parentId(w.getParentId()).build();
        });
    }

    private WarehouseDto newDept(String code, String ministryCode) {
        return WarehouseDto.builder().code(code).name("Cục " + code).whLevel("DEPT").ministryCode(ministryCode).build();
    }

    @Test
    void addDept_btc_hasNoParent_andReturnsMinistryCode() {
        stubMinistries();
        stubSaveEcho(500L);

        WarehouseDto result = service.addNewWarehouse(newDept("CUC_MOI", "BTC"));

        assertThat(result.getParentId()).isNull();
        assertThat(result.getMinistryCode()).isEqualTo("BTC");
    }

    @Test
    void addDept_bca_parentIsMinistryNode_andReturnsMinistryCode() {
        stubMinistries();
        stubSaveEcho(501L);
        WarehouseDto dto = newDept("CUC_BCA_2", "BCA");
        dto.setParentId(999L); // FE gửi gì cũng bị ghi đè theo Bộ

        WarehouseDto result = service.addNewWarehouse(dto);

        assertThat(result.getParentId()).isEqualTo(253L);
        assertThat(result.getMinistryCode()).isEqualTo("BCA");
        verify(repository, times(1)).save(any());
    }

    @Test
    void addDept_ministryWithoutNode_rejectsAndSavesNothing() {
        stubMinistries();
        WarehouseDto dto = newDept("CUC_TN_1", "BTN");

        assertThatThrownBy(() -> service.addNewWarehouse(dto))
                .isInstanceOf(ValidationException.class)
                .hasMessage("warehouse.validation.ministry.notInitialized");
        verify(repository, never()).save(any());
    }

    @Test
    void addDept_invalidOrNonDtqgMinistry_rejects() {
        stubMinistries();
        for (String code : List.of("XYZ", "BGTVT")) {
            WarehouseDto dto = newDept("CUC_X", code);
            assertThatThrownBy(() -> service.addNewWarehouse(dto))
                    .as(code)
                    .isInstanceOf(ValidationException.class)
                    .hasMessage("warehouse.validation.ministry.invalid");
        }
        verify(repository, never()).save(any());
    }

    @Test
    void addDept_missingMinistry_rejects() {
        WarehouseDto dto = newDept("CUC_X", " ");

        assertThatThrownBy(() -> service.addNewWarehouse(dto))
                .isInstanceOf(ValidationException.class)
                .hasMessage("warehouse.validation.ministry.required");
    }

    @Test
    void addDept_codeOfMinistryNode_rejectsDuplicate() {
        stubMinistries();
        when(repository.existsByCode("BCA")).thenReturn(true);
        WarehouseDto dto = newDept("BCA", "BCA");

        assertThatThrownBy(() -> service.addNewWarehouse(dto))
                .isInstanceOf(ValidationException.class)
                .hasMessage("warehouse.validation.code.duplicate");
    }

    @Test
    void addBranchUnderMinistryNode_rejects() {
        stubMinistries();
        WarehouseDto dto = WarehouseDto.builder().code("CC_X").name("Chi cục X").whLevel("BRANCH").parentId(253L).build();

        assertThatThrownBy(() -> service.addNewWarehouse(dto))
                .isInstanceOf(ValidationException.class)
                .hasMessage("warehouse.validation.ministry.childMustBeDept");
    }

    @Test
    void deptParentMustBeMinistryNode() {
        Warehouse cucBtc = Warehouse.builder().id(120L).code("WH_CUC_01").whLevel("DEPT").status(1).build();
        when(repository.findById(120L)).thenReturn(Optional.of(cucBtc));
        WarehouseDto dto = WarehouseDto.builder().code("CUC_X").name("Cục X").whLevel("DEPT").parentId(120L).build();

        assertThatThrownBy(() -> validator.validateLevelAgainstParent(dto))
                .isInstanceOf(ValidationException.class)
                .hasMessage("warehouse.validation.ministry.deptParentMustBeMinistry");
    }

    @Test
    void updateOrDeleteMinistryNode_rejectsWithoutChange() {
        when(repository.findById(253L)).thenReturn(Optional.of(bcaNode));
        WarehouseDto dto = WarehouseDto.builder().id(253L).code("BCA").name("Bộ Công an mới").build();

        assertThatThrownBy(() -> service.updateWarehouse(dto))
                .isInstanceOf(ValidationException.class)
                .hasMessage("warehouse.validation.ministry.readonly");
        assertThatThrownBy(() -> service.deleteWarehouse(253L))
                .isInstanceOf(ValidationException.class)
                .hasMessage("warehouse.validation.ministry.readonly");
        assertThat(bcaNode.getStatus()).isEqualTo(1);
        verify(repository, never()).save(any());
    }

    @Test
    void updateInactiveRecord_rejects() {
        Warehouse inactive = Warehouse.builder().id(300L).code("CUC_BCA_1").parentId(253L).whLevel("DEPT").status(0).build();
        when(repository.findById(300L)).thenReturn(Optional.of(inactive));
        WarehouseDto dto = WarehouseDto.builder().id(300L).code("CUC_BCA_1").name("Cục").whLevel("DEPT").build();

        assertThatThrownBy(() -> service.updateWarehouse(dto))
                .isInstanceOf(ValidationException.class)
                .hasMessage("warehouse.validation.inactive.cannotEdit");
    }

    @Test
    void updateDept_changeMinistry_movesUnderNewMinistryNode() {
        stubMinistries();
        Warehouse cucBca = Warehouse.builder().id(300L).code("CUC_BCA_1").name("Cục").parentId(253L).whLevel("DEPT").status(1).build();
        when(repository.findById(300L)).thenReturn(Optional.of(cucBca));
        stubSaveEcho(300L);
        WarehouseDto dto = WarehouseDto.builder().id(300L).code("CUC_BCA_1").name("Cục").whLevel("DEPT")
                .parentId(253L).ministryCode("BYT").build();

        WarehouseDto result = service.updateWarehouse(dto);

        assertThat(cucBca.getParentId()).isEqualTo(258L);
        assertThat(result.getMinistryCode()).isEqualTo("BYT");
    }

    @Test
    void updateDept_changeToBtc_hasNoParent() {
        stubMinistries();
        Warehouse cucBca = Warehouse.builder().id(300L).code("CUC_BCA_1").name("Cục").parentId(253L).whLevel("DEPT").status(1).build();
        when(repository.findById(300L)).thenReturn(Optional.of(cucBca));
        stubSaveEcho(300L);
        WarehouseDto dto = WarehouseDto.builder().id(300L).code("CUC_BCA_1").name("Cục").whLevel("DEPT")
                .parentId(253L).ministryCode("BTC").build();

        WarehouseDto result = service.updateWarehouse(dto);

        assertThat(cucBca.getParentId()).isNull();
        assertThat(result.getMinistryCode()).isEqualTo("BTC");
    }

    @Test
    void updateDept_changeToMinistryWithoutNode_rejectsKeepsParent() {
        stubMinistries();
        Warehouse cucBca = Warehouse.builder().id(300L).code("CUC_BCA_1").name("Cục").parentId(253L).whLevel("DEPT").status(1).build();
        when(repository.findById(300L)).thenReturn(Optional.of(cucBca));
        WarehouseDto dto = WarehouseDto.builder().id(300L).code("CUC_BCA_1").name("Cục").whLevel("DEPT")
                .parentId(253L).ministryCode("BTN").build();

        assertThatThrownBy(() -> service.updateWarehouse(dto))
                .isInstanceOf(ValidationException.class)
                .hasMessage("warehouse.validation.ministry.notInitialized");
        assertThat(cucBca.getParentId()).isEqualTo(253L);
    }

    @Test
    void updateBranch_changeParent_stillRejected() {
        Warehouse ccBca = Warehouse.builder().id(301L).code("CC_BCA").name("Chi cục").parentId(300L).whLevel("BRANCH").status(1).build();
        when(repository.findById(301L)).thenReturn(Optional.of(ccBca));
        WarehouseDto dto = WarehouseDto.builder().id(301L).code("CC_BCA").name("Chi cục").whLevel("BRANCH").parentId(120L).build();

        assertThatThrownBy(() -> service.updateWarehouse(dto))
                .isInstanceOf(ValidationException.class)
                .hasMessage("warehouse.validation.hierarchy.immutable");
    }

    @Test
    void validateImmutableHierarchy_nodeWithoutLevel_doesNotThrowNpe() {
        // Nút Bộ (BCA, BYT…) không có WH_LEVEL — trước đây equals trên null ném NPE → 500
        Warehouse ministryNode = Warehouse.builder().id(253L).code("BCA").build();

        validator.validateImmutableHierarchy(ministryNode, null, null);

        assertThatThrownBy(() -> validator.validateImmutableHierarchy(ministryNode, "DEPT", null))
                .isInstanceOf(ValidationException.class)
                .hasMessage("warehouse.validation.hierarchy.immutable");
    }

    // ===================== US3 — Nhập/xuất Excel theo Bộ/ngành (spec 004) =====================

    /** Danh mục MINISTRY có tên thật để kiểm nhãn "MÃ — Tên" (BTN có cờ DTQG nhưng chưa có nút). */
    private void stubNamedMinistries() {
        lenient().when(apDomainRepository.findByTypeActive("MINISTRY")).thenReturn(List.of(
                namedMinistry("BTC", "Bộ Tài chính", "BTC"), namedMinistry("BCA", "Bộ Công an", "DTQG"),
                namedMinistry("BQP", "Bộ Quốc phòng", "DTQG"), namedMinistry("BTN", "Bộ Tài nguyên", "DTQG")));
        lenient().when(repository.findFirstByCodeAndParentIdIsNullAndWhLevelIsNull("BCA")).thenReturn(Optional.of(bcaNode));
        lenient().when(repository.findFirstByCodeAndParentIdIsNullAndWhLevelIsNull("BQP"))
                .thenReturn(Optional.of(Warehouse.builder().id(254L).code("BQP").status(1).build()));
        lenient().when(repository.findFirstByCodeAndParentIdIsNullAndWhLevelIsNull("BTN")).thenReturn(Optional.empty());
        lenient().when(messageHelper.getMessage(anyString(), any())).thenAnswer(i -> i.getArgument(0));
    }

    private static com.business.common.entity.ApDomain namedMinistry(String code, String name, String value) {
        return com.business.common.entity.ApDomain.builder().type("MINISTRY").code(code).name(name).value(value).status(1).build();
    }

    /** Ghi nhận DTO được đưa sang mapper khi lưu dòng nhập (mapper là mock). */
    private org.mockito.ArgumentCaptor<WarehouseDto> captureImportedRows() {
        org.mockito.ArgumentCaptor<WarehouseDto> captor = org.mockito.ArgumentCaptor.forClass(WarehouseDto.class);
        lenient().when(mapper.toWarehouseEntity(captor.capture())).thenAnswer(i -> new Warehouse());
        lenient().when(repository.save(any(Warehouse.class))).thenAnswer(i -> i.getArgument(0));
        return captor;
    }

    private MockMultipartFile importFile(String sheetName, List<String> headers, List<List<String>> rows) throws Exception {
        try (var workbook = new XSSFWorkbook(); var output = new ByteArrayOutputStream()) {
            var sheet = workbook.createSheet(sheetName);
            var header = sheet.createRow(0);
            for (int col = 0; col < headers.size(); col++) {
                header.createCell(col).setCellValue(headers.get(col));
            }
            for (int index = 0; index < rows.size(); index++) {
                var row = sheet.createRow(index + 1);
                List<String> values = rows.get(index);
                for (int col = 0; col < values.size(); col++) {
                    row.createCell(col).setCellValue(values.get(col));
                }
            }
            workbook.write(output);
            return new MockMultipartFile("file", "warehouse.xlsx",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", output.toByteArray());
        }
    }

    private static List<String> rowTexts(org.apache.poi.ss.usermodel.Row row) {
        List<String> texts = new java.util.ArrayList<>();
        for (int col = 0; col < row.getLastCellNum(); col++) {
            texts.add(new org.apache.poi.ss.usermodel.DataFormatter().formatCellValue(row.getCell(col)));
        }
        return texts;
    }

    @Test
    void downloadImportTemplate_headersFollowTableT2() throws Exception {
        // [TL4] (cột "Tích lượng…") kiểm riêng ở US7
        java.util.Map<String, List<String>> expected = java.util.Map.of(
                "DEPT", List.of("Cấp", "Mã", "Mã cấp trên", "Tên", "Bộ/ngành quản lý", "Tỉnh/Thành (mã)", "Thứ tự", "Ghi chú"),
                "BRANCH", List.of("Cấp", "Mã", "Mã cấp trên", "Tên", "Tỉnh/Thành (mã)", "Địa chỉ", "Thứ tự", "Ghi chú"),
                "SITE", List.of("Cấp", "Mã", "Mã cấp trên", "Tên", "Tỉnh/Thành (mã)", "Địa chỉ", "Thứ tự", "Ghi chú"),
                "BUILDING", List.of("Cấp", "Mã", "Mã cấp trên", "Tên", "Tỉnh/Thành (mã)", "GPS Kinh độ", "GPS Vĩ độ",
                        "Loại kiến trúc", "Diện tích XD (m2)", "Năm hoàn thành", "Tình trạng kỹ thuật", "Thứ tự", "Ghi chú"),
                "COMPARTMENT", List.of("Cấp", "Mã", "Mã cấp trên", "Tên", "Dãy", "Diện tích ngăn/lô (m2)",
                        "Trạng thái ngăn/lô", "Điều kiện bảo quản", "Thứ tự", "Ghi chú"),
                "LOT", List.of("Cấp", "Mã", "Mã cấp trên", "Tên", "Trạng thái ngăn/lô", "Thứ tự", "Ghi chú"));
        java.util.Map<String, String> sheetNames = java.util.Map.of("DEPT", "Cục", "BRANCH", "Chi cục",
                "SITE", "Điểm kho", "BUILDING", "Nhà kho", "COMPARTMENT", "Ngăn", "LOT", "Lô");

        for (var entry : expected.entrySet()) {
            byte[] bytes = service.downloadImportTemplate(entry.getKey());
            try (var workbook = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
                var sheet = workbook.getSheetAt(0);
                List<String> titles = rowTexts(sheet.getRow(0)).stream()
                        .filter(title -> !title.startsWith("Tích lượng")).toList();
                assertThat(titles).as(entry.getKey()).isEqualTo(entry.getValue());
                assertThat(sheet.getSheetName()).isEqualTo(sheetNames.get(entry.getKey()));
            }
        }
    }

    @Test
    void downloadImportTemplate_deptPrefillsMinistryLabelAndSortOrder() throws Exception {
        stubNamedMinistries();
        Warehouse cucBca = Warehouse.builder().id(300L).code("CUC_BCA_1").name("Cục BCA").parentId(253L)
                .whLevel("DEPT").status(1).sortOrder(2).build();
        Warehouse cucBtc = Warehouse.builder().id(120L).code("WH_CUC_01").name("Cục DTNN")
                .whLevel("DEPT").status(1).sortOrder(1).build();
        when(repository.findAllByStatusOrderBySortOrderAscIdAsc(1)).thenReturn(List.of(bcaNode, cucBtc, cucBca));

        byte[] bytes = service.downloadImportTemplate("DEPT");

        try (var workbook = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            var sheet = workbook.getSheetAt(0);
            assertThat(rowTexts(sheet.getRow(1))).startsWith("Cục", "WH_CUC_01", "", "Cục DTNN", "BTC — Bộ Tài chính", "", "1");
            assertThat(rowTexts(sheet.getRow(2))).startsWith("Cục", "CUC_BCA_1", "", "Cục BCA", "BCA — Bộ Công an", "", "2");
        }
    }

    @Test
    void importDept_ministryColumnDecidesParent_andSortOrderIsSaved() throws Exception {
        stubNamedMinistries();
        var captor = captureImportedRows();
        List<String> headers = List.of("Cấp", "Mã", "Mã cấp trên", "Tên", "Bộ/ngành quản lý", "Tỉnh/Thành (mã)", "Thứ tự");
        MockMultipartFile file = importFile("Cục", headers, List.of(
                List.of("Cục", "CUC_X1", "", "Cục X1", "bộ công an", "", "1"),
                List.of("Cục", "CUC_X2", "", "Cục X2", "BCA", "", "2"),
                List.of("Cục", "CUC_X3", "", "Cục X3", "BCA — Bộ Công an", "", "3"),
                List.of("Cục", "CUC_Y", "", "Cục Y", "", "", "4"),
                List.of("Cục", "CUC-BQP", "", "Cục BQP", "BQP — Bộ Quốc phòng", "", "5"),
                List.of("Cục", "CDTNN", "", "Cục DTNN", "BTC — Bộ Tài chính", "", "6")));

        WarehouseImportResult result = service.importExcel("DEPT", file, true);

        assertThat(result.getAdded()).isEqualTo(6);
        assertThat(result.getSkipped()).isZero();
        assertThat(captor.getAllValues()).extracting(WarehouseDto::getParentId)
                .containsExactly(253L, 253L, 253L, null, 254L, null);
        assertThat(captor.getAllValues()).extracting(WarehouseDto::getSortOrder).containsExactly(1, 2, 3, 4, 5, 6);
    }

    @Test
    void importDept_unknownOrUninitializedMinistry_rowErrorOthersContinue() throws Exception {
        stubNamedMinistries();
        List<String> headers = List.of("Cấp", "Mã", "Tên", "Bộ/ngành quản lý");
        MockMultipartFile file = importFile("Cục", headers, List.of(
                List.of("Cục", "CUC_Z", "Cục Z", "Bộ ABC"),
                List.of("Cục", "CUC_TN", "Cục TN", "BTN"),
                List.of("Cục", "CUC_OK", "Cục OK", "BCA")));

        WarehouseImportResult result = service.importExcel("DEPT", file, false);

        assertThat(result.getAdded()).isEqualTo(1);
        assertThat(result.getSkipped()).isEqualTo(2);
        verify(messageHelper).getMessage("warehouse.import.ministry.notFound", "Bộ ABC");
        verify(messageHelper).getMessage("warehouse.validation.ministry.notInitialized", "BTN");
        verify(repository, never()).save(any());
    }

    @Test
    void importExistingCode_rowErrorWithoutOverwrite_noUpdatedCounter() throws Exception {
        lenient().when(messageHelper.getMessage(anyString(), any())).thenAnswer(i -> i.getArgument(0));
        when(repository.existsByCode("WH_CUC_01")).thenReturn(true);
        when(repository.existsByCode("CUC_BCA_1")).thenReturn(true);
        captureImportedRows();

        WarehouseImportResult result = service.importExcel(
                "DEPT", deptImportFile("WH_CUC_01", "CUC_BCA_1", "CUC_MOI_2"), true);

        assertThat(result.getAdded()).isEqualTo(1);
        assertThat(result.getSkipped()).isEqualTo(2);
        verify(messageHelper).getMessage("warehouse.import.code.exists", "WH_CUC_01");
        verify(messageHelper).getMessage("warehouse.import.code.exists", "CUC_BCA_1");
        verify(repository, never()).findByCode(anyString());
        verify(repository, times(1)).save(any(Warehouse.class));
    }

    /**
     * Dòng Nhà kho dưới Điểm kho DK1, đủ trường bắt buộc; tiêu đề truyền vào theo kiểu demo hoặc mẫu cũ.
     * 4 cột tích lượng (thiết kế tấn, thực tế tấn, thiết kế m², thực tế m²) nối vào cuối.
     */
    private void assertBuildingRowImported(List<String> headers, List<String> capacityHeaders) throws Exception {
        Warehouse site = Warehouse.builder().id(40L).code("DK1").whLevel("SITE").status(1).build();
        when(repository.findByCode("DK1")).thenReturn(Optional.of(site));
        var captor = captureImportedRows();
        List<String> allHeaders = new java.util.ArrayList<>(headers);
        allHeaders.addAll(capacityHeaders);
        List<String> values = List.of("Nhà kho", "NK1", "DK1", "Nhà kho 1", "Hà Nội", "105.85", "21.03",
                "Kho cuốn", "500", "2020", "Tốt", "3", "100", "80", "1224.50", "1000");
        MockMultipartFile file = importFile("Nhà kho", allHeaders, List.of(values));

        WarehouseImportResult result = service.importExcel("BUILDING", file, true);

        assertThat(result.getErrors()).isEmpty();
        WarehouseDto saved = captor.getValue();
        assertThat(saved.getParentId()).isEqualTo(40L);
        assertThat(saved.getProvince()).isEqualTo("Hà Nội");
        assertThat(saved.getGpsLongitude()).isEqualByComparingTo("105.85");
        assertThat(saved.getGpsLatitude()).isEqualByComparingTo("21.03");
        assertThat(saved.getStructureType()).isEqualTo("Kho cuốn");
        assertThat(saved.getBuildArea()).isEqualByComparingTo("500");
        assertThat(saved.getDesignCapacity()).isEqualByComparingTo("100");
        assertThat(saved.getUsableCapacity()).isEqualByComparingTo("80");
        assertThat(saved.getDesignCapacityArea()).isEqualByComparingTo("1224.50");
        assertThat(saved.getUsableCapacityArea()).isEqualByComparingTo("1000");
        assertThat(saved.getCompletionYear()).isEqualTo(2020);
        assertThat(saved.getTechCondition()).isEqualTo("Tốt");
        assertThat(saved.getSortOrder()).isEqualTo(3);
    }

    @Test
    void importBuilding_demoHeaders_allFieldsSaved() throws Exception {
        assertBuildingRowImported(List.of("Cấp", "Mã", "Mã cấp trên", "Tên", "Tỉnh/Thành (mã)", "GPS Kinh độ",
                "GPS Vĩ độ", "Loại kiến trúc", "Diện tích XD (m2)", "Năm hoàn thành", "Tình trạng kỹ thuật", "Thứ tự"),
                List.of(TL_DESIGN_WEIGHT, TL_USABLE_WEIGHT, TL_DESIGN_AREA, TL_USABLE_AREA));
    }

    @Test
    void importBuilding_legacyHeaders_stillAccepted() throws Exception {
        // AC-056, AC-062: 2 tiêu đề tích lượng cũ (tấn) vào "theo khối lượng"; cột m² viết "(m2)" vẫn nhận
        assertBuildingRowImported(List.of("Cấp", "Mã Nhà kho", "Mã cấp trên", "Tên/Số hiệu nhà kho", "Tỉnh/Thành",
                "Tọa độ GPS – Kinh độ", "Tọa độ GPS – Vĩ độ", "Loại kiến trúc/Kết cấu kho", "Diện tích xây dựng (m²)",
                "Năm hoàn thành đưa vào sử dụng", "Tình trạng kỹ thuật hiện tại", "Thứ tự"),
                List.of("Tích lượng kho thiết kế (tấn)", "Tích lượng kho thực tế sử dụng được (tấn)",
                        "Tích lượng kho thiết kế theo diện tích (m2)", "Tích lượng kho thực tế sử dụng được theo diện tích (m2)"));
    }

    @Test
    void exportToExcel_byMinistry_onlyItsBranchWithMinistryColumn() throws Exception {
        stubNamedMinistries();
        Warehouse cucBca = Warehouse.builder().id(300L).code("CUC_BCA_1").name("Cục BCA").parentId(253L)
                .whLevel("DEPT").status(1).build();
        Warehouse ccBca = Warehouse.builder().id(301L).code("CC_BCA").name("Chi cục BCA").parentId(300L)
                .whLevel("BRANCH").status(1).build();
        Warehouse e2e = Warehouse.builder().id(295L).code("E2E_KHO_BCA").name("Kho E2E").parentId(253L).status(1).build();
        Warehouse cucBtc = Warehouse.builder().id(120L).code("WH_CUC_01").name("Cục DTNN").whLevel("DEPT").status(1).build();
        when(repository.findAllByOrderBySortOrderAscIdAsc()).thenReturn(List.of(bcaNode, cucBca, ccBca, e2e, cucBtc));

        byte[] bytes = service.exportToExcel(null, false, "BCA");

        try (var workbook = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            var sheet = workbook.getSheetAt(0);
            assertThat(rowTexts(sheet.getRow(0))).startsWith("Cấp", "Bộ/ngành quản lý", "Mã");
            List<List<String>> rows = new java.util.ArrayList<>();
            for (int index = 1; index <= sheet.getLastRowNum(); index++) {
                rows.add(rowTexts(sheet.getRow(index)));
            }
            assertThat(rows).extracting(row -> row.get(2)).containsExactly("CUC_BCA_1", "CC_BCA", "E2E_KHO_BCA");
            assertThat(rows).extracting(row -> row.get(1)).containsOnly("BCA — Bộ Công an");
            assertThat(rows.get(2).get(0)).isEmpty();
        }
    }

    // ===================== US7 — 4 trường tích lượng (spec 004) =====================

    private static final String TL_DESIGN_WEIGHT = "Tích lượng kho thiết kế theo khối lượng (tấn)";
    private static final String TL_DESIGN_AREA = "Tích lượng kho thiết kế theo diện tích (m²)";
    private static final String TL_USABLE_WEIGHT = "Tích lượng kho thực tế sử dụng được theo khối lượng (tấn)";
    private static final String TL_USABLE_AREA = "Tích lượng kho thực tế sử dụng được theo diện tích (m²)";

    /** Ngăn hợp lệ đủ 4 trường tích lượng. */
    private WarehouseDto.WarehouseDtoBuilder validCompartment() {
        return WarehouseDto.builder().code("NGAN-01").name("Ngăn 01").whLevel("COMPARTMENT")
                .area(BigDecimal.TEN).lotOccupancy("Trống")
                .designCapacity(new BigDecimal("100")).usableCapacity(new BigDecimal("80"))
                .designCapacityArea(new BigDecimal("1224.50")).usableCapacityArea(new BigDecimal("1000"));
    }

    private void assertRejected(WarehouseDto dto, String messageKey) {
        assertThatThrownBy(() -> {
            validator.validateCommon(dto);
            validator.validateFieldsByLevel(dto);
        }).as(messageKey).isInstanceOf(ValidationException.class).hasMessage(messageKey);
    }

    @Test
    void capacities_allZero_accepted() {
        WarehouseDto dto = validCompartment().designCapacity(BigDecimal.ZERO).designCapacityArea(BigDecimal.ZERO)
                .usableCapacity(BigDecimal.ZERO).usableCapacityArea(BigDecimal.ZERO).build();

        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> {
            validator.validateCommon(dto);
            validator.validateFieldsByLevel(dto);
        });
    }

    @Test
    void capacities_allFourValid_accepted() {
        WarehouseDto dto = validCompartment().build();

        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> {
            validator.validateCommon(dto);
            validator.validateFieldsByLevel(dto);
        });
        assertThat(dto.getDesignCapacityArea()).isEqualByComparingTo("1224.50");
    }

    @Test
    void capacities_missingOrInvalid_rejectedWithFieldMessage() {
        assertRejected(validCompartment().usableCapacityArea(null).build(), "warehouse.validation.usableCapacityArea.required");
        assertRejected(validCompartment().usableCapacity(null).build(), "warehouse.validation.usableCapacity.required");
        // BA chỉ ghi "Số, bắt buộc": tích lượng được bằng 0, chỉ chặn số âm
        assertRejected(validCompartment().designCapacityArea(new BigDecimal("-1")).build(), "warehouse.validation.designCapacityArea.nonNegative");
        assertRejected(validCompartment().designCapacity(new BigDecimal("-12")).build(), "warehouse.validation.designCapacity.nonNegative");
        assertRejected(validCompartment().usableCapacityArea(new BigDecimal("-1")).build(), "warehouse.validation.usableCapacityArea.nonNegative");
        assertRejected(validCompartment().designCapacityArea(new BigDecimal("100")).usableCapacityArea(new BigDecimal("120")).build(),
                "warehouse.validation.usableCapacityArea.exceedsDesign");
        assertRejected(validCompartment().whLevel("LOT").designCapacityArea(null).build(), "warehouse.validation.designCapacityArea.required");
    }

    @Test
    void capacities_notRequiredForSite() {
        WarehouseDto dto = WarehouseDto.builder().code("DK-01").name("Điểm kho 01").whLevel("SITE").build();

        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> validator.validateFieldsByLevel(dto));
    }

    @Test
    void capacityArea_overPrecision_rejected() {
        when(messageHelper.getMessage("warehouse.validation.designCapacityArea.precision", 16, 2))
                .thenReturn("warehouse.validation.designCapacityArea.precision");

        assertRejected(validCompartment().designCapacityArea(new BigDecimal("12345678901234567.00")).build(),
                "warehouse.validation.designCapacityArea.precision");
    }

    @Test
    void updateWarehouse_copiesAreaCapacities() {
        Warehouse parent = Warehouse.builder().id(10L).code("NK1").whLevel("BUILDING").status(1).build();
        Warehouse existing = Warehouse.builder().id(1L).code("NGAN-01").name("Ngăn 01")
                .whLevel("COMPARTMENT").parentId(10L).status(1).build();
        WarehouseDto dto = validCompartment().id(1L).parentId(10L).status(1).build();
        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        lenient().when(repository.findById(10L)).thenReturn(Optional.of(parent));
        when(repository.save(existing)).thenReturn(existing);
        when(mapper.toWarehouseDto(existing)).thenReturn(dto);

        service.updateWarehouse(dto);

        assertThat(existing.getDesignCapacityArea()).isEqualByComparingTo("1224.50");
        assertThat(existing.getUsableCapacityArea()).isEqualByComparingTo("1000");
    }

    @Test
    void updateOldBuildingWithoutAreaCapacities_onlyNoteChanged_rejectsAndKeepsData() {
        // AC-061: Nhà kho cũ có 2 tích lượng tấn, trống 2 tích lượng m²
        Warehouse existing = Warehouse.builder().id(5L).code("NK-CU").name("Nhà kho cũ").whLevel("BUILDING")
                .parentId(40L).status(1).structureType("Kho cuốn").buildArea(BigDecimal.TEN).techCondition("Tốt")
                .designCapacity(new BigDecimal("100")).usableCapacity(new BigDecimal("80")).note("cũ").build();
        WarehouseDto dto = WarehouseDto.builder().id(5L).code("NK-CU").name("Nhà kho cũ").whLevel("BUILDING")
                .parentId(40L).status(1).structureType("Kho cuốn").buildArea(BigDecimal.TEN).techCondition("Tốt")
                .designCapacity(new BigDecimal("100")).usableCapacity(new BigDecimal("80")).note("mới").build();
        when(repository.findById(5L)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.updateWarehouse(dto))
                .isInstanceOf(ValidationException.class)
                .hasMessage("warehouse.validation.designCapacityArea.required");
        assertThat(existing.getNote()).isEqualTo("cũ");
        verify(repository, never()).save(any());
    }

    @Test
    void downloadImportTemplate_capacityLevelsHaveTl4InTableT2Order() throws Exception {
        List<String> tl4 = List.of(TL_DESIGN_WEIGHT, TL_DESIGN_AREA, TL_USABLE_WEIGHT, TL_USABLE_AREA);
        java.util.Map<String, String> before = java.util.Map.of(
                "BUILDING", "Diện tích XD (m2)", "COMPARTMENT", "Diện tích ngăn/lô (m2)", "LOT", "Tên");
        for (var entry : before.entrySet()) {
            byte[] bytes = service.downloadImportTemplate(entry.getKey());
            try (var workbook = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
                List<String> titles = rowTexts(workbook.getSheetAt(0).getRow(0));
                int start = titles.indexOf(entry.getValue()) + 1;
                assertThat(titles.subList(start, start + 4)).as(entry.getKey()).isEqualTo(tl4);
                assertThat(titles).as(entry.getKey()).doesNotContain(
                        "Tích lượng kho thiết kế (tấn)", "Tích lượng kho thực tế sử dụng được (tấn)");
            }
        }
    }

    @Test
    void importBuilding_missingAreaCapacityColumn_rowError() throws Exception {
        Warehouse site = Warehouse.builder().id(40L).code("DK1").whLevel("SITE").status(1).build();
        when(repository.findByCode("DK1")).thenReturn(Optional.of(site));
        List<String> headers = List.of("Cấp", "Mã", "Mã cấp trên", "Tên", "Loại kiến trúc", "Diện tích XD (m²)",
                "Tình trạng kỹ thuật", TL_DESIGN_WEIGHT, TL_USABLE_WEIGHT, TL_USABLE_AREA);
        MockMultipartFile file = importFile("Nhà kho", headers, List.of(
                List.of("Nhà kho", "NK1", "DK1", "Nhà kho 1", "Kho cuốn", "500", "Tốt", "100", "80", "50")));

        WarehouseImportResult result = service.importExcel("BUILDING", file, false);

        assertThat(result.getSkipped()).isEqualTo(1);
        verify(messageHelper).getMessage("warehouse.validation.designCapacityArea.required");
    }

    @Test
    void exportToExcel_hasFourCapacityColumns() throws Exception {
        Warehouse building = Warehouse.builder().id(5L).code("NK1").name("Nhà kho 1").whLevel("BUILDING").status(1)
                .designCapacity(new BigDecimal("100")).usableCapacity(new BigDecimal("80"))
                .designCapacityArea(new BigDecimal("1224.5")).usableCapacityArea(new BigDecimal("1000")).build();
        when(repository.findAllByOrderBySortOrderAscIdAsc()).thenReturn(List.of(building));

        byte[] bytes = service.exportToExcel(null, false, "BTC");

        try (var workbook = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            var sheet = workbook.getSheetAt(0);
            List<String> titles = rowTexts(sheet.getRow(0));
            List<String> values = rowTexts(sheet.getRow(1));
            assertThat(values.get(titles.indexOf(TL_DESIGN_WEIGHT))).isEqualTo("100");
            assertThat(values.get(titles.indexOf(TL_DESIGN_AREA))).isEqualTo("1224.5");
            assertThat(values.get(titles.indexOf(TL_USABLE_WEIGHT))).isEqualTo("80");
            assertThat(values.get(titles.indexOf(TL_USABLE_AREA))).isEqualTo("1000");
        }
    }

    // ===================== US4 — Tỉnh/Thành theo mã 2 số (spec 004) =====================

    @Test
    void downloadImportTemplate_branch_provinceCodeColumnSingleSheet() throws Exception {
        Warehouse dept = Warehouse.builder().id(1L).code("CUC-01").name("Cục").whLevel("DEPT").status(1).build();
        when(repository.findAllByStatusOrderBySortOrderAscIdAsc(1)).thenReturn(List.of(dept,
                Warehouse.builder().id(2L).parentId(1L).code("CC-KV1").name("KV1").whLevel("BRANCH").status(1).province("Hà Nội").build(),
                Warehouse.builder().id(3L).parentId(1L).code("CC-KV2").name("KV2").whLevel("BRANCH").status(1).province("Cao Bằng").build(),
                Warehouse.builder().id(4L).parentId(1L).code("CC-KV3").name("KV3").whLevel("BRANCH").status(1).build()));

        byte[] bytes = service.downloadImportTemplate("BRANCH");

        try (var workbook = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            var sheet = workbook.getSheetAt(0);
            int provinceCol = rowTexts(sheet.getRow(0)).indexOf("Tỉnh/Thành (mã)");
            assertThat(provinceCol).isNotNegative();
            assertThat(List.of(1, 2, 3)).extracting(index -> rowTexts(sheet.getRow(index)).get(provinceCol))
                    .containsExactly("01", "Cao Bằng", "");
            // Người dùng chốt 30/10/2026: file mẫu chỉ 1 sheet, không kèm sheet tra mã Tinh-Thanh
            assertThat(workbook.getNumberOfSheets()).isEqualTo(1);
            // Cột mã tỉnh định dạng Text (giữ số 0 đầu) và không hiện cảnh báo "Number Stored as Text"
            assertThat(sheet.getRow(1).getCell(provinceCol).getCellStyle().getDataFormatString()).isEqualTo("@");
            assertThat(sheet.getRow(100).getCell(provinceCol).getCellStyle().getDataFormatString()).isEqualTo("@");
            var ignored = ((org.apache.poi.xssf.usermodel.XSSFSheet) sheet).getIgnoredErrors()
                    .get(org.apache.poi.ss.usermodel.IgnoredErrorType.NUMBER_STORED_AS_TEXT);
            assertThat(ignored).anyMatch(range -> range.isInRange(1, provinceCol) && range.isInRange(100, provinceCol));
        }
    }

    @Test
    void downloadImportTemplate_compartment_noProvinceColumn() throws Exception {
        byte[] bytes = service.downloadImportTemplate("COMPARTMENT");

        try (var workbook = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            assertThat(workbook.getNumberOfSheets()).isEqualTo(1);
            assertThat(rowTexts(workbook.getSheetAt(0).getRow(0))).noneMatch(title -> title.startsWith("Tỉnh/Thành"));
        }
    }

    @Test
    void importBranch_provinceByCodeShortCodeOrName_savesName() throws Exception {
        Warehouse dept = Warehouse.builder().id(1L).code("CUC-01").whLevel("DEPT").status(1).build();
        when(repository.findByCode("CUC-01")).thenReturn(Optional.of(dept));
        var captor = captureImportedRows();
        List<String> headers = List.of("Cấp", "Mã", "Mã cấp trên", "Tên", "Tỉnh/Thành (mã)");
        MockMultipartFile file = importFile("Chi cục", headers, List.of(
                List.of("Chi cục", "CC-1", "CUC-01", "Chi cục 1", "01"),
                List.of("Chi cục", "CC-2", "CUC-01", "Chi cục 2", "1"),
                List.of("Chi cục", "CC-3", "CUC-01", "Chi cục 3", "  hà   nội "),
                List.of("Chi cục", "CC-4", "CUC-01", "Chi cục 4", "")));

        WarehouseImportResult result = service.importExcel("BRANCH", file, true);

        assertThat(result.getAdded()).isEqualTo(4);
        assertThat(captor.getAllValues()).extracting(WarehouseDto::getProvince)
                .containsExactly("Hà Nội", "Hà Nội", "Hà Nội", null);
    }

    @Test
    void importBranch_unknownProvince_rowErrorOthersContinue() throws Exception {
        Warehouse dept = Warehouse.builder().id(1L).code("CUC-01").whLevel("DEPT").status(1).build();
        when(repository.findByCode("CUC-01")).thenReturn(Optional.of(dept));
        List<String> headers = List.of("Cấp", "Mã", "Mã cấp trên", "Tên", "Tỉnh/Thành (mã)");
        MockMultipartFile file = importFile("Chi cục", headers, List.of(
                List.of("Chi cục", "CC-1", "CUC-01", "Chi cục 1", "99"),
                List.of("Chi cục", "CC-2", "CUC-01", "Chi cục 2", "01")));

        WarehouseImportResult result = service.importExcel("BRANCH", file, false);

        assertThat(result.getAdded()).isEqualTo(1);
        assertThat(result.getSkipped()).isEqualTo(1);
        verify(messageHelper).getMessage("warehouse.import.province.unknown", "99");
    }

    @Test
    void exportToExcel_provinceStaysName() throws Exception {
        Warehouse dept = Warehouse.builder().id(1L).code("CUC-01").name("Cục").whLevel("DEPT").status(1)
                .province("Hà Nội").build();
        when(repository.findAllByOrderBySortOrderAscIdAsc()).thenReturn(List.of(dept));

        byte[] bytes = service.exportToExcel(null, false, "BTC");

        try (var workbook = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            var sheet = workbook.getSheetAt(0);
            List<String> titles = rowTexts(sheet.getRow(0));
            assertThat(titles).contains("Tỉnh/Thành").doesNotContain("Tỉnh/Thành (mã)");
            assertThat(rowTexts(sheet.getRow(1)).get(titles.indexOf("Tỉnh/Thành"))).isEqualTo("Hà Nội");
        }
    }

    // ===================== US6 — Mã kho có dấu chấm (spec 004) =====================

    @Test
    void codePattern_allowsDot_rejectsAccentAndSlash() {
        WarehouseDto valid = WarehouseDto.builder().code(" dk2.kv1 ").name("Điểm kho 2").whLevel("SITE").build();
        validator.normalize(valid);

        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> validator.validateCommon(valid));
        assertThat(valid.getCode()).isEqualTo("DK2.KV1");

        for (String code : List.of("ĐK2.KV1", "DK2/KV1")) {
            WarehouseDto invalid = WarehouseDto.builder().code(code).name("Điểm kho 2").whLevel("SITE").build();
            validator.normalize(invalid);
            assertThatThrownBy(() -> validator.validateCommon(invalid)).as(code)
                    .isInstanceOf(ValidationException.class)
                    .hasMessage("warehouse.validation.code.pattern");
        }
    }

    @Test
    void importSite_codeWithDot_added() throws Exception {
        Warehouse branch = Warehouse.builder().id(2L).code("CC-01").whLevel("BRANCH").status(1).build();
        when(repository.findByCode("CC-01")).thenReturn(Optional.of(branch));
        var captor = captureImportedRows();
        MockMultipartFile file = importFile("Điểm kho", List.of("Cấp", "Mã", "Mã cấp trên", "Tên"), List.of(
                List.of("Điểm kho", "dk2.kv1", "CC-01", "Điểm kho 2"),
                List.of("Điểm kho", "DK2/KV1", "CC-01", "Điểm kho 3")));

        WarehouseImportResult result = service.importExcel("SITE", file, true);

        assertThat(result.getAdded()).isEqualTo(1);
        assertThat(result.getSkipped()).isEqualTo(1);
        assertThat(captor.getValue().getCode()).isEqualTo("DK2.KV1");
    }

    // ===================== US8 — Nhà kho lồng Nhà kho (spec 004) =====================

    @Test
    void buildingParent_acceptsSiteOrBuilding_rejectsCompartment() {
        Warehouse site = Warehouse.builder().id(40L).parentId(2L).whLevel("SITE").status(1).build();
        Warehouse building = Warehouse.builder().id(50L).parentId(40L).whLevel("BUILDING").status(1).build();
        Warehouse compartment = Warehouse.builder().id(60L).parentId(50L).whLevel("COMPARTMENT").status(1).build();

        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> validator.validateChildOfParent("BUILDING", site));
        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> validator.validateChildOfParent("BUILDING", building));
        assertThatThrownBy(() -> validator.validateChildOfParent("BUILDING", compartment))
                .isInstanceOf(ValidationException.class)
                .hasMessage("warehouse.validation.level.mismatch");
        // Cấp khác giữ luật cấp cha liền trước
        assertThatThrownBy(() -> validator.validateChildOfParent("COMPARTMENT", site))
                .isInstanceOf(ValidationException.class)
                .hasMessage("warehouse.validation.level.mismatch");
    }

    @Test
    void addBuildingUnderBuilding_saved() {
        Warehouse parent = Warehouse.builder().id(50L).code("KHO_CHA").parentId(40L).whLevel("BUILDING").status(1).build();
        when(repository.findById(50L)).thenReturn(Optional.of(parent));
        stubSaveEcho(51L);
        WarehouseDto dto = WarehouseDto.builder().code("KHO_CON").name("Kho con").whLevel("BUILDING").parentId(50L)
                .structureType("Kho cuốn").buildArea(BigDecimal.TEN).techCondition("Tốt")
                .designCapacity(BigDecimal.TEN).usableCapacity(BigDecimal.ONE)
                .designCapacityArea(BigDecimal.TEN).usableCapacityArea(BigDecimal.ONE).build();

        WarehouseDto saved = service.addNewWarehouse(dto);

        assertThat(saved.getParentId()).isEqualTo(50L);
    }

    @Test
    void importBuildingUnderBuilding_added() throws Exception {
        Warehouse parent = Warehouse.builder().id(50L).code("KHO_CHA").parentId(40L).whLevel("BUILDING").status(1).build();
        when(repository.findByCode("KHO_CHA")).thenReturn(Optional.of(parent));
        var captor = captureImportedRows();
        List<String> headers = List.of("Cấp", "Mã", "Mã cấp trên", "Tên", "Loại kiến trúc", "Diện tích XD (m2)",
                "Tình trạng kỹ thuật", TL_DESIGN_WEIGHT, TL_DESIGN_AREA, TL_USABLE_WEIGHT, TL_USABLE_AREA);
        MockMultipartFile file = importFile("Nhà kho", headers, List.of(
                List.of("Nhà kho", "KHO_CON", "KHO_CHA", "Kho con", "Kho cuốn", "100", "Tốt", "10", "10", "5", "5")));

        WarehouseImportResult result = service.importExcel("BUILDING", file, true);

        assertThat(result.getErrors()).isEmpty();
        assertThat(captor.getValue().getParentId()).isEqualTo(50L);
    }

    @Test
    void importExcel_provinceByCodeOrName_savesSyncAreaName_unknownIsRowError() throws Exception {
        when(messageHelper.getMessage(eq("warehouse.import.province.unknown"), any())).thenReturn("TINH_KHONG_CO");
        when(messageHelper.getMessage(eq("warehouse.import.row.error"), any(), any()))
                .thenAnswer(i -> "Dòng " + i.getArgument(1) + ": " + i.getArgument(2));
        when(mapper.toWarehouseEntity(any(WarehouseDto.class))).thenAnswer(i -> {
            WarehouseDto d = i.getArgument(0);
            return Warehouse.builder().code(d.getCode()).name(d.getName()).whLevel(d.getWhLevel())
                    .province(d.getProvince()).status(1).build();
        });
        List<Warehouse> saved = new java.util.ArrayList<>();
        when(repository.save(any(Warehouse.class))).thenAnswer(i -> {
            saved.add(i.getArgument(0));
            return i.getArgument(0);
        });
        when(transactionManager.getTransaction(any(TransactionDefinition.class)))
                .thenAnswer(i -> new SimpleTransactionStatus());

        MockMultipartFile file;
        try (var workbook = new XSSFWorkbook(); var output = new ByteArrayOutputStream()) {
            var sheet = workbook.createSheet("Cục");
            var header = sheet.createRow(0);
            header.createCell(0).setCellValue("Cấp");
            header.createCell(1).setCellValue("Mã Cục");
            header.createCell(2).setCellValue("Tên Cục");
            header.createCell(3).setCellValue("Tỉnh/Thành (mã)");
            Object[][] rows = {{"CUC-A", "01"}, {"CUC-B", 1}, {"CUC-C", "TP Hồ Chí Minh"}, {"CUC-D", "99"}};
            for (int i = 0; i < rows.length; i++) {
                var row = sheet.createRow(i + 1);
                row.createCell(0).setCellValue("Cục");
                row.createCell(1).setCellValue((String) rows[i][0]);
                row.createCell(2).setCellValue("Kho " + rows[i][0]);
                if (rows[i][1] instanceof Integer n) row.createCell(3).setCellValue(n);
                else row.createCell(3).setCellValue((String) rows[i][1]);
            }
            workbook.write(output);
            file = new MockMultipartFile("file", "warehouse.xlsx",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", output.toByteArray());
        }

        WarehouseImportResult result = service.importExcel("DEPT", file, true);

        assertThat(result.getAdded()).isEqualTo(3);
        assertThat(result.getSkipped()).isEqualTo(1);
        assertThat(result.getErrors()).containsExactly("Dòng 5: TINH_KHONG_CO");
        assertThat(saved).extracting(Warehouse::getCode, Warehouse::getProvince).containsExactly(
                org.assertj.core.groups.Tuple.tuple("CUC-A", "Hà Nội"),
                org.assertj.core.groups.Tuple.tuple("CUC-B", "Hà Nội"),
                org.assertj.core.groups.Tuple.tuple("CUC-C", "TP. Hồ Chí Minh"));
        verify(messageHelper).getMessage("warehouse.import.province.unknown", "99");
    }

    private MockMultipartFile deptImportFile(String... codes) throws Exception {
        try (var workbook = new XSSFWorkbook(); var output = new ByteArrayOutputStream()) {
            var sheet = workbook.createSheet("Cục");
            var header = sheet.createRow(0);
            header.createCell(0).setCellValue("WH_LEVEL");
            header.createCell(1).setCellValue("CODE");
            header.createCell(2).setCellValue("NAME");
            for (int index = 0; index < codes.length; index++) {
                var row = sheet.createRow(index + 1);
                row.createCell(0).setCellValue("DEPT");
                row.createCell(1).setCellValue(codes[index]);
                row.createCell(2).setCellValue("Cục " + (index + 1));
            }
            workbook.write(output);
            return new MockMultipartFile(
                    "file", "warehouse.xlsx",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    output.toByteArray());
        }
    }

}
