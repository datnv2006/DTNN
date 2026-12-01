package com.fis.category.service.impl;

import com.business.common.repository.ApDomainRepository;
import com.fis.category.dto.GoodsImportResultDto;
import com.fis.category.dto.GoodsChildDto;
import com.fis.category.dto.GoodsDto;
import com.fis.category.dto.GoodsCategoryTreeDto;
import com.fis.category.dto.GoodsTreeNode;
import com.fis.category.constants.AppConstants;
import com.fis.category.entity.Goods;
import com.fis.category.entity.GoodsAttribute;
import com.fis.category.entity.GoodsCategory;
import com.fis.category.entity.RegulationType;
import com.fis.category.model.mapper.GoodsMapper;
import com.fis.category.model.request.GoodsWithAttrRequest;
import com.fis.category.repository.*;
import com.fis.category.service.GoodsAttachmentService;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.springframework.beans.factory.ObjectProvider;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.data.domain.Sort;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GoodsServiceImplTest {

    @Mock private GoodsAttachmentService goodsAttachmentService;
    @Mock private GoodsCategoryRepository goodsCategoryRepository;
    @Mock private MessageHelper messageHelper;
    @Mock private GoodsMapper goodsMapper;
    @Mock private GoodsAttributeAssignRepository goodsAttributeAssignRepository;
    @Mock private GoodsCategoryMinistryRepository goodsCategoryMinistryRepository;
    @Mock private ApDomainRepository apDomainRepository;
    @Mock private DocumentLinkRepository documentLinkRepository;
    @Mock private DocumentRepository documentRepository;
    @Mock private RegulationTypeRepository regulationTypeRepository;
    @Mock private GoodsAttributeRepository goodsAttributeRepository;
    @Mock private GoodsRepository repo;
    @Mock private ObjectProvider<com.fis.category.service.GoodsService> selfProvider;

    private GoodsServiceImpl service;

    @Test
    void getGoodsChildren_ReturnsDirectChildrenRegardlessOfStatus() {
        Goods activeChild = Goods.builder()
                .goodsId(2L)
                .goodsCode("CHILD-A")
                .goodsName("Hàng con đang hiệu lực")
                .uom("5")
                .storageDuration(24L)
                .preservationMethod("KHO_KHO")
                .manageSerial(1)
                .status(1)
                .build();
        Goods inactiveChild = Goods.builder()
                .goodsId(3L)
                .goodsCode("CHILD-B")
                .goodsName("Hàng con hết hiệu lực")
                .status(0)
                .build();
        when(repo.findAllByParentIdOrderBySortOrderAscGoodsIdAsc(1L))
                .thenReturn(List.of(activeChild, inactiveChild));

        List<GoodsChildDto> result = service.getGoodsChildren(1L);

        assertEquals(2, result.size());
        assertEquals(2L, result.get(0).getId());
        assertEquals("CHILD-A", result.get(0).getCode());
        assertEquals("Hàng con đang hiệu lực", result.get(0).getName());
        assertEquals("5", result.get(0).getUom());
        assertEquals(24L, result.get(0).getStorageDuration());
        assertEquals("KHO_KHO", result.get(0).getPreservationMethod());
        assertEquals(1, result.get(0).getManageSerial());
        assertEquals(1, result.get(0).getStatus());
        assertEquals(0, result.get(1).getStatus());
    }

    @BeforeEach
    void setUp() {
        service = new GoodsServiceImpl(
                goodsAttachmentService,
                goodsCategoryRepository,
                messageHelper,
                goodsMapper,
                goodsAttributeAssignRepository,
                goodsCategoryMinistryRepository,
                apDomainRepository,
                documentLinkRepository,
                documentRepository,
                regulationTypeRepository,
                goodsAttributeRepository,
                selfProvider
        );
        ReflectionTestUtils.setField(service, "repo", repo);
        lenient().when(selfProvider.getObject()).thenReturn(service);
        // Danh mục ĐVT dùng chung: GOODS.UOM lưu MÃ của AP_DOMAIN TYPE='UNIT'
        lenient().when(apDomainRepository.findByTypeActive("UNIT")).thenReturn(List.of(
                unit("2", "Cái", null), unit("5", "kg", "Ki-lô-gam"), unit("11", "Tấn", null)));
    }

    private static com.business.common.entity.ApDomain unit(String code, String name, String description) {
        return com.business.common.entity.ApDomain.builder().type("UNIT").code(code).name(name)
                .description(description).status(1).build();
    }

    @Test
    void importExcel_MissingRequiredHeader_ThrowsValidationException() throws IOException {
        String[][] data = {
                {"Mã loại hàng hóa", "Tên loại hàng hóa"},
                {"LH01", "Gạo"}
        };
        byte[] bytes = createSampleExcel(data);
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "goods.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                bytes
        );

        when(messageHelper.getMessage(eq("goods.message.validation.file.missingRequiredColumns"), anyString()))
                .thenReturn("File không đúng định dạng. Thiếu cột bắt buộc: Mã Hàng hóa, Tên Hàng hóa");

        ValidationException ex = assertThrows(ValidationException.class, () -> service.importExcel(file));
        assertTrue(ex.getMessage().contains("Thiếu cột bắt buộc"));
    }

    @Test
    void importExcel_NewSchema_UsesNumericStorageDurationColumn() throws IOException {
        String[] headers = {
                "Mã hàng hóa", "Mã hàng cha", "Tên hàng hóa", "Thứ tự",
                "Phạm vi", "Phân loại hàng", "Đơn vị tính", "Mô tả chi tiết",
                "Quy chuẩn, tiêu chuẩn", "Thời gian lưu kho (tháng)", "Phương pháp bảo quản",
                "Quản lý theo số serial", "Nhóm bảo hiểm", "Hoạt động", "Trạng thái",
                "Số serial", "Thuộc tính hàng hóa (mã=giá trị | …)"
        };
        String[][] data = {headers, {
                "G001", "", "Gạo", "1", "", "Gạo", "kg", "", "QCVN-01 - Gạo", "24",
                "LANH", "1", "", "Hoạt động", "Hết hiệu lực", "SN001", "OLD-ATTR=value"
        }};
        MockMultipartFile file = new MockMultipartFile(
                "file", "goods.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                createSampleExcel(data));

        GoodsCategory category = new GoodsCategory();
        category.setId(10L);
        category.setCategoryCode("CAT01");
        category.setCategoryName("Gạo");
        category.setStatus(1);
        RegulationType regulationType = new RegulationType();
        regulationType.setId(20L);
        regulationType.setSymbol("QCVN-01");
        regulationType.setDocName("Gạo");
        when(goodsCategoryRepository.findAll()).thenReturn(List.of(category));
        when(regulationTypeRepository.findAll()).thenReturn(List.of(regulationType));
        when(repo.findByGoodsCode("G001")).thenReturn(Optional.empty());
        AtomicReference<Goods> savedGoods = new AtomicReference<>();
        doAnswer(invocation -> {
            List<?> saved = invocation.getArgument(0);
            saved.forEach(item -> {
                if (item instanceof Goods goods) {
                    goods.setGoodsId(1L);
                    savedGoods.set(goods);
                }
            });
            return saved;
        }).when(repo).saveAll(anyList());

        GoodsImportResultDto result = service.importExcel(file);

        assertEquals(1, result.getTotalRows());
        assertEquals(1, result.getSuccessRows());
        assertEquals(0, result.getErrorRows());
        assertNotNull(savedGoods.get());
        assertEquals(0, savedGoods.get().getStatus());
        assertEquals(24L, savedGoods.get().getStorageDuration());
        assertNull(savedGoods.get().getSerialNo());
        assertEquals("5", savedGoods.get().getUom(), "ô Excel ghi tên kg ⇒ lưu mã UNIT 5");
        verifyNoInteractions(goodsAttributeRepository, goodsAttributeAssignRepository);
    }

    @Test
    void importExcel_UomAcceptsCodeOrNameCaseInsensitive_StoresUnitCode() throws IOException {
        MockMultipartFile file = unitImportFile(
                new String[]{"U1", "Hàng 1", "11"},       // mã
                new String[]{"U2", "Hàng 2", "tẤn"},      // tên, khác hoa/thường
                new String[]{"U3", "Hàng 3", "Ki-lô-gam"}, // mô tả
                new String[]{"U4", "Hàng 4", ""});         // trống
        List<Goods> saved = captureSavedGoods();

        GoodsImportResultDto result = service.importExcel(file);

        assertEquals(4, result.getSuccessRows(), result.getErrorMessages().toString());
        assertEquals("11", savedByCode(saved, "U1").getUom());
        assertEquals("11", savedByCode(saved, "U2").getUom());
        assertEquals("5", savedByCode(saved, "U3").getUom());
        assertNull(savedByCode(saved, "U4").getUom());
    }

    @Test
    void importExcel_UomNotInUnitDomain_RejectsRowAndSavesNothing() throws IOException {
        MockMultipartFile file = unitImportFile(new String[]{"U1", "Hàng 1", "XYZ"});
        captureSavedGoods();

        GoodsImportResultDto result = service.importExcel(file);

        assertEquals(1, result.getErrorRows());
        assertTrue(result.getErrorMessages().get(0).contains("Đơn vị tính không hợp lệ (XYZ)"),
                result.getErrorMessages().toString());
        verify(repo, never()).saveAll(anyList());
    }

    @Test
    void createGoods_RejectsUomThatIsNotAnActiveUnitCode() {
        when(goodsMapper.toEntity(any(GoodsDto.class))).thenReturn(Goods.builder().uom("KG").build());
        GoodsDto dto = GoodsDto.builder().code("G1").name("Gạo").goodsCategoryId(10L).uom("KG").build();

        assertThrows(ValidationException.class, () -> service.createGoods(dto));
        verify(repo, never()).save(any(Goods.class));
    }

    @Test
    void exportToExcel_PrintsUnitNameNotCode() throws IOException {
        Goods goods = Goods.builder().goodsId(1L).goodsCode("G001").goodsName("Gạo").uom("11").status(1).build();
        when(repo.findAllByOrderBySortOrderAscGoodsIdAsc()).thenReturn(List.of(goods));
        when(goodsCategoryRepository.findAll()).thenReturn(List.of());
        when(regulationTypeRepository.findAll()).thenReturn(List.of());

        try (Workbook workbook = new XSSFWorkbook(new java.io.ByteArrayInputStream(service.exportToExcel()))) {
            assertEquals("Tấn", workbook.getSheetAt(0).getRow(1).getCell(6).getStringCellValue());
        }
    }

    private MockMultipartFile unitImportFile(String[]... goodsRows) throws IOException {
        String[] headers = {
                "Mã hàng hóa", "Mã hàng cha", "Tên hàng hóa", "Thứ tự",
                "Phạm vi", "Phân loại hàng", "Đơn vị tính", "Mô tả chi tiết",
                "Quy chuẩn, tiêu chuẩn", "Thời gian lưu kho (tháng)", "Phương pháp bảo quản",
                "Quản lý theo số serial", "Nhóm bảo hiểm", "Hoạt động", "Trạng thái"
        };
        List<String[]> data = new ArrayList<>();
        data.add(headers);
        for (String[] r : goodsRows) {
            data.add(new String[]{r[0], "", r[1], "1", "", "Loại", r[2], "", "", "", "", "0", "", "Hoạt động", "Hoạt động"});
            lenient().when(repo.findByGoodsCode(r[0])).thenReturn(Optional.empty());
        }
        GoodsCategory category = new GoodsCategory();
        category.setId(10L);
        category.setCategoryCode("CAT01");
        category.setCategoryName("Loại");
        category.setStatus(1);
        when(goodsCategoryRepository.findAll()).thenReturn(List.of(category));
        return new MockMultipartFile("file", "goods.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                createSampleExcel(data.toArray(new String[0][])));
    }

    private List<Goods> captureSavedGoods() {
        List<Goods> saved = new ArrayList<>();
        AtomicInteger id = new AtomicInteger(100);
        lenient().doAnswer(invocation -> {
            List<Goods> batch = invocation.getArgument(0);
            for (Goods goods : batch) {
                goods.setGoodsId((long) id.getAndIncrement());
                saved.add(goods);
            }
            return batch;
        }).when(repo).saveAll(anyList());
        return saved;
    }

    private static Goods savedByCode(List<Goods> saved, String code) {
        return saved.stream().filter(g -> code.equals(g.getGoodsCode())).findFirst().orElseThrow();
    }

    @Test
    void importExcel_CategoryCodeMissing_RejectsRow() throws IOException {
        String[] headers = {
                "Mã Hàng hóa", "Mã hàng cha", "Tên Hàng hóa", "Thứ tự sắp xếp",
                "Phạm vi", "Phân loại hàng", "Đơn vị tính", "Ký hiệu",
                "Mô tả chi tiết", "Cấp quản lý", "Quy chuẩn, tiêu chuẩn", "Nhóm bảo hiểm",
                "Hoạt động", "Trạng thái", "Thời hạn lưu kho",
                "Thuộc tính hàng hóa (mã=giá trị | …)"
        };
        String[][] data = {headers, {
                "G001", "", "Gạo", "1", "", "Gạo", "kg", "G1", "", "", "QCVN-01 - Gạo", "", "Hoạt động", "Hết hiệu lực", "24 tháng", ""
        }};
        MockMultipartFile file = new MockMultipartFile(
                "file", "goods.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                createSampleExcel(data));

        GoodsImportResultDto result = service.importExcel(file);

        assertEquals(1, result.getTotalRows());
        assertEquals(0, result.getSuccessRows());
        assertEquals(1, result.getErrorRows());
        assertTrue(result.getErrorMessages().get(0).contains("Mã loại hàng hóa không tồn tại"));
    }

    @Test
    void importExcel_CategoryNameDoesNotMatchCode_RejectsRow() throws IOException {
        String[] headers = {
                "Mã Hàng hóa", "Mã hàng cha", "Tên Hàng hóa", "Thứ tự sắp xếp",
                "Phạm vi", "Phân loại hàng", "Đơn vị tính", "Ký hiệu",
                "Mô tả chi tiết", "Cấp quản lý", "Quy chuẩn, tiêu chuẩn", "Nhóm bảo hiểm",
                "Hoạt động", "Trạng thái", "Thời hạn lưu kho",
                "Thuộc tính hàng hóa (mã=giá trị | …)"
        };
        String[][] data = {headers, {
                "G001", "CAT01", "Gạo", "1", "", "Khác", "kg", "G1", "", "", "QCVN-01 - Gạo", "", "Hoạt động", "Hết hiệu lực", "24 tháng", ""
        }};
        MockMultipartFile file = new MockMultipartFile(
                "file", "goods.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                createSampleExcel(data));

        GoodsCategory category = new GoodsCategory();
        category.setId(10L);
        category.setCategoryCode("CAT01");
        category.setCategoryName("Gạo");
        category.setStatus(1);
        when(goodsCategoryRepository.findAll()).thenReturn(List.of(category));
        when(repo.findByGoodsCode("G001")).thenReturn(Optional.empty());

        GoodsImportResultDto result = service.importExcel(file);

        assertEquals(1, result.getTotalRows());
        assertEquals(0, result.getSuccessRows());
        assertEquals(1, result.getErrorRows());
        assertTrue(result.getErrorMessages().get(0).contains("khớp với phân loại hàng"));
    }

    @Test
    void importExcel_InvalidSortOrder_RejectsRowInsteadOfIgnoringValue() throws IOException {
        String[] headers = {
                "Mã hàng hóa", "Mã hàng cha", "Tên hàng hóa", "Thứ tự",
                "Phạm vi", "Phân loại hàng", "Đơn vị tính", "Mô tả chi tiết",
                "Quy chuẩn, tiêu chuẩn", "Thời gian lưu kho (tháng)", "Phương pháp bảo quản",
                "Quản lý theo số serial", "Số serial", "Nhóm bảo hiểm", "Hoạt động", "Trạng thái"
        };
        String[][] data = {
                headers,
                {"G001", "", "Gạo hợp lệ", "1", "", "Gạo", "kg", "",
                        "", "", "", "0", "", "", "Hoạt động", "Hoạt động"},
                {"G002", "", "Gạo lỗi", "không phải số", "", "Gạo", "kg", "",
                        "", "", "", "0", "", "", "Hoạt động", "Hoạt động"}
        };
        MockMultipartFile file = new MockMultipartFile(
                "file", "goods.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                createSampleExcel(data));
        GoodsCategory category = new GoodsCategory();
        category.setId(10L);
        category.setCategoryCode("CAT01");
        category.setCategoryName("Gạo");
        category.setStatus(1);
        when(goodsCategoryRepository.findAll()).thenReturn(List.of(category));
        when(repo.findByGoodsCode("G001")).thenReturn(Optional.empty());
        when(repo.findByGoodsCode("G002")).thenReturn(Optional.empty());

        GoodsImportResultDto result = service.importExcel(file);

        assertEquals(2, result.getTotalRows());
        assertEquals(0, result.getSuccessRows());
        assertEquals(1, result.getErrorRows());
        assertTrue(result.getErrorMessages().get(0).contains("Thứ tự phải là số nguyên"));
        verify(repo, never()).saveAll(anyList());
    }

    @Test
    void importExcel_UnchangedInactiveGoodsFromExport_IsSuccessfulWithoutSaving() throws IOException {
        Goods existing = Goods.builder()
                .goodsId(1L)
                .goodsCode("G001")
                .goodsName("Gạo")
                .sortOrder(1)
                .goodsCategoryId(10L)
                .uom("kg")
                .storageDuration(24L)
                .preservationMethod("LANH")
                .manageSerial(1)
                .serialNo("SN001")
                .status(0)
                .build();
        GoodsCategory category = new GoodsCategory();
        category.setId(10L);
        category.setCategoryCode("CAT01");
        category.setCategoryName("Gạo");
        category.setStatus(1);
        when(repo.findAllByOrderBySortOrderAscGoodsIdAsc()).thenReturn(List.of(existing));
        when(goodsCategoryRepository.findAll()).thenReturn(List.of(category));
        when(regulationTypeRepository.findAll()).thenReturn(List.of());
        when(repo.findByGoodsCode("G001")).thenReturn(Optional.of(existing));
        MockMultipartFile file = new MockMultipartFile(
                "file", "goods.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                service.exportToExcel());

        GoodsImportResultDto result = service.importExcel(file);

        assertEquals(1, result.getTotalRows());
        assertEquals(1, result.getSuccessRows());
        assertEquals(0, result.getErrorRows());
        verify(repo, never()).saveAll(anyList());
        verify(repo, never()).save(any(Goods.class));
    }

    @Test
    void importExcel_ChangedInactiveGoodsFromExport_IsRejected() throws IOException {
        String[] headers = {
                "Mã hàng hóa", "Mã hàng cha", "Tên hàng hóa", "Thứ tự",
                "Phạm vi", "Phân loại hàng", "Đơn vị tính", "Mô tả chi tiết",
                "Quy chuẩn, tiêu chuẩn", "Thời gian lưu kho (tháng)", "Phương pháp bảo quản",
                "Quản lý theo số serial", "Số serial", "Nhóm bảo hiểm", "Hoạt động", "Trạng thái"
        };
        String[][] data = {headers, {
                "G001", "", "Tên đã bị sửa", "1", "", "Gạo", "kg", "",
                "", "24", "LANH", "1", "SN001", "", "Hoạt động", "Hết hiệu lực"
        }};
        MockMultipartFile file = new MockMultipartFile(
                "file", "goods.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                createSampleExcel(data));
        Goods existing = Goods.builder()
                .goodsId(1L)
                .goodsCode("G001")
                .goodsName("Gạo")
                .sortOrder(1)
                .goodsCategoryId(10L)
                .uom("kg")
                .storageDuration(24L)
                .preservationMethod("LANH")
                .manageSerial(1)
                .serialNo("SN001")
                .status(0)
                .build();
        when(goodsCategoryRepository.findAll()).thenReturn(List.of());
        when(regulationTypeRepository.findAll()).thenReturn(List.of());
        when(repo.findByGoodsCode("G001")).thenReturn(Optional.of(existing));

        GoodsImportResultDto result = service.importExcel(file);

        assertEquals(0, result.getSuccessRows());
        assertEquals(1, result.getErrorRows());
        assertTrue(result.getErrorMessages().get(0).contains("đang hết hiệu lực"));
        verify(repo, never()).saveAll(anyList());
    }

    @Test
    void importExcel_IgnoresLegacyDynamicAttributeColumn() throws IOException {
        String[] headers = {
                "Mã Hàng hóa", "Mã hàng cha", "Tên Hàng hóa", "Thứ tự sắp xếp",
                "Phạm vi", "Phân loại hàng", "Đơn vị tính", "Ký hiệu",
                "Mô tả chi tiết", "Cấp quản lý", "Quy chuẩn, tiêu chuẩn", "Nhóm bảo hiểm",
                "Hoạt động", "Trạng thái", "Thời hạn lưu kho",
                "Thuộc tính hàng hóa (mã=giá trị | …)"
        };
        String[][] data = {headers, {
                "G001", "CAT01", "Gạo", "1", "", "Gạo", "kg", "G1", "", "", "QCVN-01 - Gạo", "", "Hoạt động", "Hết hiệu lực", "24", "TT-THLK=36"
        }};
        MockMultipartFile file = new MockMultipartFile(
                "file", "goods.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                createSampleExcel(data));

        GoodsCategory category = new GoodsCategory();
        category.setId(10L);
        category.setCategoryCode("CAT01");
        category.setCategoryName("Gạo");
        category.setStatus(1);
        RegulationType regulationType = new RegulationType();
        regulationType.setId(20L);
        regulationType.setSymbol("QCVN-01");
        regulationType.setDocName("Gạo");
        when(goodsCategoryRepository.findAll()).thenReturn(List.of(category));
        when(regulationTypeRepository.findAll()).thenReturn(List.of(regulationType));
        when(repo.findByGoodsCode("G001")).thenReturn(Optional.empty());
        AtomicReference<Goods> savedGoods = new AtomicReference<>();
        doAnswer(invocation -> {
            List<Goods> batch = invocation.getArgument(0);
            for (Goods goods : batch) {
                goods.setGoodsId(1L);
                savedGoods.set(goods);
            }
            return batch;
        }).when(repo).saveAll(anyList());

        GoodsImportResultDto result = service.importExcel(file);

        assertEquals(1, result.getTotalRows());
        assertEquals(1, result.getSuccessRows());
        assertEquals(0, result.getErrorRows());
        assertEquals(24L, savedGoods.get().getStorageDuration());
        verifyNoInteractions(goodsAttributeRepository, goodsAttributeAssignRepository);
    }

    @Test
    void importExcel_StorageDurationWithoutAttributeValue_Succeeds() throws IOException {
        String[] headers = {
                "Mã Hàng hóa", "Mã hàng cha", "Tên Hàng hóa", "Thứ tự sắp xếp",
                "Phạm vi", "Phân loại hàng", "Đơn vị tính", "Ký hiệu",
                "Mô tả chi tiết", "Cấp quản lý", "Quy chuẩn, tiêu chuẩn", "Nhóm bảo hiểm",
                "Hoạt động", "Trạng thái", "Thời hạn lưu kho",
                "Thuộc tính hàng hóa (mã=giá trị | …)"
        };
        String[][] data = {headers, {
                "G001", "CAT01", "Gạo", "1", "", "Gạo", "kg", "G1", "", "", "QCVN-01 - Gạo", "", "Hoạt động", "Hết hiệu lực", "24", ""
        }};
        MockMultipartFile file = new MockMultipartFile(
                "file", "goods.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                createSampleExcel(data));

        GoodsCategory category = new GoodsCategory();
        category.setId(10L);
        category.setCategoryCode("CAT01");
        category.setCategoryName("Gạo");
        category.setStatus(1);
        RegulationType regulationType = new RegulationType();
        regulationType.setId(20L);
        regulationType.setSymbol("QCVN-01");
        regulationType.setDocName("Gạo");

        when(goodsCategoryRepository.findAll()).thenReturn(List.of(category));
        when(regulationTypeRepository.findAll()).thenReturn(List.of(regulationType));
        when(repo.findByGoodsCode("G001")).thenReturn(Optional.empty());
        doAnswer(invocation -> {
            List<Goods> batch = invocation.getArgument(0);
            batch.forEach(goods -> goods.setGoodsId(1L));
            return batch;
        }).when(repo).saveAll(anyList());

        GoodsImportResultDto result = service.importExcel(file);

        assertEquals(1, result.getTotalRows());
        assertEquals(1, result.getSuccessRows());
        assertEquals(0, result.getErrorRows());
    }

    @Test
    void importExcel_ChildBeforeParent_SavesParentFirstAndLinksParentId() throws IOException {
        String[] headers = {
                "Mã hàng hóa", "Mã hàng cha", "Tên hàng hóa", "Thứ tự",
                "Phạm vi", "Phân loại hàng", "Đơn vị tính", "Mô tả chi tiết",
                "Quy chuẩn, tiêu chuẩn", "Thời gian lưu kho (tháng)", "Phương pháp bảo quản",
                "Quản lý theo số serial", "Nhóm bảo hiểm", "Hoạt động", "Trạng thái"
        };
        String[][] data = {
                headers,
                {"CHILD", "PARENT", "Hàng con", "2", "", "Loại", "", "", "", "", "",
                        "0", "", "Hoạt động", "Hoạt động"},
                {"PARENT", "", "Hàng cha", "1", "", "Loại", "", "", "", "", "",
                        "0", "", "Hoạt động", "Hoạt động"}
        };
        MockMultipartFile file = new MockMultipartFile(
                "file", "goods.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                createSampleExcel(data));
        GoodsCategory category = new GoodsCategory();
        category.setId(10L);
        category.setCategoryCode("CAT01");
        category.setCategoryName("Loại");
        category.setStatus(1);
        when(goodsCategoryRepository.findAll()).thenReturn(List.of(category));
        when(repo.findByGoodsCode("CHILD")).thenReturn(Optional.empty());
        when(repo.findByGoodsCode("PARENT")).thenReturn(Optional.empty());
        List<List<Goods>> savedBatches = new ArrayList<>();
        AtomicInteger id = new AtomicInteger(100);
        doAnswer(invocation -> {
            List<Goods> batch = invocation.getArgument(0);
            savedBatches.add(new ArrayList<>(batch));
            for (Goods goods : batch) {
                goods.setGoodsId((long) id.getAndIncrement());
            }
            return batch;
        }).when(repo).saveAll(anyList());

        GoodsImportResultDto result = service.importExcel(file);

        assertEquals(2, result.getSuccessRows(), result.getErrorMessages().toString());
        assertEquals(0, result.getErrorRows());
        assertEquals(2, savedBatches.size());
        assertEquals("PARENT", savedBatches.get(0).get(0).getGoodsCode());
        assertEquals("CHILD", savedBatches.get(1).get(0).getGoodsCode());
        assertEquals(100L, savedBatches.get(1).get(0).getParentId());
    }

    @Test
    void createGoods_RejectsParentFromAnotherGoodsCategory() {
        GoodsCategory category = new GoodsCategory();
        category.setId(10L);
        category.setStatus(1);
        Goods parent = new Goods();
        parent.setGoodsId(20L);
        parent.setGoodsCategoryId(11L);
        parent.setStatus(1);
        when(goodsCategoryRepository.findById(10L)).thenReturn(Optional.of(category));
        when(repo.findById(20L)).thenReturn(Optional.of(parent));
        when(goodsMapper.toEntity(any(GoodsDto.class))).thenReturn(new Goods());

        GoodsDto dto = GoodsDto.builder()
                .code("CHILD")
                .name("Hàng con")
                .goodsCategoryId(10L)
                .parentId(20L)
                .build();

        assertThrows(ValidationException.class, () -> service.createGoods(dto));
    }

    @Test
    void createGoods_AllowsGoodsAtAnyDepth() {
        GoodsCategory category = new GoodsCategory();
        category.setId(10L);
        category.setStatus(1);
        Goods parent = new Goods();
        parent.setGoodsId(20L);
        parent.setGoodsCategoryId(10L);
        parent.setParentId(19L);
        parent.setStatus(1);
        when(goodsCategoryRepository.findById(10L)).thenReturn(Optional.of(category));
        when(repo.findById(20L)).thenReturn(Optional.of(parent));
        when(repo.existsByGoodsCode("CHILD")).thenReturn(false);
        when(goodsMapper.toEntity(any(GoodsDto.class))).thenReturn(new Goods());
        when(repo.save(any(Goods.class))).thenAnswer(invocation -> invocation.getArgument(0));

        GoodsDto dto = GoodsDto.builder()
                .code("CHILD")
                .name("Hàng con")
                .goodsCategoryId(10L)
                .parentId(20L)
                .build();

        assertDoesNotThrow(() -> service.createGoods(dto));
    }

    @Test
    void createGoods_DefaultsScopeWhenNotProvided() {
        GoodsCategory category = new GoodsCategory();
        category.setId(10L);
        category.setStatus(1);
        Goods savedGoods = new Goods();
        savedGoods.setGoodsId(99L);
        AtomicReference<Goods> savedEntity = new AtomicReference<>();
        when(goodsCategoryRepository.findById(10L)).thenReturn(Optional.of(category));
        when(goodsMapper.toEntity(any(GoodsDto.class))).thenAnswer(invocation -> {
            Goods goods = new Goods();
            goods.setScope(((GoodsDto) invocation.getArgument(0)).getScope());
            return goods;
        });
        when(goodsMapper.toDto(any(Goods.class))).thenReturn(new GoodsDto());
        when(repo.existsByGoodsCode("GOODS-DEFAULT-SCOPE")).thenReturn(false);
        when(repo.save(any(Goods.class))).thenAnswer(invocation -> {
            Goods goods = invocation.getArgument(0);
            goods.setGoodsId(savedGoods.getGoodsId());
            savedEntity.set(goods);
            return goods;
        });

        GoodsDto dto = GoodsDto.builder()
                .code("GOODS-DEFAULT-SCOPE")
                .name("Hàng hóa")
                .goodsCategoryId(10L)
                .build();

        service.createGoods(dto);

        assertEquals(AppConstants.GoodsScope.BO_NGANH, dto.getScope());
        assertEquals(AppConstants.GoodsScope.BO_NGANH, savedEntity.get().getScope());
    }

    @Test
    void createGoodsWithAttributes_DefaultsScopeWhenNotProvided() {
        GoodsCategory category = new GoodsCategory();
        category.setId(10L);
        category.setStatus(1);
        Goods savedGoods = new Goods();
        savedGoods.setGoodsId(99L);
        AtomicReference<Goods> savedEntity = new AtomicReference<>();
        when(goodsCategoryRepository.findById(10L)).thenReturn(Optional.of(category));
        when(goodsMapper.payloadToEntity(any(GoodsWithAttrRequest.class))).thenAnswer(invocation -> {
            Goods goods = new Goods();
            goods.setScope(((GoodsWithAttrRequest) invocation.getArgument(0)).getScope());
            return goods;
        });
        when(repo.existsByGoodsCode("GOODS-DEFAULT-SCOPE")).thenReturn(false);
        when(repo.save(any(Goods.class))).thenAnswer(invocation -> {
            Goods goods = invocation.getArgument(0);
            goods.setGoodsId(savedGoods.getGoodsId());
            savedEntity.set(goods);
            return goods;
        });
        when(repo.findById(99L)).thenReturn(Optional.of(savedGoods));

        GoodsWithAttrRequest request = GoodsWithAttrRequest.builder()
                .code("GOODS-DEFAULT-SCOPE")
                .name("Hàng hóa")
                .goodsCategoryId(10L)
                .build();

        service.createGoodsWithAttributes(request, null);

        assertEquals(AppConstants.GoodsScope.BO_NGANH, request.getScope());
        assertEquals(AppConstants.GoodsScope.BO_NGANH, savedEntity.get().getScope());
    }

    @Test
    void createGoods_DoesNotRequireSerialNumberWhenManageSerialIsEnabled() {
        GoodsCategory category = new GoodsCategory();
        category.setId(10L);
        category.setStatus(1);
        when(goodsCategoryRepository.findById(10L)).thenReturn(Optional.of(category));
        when(goodsMapper.toEntity(any(GoodsDto.class))).thenReturn(new Goods());
        when(repo.existsByGoodsCode("SERIAL-REQUIRED")).thenReturn(false);
        when(repo.save(any(Goods.class))).thenAnswer(invocation -> invocation.getArgument(0));

        GoodsDto dto = GoodsDto.builder()
                .code("SERIAL-REQUIRED")
                .name("Hàng quản lý serial")
                .goodsCategoryId(10L)
                .manageSerial(1)
                .build();

        assertDoesNotThrow(() -> service.createGoods(dto));
    }

    @Test
    void createGoods_DoesNotConsultAttributeManageSerial() {
        GoodsCategory category = new GoodsCategory();
        category.setId(10L);
        category.setStatus(1);
        Goods parent = new Goods();
        parent.setGoodsId(20L);
        parent.setGoodsCategoryId(10L);
        parent.setStatus(1);
        when(goodsCategoryRepository.findById(10L)).thenReturn(Optional.of(category));
        when(repo.findById(20L)).thenReturn(Optional.of(parent));
        when(repo.existsByGoodsCode("SERIAL-CHILD")).thenReturn(false);
        when(goodsMapper.toEntity(any(GoodsDto.class))).thenReturn(new Goods());
        when(repo.save(any(Goods.class))).thenAnswer(invocation -> invocation.getArgument(0));

        GoodsDto dto = GoodsDto.builder()
                .code("SERIAL-CHILD")
                .name("Hàng con quản lý serial theo cha")
                .goodsCategoryId(10L)
                .parentId(20L)
                .build();

        assertDoesNotThrow(() -> service.createGoods(dto));
        verifyNoInteractions(goodsAttributeRepository);
    }

    @Test
    void getGoodsById_ReturnsGoodsManageSerial() {
        Goods goods = new Goods();
        goods.setGoodsId(20L);
        goods.setGoodsCategoryId(10L);
        goods.setManageSerial(1);
        when(repo.findById(20L)).thenReturn(Optional.of(goods));
        when(goodsMapper.toDto(goods)).thenReturn(new GoodsDto());

        GoodsDto result = service.getGoodsById(20L);

        assertEquals(1, result.getManageSerial());
    }

    @Test
    void updateGoods_KeepsExistingGoodsCategoryId() {
        GoodsCategory category = new GoodsCategory();
        category.setId(10L);
        category.setCategoryCode("OTHER");
        category.setStatus(1);
        Goods existing = new Goods();
        existing.setGoodsId(9L);
        existing.setGoodsCategoryId(10L);
        existing.setManageSerial(0);
        existing.setRegulationTypeId(5L);
        when(repo.findById(9L)).thenReturn(Optional.of(existing));
        when(goodsCategoryRepository.findById(10L)).thenReturn(Optional.of(category));
        when(repo.existsByGoodsCodeAndGoodsIdNot("UPDATED", 9L)).thenReturn(false);
        when(repo.save(any(Goods.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(goodsMapper.toDto(existing)).thenReturn(new GoodsDto());
        when(goodsMapper.toEntity(any(GoodsDto.class))).thenReturn(new Goods());

        GoodsDto request = GoodsDto.builder()
                .id(9L)
                .code("UPDATED")
                .name("Updated goods")
                .goodsCategoryId(11L)
                .regulationTypeId(6L)
                .manageSerial(0)
                .riceType("Ignored")
                .brokenRate("Ignored")
                .build();

        service.updateGoods(request);

        assertEquals(10L, existing.getGoodsCategoryId());
        assertEquals(6L, existing.getRegulationTypeId());
        assertNull(existing.getRiceType());
        assertNull(existing.getBrokenRate());
    }

    @Test
    void inactivateGoods_RejectsAnyExistingChild() {
        Goods goods = new Goods();
        goods.setGoodsId(40L);
        goods.setStatus(1);
        when(repo.findById(40L)).thenReturn(Optional.of(goods));
        when(repo.existsByParentId(40L)).thenReturn(true);

        assertThrows(ValidationException.class, () -> service.inActiveGoods(40L));

        verify(repo, never()).save(any(Goods.class));
    }

    @Test
    void downloadTemplate_UsesGoodsExcelSchema() throws IOException {
        String[] expectedHeaders = {
                "Mã hàng hóa", "Mã hàng cha", "Tên hàng hóa", "Thứ tự",
                "Phạm vi", "Phân loại hàng", "Đơn vị tính", "Mô tả chi tiết",
                "Quy chuẩn, tiêu chuẩn", "Thời gian lưu kho (tháng)", "Phương pháp bảo quản",
                "Quản lý theo số serial", "Nhóm bảo hiểm", "Hoạt động", "Trạng thái"
        };
        try (Workbook workbook = WorkbookFactory.create(
                new java.io.ByteArrayInputStream(service.downloadTemplate()))) {
            Row header = workbook.getSheetAt(0).getRow(0);
            for (int i = 0; i < expectedHeaders.length; i++) {
                assertEquals(expectedHeaders[i], header.getCell(i).getStringCellValue());
            }
            assertEquals(expectedHeaders.length, header.getLastCellNum());
            assertFalse(List.of(expectedHeaders).contains("Số serial"));
            assertFalse(List.of(expectedHeaders).contains("Thuộc tính hàng hóa (mã=giá trị | …)"));
        }
    }

    @Test
    void exportExcel_WritesStorageDurationAsNumericCell() throws IOException {
        Goods goods = new Goods();
        goods.setGoodsId(1L);
        goods.setGoodsCode("G001");
        goods.setStorageDuration(24L);
        goods.setManageSerial(1);
        goods.setPreservationMethod("LANH");
        goods.setSerialNo("SN001");
        when(repo.findAllByOrderBySortOrderAscGoodsIdAsc()).thenReturn(List.of(goods));
        when(goodsCategoryRepository.findAll()).thenReturn(List.of());
        when(regulationTypeRepository.findAll()).thenReturn(List.of());

        try (Workbook workbook = WorkbookFactory.create(
                new java.io.ByteArrayInputStream(service.exportToExcel()))) {
            Row header = workbook.getSheetAt(0).getRow(0);
            Row row = workbook.getSheetAt(0).getRow(1);
            assertEquals("Mã hàng hóa", header.getCell(0).getStringCellValue());
            assertEquals("Mã hàng cha", header.getCell(1).getStringCellValue());
            assertEquals("Thời gian lưu kho (tháng)", header.getCell(9).getStringCellValue());
            assertEquals("Quản lý theo số serial", header.getCell(11).getStringCellValue());
            assertEquals(15, header.getLastCellNum());
            assertEquals(15, row.getLastCellNum());
            assertEquals(CellType.NUMERIC, row.getCell(9).getCellType());
            assertEquals(24D, row.getCell(9).getNumericCellValue());
            assertEquals("LANH", row.getCell(10).getStringCellValue());
            assertEquals(1D, row.getCell(11).getNumericCellValue());
            for (int i = 0; i < header.getLastCellNum(); i++) {
                String columnName = header.getCell(i).getStringCellValue();
                assertNotEquals("Số serial", columnName);
                assertNotEquals("Thuộc tính hàng hóa (mã=giá trị | …)", columnName);
                assertNotEquals("SN001", row.getCell(i).toString());
            }
        }
    }

    @Test
    void getTree_NestsLevel3GoodsUnderLevel2Goods() {
        GoodsCategory category = new GoodsCategory();
        category.setId(10L);
        category.setCategoryCode("CAT01");
        category.setCategoryName("Loại");
        Goods parent = new Goods();
        parent.setGoodsId(20L);
        parent.setGoodsCategoryId(10L);
        parent.setGoodsCode("PARENT");
        parent.setManageSerial(1);
        Goods child = new Goods();
        child.setGoodsId(21L);
        child.setGoodsCategoryId(10L);
        child.setParentId(20L);
        child.setGoodsCode("CHILD");
        child.setManageSerial(0);
        when(goodsCategoryRepository.findAll(any(Sort.class))).thenReturn(List.of(category));
        when(repo.findAllByOrderBySortOrderAscGoodsIdAsc()).thenReturn(List.of(parent, child));
        List<GoodsCategoryTreeDto> result = service.getTree();

        assertEquals(1, result.size());
        assertEquals(1, result.get(0).getGoodsList().size());
        assertEquals("PARENT", result.get(0).getGoodsList().get(0).getCode());
        assertEquals(1, result.get(0).getGoodsList().get(0).getManageSerial());
        assertEquals("CHILD", result.get(0).getGoodsList().get(0).getChildren().get(0).getCode());
        assertEquals(0, result.get(0).getGoodsList().get(0).getChildren().get(0).getManageSerial());
    }

    @Test
    void getTree_SupportsArbitraryDepthAndUsesEachGoodsManageSerial() {
        GoodsCategory category = new GoodsCategory();
        category.setId(10L);
        Goods parent = new Goods();
        parent.setGoodsId(20L);
        parent.setGoodsCategoryId(10L);
        parent.setManageSerial(1);
        Goods child = new Goods();
        child.setGoodsId(21L);
        child.setGoodsCategoryId(10L);
        child.setParentId(20L);
        child.setManageSerial(0);
        Goods grandchild = new Goods();
        grandchild.setGoodsId(22L);
        grandchild.setGoodsCategoryId(10L);
        grandchild.setParentId(21L);
        grandchild.setManageSerial(1);
        when(goodsCategoryRepository.findAll(any(Sort.class))).thenReturn(List.of(category));
        when(repo.findAllByOrderBySortOrderAscGoodsIdAsc()).thenReturn(List.of(parent, child, grandchild));

        List<GoodsCategoryTreeDto> result = service.getTree();

        assertEquals(1, result.get(0).getGoodsList().get(0).getManageSerial());
        GoodsTreeNode childNode = result.get(0).getGoodsList().get(0).getChildren().get(0);
        assertEquals(0, childNode.getManageSerial());
        assertEquals(1, childNode.getChildren().get(0).getManageSerial());
    }

    @Test
    void getTree_DoesNotExposeSerialFlagOnCategoryNode() {
        GoodsCategory category = new GoodsCategory();
        category.setId(10L);
        when(goodsCategoryRepository.findAll(any(Sort.class))).thenReturn(List.of(category));
        when(repo.findAllByOrderBySortOrderAscGoodsIdAsc()).thenReturn(List.of());

        List<GoodsCategoryTreeDto> result = service.getTree();

        assertTrue(result.get(0).getGoodsList().isEmpty());
    }

    private byte[] createSampleExcel(String[][] data) throws IOException {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Sheet1");
            for (int r = 0; r < data.length; r++) {
                Row row = sheet.createRow(r);
                for (int c = 0; c < data[r].length; c++) {
                    row.createCell(c).setCellValue(data[r][c]);
                }
            }
            workbook.write(out);
            return out.toByteArray();
        }
    }
}
