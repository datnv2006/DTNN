package com.fis.category.service.impl;

import com.business.common.entity.ApDomain;
import com.business.common.repository.ApDomainRepository;
import com.fis.category.dto.RegulationTypeDto;
import com.fis.category.entity.Document;
import com.fis.category.entity.DocumentLink;
import com.fis.category.entity.RegulationType;
import com.fis.category.enums.StandardType;
import com.fis.category.model.mapper.RegulationTypeMapper;
import com.fis.category.model.request.DocumentReq;
import com.fis.category.model.request.RegulationTypeAttachmentReq;
import com.fis.category.model.request.RegulationTypeFilterRequest;
import com.fis.category.model.request.RegulationTypeReq;
import com.fis.category.model.response.DocumentRes;
import com.fis.category.repository.DocumentLinkRepository;
import com.fis.category.repository.GoodsCategoryRepository;
import com.fis.category.repository.DocumentRepository;
import com.fis.category.repository.RegulationTypeRepository;
import com.fis.category.service.DocumentService;
import com.fis.category.util.RegulationTypeExcelUtil;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.time.LocalDateTime;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("RegulationType Service Unit Tests")
class RegulationTypeServiceTest {

    @Mock
    private RegulationTypeRepository regulationTypeRepository;

    @Mock
    private DocumentLinkRepository documentLinkRepository;

    @Mock
    private DocumentRepository documentRepository; // Đã thêm lại mock này để tránh NullPointerException

    @Mock
    private DocumentService documentService;

    @Mock
    private MessageHelper messageHelper;

    @Mock
    private ApDomainRepository apDomainRepository;

    @Mock
    private RegulationTypeMapper regulationTypeMapper;

    @Mock
    private RegulationTypeExcelUtil regulationTypeExcelUtil;

    /**
     * THIEU MOCK NAY LA 4 TEST DO. {@code RegulationTypeServiceImpl.quyVeCategoryId} goi
     * {@code goodsCategoryRepository.findIdsByTen(...)} — dependency them vao tu lan doi
     * GOODS_CATEGORY sang tro bang khoa thay vi chuoi ten. Khong khai o day thi
     * {@code @InjectMocks} de field null va test do voi NullPointerException tai dong 633,
     * thong bao khong he nhac gi den nguyen nhan that (thieu mock).
     */
    @Mock
    private GoodsCategoryRepository goodsCategoryRepository;

    @Mock
    private PlatformTransactionManager transactionManager;

    @InjectMocks
    private RegulationTypeServiceImpl regulationTypeService;

    private List<ApDomain> mockApDomains;
    private List<RegulationType> mockRegulationTypes;
    private RegulationType mockEntity;
    private RegulationTypeDto mockDto;

    @BeforeEach
    void setUp() {
        mockEntity = createRegulationType(1L, "QCVN_0001", "QCVN", "01:2023/BYT", "An toàn thực phẩm", "BYT");
        mockDto = new RegulationTypeDto();
        mockDto.setId(1L);
        mockDto.setDocCode("QCVN_0001");

        lenient().when(transactionManager.getTransaction(any()))
                .thenAnswer(invocation -> new SimpleTransactionStatus());
        lenient().when(goodsCategoryRepository.findIdsByTen(anyString()))
                .thenReturn(Collections.singletonList(1L));
        lenient().when(goodsCategoryRepository.findDistinctActiveCategoryNames())
                .thenReturn(Collections.singletonList("Gạo"));
        lenient().when(regulationTypeRepository.save(any(RegulationType.class)))
                .thenReturn(mockEntity);
        lenient().when(regulationTypeRepository.saveAndFlush(any(RegulationType.class)))
                .thenReturn(mockEntity);

        mockApDomains = Arrays.asList(
                createApDomain("BTC", "Bộ Tài chính", "MINISTRY"),
                createApDomain("BCT", "Bộ Công Thương", "MINISTRY"),
                createApDomain("BYT", "Bộ Y tế", "MINISTRY")
        );
        lenient().when(apDomainRepository.findByTypeActive("MINISTRY")).thenReturn(mockApDomains);
        lenient().when(apDomainRepository.findByTypeOrderByCodeAsc("MINISTRY")).thenReturn(mockApDomains);

        List<ApDomain> mockIssuingBodies = Arrays.asList(
                createApDomain("TEST_DVBH_01", "Đơn vị test 01", "ISSUINGBODY")
        );
        lenient().when(apDomainRepository.findByTypeActive("ISSUINGBODY")).thenReturn(mockIssuingBodies);
        lenient().when(apDomainRepository.findByTypeOrderByCodeAsc("ISSUINGBODY")).thenReturn(mockIssuingBodies);

        mockRegulationTypes = Arrays.asList(
                mockEntity,
                createRegulationType(2L, "QCVN_0002", "TCVN", "02:2023/BTC", "Quản lý thuế", "BTC")
        );
    }

