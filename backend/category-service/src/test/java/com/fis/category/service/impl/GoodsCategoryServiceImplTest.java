package com.fis.category.service.impl;

import com.fis.category.dto.GoodsCategoryDto;
import com.fis.category.dto.GoodsCategoryImportResultDto;
import com.fis.category.entity.GoodsCategory;
import com.fis.category.entity.GoodsCategoryMinistry;
import com.fis.category.model.mapper.GoodsCategoryMapper;
import com.fis.category.model.request.GoodsCategoryFilterRequest;
import com.fis.category.repository.DocumentFileRepository;
import com.fis.category.repository.DocumentLinkRepository;
import com.fis.category.repository.DocumentRepository;
import com.fis.category.repository.GoodsAttributeRepository;
import com.fis.category.repository.GoodsCategoryMinistryRepository;
import com.fis.category.repository.GoodsCategoryRepository;
import com.fis.category.repository.GoodsRepository;
import com.fis.common.model.Pagination;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.business.common.entity.ApDomain;
import com.business.common.repository.ApDomainRepository;
import com.fis.category.entity.Document;
import com.fis.category.entity.DocumentFile;
import com.fis.category.entity.DocumentLink;
import com.fis.category.model.response.FileDownloadDto;
import com.fis.file.service.FileStorageManager;
import com.fis.file.service.FileStorageService;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import org.mockito.ArgumentCaptor;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GoodsCategoryServiceImplTest {

    @Mock
    private GoodsCategoryRepository repo;

    @Mock
    private GoodsRepository goodsRepository;

    @Mock
    private GoodsAttributeRepository goodsAttributeRepository;

    @Mock
    private GoodsCategoryMinistryRepository goodsCategoryMinistryRepository;

    @Mock
    private GoodsCategoryMapper goodsCategoryMapper;

    @Mock
    private MessageHelper messageHelper;

    @Mock
    private DocumentLinkRepository documentLinkRepository;

    @Mock
    private DocumentRepository documentRepository;

    @Mock
    private DocumentFileRepository documentFileRepository;

    @Mock
    private ApDomainRepository apDomainRepository;

    @Mock
    private FileStorageManager fileStorageManager;

    @InjectMocks
    private GoodsCategoryServiceImpl service;

    private GoodsCategoryDto validDto;
    private GoodsCategory validEntity;

    @BeforeEach
    void setUp() {
        org.springframework.test.util.ReflectionTestUtils.setField(service, "repo", repo);
        // Mock dữ liệu chuẩn trước mỗi hàm test
        validDto = GoodsCategoryDto.builder()
                .categoryCode("LH01")
                .goodsClassName("Lương thực")
                .ministryCode("BTC")
                .purpose("BAO_QUAN")
                .build();

        // Danh mục Mục đích (AP_DOMAIN PURPOSE)
        lenient().when(apDomainRepository.findByTypeActive("PURPOSE")).thenReturn(purposeDomains());

        validEntity = GoodsCategory.builder()
                .id(1L)
                .categoryCode("LH01")
                .goodsClassName("Lương thực")
                .status(1)
                .build();
    }

    private static List<ApDomain> purposeDomains() {
        String[][] rows = {{"BAO_QUAN", "Bảo quản"}, {"DU_TRU", "Dự trữ"}, {"KHAC", "Khác"}};
        List<ApDomain> list = new ArrayList<>();
        for (String[] r : rows) {
            ApDomain d = new ApDomain();
            d.setCode(r[0]);
            d.setName(r[1]);
            list.add(d);
        }
        return list;
    }

    @Test
    void searchGoodsCategory_Success() {
        SearchRequest<GoodsCategoryFilterRequest> request = new SearchRequest<>();
        Pagination pagination = new Pagination();
        pagination.setPage(1); // FE gửi page 1
        pagination.setSize(10);
        request.setPagination(pagination);
        Page<GoodsCategory> mockPage = new PageImpl<>(List.of(validEntity));
        when(repo.findAll(any(Specification.class), any(Pageable.class))).thenReturn(mockPage);
        when(goodsCategoryMinistryRepository.findByGoodsCategoryIdIn(any())).thenReturn(List.of(
                GoodsCategoryMinistry.builder()
                        .goodsCategoryId(1L)
                        .ministryCode("BTC")
                        .sortOrder(1)
                        .build()
        ));
        when(goodsCategoryMapper.toDto(validEntity)).thenReturn(validDto);

        PageableResponse<GoodsCategoryDto> response = service.searchGoodsCategory(request);

        assertNotNull(response);
        assertEquals(1, response.getContent().size());
        assertEquals("LH01", response.getContent().get(0).getCategoryCode());
    }

    @Test
    void createGoodsCategory_Success() {
        when(repo.existsByCategoryCode("LH01")).thenReturn(false);
        when(goodsCategoryMapper.toEntity(validDto)).thenReturn(validEntity);
        when(repo.save(any(GoodsCategory.class))).thenReturn(validEntity);
        when(goodsCategoryMapper.toDto(validEntity)).thenReturn(validDto);

        GoodsCategoryDto result = service.createGoodsCategory(validDto);

        assertNotNull(result);
        assertEquals("LH01", result.getCategoryCode());
        verify(repo).save(any(GoodsCategory.class));
        verify(goodsCategoryMinistryRepository).saveAll(anyList());
    }

    @Test
    void createGoodsCategory_WithNewAttachment_Success() {
        when(repo.existsByCategoryCode("LH01")).thenReturn(false);
        when(goodsCategoryMapper.toEntity(validDto)).thenReturn(validEntity);
        when(repo.save(any(GoodsCategory.class))).thenAnswer(inv -> {
            GoodsCategory gc = inv.getArgument(0);
            gc.setId(1L);
            return gc;
        });
        when(goodsCategoryMapper.toDto(any(GoodsCategory.class))).thenReturn(validDto);

        validDto.setAttachments(List.of(
                GoodsCategoryDto.AttachmentDto.builder()
                        .fileName("new_doc.pdf")
                        .fileUrl("minio/new_doc.pdf")
                        .content("Nội dung tài liệu mới")
                        .fileSize(1024L)
                        .build()
        ));

        when(documentRepository.save(any(Document.class))).thenAnswer(inv -> {
            Document d = inv.getArgument(0);
            d.setDocumentId(50L);
            return d;
        });
        when(documentFileRepository.save(any(DocumentFile.class))).thenAnswer(inv -> {
            DocumentFile df = inv.getArgument(0);
            df.setFileId(60L);
            return df;
        });
        when(documentLinkRepository.save(any(DocumentLink.class))).thenAnswer(inv -> {
            DocumentLink dl = inv.getArgument(0);
            dl.setLinkId(70L);
            return dl;
        });

        GoodsCategoryDto result = service.createGoodsCategory(validDto);

        assertNotNull(result);
        verify(documentRepository).save(any(Document.class));
        verify(documentFileRepository).save(any(DocumentFile.class));
        verify(documentLinkRepository).save(any(DocumentLink.class));
    }

    @Test
    void createGoodsCategory_WithExistingDocumentId_Success() {
        when(repo.existsByCategoryCode("LH01")).thenReturn(false);
        when(goodsCategoryMapper.toEntity(validDto)).thenReturn(validEntity);
        when(repo.save(any(GoodsCategory.class))).thenAnswer(inv -> {
            GoodsCategory gc = inv.getArgument(0);
            gc.setId(1L);
            return gc;
        });
        when(goodsCategoryMapper.toDto(any(GoodsCategory.class))).thenReturn(validDto);

        validDto.setAttachments(List.of(
                GoodsCategoryDto.AttachmentDto.builder()
                        .documentId(100L)
                        .fileName("existing_doc.pdf")
                        .content("Tài liệu kế thừa")
                        .build()
        ));

        when(documentLinkRepository.findByObjectTypeAndObjectId("GOODS_CATEGORY", 1L))
                .thenReturn(List.of());
        when(documentLinkRepository.save(any(DocumentLink.class))).thenAnswer(inv -> {
            DocumentLink dl = inv.getArgument(0);
            dl.setLinkId(71L);
            return dl;
        });

        GoodsCategoryDto result = service.createGoodsCategory(validDto);

        assertNotNull(result);
        verify(documentLinkRepository).save(any(DocumentLink.class));
        verify(documentRepository, never()).save(any(Document.class));
    }

    @Test
    void createGoodsCategory_WithClonedAttachment_Success() {
        when(repo.existsByCategoryCode("LH01")).thenReturn(false);
        when(goodsCategoryMapper.toEntity(validDto)).thenReturn(validEntity);
        when(repo.save(any(GoodsCategory.class))).thenAnswer(inv -> {
            GoodsCategory gc = inv.getArgument(0);
            gc.setId(1L);
            return gc;
        });
        when(goodsCategoryMapper.toDto(any(GoodsCategory.class))).thenReturn(validDto);

        // Trường hợp sao chép giữ nguyên file: documentId == null, fileUrl có sẵn từ MinIO
        validDto.setAttachments(List.of(
                GoodsCategoryDto.AttachmentDto.builder()
                        .documentId(null)
                        .fileName("source_doc.pdf")
                        .fileUrl("minio/path/source_doc.pdf")
                        .content("Tài liệu sao chép")
                        .fileSize(2048L)
                        .build()
        ));

        when(documentRepository.save(any(Document.class))).thenAnswer(inv -> {
            Document d = inv.getArgument(0);
            d.setDocumentId(52L);
            return d;
        });
        when(documentFileRepository.save(any(DocumentFile.class))).thenAnswer(inv -> {
            DocumentFile df = inv.getArgument(0);
            df.setFileId(62L);
            return df;
        });
        when(documentLinkRepository.save(any(DocumentLink.class))).thenAnswer(inv -> {
            DocumentLink dl = inv.getArgument(0);
            dl.setLinkId(72L);
            return dl;
        });

        GoodsCategoryDto result = service.createGoodsCategory(validDto);

        assertNotNull(result);
        verify(documentRepository).save(any(Document.class));
        verify(documentFileRepository).save(any(DocumentFile.class));
        verify(documentLinkRepository).save(any(DocumentLink.class));
    }

    @Test
    void createGoodsCategory_Fail_MissingFields() {
        // Case 1: Thiếu Mục đích (bắt buộc từ md 11/10)
        validDto.setPurpose("  ");
        when(messageHelper.getMessage("goodsCategory.validation.purpose.required"))
                .thenReturn("Vui lòng nhập: Mục đích");

        ValidationException ex1 = assertThrows(ValidationException.class, () -> service.createGoodsCategory(validDto));
        assertTrue(ex1.getMessage().contains("Mục đích"));

        // Case 2: Thiếu Tên
        validDto.setPurpose("BAO_QUAN");
        validDto.setGoodsClassName("");
        when(messageHelper.getMessage("goodsCategory.validation.goodsClassName.required"))
                .thenReturn("Vui lòng nhập: Tên loại hàng hóa");

        ValidationException ex2 = assertThrows(ValidationException.class, () -> service.createGoodsCategory(validDto));
        assertTrue(ex2.getMessage().contains("Tên loại hàng hóa"));

        // Case 3: Thiếu Bộ/Ngành
        validDto.setGoodsClassName("Lương thực");
        validDto.setMinistryCode("");
        validDto.setMinistryCodes(null);
        when(messageHelper.getMessage("goodsCategory.validation.ministryCode.required"))
                .thenReturn("Vui lòng chọn Bộ/Ngành");

        ValidationException ex3 = assertThrows(ValidationException.class, () -> service.createGoodsCategory(validDto));
        assertTrue(ex3.getMessage().contains("Bộ/Ngành"));
    }

    @Test
    void createGoodsCategory_Fail_DuplicateCode() {
        // Mã nhập tay trùng bất kỳ bản ghi nào (kể cả Hết hiệu lực) thì báo trùng, không ghi đè.
        when(repo.existsByCategoryCode("LH01")).thenReturn(true);
        when(messageHelper.getMessage(eq("goodsCategory.validation.code.duplicate"), anyString()))
                .thenReturn("Mã đã tồn tại: LH01");

        ValidationException ex = assertThrows(ValidationException.class, () -> service.createGoodsCategory(validDto));
        assertEquals("Mã đã tồn tại: LH01", ex.getMessage());
        verify(repo, never()).save(any(GoodsCategory.class));
    }

    /** Danh mục Bộ/ngành dùng chung cho nhóm test DTNN_2026_PM-139 / -137. */
    private void mockMinistryDomains() {
        ApDomain btc = new ApDomain();
        btc.setCode("BTC");
        btc.setName("Bộ Tài chính");
        ApDomain bct = new ApDomain();
        bct.setCode("BCT");
        bct.setName("Bộ Công Thương");
        when(apDomainRepository.findByTypeActive("MINISTRY")).thenReturn(List.of(btc, bct));
    }

    @SuppressWarnings("unchecked")
    private List<String> capturedSavedMinistryCodes() {
        ArgumentCaptor<List<GoodsCategoryMinistry>> cap = ArgumentCaptor.forClass(List.class);
        verify(goodsCategoryMinistryRepository).saveAll(cap.capture());
        return cap.getValue().stream().map(GoodsCategoryMinistry::getMinistryCode).toList();
    }

    /**
     * DTNN_2026_PM-139: dữ liệu cũ lưu TÊN ("Bộ Tài Chính") ở cột mã nên popup Cập nhật/Nhân bản
     * hiển thị rỗng. Gửi tên lên thì phải quy về CODE trước khi lưu.
     * Lưu ý chữ "Chính" viết hoa C — khác danh mục ("chính") — nên phép so phải bỏ qua hoa thường.
     */
    @Test
    void createGoodsCategory_MinistryName_isResolvedToCode() {
        mockMinistryDomains();
        validDto.setMinistryCodes(List.of("Bộ Tài Chính"));
        when(repo.existsByCategoryCode("LH01")).thenReturn(false);
        when(goodsCategoryMapper.toEntity(validDto)).thenReturn(validEntity);
        when(repo.save(any(GoodsCategory.class))).thenReturn(validEntity);
        when(goodsCategoryMapper.toDto(validEntity)).thenReturn(validDto);

        service.createGoodsCategory(validDto);

        assertEquals(List.of("BTC"), capturedSavedMinistryCodes());
    }

    /**
     * DTNN_2026_PM-137: bản ghi mang cả "BTC" lẫn "Bộ Tài Chính" thì nhìn như 2 lần cùng một Bộ.
     * Sau khi quy về mã, hai giá trị phải gộp làm một.
     */
    @Test
    void createGoodsCategory_CodeAndName_areDeduplicated() {
        mockMinistryDomains();
        validDto.setMinistryCodes(List.of("BTC", "Bộ Tài Chính"));
        when(repo.existsByCategoryCode("LH01")).thenReturn(false);
        when(goodsCategoryMapper.toEntity(validDto)).thenReturn(validEntity);
        when(repo.save(any(GoodsCategory.class))).thenReturn(validEntity);
        when(goodsCategoryMapper.toDto(validEntity)).thenReturn(validDto);

        service.createGoodsCategory(validDto);

        assertEquals(List.of("BTC"), capturedSavedMinistryCodes());
    }

    /** Giá trị không có trong danh mục thì phải chặn, không âm thầm lưu vào cột mã. */
    @Test
    void createGoodsCategory_Fail_UnknownMinistry() {
        mockMinistryDomains();
        validDto.setMinistryCodes(List.of("Bộ Không Tồn Tại"));
        when(messageHelper.getMessage(eq("goodsCategory.validation.ministryCode.unknown"), anyString()))
                .thenReturn("Bộ/ngành quản lý không có trong danh mục");

        ValidationException ex = assertThrows(ValidationException.class, () -> service.createGoodsCategory(validDto));

        assertEquals("Bộ/ngành quản lý không có trong danh mục", ex.getMessage());
        verify(goodsCategoryMinistryRepository, never()).saveAll(anyList());
    }

    /** Đường ĐỌC cũng phải quy về mã, để bản ghi cũ hiển thị đúng mà không cần dọn dữ liệu. */
    @Test
    void searchGoodsCategory_legacyMinistryName_isNormalizedToCode() {
        mockMinistryDomains();
        SearchRequest<GoodsCategoryFilterRequest> request = new SearchRequest<>();
        Pagination pagination = new Pagination();
        pagination.setPage(1);
        pagination.setSize(10);
        request.setPagination(pagination);
        when(repo.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(validEntity)));
        when(goodsCategoryMinistryRepository.findByGoodsCategoryIdIn(any())).thenReturn(List.of(
                GoodsCategoryMinistry.builder().goodsCategoryId(1L).ministryCode("Bộ Tài Chính").sortOrder(1).build()
        ));
        when(goodsCategoryMapper.toDto(validEntity)).thenReturn(validDto);

        PageableResponse<GoodsCategoryDto> res = service.searchGoodsCategory(request);

        assertEquals(List.of("BTC"), res.getContent().get(0).getMinistryCodes());
    }

    @Test
    void createGoodsCategory_Fail_GoodsClassNameTooLong() {
        validDto.setGoodsClassName("B".repeat(101));
        when(messageHelper.getMessage("goodsCategory.validation.goodsClassName.maxLength"))
                .thenReturn("Tên loại hàng hóa không được vượt quá 100 ký tự");

        ValidationException ex = assertThrows(ValidationException.class, () -> service.createGoodsCategory(validDto));
        assertEquals("Tên loại hàng hóa không được vượt quá 100 ký tự", ex.getMessage());
    }

    @Test
    void createGoodsCategory_Fail_MinistryCodeTooLong() {
        // extractMinistryCodes tách ministryCode thành ministryCodes -> vướng luật 20 ký tự/mã trước
        validDto.setMinistryCode("C".repeat(256));
        when(messageHelper.getMessage("goodsCategory.validation.ministryCode.item.maxLength"))
                .thenReturn("Mỗi mã bộ/ngành không được vượt quá 20 ký tự");

        ValidationException ex = assertThrows(ValidationException.class, () -> service.createGoodsCategory(validDto));
        assertEquals("Mỗi mã bộ/ngành không được vượt quá 20 ký tự", ex.getMessage());
    }

    @Test
    void createGoodsCategory_Fail_MinistryCodeJoinedTooLong() {
        // Mỗi mã <= 20 ký tự nhưng chuỗi ghép bằng dấu phẩy vượt 255 -> luật cấp trường
        List<String> many = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            many.add("BTC" + String.format("%02d", i) + "X".repeat(10));
        }
        validDto.setMinistryCodes(many);
        validDto.setMinistryCode(null);
        when(messageHelper.getMessage("goodsCategory.validation.ministryCode.maxLength"))
                .thenReturn("Bộ/ngành quản lý không được vượt quá 255 ký tự");

        ValidationException ex = assertThrows(ValidationException.class, () -> service.createGoodsCategory(validDto));
        assertEquals("Bộ/ngành quản lý không được vượt quá 255 ký tự", ex.getMessage());
    }

    @Test
    void createGoodsCategory_WithMinistryCodesAndAttachments_Success() {
        validDto.setMinistryCodes(List.of("BTC", "BQP"));
        validDto.setAttachments(List.of(GoodsCategoryDto.AttachmentDto.builder()
                .content("Tài liệu hướng dẫn")
                .fileName("huong-dan.pdf")
                .build()));

        when(repo.existsByCategoryCode("LH01")).thenReturn(false);
        when(goodsCategoryMapper.toEntity(validDto)).thenReturn(validEntity);
        when(repo.save(any(GoodsCategory.class))).thenReturn(validEntity);
        when(goodsCategoryMapper.toDto(validEntity)).thenReturn(validDto);

        GoodsCategoryDto result = service.createGoodsCategory(validDto);

        assertNotNull(result);
        assertEquals("BTC,BQP", validDto.getMinistryCode());
        verify(repo).save(any(GoodsCategory.class));
        verify(goodsCategoryMinistryRepository).saveAll(anyList());
    }

    @Test
    void createGoodsCategory_Fail_DescriptionTooLong() {
        validDto.setDescription("D".repeat(1001));
        when(messageHelper.getMessage("goodsCategory.validation.description.maxLength"))
                .thenReturn("Mô tả không được vượt quá 1000 ký tự");

        ValidationException ex = assertThrows(ValidationException.class, () -> service.createGoodsCategory(validDto));
        assertEquals("Mô tả không được vượt quá 1000 ký tự", ex.getMessage());
    }

    @Test
    void updateGoodsCategory_Success() {
        validDto.setId(1L);
        validDto.setGoodsClassName("Muối trắng");

        when(repo.findById(1L)).thenReturn(Optional.of(validEntity));
        when(repo.existsByCategoryCodeAndIdNot("LH01", 1L)).thenReturn(false);
        when(repo.save(any(GoodsCategory.class))).thenReturn(validEntity);
        when(goodsCategoryMapper.toDto(validEntity)).thenReturn(validDto);

        GoodsCategoryDto result = service.updateGoodsCategory(validDto);

        assertNotNull(result);
        assertEquals("Muối trắng", result.getGoodsClassName());
        verify(repo).save(validEntity);
        verify(goodsCategoryMinistryRepository).deleteByGoodsCategoryId(1L);
        verify(goodsCategoryMinistryRepository).saveAll(anyList());
    }

    @Test
    void updateGoodsCategory_Fail_NotFound() {
        validDto.setId(99L);
        when(repo.findById(99L)).thenReturn(Optional.empty());
        when(messageHelper.getMessage("goodsCategory.notFound")).thenReturn("Không tìm thấy");

        ValidationException ex = assertThrows(ValidationException.class, () -> service.updateGoodsCategory(validDto));
        assertEquals("Không tìm thấy", ex.getMessage());
    }

    @Test
    void getGoodsCategoryById_Success() {
        when(repo.findById(1L)).thenReturn(Optional.of(validEntity));
        when(goodsCategoryMinistryRepository.findByGoodsCategoryIdOrderBySortOrderAsc(1L)).thenReturn(List.of(
                GoodsCategoryMinistry.builder()
                        .goodsCategoryId(1L)
                        .ministryCode("BTC")
                        .sortOrder(1)
                        .build()
        ));
        when(goodsCategoryMapper.toDto(validEntity)).thenReturn(validDto);

        GoodsCategoryDto result = service.getGoodsCategoryById(1L);

        assertNotNull(result);
        assertEquals("LH01", result.getCategoryCode());
        verify(repo).findById(1L);
    }

    @Test
    void getGoodsCategoryById_Fail_NotFound() {
        when(repo.findById(99L)).thenReturn(Optional.empty());
        when(messageHelper.getMessage("goodsCategory.notFound")).thenReturn("Không tìm thấy");

        ValidationException ex = assertThrows(ValidationException.class, () -> service.getGoodsCategoryById(99L));
        assertEquals("Không tìm thấy", ex.getMessage());
    }

    @Test
    void deleteGoodsCategory_Success() {
        when(repo.findById(1L)).thenReturn(Optional.of(validEntity));
        when(goodsRepository.existsByGoodsCategoryId(1L)).thenReturn(false);
        when(goodsAttributeRepository.existsByGoodsCategoryId(1L)).thenReturn(false);

        service.deleteGoodsCategory(1L);

        assertEquals(0, validEntity.getStatus());
        verify(repo).save(validEntity);
    }

    /** DTNN_2026_PM-140: loại hàng hóa đã gán cho thuộc tính thì KHÔNG được xóa mềm. */
    @Test
    void deleteGoodsCategory_Fail_HasAttributeReference() {
        when(repo.findById(1L)).thenReturn(Optional.of(validEntity));
        when(goodsRepository.existsByGoodsCategoryId(1L)).thenReturn(false);
        when(goodsAttributeRepository.existsByGoodsCategoryId(1L)).thenReturn(true);
        when(messageHelper.getMessage(eq("goodsCategory.validation.hasAttributeReference"), any()))
                .thenReturn("Loại hàng hóa đang được gán cho thuộc tính hàng hóa nên không thể xóa.");

        ValidationException ex = assertThrows(ValidationException.class, () -> service.deleteGoodsCategory(1L));

        assertEquals("Loại hàng hóa đang được gán cho thuộc tính hàng hóa nên không thể xóa.", ex.getMessage());
        assertEquals(1, validEntity.getStatus());
        verify(repo, never()).save(any(GoodsCategory.class));
    }

    @Test
    void deleteGoodsCategory_Fail_HasReference() {
        when(repo.findById(1L)).thenReturn(Optional.of(validEntity));
        when(goodsRepository.existsByGoodsCategoryId(1L)).thenReturn(true);
        when(messageHelper.getMessage("goodsCategory.validation.hasReference"))
                .thenReturn("Loại hàng hóa đang được sử dụng trong danh mục hàng hóa, không thể xóa");

        ValidationException ex = assertThrows(ValidationException.class, () -> service.deleteGoodsCategory(1L));
        assertTrue(ex.getMessage().contains("đang được sử dụng"));
        verify(repo, never()).save(any(GoodsCategory.class));
    }

    @Test
    void deleteGoodsCategory_Fail_NotFound() {
        when(repo.findById(99L)).thenReturn(Optional.empty());
        when(messageHelper.getMessage("goodsCategory.notFound")).thenReturn("Không tìm thấy");

        ValidationException ex = assertThrows(ValidationException.class, () -> service.deleteGoodsCategory(99L));
        assertEquals("Không tìm thấy", ex.getMessage());
    }

    @Test
    void exportToExcel_Success() throws Exception {
        validDto.setId(1L);
        validDto.setMinistryCode("BTC, BCT");
        validDto.setMinistryCodes(List.of("BTC", "BCT"));
        validDto.setUpdatedAt(java.time.LocalDateTime.of(2026, 9, 29, 14, 30, 5));
        validDto.setUpdatedBy("hanx4");
        validDto.setStatus(1);

        ApDomain d1 = new ApDomain();
        d1.setCode("BTC");
        d1.setName("Bộ Tài chính");

        ApDomain d2 = new ApDomain();
        d2.setCode("BCT");
        d2.setName("Bộ Công Thương");

        when(apDomainRepository.findByTypeActive("MINISTRY")).thenReturn(List.of(d1, d2));

        byte[] result = service.exportToExcel(List.of(validDto));
        assertNotNull(result);
        assertTrue(result.length > 0);

        try (Workbook wb = new XSSFWorkbook(new java.io.ByteArrayInputStream(result))) {
            Sheet sheet = wb.getSheet("LoaiHangHoa");
            assertNotNull(sheet);
            Row row = sheet.getRow(1);
            // DTNN_2026_PM-132: cột Bộ/ngành phải ghi "MÃ - Tên" đồng nhất với danh sách trên giao diện
            assertEquals("BTC - Bộ Tài chính, BCT - Bộ Công Thương", row.getCell(2).getStringCellValue());

            // Ngày cập nhật (dd/MM/yyyy như màn danh sách) + Người cập nhật đứng trước Trạng thái
            Row header = sheet.getRow(0);
            assertEquals("Mục đích", header.getCell(3).getStringCellValue());
            assertEquals("Ngày cập nhật", header.getCell(4).getStringCellValue());
            assertEquals("Người cập nhật", header.getCell(5).getStringCellValue());
            assertEquals("Trạng thái", header.getCell(6).getStringCellValue());
            assertEquals("Mô tả", header.getCell(7).getStringCellValue());
            assertEquals("Bảo quản", row.getCell(3).getStringCellValue());
            assertEquals("29/09/2026", row.getCell(4).getStringCellValue());
            assertEquals("hanx4", row.getCell(5).getStringCellValue());
            assertEquals("Hiệu lực", row.getCell(6).getStringCellValue());

            // Tiêu đề phải nổi bật: in đậm, căn giữa
            CellStyle headerStyle = header.getCell(0).getCellStyle();
            assertTrue(wb.getFontAt(headerStyle.getFontIndex()).getBold());
            assertEquals(HorizontalAlignment.CENTER, headerStyle.getAlignment());
        }
    }

    @Test
    void downloadAttachment_Success() {
        DocumentFile docFile = DocumentFile.builder()
                .fileId(10L)
                .fileName("huongdan.pdf")
                .filePath("documents/huongdan.pdf")
                .build();
        when(documentFileRepository.findById(10L)).thenReturn(Optional.of(docFile));

        FileStorageService storageService = mock(FileStorageService.class);
        when(fileStorageManager.getDefault()).thenReturn(storageService);
        when(storageService.get(null, "documents/huongdan.pdf", null)).thenReturn("pdf-content".getBytes());

        FileDownloadDto dto = service.downloadAttachment(10L, null, null);

        assertNotNull(dto);
        assertEquals("huongdan.pdf", dto.getFileName());
        assertArrayEquals("pdf-content".getBytes(), dto.getContent());
    }

    @Test
    void downloadAttachment_NoKeyOrFileId_ThrowsValidationException() {
        when(messageHelper.getMessage("goodsCategory.attachment.notFound")).thenReturn("Không tìm thấy tệp");
        assertThrows(ValidationException.class, () -> service.downloadAttachment(null, null, null));
    }

    @Test
    void importExcel_NullFile_ThrowsException() {
        when(messageHelper.getMessage("goodsCategory.validation.file.required")).thenReturn("File is required");
        ValidationException ex = assertThrows(ValidationException.class, () -> service.importExcel(null));
        assertEquals("File is required", ex.getMessage());
    }

    @Test
    void getActiveGoodsClassNames_Success() {
        List<String> mockNames = List.of("Lương thực", "Muối trắng", "Vật tư cứu hộ cứu nạn");
        when(repo.findDistinctActiveGoodsClassNames()).thenReturn(mockNames);

        List<String> result = service.getActiveGoodsClassNames();

        assertNotNull(result);
        assertEquals(3, result.size());
        assertEquals("Lương thực", result.get(0));
        verify(repo).findDistinctActiveGoodsClassNames();
    }

    @Test
    void importExcel_PartialErrors_RecordsErrorsInLogAndResult() throws Exception {
        String[][] excelData = {
                {"Mã loại hàng hóa", "Tên loại hàng hóa", "Bộ/ngành quản lý", "Trạng thái", "Mô tả",
                        "Mục đích", "Mục đích (Khác)"},
                {"LH05", "Gạo tẻ", "BTC", "Hiệu lực", "Mô tả gạo tẻ", "Bảo quản", ""},
                {"LH02", "", "BTC", "Hiệu lực", "Thiếu tên loại hàng hóa", "Bảo quản", ""}
        };
        byte[] bytes = createSampleExcel(excelData);
        MockMultipartFile file = new MockMultipartFile("file", "test.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", bytes);

        when(messageHelper.getMessage("goodsCategory.import.log.statusHeader")).thenReturn("Trạng thái");
        when(messageHelper.getMessage("goodsCategory.import.log.detailHeader")).thenReturn("Chi tiết lỗi / Ghi chú");
        when(messageHelper.getMessage("goodsCategory.import.log.statusSuccess")).thenReturn("Thành công");
        when(messageHelper.getMessage("goodsCategory.import.log.statusFailed")).thenReturn("Thất bại");

        when(messageHelper.getMessage("goodsCategory.validation.goodsClassName.required")).thenReturn("Tên loại hàng hóa không được để trống");
        when(messageHelper.getMessage(eq("goodsCategory.import.log.codeSnippet"), anyString())).thenReturn(" (Mã: LH02)");
        when(messageHelper.getMessage(eq("goodsCategory.import.log.rowDetail"), any(), any(), any())).thenReturn("Dòng 3: Lỗi");
        when(messageHelper.getMessage("goodsCategory.import.log.successCreated")).thenReturn("Thành công (Thêm mới)");

        when(repo.save(any(GoodsCategory.class))).thenAnswer(inv -> {
            GoodsCategory gc = inv.getArgument(0);
            gc.setId(10L);
            return gc;
        });
        when(goodsCategoryMapper.toDto(any(GoodsCategory.class))).thenReturn(validDto);

        GoodsCategoryImportResultDto result = service.importExcel(file);

        ArgumentCaptor<GoodsCategory> savedCap = ArgumentCaptor.forClass(GoodsCategory.class);
        verify(repo).save(savedCap.capture());
        assertEquals("LH05", savedCap.getValue().getCategoryCode());
        assertEquals("BAO_QUAN", savedCap.getValue().getPurpose());
        assertNotNull(result);
        assertEquals(2, result.getTotalRows());
        assertEquals(1, result.getSuccessCount());
        assertEquals(1, result.getErrorCount());
        assertFalse(result.getFileContent().isEmpty());
        assertNotNull(result.getFileName());
        assertEquals(1, result.getErrorDetails().size());

        // Kiểm tra file log chỉ có đúng 1 sheet dữ liệu duy nhất
        byte[] logBytes = java.util.Base64.getDecoder().decode(result.getFileContent());
        try (Workbook logWb = WorkbookFactory.create(new java.io.ByteArrayInputStream(logBytes))) {
            assertEquals(1, logWb.getNumberOfSheets());
        }
    }

    // ---------- Mã nhập tay khi Thêm mới (md danh-muc-loai-hang.md 21/10) ----------

    private void stubCreatePath() {
        when(goodsCategoryMapper.toEntity(any(GoodsCategoryDto.class))).thenReturn(validEntity);
        when(repo.save(any(GoodsCategory.class))).thenReturn(validEntity);
        when(goodsCategoryMapper.toDto(validEntity)).thenReturn(validDto);
    }

    @Test
    void createGoodsCategory_keepsClientCode_trimmed() {
        validDto.setCategoryCode("  VT-CHCN ");
        stubCreatePath();

        service.createGoodsCategory(validDto);

        assertEquals("VT-CHCN", validDto.getCategoryCode());
        verify(repo).existsByCategoryCode("VT-CHCN");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void createGoodsCategory_blankCode_isRejected(String code) {
        validDto.setCategoryCode(code);
        when(messageHelper.getMessage("goodsCategory.validation.categoryCode.required"))
                .thenReturn("Mã loại hàng hóa không được để trống");

        ValidationException ex = assertThrows(ValidationException.class, () -> service.createGoodsCategory(validDto));
        assertEquals("Mã loại hàng hóa không được để trống", ex.getMessage());
        verify(repo, never()).save(any(GoodsCategory.class));
    }

    /** Mã đi vào query string `?type={MENU_CODE}_METHOD_{mã}` không encode, xuất Excel và log ⇒ chỉ [A-Z0-9_-]. */
    @ParameterizedTest
    @ValueSource(strings = {"lt", "A B", "A&type=STATUS", "A#x", "=1+1", "@SUM(A1)", "MUỐI", "A%25", "A\nB"})
    void createGoodsCategory_codeOutsideWhitelist_isRejected(String code) {
        validDto.setCategoryCode(code);
        when(messageHelper.getMessage("goodsCategory.validation.categoryCode.pattern"))
                .thenReturn("Mã loại hàng hóa chỉ được chứa chữ in hoa, số, _ và -");

        ValidationException ex = assertThrows(ValidationException.class, () -> service.createGoodsCategory(validDto));
        assertEquals("Mã loại hàng hóa chỉ được chứa chữ in hoa, số, _ và -", ex.getMessage());
        verify(repo, never()).save(any(GoodsCategory.class));
    }

    @Test
    void updateGoodsCategory_legacyCodeOutsideWhitelist_isNotBlocked() {
        validEntity.setCategoryCode("lt cu");
        validDto.setId(1L);
        when(repo.findById(1L)).thenReturn(Optional.of(validEntity));
        when(repo.save(any(GoodsCategory.class))).thenReturn(validEntity);
        when(goodsCategoryMapper.toDto(validEntity)).thenReturn(validDto);

        service.updateGoodsCategory(validDto);

        verify(repo).save(any(GoodsCategory.class));
    }

    @Test
    void createGoodsCategory_codeOver50_isRejected() {
        validDto.setCategoryCode("X".repeat(51));
        when(messageHelper.getMessage("goodsCategory.validation.categoryCode.maxLength"))
                .thenReturn("Mã loại hàng hóa không được quá 50 ký tự");

        assertThrows(ValidationException.class, () -> service.createGoodsCategory(validDto));
        verify(repo, never()).save(any(GoodsCategory.class));
    }

    @Test
    void updateGoodsCategory_neverChangesCategoryCode() {
        validDto.setId(1L);
        validDto.setCategoryCode("HACK");
        when(repo.findById(1L)).thenReturn(Optional.of(validEntity));
        when(repo.existsByCategoryCodeAndIdNot("LH01", 1L)).thenReturn(false);
        when(repo.save(any(GoodsCategory.class))).thenReturn(validEntity);
        when(goodsCategoryMapper.toDto(validEntity)).thenReturn(validDto);

        service.updateGoodsCategory(validDto);

        assertEquals("LH01", validEntity.getCategoryCode());
        verify(repo, never()).existsByCategoryCodeAndIdNot(eq("HACK"), any());
    }

    // ---------- Mục đích ----------

    @Test
    void createGoodsCategory_unknownPurpose_isRejected() {
        validDto.setPurpose("XYZ");
        when(messageHelper.getMessage("goodsCategory.validation.purpose.unknown", "XYZ")).thenReturn("Mục đích không hợp lệ");

        ValidationException ex = assertThrows(ValidationException.class, () -> service.createGoodsCategory(validDto));

        assertEquals("Mục đích không hợp lệ", ex.getMessage());
        verify(repo, never()).save(any(GoodsCategory.class));
    }

    @Test
    void createGoodsCategory_khacWithoutOther_isRejected() {
        validDto.setPurpose("KHAC");
        validDto.setPurposeOther("   ");
        when(messageHelper.getMessage("goodsCategory.validation.purposeOther.required")).thenReturn("Thiếu Mục đích (Khác)");

        ValidationException ex = assertThrows(ValidationException.class, () -> service.createGoodsCategory(validDto));

        assertEquals("Thiếu Mục đích (Khác)", ex.getMessage());
    }

    @Test
    void createGoodsCategory_khacOtherOver100_isRejected() {
        validDto.setPurpose("KHAC");
        validDto.setPurposeOther("x".repeat(101));
        when(messageHelper.getMessage("goodsCategory.validation.purposeOther.maxLength")).thenReturn("Quá 100 ký tự");

        ValidationException ex = assertThrows(ValidationException.class, () -> service.createGoodsCategory(validDto));

        assertEquals("Quá 100 ký tự", ex.getMessage());
    }

    @Test
    void createGoodsCategory_khacWithOther_trimsAndKeepsOther() {
        validDto.setPurpose("KHAC");
        validDto.setPurposeOther("  Huấn luyện  ");
        stubCreatePath();

        service.createGoodsCategory(validDto);

        assertEquals("KHAC", validDto.getPurpose());
        assertEquals("Huấn luyện", validDto.getPurposeOther());
    }

    /** Sheet BA: PURPOSE 0 Bảo quản · 1 Dự trữ · 2 Khác — bật sau deploy (bước 4), thay hẳn 3 mã chữ. */
    private void stubNewPurposeCodesOnly() {
        List<ApDomain> list = new ArrayList<>();
        String[][] rows = {{"0", "Bảo quản"}, {"1", "Dự trữ"}, {"2", "Khác"}};
        for (String[] r : rows) {
            ApDomain d = new ApDomain();
            d.setCode(r[0]);
            d.setName(r[1]);
            list.add(d);
        }
        when(apDomainRepository.findByTypeActive("PURPOSE")).thenReturn(list);
    }

    @Test
    void createGoodsCategory_newCodeKhacWithoutOther_isRejected() {
        stubNewPurposeCodesOnly();
        validDto.setPurpose("2");
        validDto.setPurposeOther("  ");
        when(messageHelper.getMessage("goodsCategory.validation.purposeOther.required")).thenReturn("Thiếu Mục đích (Khác)");

        ValidationException ex = assertThrows(ValidationException.class, () -> service.createGoodsCategory(validDto));

        assertEquals("Thiếu Mục đích (Khác)", ex.getMessage());
    }

    @Test
    void createGoodsCategory_legacyKhacResolvesToNewCodeWhenDomainAlreadySwitched() {
        stubNewPurposeCodesOnly();
        validDto.setPurpose("KHAC");
        validDto.setPurposeOther("  Huấn luyện  ");
        stubCreatePath();

        service.createGoodsCategory(validDto);

        // Nhập mã cũ nhưng danh mục đã bật mã mới ⇒ ghi mã mới; vẫn coi là "Khác" nên giữ Mục đích (Khác).
        assertEquals("2", validDto.getPurpose());
        assertEquals("Huấn luyện", validDto.getPurposeOther());
    }

    @Test
    void createGoodsCategory_nonKhacClearsPurposeOther() {
        validDto.setPurpose("DU_TRU");
        validDto.setPurposeOther("còn sót từ lần chọn Khác");
        stubCreatePath();

        service.createGoodsCategory(validDto);

        assertEquals("DU_TRU", validDto.getPurpose());
        assertNull(validDto.getPurposeOther());
    }

    @Test
    void createGoodsCategory_purposeAcceptsNameIgnoringCaseAndDiacritics() {
        validDto.setPurpose("du tru");
        stubCreatePath();

        service.createGoodsCategory(validDto);

        assertEquals("DU_TRU", validDto.getPurpose());
    }

    @Test
    void updateGoodsCategory_switchingFromKhacToOther_clearsPurposeOther() {
        validEntity.setPurpose("KHAC");
        validEntity.setPurposeOther("cũ");
        validDto.setId(1L);
        validDto.setPurpose("BAO_QUAN");
        validDto.setPurposeOther("cũ");
        when(repo.findById(1L)).thenReturn(Optional.of(validEntity));
        when(repo.save(any(GoodsCategory.class))).thenReturn(validEntity);
        when(goodsCategoryMapper.toDto(validEntity)).thenReturn(validDto);

        service.updateGoodsCategory(validDto);

        assertEquals("BAO_QUAN", validEntity.getPurpose());
        assertNull(validEntity.getPurposeOther());
    }

    @Test
    void exportToExcel_khacShowsOnlyKhacLabel() throws Exception {
        validDto.setPurpose("KHAC");
        validDto.setPurposeOther("Huấn luyện");

        byte[] result = service.exportToExcel(List.of(validDto));

        try (Workbook wb = new XSSFWorkbook(new java.io.ByteArrayInputStream(result))) {
            assertEquals("Khác", wb.getSheet("LoaiHangHoa").getRow(1).getCell(3).getStringCellValue());
        }
    }

    @Test
    void searchGoodsCategory_withPurposeFilter_runsSearch() {
        GoodsCategoryFilterRequest filter = new GoodsCategoryFilterRequest();
        filter.setPurpose("KHAC");
        SearchRequest<GoodsCategoryFilterRequest> request = new SearchRequest<>();
        request.setFilter(filter);
        when(repo.findAll(any(Specification.class), any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));

        PageableResponse<GoodsCategoryDto> response = service.searchGoodsCategory(request);

        assertNotNull(response);
        verify(repo).findAll(any(Specification.class), any(Pageable.class));
    }

    // ---------- Import: Mã bắt buộc, chưa có thì thêm mới, đã có thì ghi đè ----------

    private MockMultipartFile importFile(String[]... dataRows) throws Exception {
        List<String[]> all = new ArrayList<>();
        all.add(new String[]{"Mã loại hàng hóa", "Tên loại hàng hóa", "Bộ/ngành quản lý", "Trạng thái", "Mô tả",
                "Mục đích", "Mục đích (Khác)"});
        all.addAll(List.of(dataRows));
        return new MockMultipartFile("file", "t.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                createSampleExcel(all.toArray(new String[0][])));
    }

    @Test
    void importExcel_existingCode_overwritesPurposeFields() throws Exception {
        GoodsCategory existing = GoodsCategory.builder().id(5L).categoryCode("07").status(1)
                .purpose("BAO_QUAN").build();
        when(repo.findByCategoryCode("07")).thenReturn(Optional.of(existing));
        when(repo.save(any(GoodsCategory.class))).thenAnswer(inv -> inv.getArgument(0));
        when(goodsCategoryMapper.toDto(any(GoodsCategory.class))).thenReturn(validDto);

        GoodsCategoryImportResultDto result = service.importExcel(
                importFile(new String[]{"07", "Gạo", "BTC", "Hiệu lực", "", "Khác", " Huấn luyện "}));

        assertEquals(1, result.getSuccessCount());
        assertEquals("07", existing.getCategoryCode());
        assertEquals("KHAC", existing.getPurpose());
        assertEquals("Huấn luyện", existing.getPurposeOther());
    }

    @Test
    void importExcel_newCode_isCreatedWithThatCode() throws Exception {
        when(repo.findByCategoryCode("55")).thenReturn(Optional.empty());
        when(repo.save(any(GoodsCategory.class))).thenAnswer(inv -> inv.getArgument(0));
        when(goodsCategoryMapper.toDto(any(GoodsCategory.class))).thenReturn(validDto);

        GoodsCategoryImportResultDto result = service.importExcel(
                importFile(new String[]{"55", "Gạo", "BTC", "Hiệu lực", "", "Bảo quản", ""}));

        ArgumentCaptor<GoodsCategory> savedCap = ArgumentCaptor.forClass(GoodsCategory.class);
        verify(repo).save(savedCap.capture());
        assertEquals("55", savedCap.getValue().getCategoryCode());
        assertEquals(1, result.getSuccessCount());
        assertEquals(0, result.getErrorCount());
    }

    @Test
    void importExcel_blankCode_isRowError_notCreated() throws Exception {
        GoodsCategoryImportResultDto result = service.importExcel(
                importFile(new String[]{"", "Gạo", "BTC", "Hiệu lực", "", "Bảo quản", ""}));

        assertEquals(0, result.getSuccessCount());
        assertEquals(1, result.getErrorCount());
        verify(repo, never()).save(any(GoodsCategory.class));
        verify(messageHelper).getMessage("goodsCategory.validation.categoryCode.required");
    }

    @Test
    void importExcel_codeOutsideWhitelist_isRowError_notCreated() throws Exception {
        GoodsCategoryImportResultDto result = service.importExcel(importFile(
                new String[]{"=HYPERLINK(\"x\")", "Gạo", "BTC", "Hiệu lực", "", "Bảo quản", ""},
                new String[]{"A&type=STATUS", "Ngô", "BTC", "Hiệu lực", "", "Bảo quản", ""}));

        assertEquals(0, result.getSuccessCount());
        assertEquals(2, result.getErrorCount());
        verify(repo, never()).save(any(GoodsCategory.class));
        verify(messageHelper, times(2)).getMessage("goodsCategory.validation.categoryCode.pattern");
    }

    @Test
    void importExcel_missingOrInvalidPurpose_isRowError() throws Exception {
        GoodsCategoryImportResultDto result = service.importExcel(importFile(
                new String[]{"L1", "Gạo", "BTC", "Hiệu lực", "", "", ""},
                new String[]{"L2", "Ngô", "BTC", "Hiệu lực", "", "Linh tinh", ""},
                new String[]{"L3", "Mì", "BTC", "Hiệu lực", "", "Khác", ""}));

        assertEquals(3, result.getErrorCount());
        verify(repo, never()).save(any(GoodsCategory.class));
    }

    @Test
    void downloadTemplate_containsPurposeColumns() throws Exception {
        byte[] bytes = service.downloadTemplate();

        try (Workbook wb = new XSSFWorkbook(new java.io.ByteArrayInputStream(bytes))) {
            Row header = wb.getSheetAt(0).getRow(0);
            assertEquals("Mục đích", header.getCell(5).getStringCellValue());
            assertEquals("Mục đích (Khác)", header.getCell(6).getStringCellValue());
        }
    }

    private byte[] createSampleExcel(String[][] data) throws Exception {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Sheet1");
            for (int r = 0; r < data.length; r++) {
                Row row = sheet.createRow(r);
                for (int c = 0; c < data[r].length; c++) {
                    Cell cell = row.createCell(c);
                    cell.setCellValue(data[r][c]);
                }
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            workbook.write(out);
            return out.toByteArray();
        }
    }
}