package com.fis.category.service.impl;

import com.fis.category.dto.GoodsAttributeAttachmentDto;
import com.fis.category.dto.GoodsAttributeDto;
import com.fis.category.dto.GoodsAttributeImportResultDto;
import com.fis.category.dto.GoodsAttributeValueDto;
import com.fis.category.entity.Document;
import com.fis.category.entity.DocumentFile;
import com.fis.category.entity.Goods;
import com.fis.category.entity.GoodsCategory;
import com.fis.category.entity.GoodsAttribute;
import com.fis.category.entity.GoodsAttributeValue;
import com.fis.category.model.mapper.GoodsAttributeMapper;
import com.fis.category.repository.*;
import com.fis.category.model.request.GoodsAttributeFilterRequest;
import com.fis.common.enums.SortDirection;
import com.fis.common.model.SortField;
import com.fis.common.model.request.SearchRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import com.fis.core.helper.MessageHelper;
import com.fis.file.service.FileStorageManager;
import jakarta.validation.ValidationException;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.LocalDateTime;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GoodsAttributeServiceImplTest {

    @Mock
    private GoodsAttributeRepository goodsAttributeRepository;

    @Mock
    private GoodsAttributeMapper goodsAttributeMapper;

    @Mock
    private GoodsAttributeValueRepository goodsAttributeValueRepository;

    @Mock
    private GoodsCategoryRepository goodsCategoryRepository;

    @Mock
    private GoodsAttributeImportRowService goodsAttributeImportRowService;

    @Mock
    private DocumentRepository documentRepository;

    @Mock
    private DocumentFileRepository documentFileRepository;

    @Mock
    private DocumentLinkRepository documentLinkRepository;

    @Mock
    private FileStorageManager fileStorageManager;

    @Mock
    private MessageHelper messageHelper;

    @Mock
    private GoodsRepository goodsRepository;

    private GoodsAttributeServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new GoodsAttributeServiceImpl(
                messageHelper,
                goodsAttributeMapper,
                goodsAttributeValueRepository,
                goodsCategoryRepository,
                goodsAttributeImportRowService,
                documentRepository,
                documentFileRepository,
                documentLinkRepository,
                fileStorageManager,
                goodsRepository
        );
        ReflectionTestUtils.setField(service, "repo", goodsAttributeRepository);

        lenient().when(messageHelper.getMessage(anyString())).thenAnswer(inv -> {
            String key = inv.getArgument(0);
            return switch (key) {
                case "goodsAttribute.field.code" -> "Mã thuộc tính";
                case "goodsAttribute.field.name" -> "Tên thuộc tính";
                case "goodsAttribute.field.dataType" -> "Kiểu dữ liệu";
                case "goodsAttribute.field.valueList" -> "Danh sách giá trị";
                case "goodsAttribute.field.measureUnit" -> "Đơn vị đo";
                case "goodsAttribute.field.goodsCategory" -> "Loại hàng hóa áp dụng";
                case "goodsAttribute.field.status" -> "Trạng thái";
                case "goodsAttribute.field.description" -> "Mô tả";
                case "goodsAttribute.field.isRequired" -> "Bắt buộc";
                case "goodsAttribute.field.isSystem" -> "Thuộc tính hệ thống";
                case "goodsAttribute.field.updatedAt" -> "Ngày cập nhật";
                case "goodsAttribute.field.updatedBy" -> "Người cập nhật";
                case "goodsAttribute.status.active" -> "Hiệu lực";
                case "goodsAttribute.status.inactive" -> "Hết hiệu lực";
                case "goodsAttribute.common.yes" -> "Có";
                case "goodsAttribute.common.no" -> "Không";
                case "goodsAttribute.goodsCategory.all" -> "Tất cả loại hàng";
                case "goodsAttribute.dataType.dropdown" -> "Danh sách (chọn 1)";
                case "goodsAttribute.dataType.multiselect" -> "Danh sách (chọn nhiều)";
                case "goodsAttribute.dataType.checklist" -> "Checklistbox";
                case "goodsAttribute.dataType.number" -> "Số";
                case "goodsAttribute.dataType.text" -> "Chuỗi";
                case "goodsAttribute.template.sheetName" -> "Mau_nhap";
                case "goodsAttribute.template.sample1.name" -> "Màu sắc mẫu";
                case "goodsAttribute.template.sample1.desc" -> "Mô tả mẫu";
                case "goodsAttribute.template.sample1.valueList" -> "DO:Đỏ; XANH:Xanh; VANG:Vàng;";
                case "goodsAttribute.template.sample2.name" -> "Độ ẩm tiêu chuẩn";
                case "goodsAttribute.template.sample2.goodsCategory" -> "Lương thực";
                case "goodsAttribute.template.sample2.desc" -> "Mô tả gạo";
                case "goodsAttribute.import.log.header" -> "Kết quả import";
                case "goodsAttribute.import.log.successCreated" -> "Thành công";
                case "goodsAttribute.import.log.successUpdated" -> "Thành công (Cập nhật)";
                case "goodsAttribute.validation.code.required" -> "Mã thuộc tính không được để trống";
                case "goodsAttribute.validation.name.required" -> "Tên thuộc tính không được để trống";
                case "goodsAttribute.validation.dataType.required" -> "Kiểu dữ liệu không được để trống";
                case "goodsAttribute.validation.valueList.required" -> "Thuộc tính dạng danh sách bắt buộc phải khai báo danh sách giá trị";
                default -> key;
            };
        });

        lenient().when(messageHelper.getMessage(anyString(), any())).thenAnswer(inv -> {
            String key = inv.getArgument(0);
            Object[] args = inv.getArguments();
            if ("goodsAttribute.validation.code.maxLength".equals(key)) {
                return "Mã thuộc tính không được vượt quá " + args[1] + " ký tự";
            }
            if ("goodsAttribute.import.log.errorPrefix".equals(key)) {
                return "Lỗi: " + args[1];
            }
            if ("goodsAttribute.validation.valueList.missingColon".equals(key)) {
                return "Giá trị '" + args[1] + "' không đúng định dạng mã:tên";
            }
            if ("goodsAttribute.validation.valueList.codeEmpty".equals(key)) {
                return "Mã giá trị trong cặp '" + args[1] + "' không được để trống";
            }
            if ("goodsAttribute.validation.valueList.codeDuplicate".equals(key)) {
                return "Mã giá trị '" + args[1] + "' bị trùng lặp trong danh sách";
            }
            if ("goodsAttribute.validation.valueList.labelEmpty".equals(key)) {
                return "Tên giá trị trong cặp '" + args[1] + "' không được để trống";
            }
            return key;
        });

        lenient().when(messageHelper.getMessage(anyString(), any(), any())).thenAnswer(inv -> {
            String key = inv.getArgument(0);
            Object[] args = inv.getArguments();
            if ("goodsAttribute.validation.valueList.codeMaxLength".equals(key)) {
                return "Mã giá trị '" + args[1] + "' không được vượt quá " + args[2] + " ký tự";
            }
            if ("goodsAttribute.validation.valueList.labelMaxLength".equals(key)) {
                return "Tên giá trị '" + args[1] + "' không được vượt quá " + args[2] + " ký tự";
            }
            return key;
        });

        lenient().when(messageHelper.getMessage(anyString(), any(), any(), any())).thenAnswer(inv -> {
            String key = inv.getArgument(0);
            Object[] args = inv.getArguments();
            if ("goodsAttribute.import.log.rowDetail".equals(key)) {
                return "Dòng " + args[1] + (args[2] != null ? args[2] : "") + ": " + args[3];
            }
            return key;
        });
    }

    private byte[] createSampleExcel(String[][] rows) throws Exception {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Sheet1");
            for (int r = 0; r < rows.length; r++) {
                Row row = sheet.createRow(r);
                for (int c = 0; c < rows[r].length; c++) {
                    row.createCell(c).setCellValue(rows[r][c]);
                }
            }
            workbook.write(out);
            return out.toByteArray();
        }
    }

    /**
     * DTNN_2026_PM-153: ma thuoc tinh toi da 50 (DB VARCHAR2(50)).
     * Duong create/update di qua validateCommon() — truoc day van chan o 30 nen
     * nguoi dung khong nhap noi 50 du FE va DB da cho phep.
     */
    @Test
    void addNewGoodsAttribute_codeLength50_isAccepted_but51_isRejected() {
        GoodsAttributeDto at50 = GoodsAttributeDto.builder()
                .attributeCode("A".repeat(50))
                .attributeName("Thuoc tinh 50 ky tu")
                .dataType("So")
                .build();

        // 50 ky tu phai QUA duoc validateCommon. Mock trong test nay khong dung du
        // nhanh luu nen no se nga o buoc sau — mien la KHONG phai ValidationException,
        // tuc luat do dai da cho qua.
        assertThatThrownBy(() -> service.addNewGoodsAttribute(at50))
                .isNotInstanceOf(ValidationException.class);

        GoodsAttributeDto at51 = GoodsAttributeDto.builder()
                .attributeCode("A".repeat(51))
                .attributeName("Thuoc tinh 51 ky tu")
                .dataType("So")
                .build();

        assertThatThrownBy(() -> service.addNewGoodsAttribute(at51))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("50");
    }

    @Test
    void importExcel_nullOrEmptyFile_throwsValidationException() {
        when(messageHelper.getMessage(anyString())).thenReturn("File không được để trống");

        assertThatThrownBy(() -> service.importExcel(null))
                .isInstanceOf(ValidationException.class);

        MockMultipartFile emptyFile = new MockMultipartFile("file", "test.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", new byte[0]);
        assertThatThrownBy(() -> service.importExcel(emptyFile))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void importExcel_allValidRows_insertsWithSequentialSortOrder() throws Exception {
        String[][] excelData = {
                {"Mã thuộc tính", "Tên thuộc tính", "Kiểu dữ liệu", "Danh sách giá trị", "Đơn vị đo", "Trạng thái"},
                {"TT_SO", "Thuộc tính số", "Số", "", "kg", "Hiệu lực"},
                {"TT_LIST", "Thuộc tính danh sách", "Danh sách (chọn 1)", "RED:Màu đỏ; BLUE:Màu xanh; GREEN:Màu lục;", "", "Hiệu lực"}
        };
        byte[] bytes = createSampleExcel(excelData);
        MockMultipartFile file = new MockMultipartFile("file", "test.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", bytes);

        when(goodsAttributeRepository.findByAttributeCode("TT_SO")).thenReturn(Optional.empty());
        when(goodsAttributeRepository.findByAttributeCode("TT_LIST")).thenReturn(Optional.empty());

        when(goodsAttributeImportRowService.saveImportRow(any(GoodsAttribute.class), anyList(), anyBoolean()))
                .thenAnswer(inv -> inv.getArgument(0));
        when(goodsAttributeMapper.toDto(any(GoodsAttribute.class))).thenReturn(new GoodsAttributeDto());

        GoodsAttributeImportResultDto result = service.importExcel(file);

        assertThat(result.getTotalRows()).isEqualTo(2);
        assertThat(result.getSuccessCount()).isEqualTo(2);
        assertThat(result.getErrorCount()).isZero();
        assertThat(result.getErrorDetails()).isEmpty();

        // Kiểm tra tham số truyền vào saveImportRow cho dòng 2 (kiểu danh sách)
        ArgumentCaptor<List<GoodsAttributeValue>> valuesCaptor = ArgumentCaptor.forClass(List.class);
        verify(goodsAttributeImportRowService, times(2))
                .saveImportRow(any(GoodsAttribute.class), valuesCaptor.capture(), anyBoolean());

        List<List<GoodsAttributeValue>> capturedValueLists = valuesCaptor.getAllValues();
        List<GoodsAttributeValue> listTypeValues = capturedValueLists.get(1);

        assertThat(listTypeValues).hasSize(3);
        assertThat(listTypeValues.get(0).getValueCode()).isEqualTo("RED");
        assertThat(listTypeValues.get(0).getValueLabel()).isEqualTo("Màu đỏ");
        assertThat(listTypeValues.get(0).getSortOrder()).isEqualTo(1);

        assertThat(listTypeValues.get(1).getValueCode()).isEqualTo("BLUE");
        assertThat(listTypeValues.get(1).getValueLabel()).isEqualTo("Màu xanh");
        assertThat(listTypeValues.get(1).getSortOrder()).isEqualTo(2);

        assertThat(listTypeValues.get(2).getValueCode()).isEqualTo("GREEN");
        assertThat(listTypeValues.get(2).getValueLabel()).isEqualTo("Màu lục");
        assertThat(listTypeValues.get(2).getSortOrder()).isEqualTo(3);
    }

    @Test
    void importExcel_valueListValidationErrors_capturedInLog() throws Exception {
        String[][] excelData = {
                {"Mã thuộc tính", "Tên thuộc tính", "Kiểu dữ liệu", "Danh sách giá trị"},
                // Dòng 1: kiểu danh sách nhưng để trống giá trị
                {"TT_EMPTY_VAL", "Chọn 1 thiếu giá trị", "Dropdown", ""},
                // Dòng 2: thiếu dấu hai chấm
                {"TT_NO_COLON", "Thiếu hai chấm", "Multiselect", "ABC; DEF"},
                // Dòng 3: trùng mã giá trị
                {"TT_DUP_CODE", "Trùng mã giá trị", "Checklistbox", "CODE1:Nhãn 1; code1:Nhãn 2"},
                // Dòng 4: mã giá trị quá 100 ký tự (danh-muc-thuoc-tinh-hh.md 20/10: mỗi ô ≤ 100; trước là 50)
                {"TT_LONG_CODE", "Mã quá dài", "Dropdown", "M".repeat(101) + ":Nhãn"}
        };
        byte[] bytes = createSampleExcel(excelData);
        MockMultipartFile file = new MockMultipartFile("file", "test.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", bytes);

        GoodsAttributeImportResultDto result = service.importExcel(file);

        assertThat(result.getTotalRows()).isEqualTo(4);
        assertThat(result.getSuccessCount()).isZero();
        assertThat(result.getErrorCount()).isEqualTo(4);
        assertThat(result.getErrorDetails()).hasSize(4);

        verify(goodsAttributeImportRowService, never())
                .saveImportRow(any(GoodsAttribute.class), anyList(), anyBoolean());
    }

    @Test
    void exportExcel_containsValueListColumnAndFormattedData() throws Exception {
        GoodsAttributeDto dtoDropdown = GoodsAttributeDto.builder()
                .id(10L)
                .attributeCode("TT_DROP")
                .attributeName("Thuộc tính dropdown")
                .dataType("DROPDOWN")
                .status(1)
                .build();

        GoodsAttributeDto dtoNumber = GoodsAttributeDto.builder()
                .id(20L)
                .attributeCode("TT_NUM")
                .attributeName("Thuộc tính số")
                .dataType("NUMBER")
                .measureUnit("kg")
                .status(1)
                .build();

        GoodsAttributeValue val1 = GoodsAttributeValue.builder()
                .attributeId(10L)
                .valueCode("OP1")
                .valueLabel("Lựa chọn 1")
                .sortOrder(1)
                .build();
        GoodsAttributeValue val2 = GoodsAttributeValue.builder()
                .attributeId(10L)
                .valueCode("OP2")
                .valueLabel("Lựa chọn 2")
                .sortOrder(2)
                .build();

        when(goodsAttributeValueRepository.findByAttributeIdInAndStatusOrderBySortOrderAsc(List.of(10L), 1))
                .thenReturn(List.of(val1, val2));
        when(goodsAttributeMapper.toValueDtos(anyList())).thenReturn(List.of(
                GoodsAttributeValueDto.builder().valueCode("OP1").valueLabel("Lựa chọn 1").build(),
                GoodsAttributeValueDto.builder().valueCode("OP2").valueLabel("Lựa chọn 2").build()
        ));

        byte[] excelBytes = service.exportToExcel(List.of(dtoDropdown, dtoNumber));
        assertThat(excelBytes).isNotEmpty();

        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(excelBytes))) {
            Sheet sheet = wb.getSheetAt(0);
            Row header = sheet.getRow(0);
            // Header cột 3 phải là "Danh sách giá trị"
            assertThat(header.getCell(3).getStringCellValue()).isEqualTo("Danh sách giá trị");

            // Dòng 1 (dropdown) phải chứa OP1:Lựa chọn 1; OP2:Lựa chọn 2;
            Row row1 = sheet.getRow(1);
            assertThat(row1.getCell(3).getStringCellValue()).isEqualTo("OP1:Lựa chọn 1; OP2:Lựa chọn 2;");

            // Dòng 2 (number) phải rỗng ở cột 3
            Row row2 = sheet.getRow(2);
            assertThat(row2.getCell(3).getStringCellValue()).isEmpty();
        }
    }

    /**
     * DTNN_2026_PM-145: file Excel xuất ra phải có thêm 2 cột "Ngày cập nhật" / "Người cập nhật".
     *
     * <p>Hai cột này đã bị ẩn khỏi lưới ở DTNN_2026_PM-141 nên file xuất là nơi duy nhất còn tra
     * được ai sửa, sửa lúc nào. Ngày theo BR7: `dd/MM/yyyy`, chỉ ngày, không giờ. Bản ghi chưa
     * từng sửa thì để TRỐNG, không in `null`.</p>
     */
    @Test
    void exportExcel_containsUpdatedAtAndUpdatedByColumns() throws Exception {
        GoodsAttributeDto dtoUpdated = GoodsAttributeDto.builder()
                .id(30L)
                .attributeCode("TT_AUDIT")
                .attributeName("Thuộc tính có vết sửa")
                .dataType("TEXT")
                .status(1)
                .updatedAt(LocalDateTime.of(2026, 9, 19, 17, 2, 10))
                .updatedBy("admin_dtnn")
                .build();

        GoodsAttributeDto dtoNeverUpdated = GoodsAttributeDto.builder()
                .id(31L)
                .attributeCode("TT_NO_AUDIT")
                .attributeName("Thuộc tính chưa sửa lần nào")
                .dataType("TEXT")
                .status(1)
                .build();

        byte[] excelBytes = service.exportToExcel(List.of(dtoUpdated, dtoNeverUpdated));
        assertThat(excelBytes).isNotEmpty();

        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(excelBytes))) {
            Sheet sheet = wb.getSheetAt(0);

            Row header = sheet.getRow(0);
            assertThat(header.getCell(10).getStringCellValue()).isEqualTo("Ngày cập nhật");
            assertThat(header.getCell(11).getStringCellValue()).isEqualTo("Người cập nhật");
            // Không còn cột "Quản lý serial" (BA 12/10): Thuộc tính hệ thống đứng ngay sau Bắt buộc.
            assertThat(header.getCell(8).getStringCellValue()).isEqualTo("Bắt buộc");
            assertThat(header.getCell(9).getStringCellValue()).isEqualTo("Thuộc tính hệ thống");

            // Chỉ ngày, KHÔNG kèm giờ — 17:02:10 phải bị bỏ.
            Row row1 = sheet.getRow(1);
            assertThat(row1.getCell(10).getStringCellValue()).isEqualTo("19/09/2026");
            assertThat(row1.getCell(11).getStringCellValue()).isEqualTo("admin_dtnn");

            Row row2 = sheet.getRow(2);
            assertThat(row2.getCell(10).getStringCellValue()).isEmpty();
            assertThat(row2.getCell(11).getStringCellValue()).isEmpty();
        }
    }

    @Test
    void generateTemplateExcel_containsValueListHeaderAndSampleData() throws Exception {
        byte[] templateBytes = service.generateTemplateExcel();
        assertThat(templateBytes).isNotEmpty();

        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(templateBytes))) {
            Sheet sheet = wb.getSheetAt(0);
            Row header = sheet.getRow(0);
            assertThat(header.getCell(3).getStringCellValue()).isEqualTo("Danh sách giá trị");

            // Dòng mẫu 1 (Dropdown) phải có dữ liệu mẫu
            Row sample1 = sheet.getRow(1);
            assertThat(sample1.getCell(3).getStringCellValue()).isEqualTo("DO:Đỏ; XANH:Xanh; VANG:Vàng;");

            // Dòng mẫu 2 (Number) phải rỗng ở cột này
            Row sample2 = sheet.getRow(2);
            assertThat(sample2.getCell(3).getStringCellValue()).isEmpty();
        }
    }

    // --- Ô "Tên hàng" cascade theo Loại hàng hóa áp dụng (thuoc-tinh-hh-vttb.md, 01/10) ---

    private GoodsAttributeDto goodsScopedDto(Long categoryId, Long goodsId) {
        return GoodsAttributeDto.builder()
                .attributeCode("TT_TEN_HANG")
                .attributeName("Thuoc tinh theo ten hang")
                .dataType("So")
                .goodsCategoryId(categoryId)
                .goodsId(goodsId)
                .build();
    }

    private void stubSavePath() {
        when(goodsAttributeMapper.toEntity(any(GoodsAttributeDto.class))).thenAnswer(inv -> new GoodsAttribute());
        lenient().when(goodsAttributeRepository.save(any(GoodsAttribute.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(goodsAttributeMapper.toDto(any(GoodsAttribute.class))).thenAnswer(inv -> {
            GoodsAttribute e = inv.getArgument(0);
            return GoodsAttributeDto.builder().goodsId(e.getGoodsId()).build();
        });
    }

    @Test
    void addNewGoodsAttribute_goodsOfSelectedCategory_savesGoodsIdAndReturnsGoodsName() {
        stubSavePath();
        when(goodsRepository.findById(5L)).thenReturn(Optional.of(
                Goods.builder().goodsId(5L).goodsName("Gao te").goodsCategoryId(1L).build()));

        GoodsAttributeDto result = service.addNewGoodsAttribute(goodsScopedDto(1L, 5L));

        ArgumentCaptor<GoodsAttribute> saved = ArgumentCaptor.forClass(GoodsAttribute.class);
        verify(goodsAttributeRepository).save(saved.capture());
        assertThat(saved.getValue().getGoodsId()).isEqualTo(5L);
        assertThat(result.getGoodsName()).isEqualTo("Gao te");
    }

    @Test
    void addNewGoodsAttribute_goodsOfOtherCategory_isRejected() {
        when(goodsAttributeMapper.toEntity(any(GoodsAttributeDto.class))).thenAnswer(inv -> new GoodsAttribute());
        when(goodsRepository.findById(5L)).thenReturn(Optional.of(
                Goods.builder().goodsId(5L).goodsName("Gao te").goodsCategoryId(2L).build()));

        GoodsAttributeDto dto = goodsScopedDto(1L, 5L);
        assertThatThrownBy(() -> service.addNewGoodsAttribute(dto))
                .isInstanceOf(ValidationException.class);
        verify(goodsAttributeRepository, never()).save(any());
    }

    @Test
    void addNewGoodsAttribute_goodsIdZeroMeansAll_savesNullGoodsId() {
        stubSavePath();

        service.addNewGoodsAttribute(goodsScopedDto(null, 0L));

        ArgumentCaptor<GoodsAttribute> saved = ArgumentCaptor.forClass(GoodsAttribute.class);
        verify(goodsAttributeRepository).save(saved.capture());
        assertThat(saved.getValue().getGoodsId()).isNull();
        verifyNoInteractions(goodsRepository);
    }

    // --- Quy cách/chủng loại (cấp 3) — thuoc-tinh-hh.md dòng 50-51, md 11/10 ---

    private static Goods level2(long id, long categoryId, String name) {
        return Goods.builder().goodsId(id).goodsName(name).goodsCategoryId(categoryId).build();
    }

    private static Goods level3(long id, long parentId, long categoryId, String name) {
        return Goods.builder().goodsId(id).parentId(parentId).goodsName(name).goodsCategoryId(categoryId).build();
    }

    private GoodsAttributeDto specScopedDto(Long categoryId, Long goodsId, Long specGoodsId) {
        GoodsAttributeDto dto = goodsScopedDto(categoryId, goodsId);
        dto.setSpecGoodsId(specGoodsId);
        return dto;
    }

    @Test
    void addNewGoodsAttribute_withSpec_savesSpecAsGoodsIdAndSplitsResult() {
        stubSavePath();
        when(goodsRepository.findById(5L)).thenReturn(Optional.of(level2(5L, 1L, "Gao")));
        when(goodsRepository.findById(50L)).thenReturn(Optional.of(level3(50L, 5L, 1L, "Gao tam thom")));

        GoodsAttributeDto result = service.addNewGoodsAttribute(specScopedDto(1L, 5L, 50L));

        ArgumentCaptor<GoodsAttribute> saved = ArgumentCaptor.forClass(GoodsAttribute.class);
        verify(goodsAttributeRepository).save(saved.capture());
        assertThat(saved.getValue().getGoodsId()).isEqualTo(50L);
        assertThat(result.getGoodsId()).isEqualTo(5L);
        assertThat(result.getGoodsName()).isEqualTo("Gao");
        assertThat(result.getSpecGoodsId()).isEqualTo(50L);
        assertThat(result.getSpecGoodsName()).isEqualTo("Gao tam thom");
    }

    @Test
    void addNewGoodsAttribute_onlyGoods_savesLevel2AndNoSpec() {
        stubSavePath();
        when(goodsRepository.findById(5L)).thenReturn(Optional.of(level2(5L, 1L, "Gao")));

        GoodsAttributeDto result = service.addNewGoodsAttribute(specScopedDto(1L, 5L, 0L));

        ArgumentCaptor<GoodsAttribute> saved = ArgumentCaptor.forClass(GoodsAttribute.class);
        verify(goodsAttributeRepository).save(saved.capture());
        assertThat(saved.getValue().getGoodsId()).isEqualTo(5L);
        assertThat(result.getSpecGoodsId()).isNull();
        assertThat(result.getGoodsName()).isEqualTo("Gao");
    }

    @Test
    void addNewGoodsAttribute_specOfOtherGoods_isRejected() {
        when(goodsAttributeMapper.toEntity(any(GoodsAttributeDto.class))).thenAnswer(inv -> new GoodsAttribute());
        when(goodsRepository.findById(5L)).thenReturn(Optional.of(level2(5L, 1L, "Gao")));
        when(goodsRepository.findById(60L)).thenReturn(Optional.of(level3(60L, 6L, 1L, "Ngo hat")));
        when(messageHelper.getMessage(eq("goodsAttribute.validation.specGoods.parentMismatch"), any(), any()))
                .thenReturn("Quy cách không thuộc Tên hàng");

        GoodsAttributeDto dto = specScopedDto(1L, 5L, 60L);
        assertThatThrownBy(() -> service.addNewGoodsAttribute(dto))
                .isInstanceOf(ValidationException.class)
                .hasMessage("Quy cách không thuộc Tên hàng");
        verify(goodsAttributeRepository, never()).save(any());
    }

    @Test
    void addNewGoodsAttribute_specWithoutGoods_isRejected() {
        when(goodsAttributeMapper.toEntity(any(GoodsAttributeDto.class))).thenAnswer(inv -> new GoodsAttribute());
        when(messageHelper.getMessage("goodsAttribute.validation.specGoods.goodsRequired")).thenReturn("Chọn Tên hàng trước");

        GoodsAttributeDto dto = specScopedDto(1L, null, 50L);
        assertThatThrownBy(() -> service.addNewGoodsAttribute(dto))
                .isInstanceOf(ValidationException.class)
                .hasMessage("Chọn Tên hàng trước");
        verify(goodsAttributeRepository, never()).save(any());
    }

    @Test
    void addNewGoodsAttribute_specNotFound_isRejected() {
        when(goodsAttributeMapper.toEntity(any(GoodsAttributeDto.class))).thenAnswer(inv -> new GoodsAttribute());
        when(goodsRepository.findById(5L)).thenReturn(Optional.of(level2(5L, 1L, "Gao")));
        when(goodsRepository.findById(50L)).thenReturn(Optional.empty());

        GoodsAttributeDto dto = specScopedDto(1L, 5L, 50L);
        assertThatThrownBy(() -> service.addNewGoodsAttribute(dto)).isInstanceOf(ValidationException.class);
        verify(goodsAttributeRepository, never()).save(any());
    }

    @Test
    void searchGoodsAttributes_level3Stored_isSplitIntoGoodsAndSpec_withBatchLoad() {
        GoodsAttribute withSpec = GoodsAttribute.builder().id(1L).attributeCode("A1").goodsId(50L).status(1).build();
        GoodsAttribute onlyGoods = GoodsAttribute.builder().id(2L).attributeCode("A2").goodsId(5L).status(1).build();
        GoodsAttribute all = GoodsAttribute.builder().id(3L).attributeCode("A3").status(1).build();
        when(goodsAttributeRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of(withSpec, onlyGoods, all)));
        when(goodsAttributeMapper.toDto(any(GoodsAttribute.class))).thenAnswer(inv -> {
            GoodsAttribute e = inv.getArgument(0);
            return GoodsAttributeDto.builder().id(e.getId()).goodsId(e.getGoodsId()).build();
        });
        when(goodsRepository.findAllById(any())).thenAnswer(inv -> {
            Set<Long> ids = new HashSet<>();
            ((Iterable<Long>) inv.getArgument(0)).forEach(ids::add);
            List<Goods> out = new ArrayList<>();
            if (ids.contains(50L)) out.add(level3(50L, 5L, 1L, "Gao tam thom"));
            if (ids.contains(5L)) out.add(level2(5L, 1L, "Gao"));
            return out;
        });

        List<GoodsAttributeDto> content = service.searchGoodsAttributes(new SearchRequest<>()).getContent();

        assertThat(content.get(0).getGoodsId()).isEqualTo(5L);
        assertThat(content.get(0).getGoodsName()).isEqualTo("Gao");
        assertThat(content.get(0).getSpecGoodsId()).isEqualTo(50L);
        assertThat(content.get(0).getSpecGoodsName()).isEqualTo("Gao tam thom");
        assertThat(content.get(1).getGoodsId()).isEqualTo(5L);
        assertThat(content.get(1).getSpecGoodsId()).isNull();
        assertThat(content.get(2).getGoodsId()).isNull();
        // Nạp theo lô: 1 lần cho id lưu (50, 5) + tối đa 1 lần cho cha còn thiếu — không N+1.
        verify(goodsRepository, times(1)).findAllById(any());
        verify(goodsRepository, never()).findById(any());
    }

    @Test
    void goodsAttributeDto_hasNoManageSerial_andHasSpecFields() {
        assertThat(Arrays.stream(GoodsAttributeDto.class.getDeclaredFields()).map(java.lang.reflect.Field::getName))
                .doesNotContain("manageSerial")
                .contains("specGoodsId", "specGoodsName");
    }

    @Test
    void updateGoodsAttribute_keepsStatusWhenDtoStatusNull() {
        GoodsAttribute existing = GoodsAttribute.builder().id(9L).attributeCode("TT_X").status(1).build();
        when(goodsAttributeRepository.findById(9L)).thenReturn(Optional.of(existing));
        when(goodsAttributeRepository.save(any(GoodsAttribute.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(goodsAttributeMapper.toDto(any(GoodsAttribute.class))).thenReturn(new GoodsAttributeDto());
        GoodsAttributeDto dto = goodsScopedDto(null, null);
        dto.setId(9L);
        dto.setAttributeCode("TT_X");
        dto.setStatus(null);

        service.updateGoodsAttribute(dto);

        assertThat(existing.getStatus()).isEqualTo(1);
    }

    @Test
    void getAttributesByGoodsCategoryId_ReturnsCategoryAttributesAndActiveValueLists() {
        GoodsAttribute dropdownAttribute = GoodsAttribute.builder()
                .id(31L)
                .dataType("DROPDOWN")
                .goodsCategoryId(10L)
                .isRequired(1)
                .build();
        GoodsAttribute textAttribute = GoodsAttribute.builder()
                .id(32L)
                .dataType("TEXT")
                .goodsCategoryId(10L)
                .build();
        GoodsAttributeValue activeValue = GoodsAttributeValue.builder()
                .id(41L)
                .attributeId(31L)
                .valueCode("A")
                .valueLabel("Alpha")
                .build();
        GoodsAttributeDto dropdownDto = new GoodsAttributeDto();
        dropdownDto.setId(31L);
        GoodsAttributeDto textDto = new GoodsAttributeDto();
        textDto.setId(32L);
        GoodsAttributeValueDto activeValueDto = new GoodsAttributeValueDto();
        when(goodsAttributeRepository.findApplicableAttributes(10L, null, null, 1))
                .thenReturn(List.of(dropdownAttribute, textAttribute));
        when(goodsAttributeMapper.toDto(dropdownAttribute)).thenReturn(dropdownDto);
        when(goodsAttributeMapper.toDto(textAttribute)).thenReturn(textDto);
        when(goodsAttributeValueRepository.findByAttributeIdInAndStatusOrderBySortOrderAsc(List.of(31L), 1))
                .thenReturn(List.of(activeValue));
        when(goodsAttributeMapper.toValueDtos(List.of(activeValue))).thenReturn(List.of(activeValueDto));

        List<GoodsAttributeDto> result = service.getAttributesByGoodsCategoryId(10L);

        assertThat(result).containsExactly(dropdownDto, textDto);
        assertThat(dropdownDto.getValues()).containsExactly(activeValueDto);
        assertThat(dropdownDto.getIsRequired()).isEqualTo(1);
        assertThat(textDto.getValues()).isEmpty();
        verify(goodsAttributeRepository).findApplicableAttributes(10L, null, null, 1);
        verify(goodsAttributeValueRepository)
                .findByAttributeIdInAndStatusOrderBySortOrderAsc(List.of(31L), 1);
    }

    @Test
    void getAttributesByGoodsId_QueriesGlobalCategoryAndGoodsSpecificAttributes() {
        Goods goods = new Goods();
        goods.setGoodsId(20L);
        goods.setGoodsCategoryId(10L);
        goods.setParentId(15L);
        GoodsAttribute attribute = new GoodsAttribute();
        GoodsAttributeDto expected = new GoodsAttributeDto();
        when(goodsRepository.findById(20L)).thenReturn(Optional.of(goods));
        when(goodsAttributeRepository.findApplicableAttributes(10L, 20L, 15L, 1))
                .thenReturn(List.of(attribute));
        when(goodsAttributeMapper.toDto(attribute)).thenReturn(expected);

        List<GoodsAttributeDto> result = service.getAttributesByGoodsId(20L);

        assertThat(result).containsExactly(expected);
        verify(goodsAttributeRepository).findApplicableAttributes(10L, 20L, 15L, 1);
    }

    @Test
    void importExcel_overwriteChangesCategory_clearsGoodsOfOldCategory() throws Exception {
        String[][] excelData = {
                {"Mã thuộc tính", "Tên thuộc tính", "Kiểu dữ liệu", "Loại hàng hóa áp dụng", "Trạng thái"},
                {"TT_SO", "Thuộc tính số", "Số", "VT", "Hiệu lực"}
        };
        MockMultipartFile file = new MockMultipartFile("file", "test.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", createSampleExcel(excelData));

        GoodsAttribute existing = GoodsAttribute.builder()
                .id(1L).attributeCode("TT_SO").goodsCategoryId(1L).goodsId(5L).status(1).build();
        when(goodsAttributeRepository.findByAttributeCode("TT_SO")).thenReturn(Optional.of(existing));
        when(goodsCategoryRepository.findAll()).thenReturn(List.of(
                GoodsCategory.builder().id(2L).categoryCode("VT").categoryName("Vật tư").build()));
        when(goodsRepository.findById(5L)).thenReturn(Optional.of(
                Goods.builder().goodsId(5L).goodsName("Gao te").goodsCategoryId(1L).build()));
        when(goodsAttributeImportRowService.saveImportRow(any(GoodsAttribute.class), anyList(), anyBoolean()))
                .thenAnswer(inv -> inv.getArgument(0));
        lenient().when(goodsAttributeMapper.toDto(any(GoodsAttribute.class))).thenReturn(new GoodsAttributeDto());

        GoodsAttributeImportResultDto result = service.importExcel(file);

        assertThat(result.getSuccessCount()).isEqualTo(1);
        ArgumentCaptor<GoodsAttribute> saved = ArgumentCaptor.forClass(GoodsAttribute.class);
        verify(goodsAttributeImportRowService).saveImportRow(saved.capture(), anyList(), anyBoolean());
        assertThat(saved.getValue().getGoodsCategoryId()).isEqualTo(2L);
        assertThat(saved.getValue().getGoodsId()).isNull();
    }

    @Test
    void searchGoodsAttributes_defaultSort_addsIdTieBreak() {
        Pageable pageable = captureSearchPageable(new SearchRequest<>());

        assertThat(pageable.getSort().toList()).containsExactly(
                Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
    }

    @Test
    void searchGoodsAttributes_clientSort_keepsClientOrderThenIdTieBreak() {
        SortField byCreated = new SortField();
        byCreated.setField("createdAt");
        byCreated.setDirection(SortDirection.DESC);
        SearchRequest<GoodsAttributeFilterRequest> request = new SearchRequest<>();
        request.setSorts(List.of(byCreated));

        Pageable pageable = captureSearchPageable(request);

        assertThat(pageable.getSort().toList()).containsExactly(
                Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
    }

    /** danh-muc-thuoc-tinh-hh.md 20/10: Đơn vị đo tối đa 50 ký tự (trước chặn ở 30). */
    @Test
    void addNewGoodsAttribute_measureUnit50_isAccepted_but51_isRejected() {
        GoodsAttributeDto at50 = goodsScopedDto(null, null);
        at50.setMeasureUnit("D".repeat(50));
        assertThatThrownBy(() -> service.addNewGoodsAttribute(at50))
                .isNotInstanceOf(ValidationException.class);

        GoodsAttributeDto at51 = goodsScopedDto(null, null);
        at51.setMeasureUnit("D".repeat(51));
        assertThatThrownBy(() -> service.addNewGoodsAttribute(at51))
                .isInstanceOf(ValidationException.class)
                .hasMessage("goodsAttribute.validation.measureUnit.maxLength");
    }

    /** md 20/10: mỗi ô của bảng Giá trị ≤ 100 ký tự — đường form (trước chỉ import có kiểm, và ở 50/255). */
    @Test
    void addNewGoodsAttribute_valueCodeOver100_isRejected() {
        // Giá trị được kiểm SAU khi lưu bản ghi cha (saveNewValues) — ValidationException làm rollback cả giao dịch.
        stubSavePath();
        GoodsAttributeDto dto = goodsScopedDto(null, null);
        dto.setDataType("DROPDOWN");
        dto.setValues(List.of(GoodsAttributeValueDto.builder()
                .valueCode("V".repeat(101)).valueLabel("Giá trị").build()));

        assertThatThrownBy(() -> service.addNewGoodsAttribute(dto))
                .isInstanceOf(ValidationException.class)
                .hasMessage("goodsAttribute.validation.valueCode.maxLength");
        verify(goodsAttributeValueRepository, never()).saveAll(anyList());
    }

    /** md 20/10: File đính kèm dạng bảng có cột Nội dung ⇒ lưu DOCUMENT.DESCRIPTION (đã trim). */
    @Test
    void addNewGoodsAttribute_attachmentContent_isSavedToDocumentDescription() {
        when(goodsAttributeMapper.toEntity(any(GoodsAttributeDto.class))).thenAnswer(inv -> new GoodsAttribute());
        when(goodsAttributeRepository.save(any(GoodsAttribute.class))).thenAnswer(inv -> {
            GoodsAttribute e = inv.getArgument(0);
            e.setId(11L);
            return e;
        });
        lenient().when(goodsAttributeMapper.toDto(any(GoodsAttribute.class))).thenReturn(new GoodsAttributeDto());
        when(documentRepository.save(any(Document.class))).thenAnswer(inv -> {
            Document d = inv.getArgument(0);
            d.setDocumentId(70L);
            return d;
        });
        when(documentFileRepository.save(any(DocumentFile.class))).thenAnswer(inv -> inv.getArgument(0));

        GoodsAttributeDto dto = goodsScopedDto(null, null);
        dto.setFileDinhKem(List.of(GoodsAttributeAttachmentDto.builder()
                .name("huong-dan.pdf").key("category/huong-dan.pdf").content("  Hướng dẫn đo  ").build()));

        service.addNewGoodsAttribute(dto);

        ArgumentCaptor<Document> doc = ArgumentCaptor.forClass(Document.class);
        verify(documentRepository).save(doc.capture());
        assertThat(doc.getValue().getDescription()).isEqualTo("Hướng dẫn đo");
    }

    @Test
    void addNewGoodsAttribute_attachmentContentOver150_isRejected() {
        GoodsAttributeDto dto = goodsScopedDto(null, null);
        dto.setFileDinhKem(List.of(GoodsAttributeAttachmentDto.builder()
                .name("a.pdf").key("k").content("N".repeat(151)).build()));

        assertThatThrownBy(() -> service.addNewGoodsAttribute(dto))
                .isInstanceOf(ValidationException.class)
                .hasMessage("goodsAttribute.validation.attachmentContent.maxLength");
        verify(documentRepository, never()).save(any());
    }

    /** Sửa thuộc tính: tệp giữ lại (đã có documentId) đổi Nội dung thì ghi đè DOCUMENT.DESCRIPTION. */
    @Test
    void updateGoodsAttribute_keptAttachment_updatesDocumentDescription() {
        GoodsAttribute existing = GoodsAttribute.builder().id(9L).attributeCode("TT_X").status(1).build();
        when(goodsAttributeRepository.findById(9L)).thenReturn(Optional.of(existing));
        when(goodsAttributeRepository.save(any(GoodsAttribute.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(goodsAttributeMapper.toDto(any(GoodsAttribute.class))).thenReturn(new GoodsAttributeDto());
        Document stored = Document.builder().documentId(7L).description("Nội dung cũ").build();
        when(documentRepository.findAllById(anyIterable())).thenReturn(List.of(stored));

        GoodsAttributeDto dto = goodsScopedDto(null, null);
        dto.setId(9L);
        dto.setAttributeCode("TT_X");
        dto.setFileDinhKem(List.of(GoodsAttributeAttachmentDto.builder()
                .documentId(7L).fileId(8L).name("a.pdf").content("Nội dung mới").build()));

        service.updateGoodsAttribute(dto);

        assertThat(stored.getDescription()).isEqualTo("Nội dung mới");
        verify(documentRepository).saveAll(List.of(stored));
        verify(documentRepository, never()).save(any(Document.class));
    }

    @SuppressWarnings("unchecked")
    private Pageable captureSearchPageable(SearchRequest<GoodsAttributeFilterRequest> request) {
        when(goodsAttributeRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(Page.empty());
        service.searchGoodsAttributes(request);
        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(goodsAttributeRepository).findAll(any(Specification.class), captor.capture());
        return captor.getValue();
    }
}