    // ==========================================
    // SEARCH TESTS
    // ==========================================
    @Nested
    @DisplayName("Search Tests")
    class SearchTests {

        @Test
        @DisplayName("Should search regulation types with filters successfully")
        void testSearchRegulationType_Success() {
            SearchRequest<RegulationTypeFilterRequest> request = new SearchRequest<>();
            RegulationTypeFilterRequest filter = new RegulationTypeFilterRequest();
            filter.setStandardType("QCVN");
            filter.setIssuerCode("BYT");
            request.setFilter(filter);

            Page<RegulationType> mockPage = new PageImpl<>(mockRegulationTypes);
            when(regulationTypeRepository.findAll(any(Specification.class), any(Pageable.class)))
                    .thenReturn(mockPage);
            when(regulationTypeMapper.toRegulationTypeDto(any(RegulationType.class))).thenReturn(mockDto);
            when(documentLinkRepository.findAttachmentsByObjectTypeAndObjectIds(anyString(), anyList()))
                    .thenReturn(Collections.emptyList());

            PageableResponse<RegulationTypeDto> result = regulationTypeService.searchRegulationType(request);

            assertNotNull(result);
            assertEquals(2, result.getContent().size());
            verify(regulationTypeRepository, times(1)).findAll(any(Specification.class), any(Pageable.class));
        }
    }

    // ==========================================
    // CREATE TESTS
    // ==========================================
    @Nested
    @DisplayName("Create Tests")
    class CreateTests {

        @Test
        @DisplayName("Should create regulation type successfully without files")
        void testCreateRegulationType_Success() {
            RegulationTypeReq req = createValidReq();
            req.setId(null);

            Document mockDocument = Document.builder().documentId(10L).description("File mô tả").build();
            when(documentRepository.findAllById(anyList())).thenReturn(Collections.singletonList(mockDocument));
            when(regulationTypeRepository.save(any(RegulationType.class))).thenReturn(mockEntity);
            when(regulationTypeMapper.toRegulationTypeDto(any(RegulationType.class))).thenReturn(mockDto);

            RegulationTypeDto result = regulationTypeService.createRegulationType(req, null);

            assertNotNull(result);
            verify(regulationTypeRepository, times(1)).save(any(RegulationType.class));
        }

        @Test
        @DisplayName("Should create regulation type successfully with new attachment file")
        void testCreateRegulationType_WithNewAttachment_Success() {
            RegulationTypeReq req = createValidReq();
            req.setId(null);

            RegulationTypeAttachmentReq newAttachment = new RegulationTypeAttachmentReq();
            newAttachment.setDocumentId(null);
            newAttachment.setFileName("NewAttachment.pdf");
            newAttachment.setContent("Mô tả file mới");
            req.setDocumentLinks(Collections.singletonList(newAttachment));

            MockMultipartFile file = new MockMultipartFile("files", "NewAttachment.pdf", "application/pdf", "content".getBytes());
            List<MultipartFile> files = Collections.singletonList(file);

            DocumentRes mockDocRes = DocumentRes.builder().documentId(100L).build();
            com.fis.category.model.response.DocumentFileRes mockFileRes = com.fis.category.model.response.DocumentFileRes.builder()
                    .filePath("uploads/NewAttachment.pdf")
                    .build();

            when(regulationTypeRepository.save(any(RegulationType.class))).thenReturn(mockEntity);
            when(documentService.createDocument(any(DocumentReq.class), anyList())).thenReturn(mockDocRes);
            when(documentService.getFilesByDocumentId(100L)).thenReturn(Collections.singletonList(mockFileRes));
            when(regulationTypeMapper.toRegulationTypeDto(any(RegulationType.class))).thenReturn(mockDto);

            RegulationTypeDto result = regulationTypeService.createRegulationType(req, files);

            assertNotNull(result);
            verify(documentService, times(1)).createDocument(any(DocumentReq.class), anyList());
            verify(documentLinkRepository, times(1)).save(any(DocumentLink.class));
            verify(regulationTypeRepository, times(1)).save(any(RegulationType.class));
        }

        @Test
        @DisplayName("TC_DM_QCVNTCVN_0263: Should throw ValidationException when attachment content exceeds 500 characters")
        void testCreateRegulationType_AttachmentContentExceeds500_ThrowsException() {
            RegulationTypeReq req = createValidReq();
            RegulationTypeAttachmentReq attachment = new RegulationTypeAttachmentReq();
            attachment.setDocumentId(50L);
            attachment.setFileName("Doc.pdf");
            attachment.setContent("a".repeat(501));
            req.setDocumentLinks(Collections.singletonList(attachment));

            when(messageHelper.getMessage(eq("regulationType.validation.attachment.content.maxLength"), any(), any()))
                    .thenReturn("Nội dung tài liệu đính kèm dòng 1 không được vượt quá 500 ký tự");

            ValidationException ex = assertThrows(ValidationException.class,
                    () -> regulationTypeService.createRegulationType(req, null));
            assertTrue(ex.getMessage().contains("500"));
        }

