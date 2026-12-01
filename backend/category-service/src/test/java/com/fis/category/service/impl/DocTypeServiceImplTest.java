package com.fis.category.service.impl;

import org.springframework.data.domain.Sort;
import com.business.common.repository.ApDomainRepository;
import com.fis.category.dto.DocTypeDto;
import com.fis.category.entity.DocType;
import com.fis.category.model.mapper.DocTypeMapper;
import com.fis.category.model.request.DocTypeFilterRequest;
import com.fis.category.repository.DocTemplateFieldRepository;
import com.fis.category.repository.DocTypeFieldRepository;
import com.fis.category.repository.DocTypeGridRepository;
import com.fis.category.repository.DocTypeListColRepository;
import com.fis.category.repository.DocTypeRepository;
import com.fis.category.repository.DocTypeSectionRepository;
import com.fis.category.repository.DossierTypeRepository;
import com.fis.common.model.Pagination;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link DocTypeServiceImpl}. Mỗi luật nghiệp vụ có tối thiểu 1 happy-path
 * và 1 error-path. Repository/Mapper/MessageHelper được mock; {@code repo} kế thừa từ
 * {@link com.fis.data.service.impl.BaseServiceImpl} được set qua {@link ReflectionTestUtils}.
 *
 * @author system
 * @since 2026-07-28
 */
@ExtendWith(MockitoExtension.class)
class DocTypeServiceImplTest {

    @Mock
    private DocTypeRepository repository;

    @Mock
    private DocTypeMapper mapper;

    @Mock
    private MessageHelper messageHelper;

    @Mock
    private DossierTypeRepository dossierTypeRepository;

    /*
     * 7 Sync component của cấu hình động (§ "Backend Danh mục chứng từ — cấu hình động") — mock
     * thuần, không stub gì thêm: Mockito trả collection/map RỖNG mặc định cho method không
     * stub, đủ để DocTypeServiceImpl chạy qua các bước điều phối (loadFullConfig/syncFullConfig)
     * mà không NPE. Logic THẬT của từng Sync có bộ test riêng, không lặp lại ở đây.
     */
    @Mock
    private DocTypeSectionSync docTypeSectionSync;

    @Mock
    private DocTypeGridSync docTypeGridSync;

    @Mock
    private DocTypeFieldSync docTypeFieldSync;

    @Mock
    private DocFieldRuleSync docFieldRuleSync;

    @Mock
    private DocTypeLookupSync docTypeLookupSync;

    @Mock
    private DocTemplateFieldSync docTemplateFieldSync;

    @Mock
    private DocTypeListColSync docTypeListColSync;

    @Mock
    private DocTypeSectionRepository docTypeSectionRepository;

    @Mock
    private DocTypeFieldRepository docTypeFieldRepository;

    @Mock
    private DocTypeGridRepository docTypeGridRepository;

    @Mock
    private DocTemplateFieldRepository docTemplateFieldRepository;

    @Mock
    private DocTypeListColRepository docTypeListColRepository;

    @Mock
    private ApDomainRepository apDomainRepository;

