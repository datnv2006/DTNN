package com.fis.configengine.service.impl;

import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.entity.DocTypeListCol;
import com.fis.configengine.dto.DocFieldOptionDto;
import com.fis.configengine.entity.DocType;
import com.fis.configengine.entity.DocTypeField;
import com.fis.configengine.repository.DocFieldKeyRepository;
import com.fis.configengine.repository.DocTypeFieldRepository;
import com.fis.configengine.repository.DocTypeListColRepository;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.configengine.service.DocFieldOptionService;
import com.fis.configengine.service.DocTypeConfigService;
import com.fis.configengine.service.DocTypePolicyService;
import com.fis.core.helper.MessageHelper;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class DocHeaderConfiguredExportTest {
    private final MessageHelper messages = mock(MessageHelper.class);

    @Test void exportsConfiguredColumnsAndComputedStatusWithSafeStringCellsAcrossBatches() throws Exception {
        when(messages.getMessage(anyString())).thenAnswer(call -> call.getArgument(0));
        var helper = new DocHeaderExcelHelper(messages);
        byte[] bytes;
        try (var export = helper.start(code -> code, List.of(
                new DocHeaderExcelHelper.ExportColumn("DOC_NO", "Số văn bản", 24),
                new DocHeaderExcelHelper.ExportColumn("CUSTOM_DATE", "Ngày ban hành", 20),
                new DocHeaderExcelHelper.ExportColumn("CUSTOM_TEXT", "Trích yếu", 60),
                new DocHeaderExcelHelper.ExportColumn("$STATUS", "Trạng thái thực hiện", 24)))) {
            var dto = DocHeaderDto.builder().docNo("QD-1").approvalStatus("DuThao").executionStatus("HoanThanh")
                    .attrs(Map.of("CUSTOM_DATE", "2026-10-21T12:00:00", "CUSTOM_TEXT", "=1+1")).build();
            export.append(List.of(dto)); export.append(List.of(dto)); bytes = export.finish();
        }
        try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            var sheet = workbook.getSheetAt(0);
            assertThat(sheet.getRow(0).getLastCellNum()).isEqualTo((short) 5);
            assertThat(sheet.getRow(0).getCell(1).getStringCellValue()).isEqualTo("Số văn bản");
            assertThat(sheet.getRow(1).getCell(1).getStringCellValue()).isEqualTo("QD-1");
            assertThat(sheet.getRow(1).getCell(2).getStringCellValue()).isEqualTo("21/10/2026");
            assertThat(sheet.getRow(1).getCell(3).getCellType()).isEqualTo(CellType.STRING);
            assertThat(sheet.getRow(1).getCell(3).getStringCellValue()).isEqualTo("=1+1");
            assertThat(sheet.getRow(1).getCell(4).getStringCellValue()).isEqualTo("executionStatus.HoanThanh");
            assertThat(sheet.getRow(2).getCell(0).getNumericCellValue()).isEqualTo(2);
        }
    }

    @Test void readsVisibleColumnsInConfiguredOrderAndAddsOnlyOneStatusColumn() {
        var service = mock(DocHeaderExportService.class, CALLS_REAL_METHODS);
        var repository = mock(DocTypeListColRepository.class);
        var configs = mock(DocTypeConfigService.class);
        ReflectionTestUtils.setField(service, "listColRepository", repository);
        ReflectionTestUtils.setField(service, "docTypeConfigService", configs);
        ReflectionTestUtils.setField(service, "messageHelper", messages);
        var config = new DocTypeConfigDto(); config.setCode("CUSTOM"); config.setRequireApproval(0);
        config.setLabelByFieldKey(Map.of("FIRST", "Nhãn mặc định"));
        when(configs.fetch("CUSTOM")).thenReturn(config);
        when(repository.findActiveByDocTypeCode("CUSTOM")).thenReturn(List.of(
                DocTypeListCol.builder().fieldKey("SECOND").label("Cột hai").sortOrder(2).isDefault(1).build(),
                DocTypeListCol.builder().fieldKey("HIDDEN").sortOrder(0).isDefault(0).build(),
                DocTypeListCol.builder().fieldKey("EXECUTION_STATUS").sortOrder(3).isDefault(1).build(),
                DocTypeListCol.builder().fieldKey("FIRST").sortOrder(1).isDefault(1).build()));
        List<DocHeaderExcelHelper.ExportColumn> columns = exportColumns(service, "CUSTOM", "EXPORT");
        assertThat(columns).extracting(DocHeaderExcelHelper.ExportColumn::fieldKey).containsExactly("FIRST", "SECOND", "$STATUS");
        assertThat(columns.getFirst().label()).isEqualTo("Nhãn mặc định");
        verify(messages).getMessage("businessMinutes.export.header.executionStatus");
    }

    /** Ngày xử lý (quy-uoc-ql-nk.md): ngay sau Trạng thái, chỉ danh sách nhập hàng — BCKQ dùng chung 2 chiều. */
    @Test void processedDateColumnFollowsStatusOnlyForImportLists() {
        var service = mock(DocHeaderExportService.class, CALLS_REAL_METHODS);
        var repository = mock(DocTypeListColRepository.class);
        var configs = mock(DocTypeConfigService.class);
        ReflectionTestUtils.setField(service, "listColRepository", repository);
        ReflectionTestUtils.setField(service, "docTypeConfigService", configs);
        ReflectionTestUtils.setField(service, "messageHelper", messages);
        var config = new DocTypeConfigDto(); config.setCode("BCKQ"); config.setRequireApproval(1);
        when(configs.fetch("BCKQ")).thenReturn(config);
        when(repository.findActiveByDocTypeCode("BCKQ")).thenReturn(List.of(
                DocTypeListCol.builder().fieldKey("DOC_NO").label("Số").sortOrder(1).isDefault(1).build(),
                DocTypeListCol.builder().fieldKey("PROCESSED_AT").label("Ngày xử lý").sortOrder(2).isDefault(1).build(),
                DocTypeListCol.builder().fieldKey("ABSTRACT").label("Trích yếu").sortOrder(3).isDefault(1).build()));
        List<DocHeaderExcelHelper.ExportColumn> imports = exportColumns(service, "BCKQ", "IMPORT");
        List<DocHeaderExcelHelper.ExportColumn> exports = exportColumns(service, "BCKQ", "EXPORT");
        assertThat(imports).extracting(DocHeaderExcelHelper.ExportColumn::fieldKey)
                .containsExactly("DOC_NO", "ABSTRACT", "$STATUS", "PROCESSED_AT");
        assertThat(exports).extracting(DocHeaderExcelHelper.ExportColumn::fieldKey).containsExactly("DOC_NO", "ABSTRACT", "$STATUS");
    }

    @Test void unconfiguredExportRetainsItsExistingDefaultColumns() throws Exception {
        when(messages.getMessage(anyString())).thenAnswer(call -> call.getArgument(0));
        byte[] bytes;
        try (var export = new DocHeaderExcelHelper(messages).start(code -> "Tên loại")) {
            export.append(List.of(DocHeaderDto.builder().docNo("BC-1").docTypeCode("BC").approvalStatus("DaDuyet").build()));
            bytes = export.finish();
        }
        try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            assertThat(workbook.getSheetAt(0).getRow(0).getLastCellNum()).isEqualTo((short) 7);
            assertThat(workbook.getSheetAt(0).getRow(1).getCell(6).getStringCellValue()).isEqualTo("businessMinutes.export.status.DaDuyet");
        }
    }

    @Test void headerColumnValuesAreLabelledAndNumberColumnsAreWrittenAsFormattedNumbers() throws Exception {
        when(messages.getMessage(anyString())).thenAnswer(call -> call.getArgument(0));
        var labeler = new DocHeaderExcelHelper.ValueLabeler() {
            @Override public String label(String key, String raw, Map<String, String> attrs) { return raw; }
            @Override public String labelHeaderValue(String key, String raw, Map<String, String> attrs) {
                return "INSPECTION_KIND".equals(key) && "0".equals(raw) ? "Trước khi nhập kho" : raw;
            }
        };
        byte[] bytes;
        try (var export = new DocHeaderExcelHelper(messages).start(code -> code, List.of(
                new DocHeaderExcelHelper.ExportColumn("INSPECTION_KIND", "Loại kiểm tra", 20),
                new DocHeaderExcelHelper.ExportColumn("QTY", "Khối lượng", 14, true),
                new DocHeaderExcelHelper.ExportColumn("AMOUNT", "Giá trị", 14, true),
                new DocHeaderExcelHelper.ExportColumn("LOT_CODE", "Mã lô", 14)), labeler)) {
            export.append(List.of(
                    DocHeaderDto.builder().inspectionKind("0").attrs(Map.of("QTY", "1234567", "AMOUNT", "12.5", "LOT_CODE", "007")).build(),
                    DocHeaderDto.builder().inspectionKind("0").attrs(Map.of("QTY", "abc", "LOT_CODE", "1")).build()));
            bytes = export.finish();
        }
        try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            var sheet = workbook.getSheetAt(0);
            assertThat(sheet.getRow(1).getCell(1).getStringCellValue()).isEqualTo("Trước khi nhập kho");
            var qty = sheet.getRow(1).getCell(2);
            assertThat(qty.getCellType()).isEqualTo(CellType.NUMERIC);
            assertThat(qty.getNumericCellValue()).isEqualTo(1234567d);
            assertThat(qty.getCellStyle().getDataFormatString()).isEqualTo("#,##0");
            var amount = sheet.getRow(1).getCell(3);
            assertThat(amount.getCellType()).isEqualTo(CellType.NUMERIC);
            assertThat(amount.getNumericCellValue()).isEqualTo(12.5d);
            assertThat(amount.getCellStyle().getDataFormatString()).isEqualTo("#,##0.######");
            // cột không khai NUMBER (mã lô "007") giữ chữ; ô NUMBER rỗng / không phải số giữ chữ như cũ
            assertThat(sheet.getRow(1).getCell(4).getCellType()).isEqualTo(CellType.STRING);
            assertThat(sheet.getRow(1).getCell(4).getStringCellValue()).isEqualTo("007");
            assertThat(sheet.getRow(2).getCell(2).getCellType()).isEqualTo(CellType.STRING);
            assertThat(sheet.getRow(2).getCell(2).getStringCellValue()).isEqualTo("abc");
            assertThat(sheet.getRow(2).getCell(3).getStringCellValue()).isEqualTo("—");
        }
    }

    @Test void numberColumnsAreFlaggedFromTheFieldDataTypeOnlyWhenExportNumericCellsIsOn() {
        var service = mock(DocHeaderExportService.class, CALLS_REAL_METHODS);
        var repository = mock(DocTypeListColRepository.class);
        var configs = mock(DocTypeConfigService.class);
        var policies = mock(DocTypePolicyService.class);
        when(policies.exportPolicy(any(), any())).thenReturn(new DocTypePolicyService.ExportPolicy(true, false, Set.of()));
        ReflectionTestUtils.setField(service, "listColRepository", repository);
        ReflectionTestUtils.setField(service, "docTypeConfigService", configs);
        ReflectionTestUtils.setField(service, "docTypePolicyService", policies);
        ReflectionTestUtils.setField(service, "messageHelper", messages);
        when(messages.getMessage(anyString())).thenAnswer(call -> call.getArgument(0));
        var config = new DocTypeConfigDto(); config.setCode("CUSTOM"); config.setRequireApproval(0);
        config.setDataTypeByFieldKey(Map.of("QTY", "NUMBER", "NAME", "TEXT"));
        when(configs.fetch("CUSTOM")).thenReturn(config);
        when(repository.findActiveByDocTypeCode("CUSTOM")).thenReturn(List.of(
                DocTypeListCol.builder().fieldKey("QTY").label("Khối lượng").sortOrder(1).isDefault(1).build(),
                DocTypeListCol.builder().fieldKey("NAME").label("Tên").sortOrder(2).isDefault(1).build()));
        List<DocHeaderExcelHelper.ExportColumn> columns = exportColumns(service, "CUSTOM", "EXPORT");
        assertThat(columns).extracting(DocHeaderExcelHelper.ExportColumn::numeric).containsExactly(true, false, false);
    }

    // ---------- review #1/#2: hành vi mới của file xuất chỉ bật bằng ACTION_POLICY ----------

    private DocHeaderExportService exportService(DocTypePolicyService.ExportPolicy policy, List<DocTypeListCol> cols, Map<String, String> types) {
        var service = mock(DocHeaderExportService.class, CALLS_REAL_METHODS);
        var repository = mock(DocTypeListColRepository.class);
        var configs = mock(DocTypeConfigService.class);
        var config = new DocTypeConfigDto(); config.setCode("CUSTOM"); config.setRequireApproval(0);
        config.setDataTypeByFieldKey(types);
        when(configs.fetch("CUSTOM")).thenReturn(config);
        when(repository.findActiveByDocTypeCode("CUSTOM")).thenReturn(cols);
        ReflectionTestUtils.setField(service, "listColRepository", repository);
        ReflectionTestUtils.setField(service, "docTypeConfigService", configs);
        ReflectionTestUtils.setField(service, "messageHelper", messages);
        if (policy != null) {
            var policies = mock(DocTypePolicyService.class);
            when(policies.exportPolicy(any(), any())).thenReturn(policy);
            ReflectionTestUtils.setField(service, "docTypePolicyService", policies);
        }
        when(messages.getMessage(anyString())).thenAnswer(call -> call.getArgument(0));
        return service;
    }

    private static List<DocTypeListCol> yearQtyCols() {
        return List.of(
                DocTypeListCol.builder().fieldKey("PLAN_YEAR").label("Năm kế hoạch").sortOrder(1).isDefault(1).build(),
                DocTypeListCol.builder().fieldKey("QTY").label("Khối lượng").sortOrder(2).isDefault(1).build(),
                DocTypeListCol.builder().fieldKey("AMOUNT").label("Giá trị").sortOrder(3).isDefault(1).build());
    }

    private byte[] write(List<DocHeaderExcelHelper.ExportColumn> columns, Map<String, String> attrs) {
        try (var export = new DocHeaderExcelHelper(messages).start(code -> code, columns)) {
            export.append(List.of(DocHeaderDto.builder().attrs(attrs).build()));
            return export.finish();
        }
    }

    @Test void withoutThePolicyEveryNumberColumnStaysTextSoPlanYearIsStill2026() throws Exception {
        var types = Map.of("PLAN_YEAR", "NUMBER", "QTY", "NUMBER", "AMOUNT", "NUMBER");
        for (var policy : new DocTypePolicyService.ExportPolicy[]{null, DocTypePolicyService.ExportPolicy.OFF}) {
            var service = exportService(policy, yearQtyCols(), types);
            List<DocHeaderExcelHelper.ExportColumn> columns = exportColumns(service, "CUSTOM", "EXPORT");
            assertThat(columns).extracting(DocHeaderExcelHelper.ExportColumn::numeric).containsExactly(false, false, false, false);
            try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(write(columns, Map.of("PLAN_YEAR", "2026", "QTY", "1500", "AMOUNT", "12.5"))))) {
                var row = workbook.getSheetAt(0).getRow(1);
                assertThat(row.getCell(1).getCellType()).isEqualTo(CellType.STRING);
                assertThat(row.getCell(1).getStringCellValue()).isEqualTo("2026");
                assertThat(row.getCell(2).getStringCellValue()).isEqualTo("1500");
                assertThat(row.getCell(3).getStringCellValue()).isEqualTo("12.5");
                // không phát sinh style số nào ⇒ đầu ra như trước !546
                assertThat(workbook.getNumCellStyles()).isLessThanOrEqualTo(3);
            }
        }
    }

    @Test void withExportNumericCellsQuantitiesGroupThousandsButYearsIdsAndPlainKeysDoNot() throws Exception {
        var types = Map.of("PLAN_YEAR", "NUMBER", "QTY", "NUMBER", "AMOUNT", "NUMBER", "LOT_ID", "NUMBER");
        var cols = new java.util.ArrayList<>(yearQtyCols());
        cols.add(DocTypeListCol.builder().fieldKey("LOT_ID").label("Lô").sortOrder(4).isDefault(1).build());
        var service = exportService(new DocTypePolicyService.ExportPolicy(true, false, Set.of("AMOUNT")), cols, types);
        List<DocHeaderExcelHelper.ExportColumn> columns = exportColumns(service, "CUSTOM", "EXPORT");
        assertThat(columns).extracting(DocHeaderExcelHelper.ExportColumn::numeric).containsExactly(true, true, true, true, false);
        assertThat(columns).extracting(DocHeaderExcelHelper.ExportColumn::plain).containsExactly(true, false, true, true, false);
        try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(write(columns,
                Map.of("PLAN_YEAR", "2026", "QTY", "1500", "AMOUNT", "12.5", "LOT_ID", "168"))))) {
            var row = workbook.getSheetAt(0).getRow(1);
            assertThat(row.getCell(1).getNumericCellValue()).isEqualTo(2026d);
            assertThat(row.getCell(1).getCellStyle().getDataFormatString()).isEqualTo("0");
            assertThat(row.getCell(2).getNumericCellValue()).isEqualTo(1500d);
            assertThat(row.getCell(2).getCellStyle().getDataFormatString()).isEqualTo("#,##0");
            assertThat(row.getCell(3).getCellStyle().getDataFormatString()).isEqualTo("0.######");
            assertThat(row.getCell(4).getCellStyle().getDataFormatString()).isEqualTo("0");
        }
    }

    private static List<DocHeaderExcelHelper.ExportColumn> exportColumns(DocHeaderExportService service, String code, String direction) {
        Map<String, String> listContext = DocListSearchResolver.listContext(direction, null, null);
        Object policy = ReflectionTestUtils.invokeMethod(service, "exportPolicy", code, listContext);
        return ReflectionTestUtils.invokeMethod(service, "exportColumns", code, direction, listContext, policy);
    }

    private DocHeaderExcelHelper.ValueLabeler labeler(DocTypePolicyService.ExportPolicy policy, DocFieldOptionService options) {
        var docTypes = mock(DocTypeRepository.class);
        var fields = mock(DocTypeFieldRepository.class);
        when(docTypes.findByCodeIgnoreCase("CUSTOM")).thenReturn(Optional.of(DocType.builder().docTypeId(9L).code("CUSTOM").build()));
        when(fields.findByDocTypeId(9L)).thenReturn(List.of(
                DocTypeField.builder().docTypeId(9L).fieldKey("INSPECTION_KIND").widget("SELECT").sourceKind("SQL").sourceRef("S").status(1).build()));
        var service = mock(DocHeaderExportService.class, CALLS_REAL_METHODS);
        ReflectionTestUtils.setField(service, "optionLabelResolver",
                new DocOptionLabelResolver(docTypes, fields, mock(DocFieldKeyRepository.class), options));
        return ReflectionTestUtils.invokeMethod(service, "exportLabeler", ((DocOptionLabelResolver) ReflectionTestUtils.getField(service, "optionLabelResolver")).open("CUSTOM"), policy);
    }

    @Test void headerColumnValuesAreLabelledOnlyWithExportHeaderLabelsAndSqlRunsOncePerDistinctParams() {
        var options = mock(DocFieldOptionService.class);
        when(options.getOptionsForLabel(any(), any(), eq("INSPECTION_KIND"), any()))
                .thenReturn(List.of(DocFieldOptionDto.builder().value("0").label("Trước khi nhập kho").build()));

        var off = labeler(DocTypePolicyService.ExportPolicy.OFF, options);
        assertThat(off.labelHeaderValue("INSPECTION_KIND", "0", Map.of())).isEqualTo("0");
        verifyNoInteractions(options);

        var on = labeler(new DocTypePolicyService.ExportPolicy(false, true, Set.of()), options);
        for (int i = 0; i < 50; i++) {
            assertThat(on.labelHeaderValue("INSPECTION_KIND", "0", Map.of("ROW", String.valueOf(i)))).isEqualTo("Trước khi nhập kho");
        }
        verify(options, times(1)).getOptionsForLabel(any(), any(), eq("INSPECTION_KIND"), any());

        var plain = labeler(new DocTypePolicyService.ExportPolicy(false, true, Set.of("INSPECTION_KIND")), options);
        assertThat(plain.labelHeaderValue("inspection_kind", "0", Map.of())).isEqualTo("0");
    }
}