        @Test
        @DisplayName("Should copy document links when creating regulation type with existing documentIds")
        void testCreateRegulationType_WithExistingDocumentIds_CopyScenario() {
            RegulationTypeReq req = createValidReq();
            RegulationTypeAttachmentReq existingAttachment = new RegulationTypeAttachmentReq();
            existingAttachment.setDocumentId(50L);
            existingAttachment.setFileName("CopiedDoc.pdf");
            existingAttachment.setContent("Mô tả copy");
            req.setDocumentLinks(Collections.singletonList(existingAttachment));

            when(regulationTypeRepository.save(any(RegulationType.class))).thenReturn(mockEntity);
            when(regulationTypeMapper.toRegulationTypeDto(any(RegulationType.class))).thenReturn(mockDto);

            RegulationTypeDto result = regulationTypeService.createRegulationType(req, null);

            assertNotNull(result);
            verify(documentService, never()).createDocument(any(), any());
            verify(documentLinkRepository, times(1)).save(argThat(link -> 
                Long.valueOf(50L).equals(link.getDocumentId()) && "REGULATION_TYPES".equals(link.getObjectType())
            ));
        }

        @Test
        @DisplayName("Should resolve goods category ID via fallback when findIdsByTen returns empty")
        void testCreateRegulationType_GoodsCategoryFallback_Muoi() {
            RegulationTypeReq req = createValidReq();
            req.setId(null);
            req.setGoodClassName("Muối");

            when(goodsCategoryRepository.findIdsByTen("Muối")).thenReturn(Collections.emptyList());
            com.fis.category.entity.GoodsCategory muoiCategory = new com.fis.category.entity.GoodsCategory();
            muoiCategory.setId(99L);
            muoiCategory.setCategoryName("Muối");
            muoiCategory.setCategoryCode("MUOI");
            muoiCategory.setStatus(1);
            when(goodsCategoryRepository.findByStatus(1)).thenReturn(Collections.singletonList(muoiCategory));

            when(regulationTypeRepository.save(any(RegulationType.class))).thenAnswer(invocation -> {
                RegulationType saved = invocation.getArgument(0);
                assertEquals(99L, saved.getGoodsCategoryId());
                return mockEntity;
            });
            when(regulationTypeMapper.toRegulationTypeDto(any(RegulationType.class))).thenReturn(mockDto);

            RegulationTypeDto result = regulationTypeService.createRegulationType(req, null);
            assertNotNull(result);
            verify(goodsCategoryRepository, times(1)).findByStatus(1);
        }

        @Test
        @DisplayName("Should map issuer name 'Bộ Y tế' to code 'BYT' on save")
        void testCreateRegulationType_IssuerCodeMapping_BoYTeToBYT() {
            RegulationTypeReq req = createValidReq();
            req.setId(null);
            req.setIssuerCode("Bộ Y tế");

            when(regulationTypeRepository.save(any(RegulationType.class))).thenAnswer(invocation -> {
                RegulationType saved = invocation.getArgument(0);
                assertEquals("BYT", saved.getIssuerCode());
                return mockEntity;
            });
            when(regulationTypeMapper.toRegulationTypeDto(any(RegulationType.class))).thenReturn(mockDto);

            RegulationTypeDto result = regulationTypeService.createRegulationType(req, null);
            assertNotNull(result);
        }

        @Test
        @DisplayName("Should throw exception when req is null")
        void testCreateRegulationType_NullReq() {
            when(messageHelper.getMessage(anyString())).thenReturn("Request required");

            assertThrows(ValidationException.class, () -> regulationTypeService.createRegulationType(null, null));
        }

        @Test
        @DisplayName("Should throw exception when required field is empty")
        void testCreateRegulationType_MissingDocName() {
            RegulationTypeReq req = createValidReq();
            req.setDocName(null);
            when(messageHelper.getMessage(anyString())).thenReturn("Doc name required");

            assertThrows(ValidationException.class, () -> regulationTypeService.createRegulationType(req, null));
        }

        @Test
        @DisplayName("Should throw exception when docName exceeds 255 characters")
        void testCreateRegulationType_DocNameExceedsMaxLength() {
            RegulationTypeReq req = createValidReq();
            req.setDocName("A".repeat(256));
            when(messageHelper.getMessage("regulationType.validation.docName.maxLength", 255))
                    .thenReturn("Doc name exceeds 255 characters");

            assertThrows(ValidationException.class, () -> regulationTypeService.createRegulationType(req, null));
        }