    private DocTypeServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new DocTypeServiceImpl(messageHelper, mapper,
                docTypeSectionSync, docTypeGridSync, docTypeFieldSync, docFieldRuleSync,
                docTypeLookupSync, docTemplateFieldSync, docTypeListColSync,
                docTypeSectionRepository, docTypeFieldRepository, docTypeGridRepository,
                docTemplateFieldRepository, docTypeListColRepository, new DocTypeConfigValidator(messageHelper, new com.fasterxml.jackson.databind.ObjectMapper(), mock(com.business.common.repository.ApDomainRepository.class)),
                mock(com.fis.integration.repository.ItgEndpointRepository.class), apDomainRepository);
        ReflectionTestUtils.setField(service, "repo", repository);
        lenient().when(repository.findByIdForConfigUpdate(any())).thenAnswer(inv -> repository.findById(inv.getArgument(0)));
        lenient().when(repository.findByCodeForConfigUpdate(any())).thenAnswer(inv -> repository.findByCode(inv.getArgument(0)));
        // loadFullConfig() đọc trường + tham số trong MỘT lượt (loadAllWithParams) rồi mới tách lưới/header.
        // Mock trả null mặc định ⇒ NPE ở mọi test đi qua getById/add/update. lenient: test không nạp cấu hình
        // (import, validate) không bị Mockito strict-stubs báo "thừa stub".
        lenient().when(docTypeFieldSync.loadAllWithParams(any()))
                .thenReturn(new DocTypeFieldSync.FieldsWithParams(List.of(), Map.of()));
    }

    private DocType entity(Long id, String code, String name, String symbol,
            String numberingRule, Integer status) {
        return DocType.builder()
                .docTypeId(id)
                .code(code)
                .name(name)
                .symbol(symbol)
                .numberingRule(numberingRule)
                .status(status)
                .build();
    }

    private DocTypeDto dto(Long id, String code, String name,
            String numberingRule, Integer status) {
        return DocTypeDto.builder()
                .docTypeId(id)
                .code(code)
                .name(name)
                .numberingRule(numberingRule)
                .status(status)
                .build();
    }

    // ===================== getDocTypeById =====================

    @Test
    void getDocTypeById_found_returnsDto() {
        DocType e = entity(
                1L,
                "CT001",
                "Phieu nhap kho",
                "PNK",
                "PNK/{Nam}/0001",
                1
        );
        DocTypeDto d = dto(1L, "CT001", "Phieu nhap kho", "PNK/{Nam}/0001", 1);
        when(repository.findById(1L)).thenReturn(Optional.of(e));
        when(mapper.toDocTypeDto(e)).thenReturn(d);

        DocTypeDto result = service.getDocTypeById(1L);

        assertThat(result).isEqualTo(d);
    }

    @Test
    void getDocTypeById_notFound_throwsValidationException() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getDocTypeById(99L)).isInstanceOf(ValidationException.class);

        verify(messageHelper).getMessage("docType.notFound", 99L);
    }

    // ===================== cache theo UPDATED_AT =====================

    @Test
    void getDocTypeById_cacheChiDungKhiMocUpdatedAtTrongDbKhongDoi() {
        java.time.LocalDateTime t1 = java.time.LocalDateTime.of(2026, 10, 13, 17, 33, 29);
        java.time.LocalDateTime t2 = t1.plusMinutes(5);
        DocType e = entity(1L, "CT001", "Phieu nhap kho", "PNK", "PNK/{Nam}/0001", 1);
        DocTypeDto d = dto(1L, "CT001", "Phieu nhap kho", "PNK/{Nam}/0001", 1);
        d.setUpdatedAt(t1);
        when(repository.findById(1L)).thenReturn(Optional.of(e));
        when(mapper.toDocTypeDto(e)).thenReturn(d);

        service.getDocTypeById(1L); // nạp lần đầu
        when(repository.findUpdatedAtById(1L)).thenReturn(Optional.of(t1));
        service.getDocTypeById(1L); // mốc không đổi ⇒ dùng cache
        verify(repository, times(1)).findById(1L);

        // Người khác lưu cấu hình (ở tiến trình khác) ⇒ mốc trong DB đổi ⇒ lần đọc kế tiếp phải nạp lại
        when(repository.findUpdatedAtById(1L)).thenReturn(Optional.of(t2));
        service.getDocTypeById(1L);
        verify(repository, times(2)).findById(1L);
    }

    // ===================== search =====================

    @Test
    void searchDocTypes_emptyFilterAndNoPagination_usesDefaultPageAndSort() {
        SearchRequest<DocTypeFilterRequest> request = new SearchRequest<>();
        Page<DocType> page = new PageImpl<>(Collections.emptyList());
        when(repository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(page);

        PageableResponse<DocTypeDto> result = service.searchDocTypes(request);

        assertThat(result.getContent()).isEmpty();
        assertThat(result.getTotalElements()).isZero();
    }

    @Test
    void searchDocTypes_withFilterAndPagination_mapsPageContent() {
        SearchRequest<DocTypeFilterRequest> request = new SearchRequest<>();
        DocTypeFilterRequest filter = new DocTypeFilterRequest();
        filter.setCode("CT");
        filter.setKeyword("nhap");
        request.setFilter(filter);
        Pagination pagination = new Pagination();
        pagination.setPage(2);
        pagination.setSize(5);
        request.setPagination(pagination);

        DocType e = entity(
                1L,
                "CT001",
                "Phieu nhap kho",
                "PNK",
                "PNK/{Nam}/0001",
                1
        );
        DocTypeDto d = dto(1L, "CT001", "Phieu nhap kho", "PNK/{Nam}/0001", 1);
        Page<DocType> page = new PageImpl<>(List.of(e));
        when(repository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(page);
        when(mapper.toDocTypeDto(e)).thenReturn(d);

        PageableResponse<DocTypeDto> result = service.searchDocTypes(request);

        assertThat(result.getContent()).containsExactly(d);
    }

    // ===================== addNewDocType =====================

    @Test
    void addNewDocType_missingCode_throwsValidationException() {
        DocTypeDto d = dto(null, null, "Ten", "R", 1);

        assertThatThrownBy(() -> service.addNewDocType(d)).isInstanceOf(ValidationException.class);

        verify(messageHelper).getMessage("docType.validation.code.required");
    }

    @Test
    void addNewDocType_missingName_throwsValidationException() {
        DocTypeDto d = dto(null, "CT001", null, "R", 1);

        assertThatThrownBy(() -> service.addNewDocType(d)).isInstanceOf(ValidationException.class);

        verify(messageHelper).getMessage("docType.validation.name.required");
    }

    // Gỡ 2026-09-09: 2 test thiếu loại hồ sơ / thiếu ký hiệu đòi validateCommon ném lỗi. Cả hai không còn
    // là phần của hợp đồng DocType: DTO không có 2 trường đó, cột SYMBOL của DOC_TYPE cho phép null trong
    // cả entity lẫn schema-oracle.sql, và form doc-type ở FE cũng không có ô nào cho chúng.
    // Giữ lại thì test đòi một luật không tồn tại; chúng cũng đỏ vì lý do khác hẳn cái định kiểm
    // (mapper là mock trả null nên setDocTypeId(null) ném NPE trước khi tới validate).

    @Test
    void addNewDocType_missingNumberingRule_throwsValidationException() {
        DocTypeDto d = dto(null, "CT001", "Ten", null, 1);

        assertThatThrownBy(() -> service.addNewDocType(d)).isInstanceOf(ValidationException.class);

        verify(messageHelper).getMessage("docType.validation.numberingRule.required");
    }

    // Sửa 2026-09-17: status KHÔNG còn bắt buộc. `DocTypeServiceImpl` (khối B30) cố ý bỏ nó
    // khỏi validateCommon và mặc định 1 khi create không truyền. Test cũ vẫn đòi ném
    // ValidationException nên đỏ — đổi sang kiểm đúng hành vi hiện tại.
    @Test
    void addNewDocType_missingStatus_defaultsToActive() {
        DocTypeDto d = dto(null, "CT001", "Ten", "R", null);
        DocType mapped = entity(null, "CT001", "Ten", "PNK", "R", null);
        when(repository.existsByCode("CT001")).thenReturn(false);
        when(mapper.toDocTypeEntity(d)).thenReturn(mapped);
        when(repository.save(any(DocType.class))).thenAnswer(i -> i.getArgument(0));
        when(mapper.toDocTypeDto(any(DocType.class)))
                .thenAnswer(i -> dto(1L, "CT001", "Ten", "R",
                        ((DocType) i.getArgument(0)).getStatus()));

        DocTypeDto result = service.addNewDocType(d);

        assertThat(result.getStatus()).isEqualTo(1);
    }

    @Test
    void addNewDocType_duplicateCode_throwsValidationException() {
        DocTypeDto d = dto(null, "CT001", "Ten", "R", 1);
        when(repository.existsByCode("CT001")).thenReturn(true);

        assertThatThrownBy(() -> service.addNewDocType(d)).isInstanceOf(ValidationException.class);

        verify(messageHelper).getMessage("docType.validation.code.duplicate", "CT001");
    }

    @Test
    void addNewDocType_success_setsCreatedAudit() {
        DocTypeDto d = dto(null, "CT001", "Phieu nhap kho", "PNK/{Nam}/0001", 1);
        DocType mapped = entity(
                null,
                "CT001",
                "Phieu nhap kho",
                "PNK",
                "PNK/{Nam}/0001",
                1
        );
        when(repository.existsByCode("CT001")).thenReturn(false);
        when(mapper.toDocTypeEntity(d)).thenReturn(mapped);
        when(repository.save(mapped)).thenAnswer(inv -> inv.getArgument(0));
        when(mapper.toDocTypeDto(mapped)).thenReturn(dto(1L, "CT001", "Phieu nhap kho", "PNK/{Nam}/0001", 1));

        DocTypeDto result = service.addNewDocType(d);

        assertThat(mapped.getStatus()).isEqualTo(1);
        assertThat(mapped.getCreatedAt()).isNotNull();
        assertThat(result.getCode()).isEqualTo("CT001");
        verify(repository).save(mapped);
    }

    // Chứng từ mới tạo ở Danh mục chứng từ (request không mang cấu hình) phải có sẵn cấu hình mặc định (§4).
    @Test
    void addNewDocType_withoutConfig_seedsDefaultSectionAndListColumns() {
        DocTypeDto d = dto(null, "CT002", "Phieu moi", "{So}", 1);
        DocType mapped = entity(null, "CT002", "Phieu moi", null, "{So}", 1);
        when(repository.existsByCode("CT002")).thenReturn(false);
        when(mapper.toDocTypeEntity(d)).thenReturn(mapped);
        when(repository.save(mapped)).thenAnswer(inv -> {
            DocType saved = inv.getArgument(0);
            saved.setDocTypeId(5L);
            return saved;
        });
        when(mapper.toDocTypeDto(mapped)).thenReturn(dto(5L, "CT002", "Phieu moi", "{So}", 1));

        service.addNewDocType(d);

        verify(docTypeSectionSync).seedDefault(5L);
        verify(docTypeListColSync).seedDefaults(5L);
    }

    @Test
    void addNewDocType_withExplicitConfig_doesNotSeedWhatTheRequestAlreadyDefines() {
        DocTypeDto d = dto(null, "CT003", "Phieu rieng", "{So}", 1);
        d.setSections(List.of());
        d.setListCols(List.of());
        DocType mapped = entity(null, "CT003", "Phieu rieng", null, "{So}", 1);
        when(repository.existsByCode("CT003")).thenReturn(false);
        when(mapper.toDocTypeEntity(d)).thenReturn(mapped);
        when(repository.save(mapped)).thenAnswer(inv -> {
            DocType saved = inv.getArgument(0);
            saved.setDocTypeId(6L);
            return saved;
        });
        when(mapper.toDocTypeDto(mapped)).thenReturn(dto(6L, "CT003", "Phieu rieng", "{So}", 1));

        service.addNewDocType(d);

        verify(docTypeSectionSync, never()).seedDefault(any());
        verify(docTypeListColSync, never()).seedDefaults(any());
    }

    // ===================== updateDocType =====================

    @Test
    void updateDocType_missingId_throwsValidationException() {
        DocTypeDto d = dto(null, "CT001", "Ten", "R", 1);

        assertThatThrownBy(() -> service.updateDocType(d)).isInstanceOf(ValidationException.class);

        verify(messageHelper).getMessage("docType.validation.id.required");
    }

    @Test
    void updateDocType_notFound_throwsValidationException() {
        DocTypeDto d = dto(1L, "CT001", "Ten", "R", 1);
        when(repository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateDocType(d)).isInstanceOf(ValidationException.class);

        verify(messageHelper).getMessage("docType.notFound", 1L);
    }

    // Sửa 2026-09-17: MÃ chứng từ nay READONLY khi sửa — `updateDocType` giữ nguyên mã đang có
    // trong DB và KHÔNG còn kiểm trùng mã. Test cũ đòi ném ValidationException nên đỏ; nay kiểm
    // đúng cái hợp đồng mới: mã client gửi lên bị bỏ qua.
    @Test
    void updateDocType_ignoresCodeSentByClient() {
        DocTypeDto d = dto(1L, "CT-KHAC", "Ten moi", "R", 1);
        DocType existing = entity(1L, "CT001", "Ten cu", "PNK", "R", 1);
        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        when(repository.save(any(DocType.class))).thenAnswer(i -> i.getArgument(0));
        when(mapper.toDocTypeDto(any(DocType.class)))
                .thenAnswer(i -> dto(1L, ((DocType) i.getArgument(0)).getCode(), "Ten moi", "R", 1));

        DocTypeDto result = service.updateDocType(d);

        assertThat(result.getCode()).isEqualTo("CT001");
        verify(repository, never()).existsByCodeAndIdNot(any(), any());
    }

    @Test
    void updateDocType_success_keepsOriginalCodeAndUpdatesOtherFields() {
        DocTypeDto d = dto(1L, "CT999-attempted-change", "Ten moi", "PXK/{Nam}/0002", 0);
        DocType existing = entity(
                1L,
                "CT001",
                "Ten cu",
                "PNK",
                "PNK/{Nam}/0001",
                1
        );
        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        // Bỏ stub existsByCodeAndIdNot: mã READONLY khi sửa nên updateDocType không còn
        // kiểm trùng mã — Mockito strict-stubs coi stub thừa là lỗi.
        when(repository.save(existing)).thenAnswer(inv -> inv.getArgument(0));
        when(mapper.toDocTypeDto(existing)).thenReturn(dto(1L, "CT001", "Ten moi", "PXK/{Nam}/0002", 0));

        DocTypeDto result = service.updateDocType(d);

        // Code không đổi dù dto gửi lên code khác — readonly khi update
        assertThat(existing.getCode()).isEqualTo("CT001");
        assertThat(existing.getName()).isEqualTo("Ten moi");

        // `symbol` GIỮ NGUYÊN giá trị cũ: `DocTypeDto` không có field `symbol` nên dto gửi lên
        // không mang được giá trị mới, và `updateDocType` cũng không set nó. Test cũ assert
        // "PXK" là bản còn sót từ khi DTO còn field đó.
        assertThat(existing.getSymbol()).isEqualTo("PNK");
        assertThat(existing.getNumberingRule()).isEqualTo("PXK/{Nam}/0002");
        assertThat(existing.getStatus()).isZero();
        assertThat(existing.getUpdatedAt()).isNotNull();
        assertThat(result.getCode()).isEqualTo("CT001");
    }

    // Ngừng hiệu lực từ màn danh sách chỉ gửi {id, code, name, numberingRule, status}. Request thiếu cột
    // cấu hình KHÔNG được hiểu là "đặt về mặc định" — trước đây nó xoá hành vi kho/duyệt + mẫu in + mô tả.
    @Test
    void updateDocType_requestWithoutConfigColumns_keepsBehaviourTemplateAndDescription() {
        DocType existing = entity(1L, "PNK", "Phieu nhap kho", null, "{So}", 1);
        existing.setStockEffect("IN");
        existing.setStockPostOn("CREATED");
        existing.setRequireApproval(1);
        existing.setTemplatePath("minio://dtnn-template/pnk.docx");
        existing.setTemplateEngine("JASPER");
        existing.setOutputFormat("DOCX");
        existing.setDescription("Mo ta cu");
        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        when(repository.save(existing)).thenAnswer(inv -> inv.getArgument(0));
        when(mapper.toDocTypeDto(existing)).thenReturn(dto(1L, "PNK", "Phieu nhap kho", "{So}", 0));

        service.updateDocType(dto(1L, "PNK", "Phieu nhap kho", "{So}", 0));

        assertThat(existing.getStatus()).isZero();
        assertThat(existing.getStockEffect()).isEqualTo("IN");
        assertThat(existing.getStockPostOn()).isEqualTo("CREATED");
        assertThat(existing.getRequireApproval()).isEqualTo(1);
        assertThat(existing.getTemplatePath()).isEqualTo("minio://dtnn-template/pnk.docx");
        assertThat(existing.getTemplateEngine()).isEqualTo("JASPER");
        assertThat(existing.getOutputFormat()).isEqualTo("DOCX");
        assertThat(existing.getDescription()).isEqualTo("Mo ta cu");
    }

    // ===================== DOC_GROUP (nhóm/tab chứng từ) =====================

    @Test
    void addNewDocType_docGroupInDomain_storesUppercaseCode() {
        DocTypeDto d = dto(null, "PNK", "Phieu nhap kho", "{So}", 1);
        d.setDocGroup(" stock_io ");
        DocType mapped = entity(null, "PNK", "Phieu nhap kho", null, "{So}", 1);
        when(repository.existsByCode("PNK")).thenReturn(false);
        when(mapper.toDocTypeEntity(d)).thenReturn(mapped);
        when(apDomainRepository.existsByTypeAndCode("DOC_GROUP", "STOCK_IO")).thenReturn(true);
        when(repository.save(mapped)).thenAnswer(inv -> inv.getArgument(0));
        when(mapper.toDocTypeDto(mapped)).thenReturn(dto(1L, "PNK", "Phieu nhap kho", "{So}", 1));

        service.addNewDocType(d);

        assertThat(mapped.getDocGroup()).isEqualTo("STOCK_IO");
    }

    @Test
    void addNewDocType_docGroupNotInDomain_throwsAndDoesNotSave() {
        DocTypeDto d = dto(null, "PNK", "Phieu nhap kho", "{So}", 1);
        d.setDocGroup("KHONG_CO");
        when(repository.existsByCode("PNK")).thenReturn(false);
        when(mapper.toDocTypeEntity(d)).thenReturn(entity(null, "PNK", "Phieu nhap kho", null, "{So}", 1));
        when(apDomainRepository.existsByTypeAndCode("DOC_GROUP", "KHONG_CO")).thenReturn(false);

        assertThatThrownBy(() -> service.addNewDocType(d)).isInstanceOf(ValidationException.class);

        verify(messageHelper).getMessage("docType.validation.docGroup.invalid", "KHONG_CO");
        verify(repository, never()).save(any());
    }

    @Test
    void updateDocType_docGroup_nullKeepsBlankClears() {
        DocType existing = entity(1L, "PNK", "Phieu nhap kho", null, "{So}", 1);
        existing.setDocGroup("STOCK_IO");
        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        when(repository.save(existing)).thenAnswer(inv -> inv.getArgument(0));
        when(mapper.toDocTypeDto(existing)).thenReturn(dto(1L, "PNK", "Phieu nhap kho", "{So}", 1));

        service.updateDocType(dto(1L, "PNK", "Phieu nhap kho", "{So}", 1));
        assertThat(existing.getDocGroup()).isEqualTo("STOCK_IO");

        DocTypeDto clear = dto(1L, "PNK", "Phieu nhap kho", "{So}", 1);
        clear.setDocGroup("");
        service.updateDocType(clear);
        assertThat(existing.getDocGroup()).isNull();
        verify(apDomainRepository, never()).existsByTypeAndCode(any(), any());
    }

    // ===================== updateDocTypeConfig =====================

    private DocType activeDocType(Long id, String code) {
        DocType e = entity(id, code, "Ten " + code, null, "{So}", 1);
        e.setDescription("Mo ta");
        return e;
    }

    @Test
    void updateDocTypeConfig_generalInfoChanged_throwsAndWritesNothing() {
        DocType existing = activeDocType(1L, "PNK");
        when(repository.findById(1L)).thenReturn(Optional.of(existing));

        DocTypeDto d = dto(1L, "PNK", "Ten bi sua", "{So}", 1);

        assertThatThrownBy(() -> service.updateDocTypeConfig(d)).isInstanceOf(ValidationException.class);

        verify(messageHelper).getMessage("docType.config.validation.generalInfoReadonly", "name");
        verify(repository, never()).save(any(DocType.class));
    }

    @Test
    void updateDocTypeConfig_statusChanged_throws() {
        DocType existing = activeDocType(1L, "PNK");
        when(repository.findById(1L)).thenReturn(Optional.of(existing));

        DocTypeDto d = DocTypeDto.builder().docTypeId(1L).status(0).build();

        assertThatThrownBy(() -> service.updateDocTypeConfig(d)).isInstanceOf(ValidationException.class);

        verify(messageHelper).getMessage("docType.config.validation.generalInfoReadonly", "status");
        verify(repository, never()).save(any(DocType.class));
    }

    @Test
    void updateDocTypeConfig_inactiveDocType_throws() {
        DocType existing = entity(1L, "BBGNHS", "Ten", null, "{So}", 0);
        when(repository.findById(1L)).thenReturn(Optional.of(existing));

        var invalidInput1 = DocTypeDto.builder().docTypeId(1L).build();
        assertThatThrownBy(() -> service.updateDocTypeConfig(invalidInput1))
                .isInstanceOf(ValidationException.class);

        verify(messageHelper).getMessage("docType.config.validation.inactive", "BBGNHS");
        verify(repository, never()).save(any(DocType.class));
    }

    @Test
    void updateDocTypeConfig_requestWithoutGeneralInfo_writesAllConfigColumnsAndSyncsChildren() {
        DocType existing = activeDocType(1L, "PNK");
        existing.setTemplatePath("minio://dtnn-template/cu.docx");
        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        when(repository.save(existing)).thenAnswer(inv -> inv.getArgument(0));
        when(mapper.toDocTypeDto(existing)).thenReturn(dto(1L, "PNK", "Ten PNK", "{So}", 1));

        DocTypeDto d = DocTypeDto.builder()
                .docTypeId(1L)
                .stockEffect("OUT")
                .stockPostOn("APPROVED")
                .requireApproval(1)
                .templatePath(null)
                .templateEngine("DOCX")
                .outputFormat("PDF")
                .sections(List.of())
                .build();

        service.updateDocTypeConfig(d);

        assertThat(existing.getStockEffect()).isEqualTo("OUT");
        assertThat(existing.getRequireApproval()).isEqualTo(1);
        // Cấu hình ghi ĐỦ: xoá đường dẫn mẫu trên màn Cấu hình phải xoá thật.
        assertThat(existing.getTemplatePath()).isNull();
        // Thông tin chung giữ nguyên.
        assertThat(existing.getName()).isEqualTo("Ten PNK");
        assertThat(existing.getNumberingRule()).isEqualTo("{So}");
        assertThat(existing.getDescription()).isEqualTo("Mo ta");
        assertThat(existing.getStatus()).isEqualTo(1);
        verify(docTypeSectionSync).replace(1L, List.of());
    }

    // ===================== copyDocTypeConfig / listCopyTargets =====================

    private DocType configured(Long id, String code) {
        DocType e = activeDocType(id, code);
        e.setStockEffect("IN");
        e.setRequireApproval(1);
        e.setTemplatePath("minio://dtnn-template/" + code + ".docx");
        return e;
    }

    @Test
    void copyDocTypeConfig_sameSourceAndTarget_throws() {
        assertThatThrownBy(() -> service.copyDocTypeConfig("pnk", "PNK")).isInstanceOf(ValidationException.class);

        verify(messageHelper).getMessage("docType.copyConfig.validation.sameDocType");
        verify(repository, never()).save(any(DocType.class));
    }

    @Test
    void copyDocTypeConfig_targetNotFound_throws() {
        when(repository.findByCode("PNK")).thenReturn(Optional.of(configured(1L, "PNK")));
        when(repository.findByCode("PXK")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.copyDocTypeConfig("PNK", "PXK")).isInstanceOf(ValidationException.class);

        verify(messageHelper).getMessage("docType.notFound.byCode", "PXK");
        verify(repository, never()).save(any(DocType.class));
    }

    @Test
    void copyDocTypeConfig_targetAlreadyConfigured_throwsAndKeepsTarget() {
        DocType target = configured(2L, "PXK");
        when(repository.findByCode("PNK")).thenReturn(Optional.of(configured(1L, "PNK")));
        when(repository.findByCode("PXK")).thenReturn(Optional.of(target));

        assertThatThrownBy(() -> service.copyDocTypeConfig("PNK", "PXK")).isInstanceOf(ValidationException.class);

        verify(messageHelper).getMessage("docType.copyConfig.validation.targetConfigured", "PXK");
        assertThat(target.getTemplatePath()).isEqualTo("minio://dtnn-template/PXK.docx");
        verify(repository, never()).save(any(DocType.class));
    }

    @Test
    void copyDocTypeConfig_inactiveTarget_throws() {
        when(repository.findByCode("PNK")).thenReturn(Optional.of(configured(1L, "PNK")));
        when(repository.findByCode("BBGNHS")).thenReturn(Optional.of(entity(3L, "BBGNHS", "Ten", null, "{So}", 0)));

        assertThatThrownBy(() -> service.copyDocTypeConfig("PNK", "BBGNHS")).isInstanceOf(ValidationException.class);

        verify(messageHelper).getMessage("docType.config.validation.inactive", "BBGNHS");
        verify(repository, never()).save(any(DocType.class));
    }

    @Test
    void copyDocTypeConfig_unconfiguredTarget_copiesConfigWithoutCreatingDocTypeOrTouchingGeneralInfo() {
        DocType source = configured(1L, "PNK");
        source.setStockPostOn("CREATED");
        DocType target = activeDocType(2L, "PXK");
        when(repository.findByCode("PNK")).thenReturn(Optional.of(source));
        when(repository.findByCode("PXK")).thenReturn(Optional.of(target));
        when(repository.save(target)).thenAnswer(inv -> inv.getArgument(0));
        when(mapper.toDocTypeDto(target)).thenReturn(dto(2L, "PXK", "Ten PXK", "{So}", 1));

        service.copyDocTypeConfig("PNK", "PXK");

        assertThat(target.getStockEffect()).isEqualTo("IN");
        assertThat(target.getStockPostOn()).isEqualTo("CREATED");
        assertThat(target.getRequireApproval()).isEqualTo(1);
        assertThat(target.getTemplatePath()).isEqualTo("minio://dtnn-template/PNK.docx");
        // Thông tin chung của đích giữ nguyên, và không có DOC_TYPE mới nào được lưu.
        assertThat(target.getCode()).isEqualTo("PXK");
        assertThat(target.getName()).isEqualTo("Ten PXK");
        verify(repository, times(1)).save(any(DocType.class));
        verify(repository, never()).existsByCode(any());
    }

    @Test
    void listCopyTargets_onlyActiveUnconfiguredAndNotTheSource() {
        DocType source = configured(1L, "PNK");
        DocType free = activeDocType(2L, "PXK");
        DocType alreadyConfigured = configured(3L, "BKCH");
        DocType inactive = entity(4L, "BBGNHS", "Ten", null, "{So}", 0);
        when(repository.findAll(any(Sort.class))).thenReturn(List.of(source, free, alreadyConfigured, inactive));
        when(mapper.toDocTypeDto(free)).thenReturn(dto(2L, "PXK", "Ten PXK", "{So}", 1));

        List<DocTypeDto> targets = service.listCopyTargets("PNK");

        assertThat(targets).extracting(DocTypeDto::getCode).containsExactly("PXK");
    }

    // ===================== deleteDocType =====================

    @Test
    void copyTargetWithOnlyDefaultSectionCodeButCustomLayoutIsProtected() {
        var target = activeDocType(2L, "PXK");
        when(repository.findByCode("PNK")).thenReturn(Optional.of(configured(1L, "PNK")));
        when(repository.findByCode("PXK")).thenReturn(Optional.of(target));
        when(docTypeSectionSync.load(2L)).thenReturn(List.of(com.fis.category.dto.DocTypeSectionDto.builder()
                .sectionCode("BASIS").name("Tiêu đề riêng").kind("FIELDS").colCount(3).collapsible(1)
                .defaultOpen(0).status(1).build()));
        assertThatThrownBy(() -> service.copyDocTypeConfig("PNK", "PXK")).isInstanceOf(ValidationException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void copyTargetWithCustomDefaultListColumnWidthIsProtected() {
        var target = activeDocType(2L, "PXK");
        when(repository.findByCode("PNK")).thenReturn(Optional.of(configured(1L, "PNK")));
        when(repository.findByCode("PXK")).thenReturn(Optional.of(target));
        var columns = DocTypeListColSync.DEFAULT_COLUMNS.stream().map(c -> com.fis.category.dto.DocTypeListColDto.builder()
                .fieldKey(c.getFieldKey()).label(c.getLabel()).inAdvFilter(c.getInAdvFilter()).filterOp(c.getFilterOp())
                .isDefault(c.getIsDefault()).widthPx(999).clickAction(c.getClickAction()).status(1).build()).toList();
        when(docTypeListColSync.load(2L)).thenReturn(columns);
        assertThatThrownBy(() -> service.copyDocTypeConfig("PNK", "PXK")).isInstanceOf(ValidationException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void copyLocksBothRecordsInCodeOrderAndPassesTheSourceSnapshot() {
        when(repository.findByCode("ZZZ")).thenReturn(Optional.of(configured(1L, "ZZZ")));
        when(repository.findByCode("AAA")).thenReturn(Optional.of(activeDocType(2L, "AAA")));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(mapper.toDocTypeDto(any())).thenReturn(dto(2L, "AAA", "Tên đích", "{So}", 1));
        service.copyDocTypeConfig("ZZZ", "AAA");
        var order = org.mockito.Mockito.inOrder(repository);
        order.verify(repository).findByCodeForConfigUpdate("AAA");
        order.verify(repository).findByCodeForConfigUpdate("ZZZ");
        verify(docTypeFieldSync).replace(org.mockito.ArgumentMatchers.eq(2L), any(), any(), any(),
                org.mockito.ArgumentMatchers.isA(DocTypeFieldSync.FieldsWithParams.class));
    }

    @Test
    void deleteDocType_notFound_throwsValidationException() {
        when(repository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deleteDocType(1L)).isInstanceOf(ValidationException.class);

        verify(repository, never()).deleteById(any());
    }

    @Test
    void deleteDocType_success_callsRepositoryDeleteById() {
        DocType existing = entity(
                1L,
                "CT001",
                "Ten",
                "PNK",
                "R",
                1
        );
        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        when(repository.save(existing)).thenAnswer(inv -> inv.getArgument(0));

        service.deleteDocType(1L);

        // Xoá MỀM: `DocTypeServiceImpl.deleteDocType` đặt STATUS = 0 rồi `save`, KHÔNG
        // `deleteById`. Đây là quy ước cho màn danh mục (Rule §11.13) — cũng là lý do
        // `CrudFeedbackService.confirmSoftDelete` ở FE nói "bản ghi sẽ chuyển trạng thái".
        // Test cũ `verify(deleteById)` là bản còn sót từ trước khi đổi sang xoá mềm.
        assertThat(existing.getStatus()).isZero();
        verify(repository, times(1)).save(existing);
        verify(repository, never()).deleteById(any());
    }

    // ===================== importExcel =====================

    @Test
    void importExcel_nullFile_throwsValidationException() {
        assertThatThrownBy(() -> service.importExcel(null)).isInstanceOf(ValidationException.class);

        verify(messageHelper).getMessage("docType.validation.file.required");
    }

    @Test
    void importExcel_invalidFormat_throwsValidationException() {
        MultipartFile file = new MockMultipartFile("file", "data.csv", "text/csv", "a,b".getBytes());

        assertThatThrownBy(() -> service.importExcel(file)).isInstanceOf(ValidationException.class);

        verify(messageHelper).getMessage("docType.validation.file.invalidFormat");
    }

    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private void stubNumberingRuleDomain() {
        when(apDomainRepository.findByTypeActive("NUMBERING_RULE")).thenReturn(List.of(
                com.business.common.entity.ApDomain.builder()
                        .type("NUMBERING_RULE").code("MaChungTu").name("Mã chứng từ").value("{MaChungTu}").build(),
                com.business.common.entity.ApDomain.builder()
                        .type("NUMBERING_RULE").code("So").name("Số thứ tự").value("{So}").build()));
    }

    @Test
    void importExcel_dongMoi_thiInsertVaGhepNguyenTacTuMaThanhPhan() throws Exception {
        MultipartFile file = new MockMultipartFile("file", "doc-type.xlsx", XLSX,
                buildSampleWorkbook("CT001", "Phieu nhap kho", "MaChungTu,So"));

        stubNumberingRuleDomain();
        when(repository.existsByCode("CT001")).thenReturn(false);
        when(repository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));
        when(mapper.toDocTypeDtos(any()))
                .thenReturn(List.of(dto(1L, "CT001", "Phieu nhap kho", "R", 1)));

        List<DocTypeDto> result = service.importExcel(file);

        assertThat(result).hasSize(1);
        @SuppressWarnings("unchecked")
        org.mockito.ArgumentCaptor<List<DocType>> saved = org.mockito.ArgumentCaptor.forClass(List.class);
        verify(repository).saveAll(saved.capture());
        assertThat(saved.getValue()).singleElement().satisfies(d -> {
            assertThat(d.getNumberingRule()).isEqualTo("{MaChungTu}/{So}");
            assertThat(d.getStatus()).isEqualTo(1);
        });
    }

    /** Trùng Mã chứng từ với bản ghi đã có → báo lỗi, không ghi gì (không ghi đè). */
    @Test
    void importExcel_maDaTonTai_thiBaoLoiVaKhongGhi() throws Exception {
        MultipartFile file = new MockMultipartFile("file", "doc-type.xlsx", XLSX,
                buildSampleWorkbook("CT001", "Ten moi", "MaChungTu,So"));

        stubNumberingRuleDomain();
        when(repository.existsByCode("CT001")).thenReturn(true);

        assertThatThrownBy(() -> service.importExcel(file))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Dòng 2");
        verify(repository, never()).saveAll(any());
    }

    @Test
    void importExcel_maThanhPhanLa_thiBaoLoiVaKhongGhi() throws Exception {
        MultipartFile file = new MockMultipartFile("file", "doc-type.xlsx", XLSX,
                buildSampleWorkbook("CT001", "Ten", "MaChungTu,KhongCo"));

        stubNumberingRuleDomain();
        when(repository.existsByCode("CT001")).thenReturn(false);

        assertThatThrownBy(() -> service.importExcel(file))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("KhongCo");
        verify(repository, never()).saveAll(any());
    }

    /** Bố cục file mẫu: A Mã (*) · B Tên (*) · C Mã thành phần sinh số (*) · D Mô tả. */
    private byte[] buildSampleWorkbook(String code, String name, String components) throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Chứng từ");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("Mã chứng từ (*)");
            header.createCell(1).setCellValue("Tên chứng từ (*)");
            header.createCell(2).setCellValue("Mã thành phần sinh số (*)");
            header.createCell(3).setCellValue("Mô tả");

            Row data = sheet.createRow(1);
            data.createCell(0).setCellValue(code);
            data.createCell(1).setCellValue(name);
            data.createCell(2).setCellValue(components);

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            workbook.write(out);
            return out.toByteArray();
        }
    }

    // ===================== exportToExcel =====================

    @Test
    void exportToExcel_generatesNonEmptyWorkbookBytes() {
        // KHÔNG stub `dossierTypeRepository`: `exportToExcel` không còn tra loại hồ sơ nữa
        // (EXPORT_HEADERS chỉ có STT / Mã / Tên / Ngày cập nhật / Người cập nhật / Trạng thái).
        // Stub thừa làm Mockito strict-stubs ném UnnecessaryStubbingException.
        //
        // Sửa 2026-09-17: `exportToExcel` nay nhận SearchRequest chứ không nhận sẵn List —
        // export phải lấy TOÀN BỘ theo filter, không đi qua searchDocTypes (vốn có phân trang).
        // Test cũ còn truyền List nên module test của category-service KHÔNG biên dịch được,
        // kéo theo `./gradlew build` của service này hỏng từ lâu mà không ai chạy tới.
        DocType docType = entity(1L, "CT001", "Phieu nhap kho", null, "PNK/{Nam}/0001", 1);
        when(repository.findAll(any(Specification.class), any(Sort.class)))
                .thenReturn(List.of(docType));
        when(mapper.toDocTypeDto(docType))
                .thenReturn(dto(1L, "CT001", "Phieu nhap kho", "PNK/{Nam}/0001", 1));

        byte[] result = service.exportToExcel(new SearchRequest<>());

        assertThat(result).isNotEmpty();
    }
}