        @Test
        @DisplayName("Should throw exception when symbol exceeds 100 characters")
        void testCreateRegulationType_SymbolExceedsMaxLength() {
            RegulationTypeReq req = createValidReq();
            req.setSymbol("S".repeat(101));
            when(messageHelper.getMessage("regulationType.validation.symbol.maxLength", 100))
                    .thenReturn("Symbol exceeds 100 characters");

            assertThrows(ValidationException.class, () -> regulationTypeService.createRegulationType(req, null));
        }

        @Test
        @DisplayName("Should throw exception when note exceeds 1000 characters")
        void testCreateRegulationType_NoteExceedsMaxLength() {
            RegulationTypeReq req = createValidReq();
            req.setNote("N".repeat(1001));
            when(messageHelper.getMessage("regulationType.validation.note.maxLength", 1000))
                    .thenReturn("Note exceeds 1000 characters");

            assertThrows(ValidationException.class, () -> regulationTypeService.createRegulationType(req, null));
        }

        @Test
        @DisplayName("Should throw exception when Khac standardType is missing standardTypeOther")
        void testCreateRegulationType_OtherTypeMissingOtherText() {
            RegulationTypeReq req = createValidReq();
            req.setStandardType("Khac");
            req.setStandardTypeOther(null);
            when(messageHelper.getMessage("regulationType.validation.standardTypeOther.required"))
                    .thenReturn("Loại tài liệu khác là bắt buộc");

            assertThrows(ValidationException.class, () -> regulationTypeService.createRegulationType(req, null));
        }

        @Test
        @DisplayName("Should allow Khac standardType when standardTypeOther is provided")
        void testCreateRegulationType_OtherTypeWithOtherText() {
            RegulationTypeReq req = createValidReq();
            req.setStandardType("Khac");
            req.setStandardTypeOther("Tài liệu nội bộ");
            when(regulationTypeRepository.save(any(RegulationType.class))).thenReturn(mockEntity);
            when(regulationTypeMapper.toRegulationTypeDto(any(RegulationType.class))).thenReturn(mockDto);

            assertDoesNotThrow(() -> regulationTypeService.createRegulationType(req, null));
        }

        @Test
        @DisplayName("Should throw exception when effectiveDate before issuedDate")
        void testCreateRegulationType_InvalidDates() {
            RegulationTypeReq req = createValidReq();
            LocalDateTime now = LocalDateTime.now();
            req.setIssuedDate(now);
            req.setEffectiveDate(now.minusDays(1));
            when(messageHelper.getMessage(anyString())).thenReturn("Effective date invalid");

            assertThrows(ValidationException.class, () -> regulationTypeService.createRegulationType(req, null));
        }

        @Test
        @DisplayName("Should throw exception when symbol is duplicate on create")
        void testCreateRegulationType_DuplicateSymbol() {
            RegulationTypeReq req = createValidReq();
            when(regulationTypeRepository.existsBySymbol(req.getSymbol())).thenReturn(true);
            when(messageHelper.getMessage(eq("regulationType.validation.symbol.duplicate"), any())).thenReturn("Symbol duplicate");

            assertThrows(ValidationException.class, () -> regulationTypeService.createRegulationType(req, null));
        }

        @Test
        @DisplayName("Should throw exception when docCode is duplicate on create")
        void testCreateRegulationType_DuplicateDocCode() {
            RegulationTypeReq req = createValidReq();
            when(regulationTypeRepository.existsByCodeAndIdNot("QCVN_0001", -1L)).thenReturn(true);
            when(messageHelper.getMessage(eq("regulationType.validation.docCode.duplicate"), any())).thenReturn("DocCode duplicate");

            assertThrows(ValidationException.class, () -> regulationTypeService.createRegulationType(req, null));
        }

        @Test
        @DisplayName("Should throw exception when docCode is blank on create")
        void testCreateRegulationType_BlankDocCode() {
            RegulationTypeReq req = createValidReq();
            req.setDocCode("   ");
            when(messageHelper.getMessage("regulationType.validation.docCode.required")).thenReturn("DocCode required");

            assertThrows(ValidationException.class, () -> regulationTypeService.createRegulationType(req, null));
        }

        @Test
        @DisplayName("Should allow free-form docCode with leading spaces trimmed")
        void testCreateRegulationType_FreeFormDocCode() {
            RegulationTypeReq req = createValidReq();
            req.setDocCode("  QCVN_K90  ");
            when(regulationTypeRepository.save(any(RegulationType.class))).thenAnswer(invocation -> {
                RegulationType saved = invocation.getArgument(0);
                assertEquals("QCVN_K90", saved.getDocCode(), "DocCode should be trimmed");
                return saved;
            });
            when(regulationTypeMapper.toRegulationTypeDto(any(RegulationType.class))).thenReturn(mockDto);

            assertDoesNotThrow(() -> regulationTypeService.createRegulationType(req, null));
        }

        @Test
        @DisplayName("Should throw exception when docCode exceeds 100 characters")
        void testCreateRegulationType_DocCodeExceedsMaxLength() {
            RegulationTypeReq req = createValidReq();
            req.setDocCode("Q".repeat(101));
            when(messageHelper.getMessage("regulationType.validation.docCode.maxLength", 100))
                    .thenReturn("DocCode exceeds 100 characters");

            assertThrows(ValidationException.class, () -> regulationTypeService.createRegulationType(req, null));
        }
    }

    // ==========================================
    // UPDATE TESTS
    // ==========================================
    @Nested
    @DisplayName("Update Tests")
    class UpdateTests {

        @Test
        @DisplayName("Should update regulation type successfully")
        void testUpdateRegulationType_Success() {
            RegulationTypeReq req = createValidReq();
            req.setId(1L);

            Document mockDocument = Document.builder().documentId(10L).description("File mô tả").build();
            when(documentRepository.findAllById(anyList())).thenReturn(Collections.singletonList(mockDocument));
            when(regulationTypeRepository.findById(1L)).thenReturn(Optional.of(mockEntity));
            when(regulationTypeRepository.save(any(RegulationType.class))).thenReturn(mockEntity);
            when(regulationTypeMapper.toRegulationTypeDto(any(RegulationType.class))).thenReturn(mockDto);

            DocumentLink existingLink = DocumentLink.builder().documentId(10L).objectType("REGULATION_TYPES").objectId(1L).build();
            when(documentLinkRepository.findByObjectTypeAndObjectId(anyString(), eq(1L)))
                    .thenReturn(Collections.singletonList(existingLink));

            RegulationTypeDto result = regulationTypeService.updateRegulationType(req, null);

            assertNotNull(result);
            verify(regulationTypeRepository, times(1)).save(any(RegulationType.class));
        }

        @Test
        @DisplayName("Should throw exception when ID is missing on update")
        void testUpdateRegulationType_MissingId() {
            RegulationTypeReq req = createValidReq();
            req.setId(null);
            when(messageHelper.getMessage(anyString())).thenReturn("ID is required");

            assertThrows(ValidationException.class, () -> regulationTypeService.updateRegulationType(req, null));
        }

        @Test
        @DisplayName("Should throw exception when entity not found on update")
        void testUpdateRegulationType_NotFound() {
            RegulationTypeReq req = createValidReq();
            req.setId(99L);
            when(regulationTypeRepository.findById(99L)).thenReturn(Optional.empty());
            when(messageHelper.getMessage(anyString(), any())).thenReturn("Not found");

            assertThrows(RuntimeException.class, () -> regulationTypeService.updateRegulationType(req, null));
        }

        @Test
        @DisplayName("Should throw exception when symbol is duplicate on update")
        void testUpdateRegulationType_DuplicateSymbol() {
            RegulationTypeReq req = createValidReq();
            req.setId(1L);
            when(regulationTypeRepository.findById(1L)).thenReturn(Optional.of(mockEntity));
            when(regulationTypeRepository.existsBySymbolAndIdNot(req.getSymbol(), 1L)).thenReturn(true);
            when(messageHelper.getMessage(eq("regulationType.validation.symbol.duplicate"), any())).thenReturn("Symbol duplicate");

            assertThrows(ValidationException.class, () -> regulationTypeService.updateRegulationType(req, null));
        }

        @Test
        @DisplayName("Should throw exception when entity is inactive (status = 0) on update")
        void testUpdateRegulationType_InactiveRecord() {
            RegulationTypeReq req = createValidReq();
            req.setId(1L);

            RegulationType inactiveEntity = createRegulationType(1L, "QCVN_0001", "QCVN", "01:2023/BYT", "An toàn thực phẩm", "BYT");
            inactiveEntity.setStatus(0);

            when(regulationTypeRepository.findById(1L)).thenReturn(Optional.of(inactiveEntity));
            when(messageHelper.getMessage("regulationType.validation.status.inactiveReadonly")).thenReturn("Bản ghi đã chuyển Hết hiệu lực, không thể cập nhật");

            ValidationException ex = assertThrows(ValidationException.class, () -> regulationTypeService.updateRegulationType(req, null));
            assertEquals("Bản ghi đã chuyển Hết hiệu lực, không thể cập nhật", ex.getMessage());
            verify(regulationTypeRepository, never()).save(any(RegulationType.class));
        }

        @Test
        @DisplayName("Should throw exception when attachment file is empty (0 byte) on update")
        void testUpdateRegulationType_EmptyAttachmentFile() {
            RegulationTypeReq req = createValidReq();
            req.setId(1L);

            RegulationTypeAttachmentReq newAttachment = new RegulationTypeAttachmentReq();
            newAttachment.setDocumentId(null);
            newAttachment.setFileName("file-rong.pdf");
            newAttachment.setContent("Mô tả file rỗng");
            req.setDocumentLinks(Collections.singletonList(newAttachment));

            MockMultipartFile emptyFile = new MockMultipartFile("files", "file-rong.pdf", "application/pdf", new byte[0]);
            List<MultipartFile> files = Collections.singletonList(emptyFile);

            when(regulationTypeRepository.findById(1L)).thenReturn(Optional.of(mockEntity));
            when(messageHelper.getMessage("regulationType.validation.attachment.fileEmpty", 1))
                    .thenReturn("Tệp đính kèm dòng 1 rỗng (0 byte), vui lòng chọn tệp khác");

            ValidationException ex = assertThrows(ValidationException.class, () -> regulationTypeService.updateRegulationType(req, files));
            assertEquals("Tệp đính kèm dòng 1 rỗng (0 byte), vui lòng chọn tệp khác", ex.getMessage());
            verify(regulationTypeRepository, never()).save(any(RegulationType.class));
        }

        @Test
        @DisplayName("Should throw exception when attachment row has no file on update")
        void testUpdateRegulationType_MissingAttachmentFile() {
            RegulationTypeReq req = createValidReq();
            req.setId(1L);

            RegulationTypeAttachmentReq newAttachment = new RegulationTypeAttachmentReq();
            newAttachment.setDocumentId(null);
            newAttachment.setFileName("missing.pdf");
            req.setDocumentLinks(Collections.singletonList(newAttachment));

            when(regulationTypeRepository.findById(1L)).thenReturn(Optional.of(mockEntity));
            when(messageHelper.getMessage("regulationType.validation.attachment.fileRequired", 1))
                    .thenReturn("Dòng tài liệu đính kèm thứ 1 chưa chọn file");

            ValidationException ex = assertThrows(ValidationException.class, () -> regulationTypeService.updateRegulationType(req, Collections.emptyList()));
            assertEquals("Dòng tài liệu đính kèm thứ 1 chưa chọn file", ex.getMessage());
            verify(regulationTypeRepository, never()).save(any(RegulationType.class));
        }
    }

    // ==========================================
    // DELETE TESTS
    // ==========================================
    @Nested
    @DisplayName("Delete Tests")
    class DeleteTests {

        @Test
        @DisplayName("Should delete regulation type (soft delete) successfully")
        void testDeleteRegulationType_Success() {
            when(regulationTypeRepository.findById(1L)).thenReturn(Optional.of(mockEntity));

            regulationTypeService.deleteRegulationType(1L);

            assertEquals(0, mockEntity.getStatus());
            assertNotNull(mockEntity.getUpdatedAt());
            verify(regulationTypeRepository, times(1)).save(mockEntity);
        }

        @Test
        @DisplayName("Should throw exception when deleting non-existing record")
        void testDeleteRegulationType_NotFound() {
            when(regulationTypeRepository.findById(99L)).thenReturn(Optional.empty());
            when(messageHelper.getMessage(anyString(), any())).thenReturn("Not found");

            assertThrows(RuntimeException.class, () -> regulationTypeService.deleteRegulationType(99L));
        }
    }

    // ==========================================
    // EXPORT & IMPORT TESTS
    // ==========================================
    @Nested
    @DisplayName("Export and Import Tests")
    class ExportImportTests {

        @Test
        @DisplayName("Should generate import template successfully")
        void testGenerateImportTemplate() throws Exception {
            byte[] mockBytes = "template bytes".getBytes();
            when(regulationTypeExcelUtil.generateTemplate()).thenReturn(mockBytes);

            byte[] template = regulationTypeService.generateImportTemplate();

            assertNotNull(template);
            assertTrue(template.length > 0);
            verify(regulationTypeExcelUtil, times(1)).generateTemplate();
        }

        @Test
        @DisplayName("Should export to excel successfully")
        void testExportToExcel_Success() throws Exception {
            when(apDomainRepository.findByTypeActive("MINISTRY")).thenReturn(mockApDomains);
            when(regulationTypeRepository.findAll(any(Specification.class), any(Sort.class)))
                    .thenReturn(mockRegulationTypes);

            byte[] mockExportBytes = "export data".getBytes();
            when(regulationTypeExcelUtil.exportData(anyList(), anyMap())).thenReturn(mockExportBytes);

            SearchRequest<RegulationTypeFilterRequest> request = new SearchRequest<>();
            byte[] bytes = regulationTypeService.exportToExcel(request);

            assertNotNull(bytes);
            assertTrue(bytes.length > 0);
            verify(regulationTypeExcelUtil, times(1)).exportData(anyList(), anyMap());
        }

        @Test
        @DisplayName("Should import from excel successfully")
        void testImportFromExcel_Success() throws Exception {
            MockMultipartFile file = new MockMultipartFile("file", "import.xlsx",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "dummy data".getBytes());

            when(apDomainRepository.findByTypeActive("MINISTRY")).thenReturn(mockApDomains);

            Map<String, Object> parseResult = new HashMap<>();
            List<Map<String, Object>> rows = new ArrayList<>();
            Map<String, Object> row1 = new HashMap<>();
            row1.put("docCode", "QCVN_0001");
            row1.put("standardType", "QCVN");
            row1.put("symbol", "01/2024");
            row1.put("docName", "Văn bản A");
            row1.put("goodClassName", "Hàng hóa A");
            row1.put("issuerCode", "BTC");
            row1.put("rowNumber", 2);
            rows.add(row1);

            parseResult.put("rows", rows);
            parseResult.put("errors", new ArrayList<>());

            when(regulationTypeExcelUtil.parseImportFile(any(InputStream.class), anyMap()))
                    .thenReturn(parseResult);
            when(regulationTypeRepository.findByDocCode("QCVN_0001")).thenReturn(Optional.of(mockEntity));

            Map<String, Object> result = regulationTypeService.importFromExcel(file);

            assertNotNull(result);
            assertEquals(1, result.get("success"));
            assertEquals(0, result.get("failed"));
            verify(regulationTypeExcelUtil, times(1)).parseImportFile(any(InputStream.class), anyMap());
        }

        @Test
        @DisplayName("Should fail row when docCode is missing in imported row")
        void testImportFromExcel_MissingDocCode_FailedRow() throws Exception {
            MockMultipartFile file = new MockMultipartFile("file", "import.xlsx",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "dummy data".getBytes());

            when(apDomainRepository.findByTypeActive("MINISTRY")).thenReturn(mockApDomains);

            Map<String, Object> parseResult = new HashMap<>();
            List<Map<String, Object>> rows = new ArrayList<>();
            Map<String, Object> row1 = new HashMap<>();
            row1.put("docCode", null);
            row1.put("standardType", "QCVN");
            row1.put("symbol", "01/2024");
            row1.put("docName", "Văn bản A");
            row1.put("issuerCode", "BTC");
            row1.put("rowNumber", 2);
            rows.add(row1);

            parseResult.put("rows", rows);
            parseResult.put("errors", new ArrayList<>());

            when(regulationTypeExcelUtil.parseImportFile(any(InputStream.class), anyMap()))
                    .thenReturn(parseResult);

            Map<String, Object> result = regulationTypeService.importFromExcel(file);

            assertNotNull(result);
            assertEquals(0, result.get("success"));
            assertEquals(1, result.get("failed"));
        }

        @Test
        @DisplayName("Should fail row when circularIssuerCode is inactive or not found in catalogue")
        void testImportFromExcel_InactiveCircularIssuerCode_FailedRow() throws Exception {
            MockMultipartFile file = new MockMultipartFile("file", "import.xlsx",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "dummy data".getBytes());

            when(apDomainRepository.findByTypeActive("MINISTRY")).thenReturn(mockApDomains);

            Map<String, Object> parseResult = new HashMap<>();
            List<Map<String, Object>> rows = new ArrayList<>();
            Map<String, Object> row1 = new HashMap<>();
            row1.put("docCode", "QCVN_0001");
            row1.put("standardType", "QCVN");
            row1.put("symbol", "01/2024");
            row1.put("docName", "Văn bản A");
            row1.put("issuerCode", "BTC");
            row1.put("circularIssuerCode", "Đơn vị test 02"); // Đơn vị hết hiệu lực hoặc không tồn tại
            row1.put("rowNumber", 2);
            rows.add(row1);

            parseResult.put("rows", rows);
            parseResult.put("errors", new ArrayList<>());

            when(regulationTypeExcelUtil.parseImportFile(any(InputStream.class), anyMap()))
                    .thenReturn(parseResult);
            when(messageHelper.getMessage(eq("regulationType.validation.circularIssuerCode.invalid"), any()))
                    .thenReturn("Mã đơn vị ban hành \"Đơn vị test 02\" không có trong ISSUINGBODY (sheet DM Đơn vị ban hành)");

            Map<String, Object> result = regulationTypeService.importFromExcel(file);

            assertNotNull(result);
            assertEquals(0, result.get("success"));
            assertEquals(1, result.get("failed"));
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> errors = (List<Map<String, Object>>) result.get("errors");
            assertNotNull(errors);
            assertEquals(1, errors.size());
            assertEquals(2, errors.get(0).get("row"));
            assertTrue(((String) errors.get(0).get("message")).contains("không có trong ISSUINGBODY"));
        }

        @Test
        @DisplayName("Should generate log file when import has errors")
        void testImportFromExcel_WithErrors_GeneratesLogFile() throws Exception {
            MockMultipartFile file = new MockMultipartFile("file", "import.xlsx",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "dummy data".getBytes());

            when(apDomainRepository.findByTypeActive("MINISTRY")).thenReturn(mockApDomains);

            Map<String, Object> parseResult = new HashMap<>();
            List<Map<String, Object>> rows = new ArrayList<>();
            Map<String, Object> row1 = new HashMap<>();
            row1.put("docCode", "QCVN_0001");
            row1.put("standardType", "INVALID_TYPE");
            row1.put("symbol", "01/2024");
            row1.put("docName", "Văn bản A");
            row1.put("goodClassName", "Hàng hóa A");
            row1.put("issuerCode", "BTC");
            row1.put("rowNumber", 2);
            rows.add(row1);

            List<Map<String, Object>> parseErrors = new ArrayList<>();
            Map<String, Object> parseErr = new HashMap<>();
            parseErr.put("row", 3);
            parseErr.put("message", "Thiếu cột bắt buộc");
            parseErrors.add(parseErr);

            parseResult.put("rows", rows);
            parseResult.put("errors", parseErrors);

            when(regulationTypeExcelUtil.parseImportFile(any(InputStream.class), anyMap()))
                    .thenReturn(parseResult);
            when(regulationTypeExcelUtil.generateImportLogExcel(any(), anyMap()))
                    .thenReturn("log file content".getBytes());

            Map<String, Object> result = regulationTypeService.importFromExcel(file);

            assertNotNull(result);
            assertEquals(0, result.get("success"));
            assertEquals(2, result.get("failed"));
            assertNotNull(result.get("fileContent"));
            assertNotNull(result.get("fileName"));
            assertTrue(((String) result.get("fileName")).startsWith("log_import_QCVN_TCVN_"));
            verify(regulationTypeExcelUtil, times(1)).generateImportLogExcel(any(), anyMap());
        }

        @Test
        @DisplayName("Should throw ValidationException when import file is empty")
        void testImportFromExcel_EmptyFile_ThrowsValidationException() {
            MockMultipartFile emptyFile = new MockMultipartFile("file", "empty.xlsx",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", new byte[0]);

            assertThrows(ValidationException.class, () -> regulationTypeService.importFromExcel(emptyFile));
        }
    }

    // ==========================================
    // UTILS & ENUM TESTS
    // ==========================================
    @Test
    @DisplayName("Should get standard types enum list correctly")
    void testGetStandardTypes() {
        List<Map<String, String>> result = regulationTypeService.getStandardTypes();

        assertNotNull(result);
        assertEquals(StandardType.values().length, result.size());
        assertTrue(result.stream().anyMatch(m -> "QCVN".equals(m.get("code"))));
    }

    // ==========================================
    // HELPER METHODS
    // ==========================================
    private RegulationTypeReq createValidReq() {
        RegulationTypeReq req = new RegulationTypeReq();
        req.setId(1L);
        req.setDocCode("QCVN_0001");
        req.setStandardType("QCVN");
        req.setSymbol("01:2023/BYT");
        req.setDocName("Quy chuẩn Kỹ thuật");
        req.setGoodClassName("Vật tư y tế");
        req.setIssuerCode("BYT");
        req.setIssuedDate(LocalDateTime.now().minusDays(5));
        req.setEffectiveDate(LocalDateTime.now().plusDays(5));
        req.setStatus(1);

        RegulationTypeAttachmentReq attachmentReq = new RegulationTypeAttachmentReq();
        attachmentReq.setDocumentId(10L);
        attachmentReq.setContent("File mô tả");
        req.setDocumentLinks(Collections.singletonList(attachmentReq));

        return req;
    }

    private ApDomain createApDomain(String code, String name, String type) {
        ApDomain domain = new ApDomain();
        domain.setCode(code);
        domain.setName(name);
        domain.setType(type);
        domain.setStatus(1);
        return domain;
    }

    private RegulationType createRegulationType(Long id, String docCode, String standardType,
                                                String symbol, String docName, String issuerCode) {
        RegulationType rt = new RegulationType();
        rt.setId(id);
        rt.setDocCode(docCode);
        rt.setStandardType(StandardType.fromString(standardType, messageHelper));
        rt.setSymbol(symbol);
        rt.setDocName(docName);
        rt.setGoodClassName("Test Goods");
        rt.setIssuerCode(issuerCode);
        rt.setIssuedDate(LocalDateTime.now());
        rt.setEffectiveDate(LocalDateTime.now().plusMonths(1));
        rt.setStatus(1);
        return rt;
    }
}