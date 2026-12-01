package com.fis.category.service.impl;

import com.business.common.entity.ApDomain;
import com.business.common.entity.SyncArea;
import com.business.common.repository.ApDomainRepository;
import com.business.common.repository.SyncAreaRepository;
import com.fis.category.dto.InspectionOrgDto;
import com.fis.category.dto.InspectionOrgImportResultDto;
import com.fis.category.entity.InspectionOrg;
import com.fis.category.entity.InspectionOrgType;
import com.fis.category.model.mapper.InspectionOrgMapperImpl;
import com.fis.category.model.request.InspectionOrgFilterRequest;
import com.fis.category.repository.DocumentFileRepository;
import com.fis.category.repository.DocumentLinkRepository;
import com.fis.category.repository.DocumentRepository;
import com.fis.category.repository.InspectionOrgRepository;
import com.fis.category.repository.InspectionOrgTypeRepository;
import com.fis.category.util.InspectionOrgExcelHelper;
import com.fis.common.model.Pagination;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.core.helper.MessageHelper;
import com.fis.file.service.FileStorageManager;
import jakarta.validation.ValidationException;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

/**
 * Test nghiệp vụ Tổ chức đánh giá sự phù hợp. MessageHelper trả về chính KHÓA thông báo nên assert theo khóa;
 * mapper và Excel helper là bản thật (không mock) để test bao cả đường map/đọc file.
 */
@ExtendWith(MockitoExtension.class)
class InspectionOrgServiceImplTest {

    @Mock
    private InspectionOrgRepository repo;
    @Mock
    private InspectionOrgTypeRepository typeRepo;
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
    @Mock
    private SyncAreaRepository syncAreaRepository;

    private InspectionOrgServiceImpl service;

    @BeforeEach
    void setUp() {
        // getMessage(key, args...) -> trả về key: assert theo khóa, không phụ thuộc locale/bản dịch.
        MessageHelper messageHelper = mock(MessageHelper.class,
                inv -> inv.getArguments().length > 0 && inv.getArgument(0) instanceof String ? inv.getArgument(0) : null);
        service = new InspectionOrgServiceImpl(messageHelper, new InspectionOrgMapperImpl(), typeRepo,
                documentLinkRepository, documentRepository, documentFileRepository, apDomainRepository,
                fileStorageManager, new InspectionOrgExcelHelper(messageHelper),
                new InspectionOrgAreaResolver(new SyncAreaLookup(syncAreaRepository, messageHelper), messageHelper));
        ReflectionTestUtils.setField(service, "repo", repo);

        lenient().when(apDomainRepository.findByTypeActive("ORGANIZATION_TYPE")).thenReturn(List.of(
                domain("ThuNghiem", "Thử nghiệm"), domain("GiamDinh", "Giám định"), domain("KiemDinh", "Kiểm định"),
                domain("HieuChuan", "Hiệu chuẩn"), domain("Khac", "Khác")));
        lenient().when(repo.save(any(InspectionOrg.class))).thenAnswer(inv -> withId(inv.getArgument(0)));
        lenient().when(repo.saveAndFlush(any(InspectionOrg.class))).thenAnswer(inv -> withId(inv.getArgument(0)));
    }

    private static InspectionOrg withId(InspectionOrg e) {
        if (e.getId() == null) {
            e.setId(100L);
        }
        return e;
    }

    private static ApDomain domain(String code, String name) {
        return ApDomain.builder().type("ORGANIZATION_TYPE").code(code).name(name).status(1).build();
    }

    private static InspectionOrgDto validDto() {
        return InspectionOrgDto.builder()
                .taxCode("0100108456").name("Công ty CP Giám định Vinacontrol").shortName("Vinacontrol")
                .orgTypes(new ArrayList<>(List.of("GiamDinh", "ThuNghiem")))
                .representative("Nguyễn Văn Hùng").representativeIdNo("001087012345")
                .province("Hải Phòng").ward("Phường Ngô Quyền").address("80 Phạm Minh Đức")
                .phone("0225.3836.814").email("hp@vinacontrol.com.vn")
                .registrationNo("1024/GCN-TĐC")
                .registrationEffectiveDate(LocalDate.of(2022, 1, 15)).registrationExpiryDate(LocalDate.of(2027, 1, 14))
                .foundedDate(LocalDate.of(1957, 3, 4))
                .build();
    }

    private static InspectionOrg existing(long id, String taxCode, int status) {
        return InspectionOrg.builder().id(id).taxCode(taxCode).name("Tên cũ").address("Địa chỉ cũ").province("Hà Nội")
                .ward("Phường Ba Đình").phone("024").representative("Người cũ").foundedDate(LocalDate.of(2000, 1, 1))
                .status(status).createdBy("u1").build();
    }

    private static void assertInvalid(String messageKey, Runnable action) {
        ValidationException ex = assertThrows(ValidationException.class, action::run);
        assertEquals(messageKey, ex.getMessage());
    }

    // ───────────────────────────── create ─────────────────────────────

    @Test
    void create_success_setsActiveStatusAuditAndSavesOrgTypesInOrder() {
        when(repo.existsByTaxCode("0100108456")).thenReturn(false);

        InspectionOrgDto result = service.createInspectionOrg(validDto());

        ArgumentCaptor<InspectionOrg> saved = ArgumentCaptor.forClass(InspectionOrg.class);
        verify(repo).save(saved.capture());
        assertEquals(1, saved.getValue().getStatus());
        assertEquals("admin", saved.getValue().getCreatedBy());
        assertNotNull(saved.getValue().getCreatedAt());
        assertNull(saved.getValue().getOrgType(), "cột ORG_TYPE cũ không được ghi");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<InspectionOrgType>> types = ArgumentCaptor.forClass(List.class);
        verify(typeRepo).saveAll(types.capture());
        assertEquals(List.of("GiamDinh", "ThuNghiem"), types.getValue().stream().map(InspectionOrgType::getOrgType).toList());
        assertEquals(List.of(1, 2), types.getValue().stream().map(InspectionOrgType::getSortOrder).toList());
        assertEquals(100L, types.getValue().get(0).getInspectionOrgId());
        assertEquals(List.of("GiamDinh", "ThuNghiem"), result.getOrgTypes());
    }

    @Test
    void create_duplicateTaxCode_rejectedEvenForInactiveRecords() {
        when(repo.existsByTaxCode("0100108456")).thenReturn(true);

        assertInvalid("inspectionOrg.validation.taxCode.duplicate", () -> service.createInspectionOrg(validDto()));
        verify(repo, never()).save(any());
    }

    @Test
    void create_trimsTextAndConvertsBlankToNull() {
        InspectionOrgDto dto = validDto();
        dto.setTaxCode("  0100108456  ");
        dto.setShortName("   ");
        service.createInspectionOrg(dto);

        ArgumentCaptor<InspectionOrg> saved = ArgumentCaptor.forClass(InspectionOrg.class);
        verify(repo).save(saved.capture());
        assertEquals("0100108456", saved.getValue().getTaxCode());
        assertNull(saved.getValue().getShortName());
    }

    @Test
    void create_missingRequiredFields_failsWithRequiredMessage() {
        assertInvalid("inspectionOrg.validation.required", () -> service.createInspectionOrg(new InspectionOrgDto()));
        verify(repo, never()).save(any());
    }

    @Test
    void create_orgTypesRequired() {
        InspectionOrgDto dto = validDto();
        dto.setOrgTypes(new ArrayList<>());
        assertInvalid("inspectionOrg.validation.required", () -> service.createInspectionOrg(dto));
    }

    @Test
    void create_unknownOrgType_rejected() {
        InspectionOrgDto dto = validDto();
        dto.setOrgTypes(new ArrayList<>(List.of("KhongCo")));
        assertInvalid("inspectionOrg.validation.orgType.unknown", () -> service.createInspectionOrg(dto));
    }

    @Test
    void create_orgTypesAcceptNameAndAreDeduplicated() {
        InspectionOrgDto dto = validDto();
        dto.setOrgTypes(new ArrayList<>(List.of("Giám định", "GiamDinh", "thu nghiem")));
        service.createInspectionOrg(dto);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<InspectionOrgType>> types = ArgumentCaptor.forClass(List.class);
        verify(typeRepo).saveAll(types.capture());
        assertEquals(List.of("GiamDinh", "ThuNghiem"), types.getValue().stream().map(InspectionOrgType::getOrgType).toList());
    }

    @Test
    void create_orgTypeOtherKeptOnlyWhenKhacTicked() {
        InspectionOrgDto noKhac = validDto();
        noKhac.setOrgTypeOther("Loại lạ");
        service.createInspectionOrg(noKhac);

        InspectionOrgDto withKhac = validDto();
        withKhac.setTaxCode("0300768428");
        withKhac.setOrgTypes(new ArrayList<>(List.of("Khac")));
        withKhac.setOrgTypeOther("Loại lạ");
        service.createInspectionOrg(withKhac);

        ArgumentCaptor<InspectionOrg> saved = ArgumentCaptor.forClass(InspectionOrg.class);
        verify(repo, times(2)).save(saved.capture());
        assertNull(saved.getAllValues().get(0).getOrgTypeOther());
        assertEquals("Loại lạ", saved.getAllValues().get(1).getOrgTypeOther());
    }

    @Test
    void create_invalidEmail_rejected() {
        InspectionOrgDto dto = validDto();
        dto.setEmail("khong-phai-email");
        assertInvalid("inspectionOrg.validation.email.invalid", () -> service.createInspectionOrg(dto));
    }

    @Test
    void create_emailIsOptional() {
        InspectionOrgDto dto = validDto();
        dto.setEmail(null);
        assertDoesNotThrow(() -> service.createInspectionOrg(dto));
    }

    @Test
    void create_invalidPhone_rejected() {
        InspectionOrgDto dto = validDto();
        dto.setPhone("abc123");
        assertInvalid("inspectionOrg.validation.phone.invalid", () -> service.createInspectionOrg(dto));
    }

    @Test
    void create_expiryBeforeEffective_rejected() {
        InspectionOrgDto dto = validDto();
        dto.setRegistrationExpiryDate(LocalDate.of(2021, 12, 31));
        assertInvalid("inspectionOrg.validation.expiryBeforeEffective", () -> service.createInspectionOrg(dto));
    }

    @Test
    void create_expiryEqualToEffective_allowed() {
        InspectionOrgDto dto = validDto();
        dto.setRegistrationExpiryDate(dto.getRegistrationEffectiveDate());
        assertDoesNotThrow(() -> service.createInspectionOrg(dto));
    }

    @Test
    void create_tooLongName_rejected() {
        InspectionOrgDto dto = validDto();
        dto.setName("x".repeat(201));
        assertInvalid("inspectionOrg.validation.maxLength", () -> service.createInspectionOrg(dto));
    }

    // ───────────────────────────── update ─────────────────────────────

    @Test
    void update_requiresId() {
        assertInvalid("inspectionOrg.validation.id.required", () -> service.updateInspectionOrg(new InspectionOrgDto()));
    }

    @Test
    void update_notFound() {
        InspectionOrgDto dto = validDto();
        dto.setId(9L);
        when(repo.findById(9L)).thenReturn(Optional.empty());
        assertInvalid("inspectionOrg.notFound", () -> service.updateInspectionOrg(dto));
    }

    @Test
    void update_inactiveRecord_isReadOnly() {
        InspectionOrgDto dto = validDto();
        dto.setId(5L);
        when(repo.findById(5L)).thenReturn(Optional.of(existing(5L, "0100108456", 0)));

        assertInvalid("inspectionOrg.validation.inactiveReadonly", () -> service.updateInspectionOrg(dto));
        verify(repo, never()).save(any());
    }

    @Test
    void update_keepsTaxCodeStatusAndCreatedAudit_andReplacesOrgTypes() {
        InspectionOrg existing = existing(5L, "0100108456", 1);
        when(repo.findById(5L)).thenReturn(Optional.of(existing));
        InspectionOrgDto dto = validDto();
        dto.setId(5L);
        dto.setTaxCode("9999999999");   // client cố đổi MST: phải bị bỏ qua
        dto.setStatus(0);               // client cố đổi trạng thái: phải bị bỏ qua
        dto.setName("Tên mới");

        InspectionOrgDto result = service.updateInspectionOrg(dto);

        assertEquals("0100108456", existing.getTaxCode());
        assertEquals(1, existing.getStatus());
        assertEquals("Tên mới", existing.getName());
        assertEquals("u1", existing.getCreatedBy());
        assertEquals("admin", existing.getUpdatedBy());
        assertNotNull(existing.getUpdatedAt());
        verify(typeRepo).deleteByInspectionOrgId(5L);
        verify(typeRepo).saveAll(anyList());
        verify(repo, never()).existsByTaxCode(any());
        assertEquals("0100108456", result.getTaxCode());
    }

    // ───────────────────────────── delete ─────────────────────────────

    @Test
    void delete_isSoft_setsInactiveAndKeepsRecord() {
        InspectionOrg existing = existing(5L, "0100108456", 1);
        when(repo.findById(5L)).thenReturn(Optional.of(existing));

        service.deleteInspectionOrg(5L);

        assertEquals(0, existing.getStatus());
        assertEquals("admin", existing.getUpdatedBy());
        verify(repo).save(existing);
        verify(repo, never()).delete(any(InspectionOrg.class));
        verify(repo, never()).deleteById(any());
    }

    @Test
    void delete_alreadyInactive_isNoOp() {
        when(repo.findById(5L)).thenReturn(Optional.of(existing(5L, "0100108456", 0)));
        service.deleteInspectionOrg(5L);
        verify(repo, never()).save(any());
    }

    @Test
    void delete_notFound() {
        when(repo.findById(7L)).thenReturn(Optional.empty());
        assertInvalid("inspectionOrg.notFound", () -> service.deleteInspectionOrg(7L));
    }

    // ───────────────────────────── search / export ─────────────────────────────

    @Test
    void search_treatsPageAsOneBased_andAttachesOrgTypes() {
        SearchRequest<InspectionOrgFilterRequest> request = new SearchRequest<>();
        request.setFilter(new InspectionOrgFilterRequest());
        Pagination pagination = new Pagination();
        pagination.setPage(3);
        pagination.setSize(5);
        request.setPagination(pagination);

        InspectionOrg e = existing(1L, "0100108456", 1);
        when(repo.findAll(any(Specification.class), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(e)));
        when(typeRepo.findByInspectionOrgIdIn(any())).thenReturn(List.of(
                InspectionOrgType.builder().inspectionOrgId(1L).orgType("ThuNghiem").sortOrder(2).build(),
                InspectionOrgType.builder().inspectionOrgId(1L).orgType("GiamDinh").sortOrder(1).build()));

        PageableResponse<InspectionOrgDto> response = service.searchInspectionOrg(request);

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(repo).findAll(any(Specification.class), pageable.capture());
        assertEquals(2, pageable.getValue().getPageNumber(), "page 3 của FE (1-based) = trang 2 (0-based)");
        assertEquals(5, pageable.getValue().getPageSize());
        assertEquals(List.of("GiamDinh", "ThuNghiem"), response.getContent().get(0).getOrgTypes(), "xếp theo SORT_ORDER");
    }

    @Test
    void search_withoutFilterOrPagination_usesDefaults() {
        when(repo.findAll(any(Specification.class), any(Pageable.class))).thenReturn(Page.empty());
        PageableResponse<InspectionOrgDto> response = service.searchInspectionOrg(new SearchRequest<>());
        assertEquals(0, response.getTotalElements());
        verify(typeRepo, never()).findByInspectionOrgIdIn(any());
    }

    @Test
    void export_ignoresPagination_andWritesAllMatchingRows() throws Exception {
        SearchRequest<InspectionOrgFilterRequest> request = new SearchRequest<>();
        Pagination pagination = new Pagination();
        pagination.setPage(1);
        pagination.setSize(1);   // nếu export dùng phân trang thì chỉ ra 1 dòng
        request.setPagination(pagination);
        InspectionOrg a = existing(1L, "0100108456", 1);
        InspectionOrg b = existing(2L, "0300768428", 0);
        when(repo.findAll(any(Specification.class), any(Sort.class))).thenReturn(List.of(a, b));
        when(typeRepo.findByInspectionOrgIdIn(any())).thenReturn(List.of(
                InspectionOrgType.builder().inspectionOrgId(1L).orgType("GiamDinh").sortOrder(1).build(),
                InspectionOrgType.builder().inspectionOrgId(1L).orgType("ThuNghiem").sortOrder(2).build(),
                InspectionOrgType.builder().inspectionOrgId(1L).orgType("KiemDinh").sortOrder(3).build()));

        byte[] bytes = service.exportExcel(request);

        verify(repo, never()).findAll(any(Specification.class), any(Pageable.class));
        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            Sheet sheet = wb.getSheetAt(0);
            assertEquals(2, sheet.getLastRowNum(), "header + 2 dòng dữ liệu");
            assertEquals("Mã tổ chức (MST)", sheet.getRow(0).getCell(0).getStringCellValue());
            assertEquals("0100108456", sheet.getRow(1).getCell(0).getStringCellValue());
            assertEquals("Giám định; Thử nghiệm; Kiểm định", sheet.getRow(1).getCell(3).getStringCellValue(),
                    "xuất đủ nhãn, không cắt '; ...'");
            int last = sheet.getRow(0).getLastCellNum() - 1;
            assertEquals("Trạng thái", sheet.getRow(0).getCell(last).getStringCellValue());
            assertEquals("Hiệu lực", sheet.getRow(1).getCell(last).getStringCellValue());
            assertEquals("Hết hiệu lực", sheet.getRow(2).getCell(last).getStringCellValue());
        }
    }

    // ───────────────────────────── template / import ─────────────────────────────

    @Test
    void template_hasAllColumnHeadersOnly() throws Exception {
        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(service.downloadTemplate()))) {
            Sheet sheet = wb.getSheetAt(0);
            assertEquals(0, sheet.getLastRowNum());
            List<String> headers = new ArrayList<>();
            sheet.getRow(0).forEach(c -> headers.add(c.getStringCellValue()));
            assertEquals(InspectionOrgExcelHelper.Col.values().length, headers.size());
            assertTrue(headers.contains("Số văn bản/Số GCN đăng ký hoạt động"));
            assertTrue(headers.contains("Trạng thái"));
        }
    }

    @Test
    void import_mixedRows_partialSuccessAndLogColumns() throws Exception {
        // Dòng 1: hợp lệ, MST mới. Dòng 2: thiếu Tên tổ chức. Dòng 3: MST trùng bản Hết hiệu lực -> ghi đè, giữ trạng thái.
        InspectionOrg inactive = existing(8L, "0300768428", 0);
        when(repo.findByTaxCode("0100108456")).thenReturn(Optional.empty());
        when(repo.findByTaxCode("0300768428")).thenReturn(Optional.of(inactive));

        byte[] file = workbook(List.of(
                row("0100108456", "Công ty A", "Giám định; Thử nghiệm", "01/02/2022", ""),
                row("0200000001", "", "Giám định", "01/02/2022", ""),
                row("0300768428", "Công ty C", "Kiểm định", "2022-03-04", "")));

        InspectionOrgImportResultDto result = service.importExcel(
                new MockMultipartFile("file", "tc.xlsx", "application/octet-stream", file));

        assertEquals(3, result.getTotalRows());
        assertEquals(2, result.getSuccessCount());
        assertEquals(1, result.getErrorCount());
        assertEquals(1, result.getErrorDetails().size());
        assertTrue(logDetail(result, 2).contains("inspectionOrg.validation.required"));

        assertEquals(0, inactive.getStatus(), "import không tự kích hoạt lại bản Hết hiệu lực");
        assertEquals("Công ty C", inactive.getName());
        assertEquals("u1", inactive.getCreatedBy(), "ghi đè không đổi người tạo");
        assertEquals(LocalDate.of(2022, 3, 4), inactive.getRegistrationEffectiveDate());

        ArgumentCaptor<InspectionOrg> saved = ArgumentCaptor.forClass(InspectionOrg.class);
        verify(repo, times(2)).saveAndFlush(saved.capture());
        InspectionOrg created = saved.getAllValues().get(0);
        assertEquals(1, created.getStatus());
        assertEquals(LocalDate.of(2022, 2, 1), created.getRegistrationEffectiveDate());
        verify(typeRepo, times(2)).deleteByInspectionOrgId(any());

        try (Workbook log = new XSSFWorkbook(new ByteArrayInputStream(Base64.getDecoder().decode(result.getFileContent())))) {
            Sheet sheet = log.getSheetAt(0);
            Row header = sheet.getRow(0);
            int statusCol = header.getLastCellNum() - 2;
            assertEquals("inspectionOrg.import.log.statusHeader", header.getCell(statusCol).getStringCellValue());
            assertEquals("inspectionOrg.import.log.statusSuccess", sheet.getRow(1).getCell(statusCol).getStringCellValue());
            assertEquals("inspectionOrg.import.log.statusFailed", sheet.getRow(2).getCell(statusCol).getStringCellValue());
        }
    }

    @Test
    void import_statusColumnOverridesStatus() throws Exception {
        InspectionOrg active = existing(8L, "0300768428", 1);
        when(repo.findByTaxCode("0300768428")).thenReturn(Optional.of(active));
        List<String[]> rows = List.<String[]>of(row("0300768428", "Công ty C", "Kiểm định", "01/02/2022", "Hết hiệu lực"));

        service.importExcel(new MockMultipartFile("file", "tc.xlsx", "application/octet-stream", workbook(rows)));

        assertEquals(0, active.getStatus());
    }

    @Test
    void import_duplicateTaxCodeInsideFile_secondRowFails() throws Exception {
        when(repo.findByTaxCode("0100108456")).thenReturn(Optional.empty());
        byte[] file = workbook(List.of(
                row("0100108456", "Công ty A", "Giám định", "01/02/2022", ""),
                row("0100108456", "Công ty A bản 2", "Giám định", "01/02/2022", "")));

        InspectionOrgImportResultDto result = service.importExcel(
                new MockMultipartFile("file", "tc.xlsx", "application/octet-stream", file));

        assertEquals(1, result.getSuccessCount());
        assertEquals(1, result.getErrorCount());
        assertTrue(logDetail(result, 2).contains("inspectionOrg.validation.file.duplicateCodeInFile"));
    }

    @Test
    void import_unknownOrgTypeAndBadDate_reportedPerRow() throws Exception {
        byte[] file = workbook(List.<String[]>of(row("0100108456", "Công ty A", "Loại lạ", "31/31/2022", "")));

        InspectionOrgImportResultDto result = service.importExcel(
                new MockMultipartFile("file", "tc.xlsx", "application/octet-stream", file));

        assertEquals(0, result.getSuccessCount());
        String detail = logDetail(result, 1);
        assertTrue(detail.contains("inspectionOrg.validation.orgType.unknown"));
        assertTrue(detail.contains("inspectionOrg.import.invalidDate"));
        verify(repo, never()).saveAndFlush(any());
    }

    @Test
    void create_keysProvinceAndWardToSyncArea() {
        stubAreas();
        when(repo.existsByTaxCode("0100108456")).thenReturn(false);

        service.createInspectionOrg(validDto());

        ArgumentCaptor<InspectionOrg> saved = ArgumentCaptor.forClass(InspectionOrg.class);
        verify(repo).save(saved.capture());
        assertEquals(2L, saved.getValue().getProvinceId());
        assertEquals(1128L, saved.getValue().getWardId());
        assertEquals("Phường Ngô Quyền", saved.getValue().getWard());
    }

    @Test
    void import_provinceNotInSyncArea_reportedPerRow() throws Exception {
        stubAreas();
        byte[] file = workbook(List.<String[]>of(row("0100108456", "Công ty A", "Giám định", "01/01/2022", "")));

        InspectionOrgImportResultDto result = service.importExcel(
                new MockMultipartFile("file", "tc.xlsx", "application/octet-stream", file));

        assertEquals(0, result.getSuccessCount());
        assertTrue(logDetail(result, 1).contains("inspectionOrg.validation.province.unknown"));
        verify(repo, never()).saveAndFlush(any());
    }

    /** Danh mục địa bàn chỉ có Hải Phòng (mã 31) + Phường Ngô Quyền — Hà Nội trong file import là tỉnh lạ. */
    private void stubAreas() {
        when(syncAreaRepository.findByAreaLevelAndStatusOrderBySortOrderAscCodeAsc("TINH", 1)).thenReturn(List.of(
                SyncArea.builder().areaId(2L).code("31").name("Hải Phòng").areaLevel("TINH").status(1).build()));
        lenient().when(syncAreaRepository.findByParentId(2L)).thenReturn(List.of(
                SyncArea.builder().areaId(1128L).code("11311").name("Phường Ngô Quyền").parentId(2L).areaLevel("XA").status(1).build()));
    }

    @Test
    void import_missingRequiredColumn_rejectedBeforeAnyRow() throws Exception {
        try (Workbook wb = new XSSFWorkbook()) {
            Sheet sheet = wb.createSheet("S");
            sheet.createRow(0).createCell(0).setCellValue("Mã tổ chức (MST)");
            sheet.createRow(1).createCell(0).setCellValue("0100108456");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            wb.write(out);

            assertInvalid("inspectionOrg.validation.file.missingRequiredColumns", () -> service.importExcel(
                    new MockMultipartFile("file", "tc.xlsx", "application/octet-stream", out.toByteArray())));
        }
        verify(repo, never()).saveAndFlush(any());
    }

    @Test
    void import_unknownColumn_rejected() throws Exception {
        byte[] file = workbook(List.<String[]>of(row("0100108456", "Công ty A", "Giám định", "01/02/2022", "")), "Cột lạ");
        assertInvalid("inspectionOrg.validation.file.invalidColumns", () -> service.importExcel(
                new MockMultipartFile("file", "tc.xlsx", "application/octet-stream", file)));
    }

    @Test
    void import_rejectsNonExcelAndEmptyFile() {
        assertInvalid("inspectionOrg.validation.file.required", () -> service.importExcel(null));
        assertInvalid("inspectionOrg.validation.file.invalidFormat", () -> service.importExcel(
                new MockMultipartFile("file", "tc.csv", "text/csv", "a,b".getBytes())));
    }

    // ───────────────────────────── helpers dựng file Excel ─────────────────────────────

    /**
     * Nội dung cột "Chi tiết lỗi" của dòng {@code rowIndex} (0-based, dòng 0 là header) trong file log trả về.
     * Dùng ô log thay vì {@code errorDetails}: chuỗi đó được ghép qua message "rowDetail" nên với MessageHelper
     * giả (trả về khóa) sẽ không còn nội dung lỗi.
     */
    private static String logDetail(InspectionOrgImportResultDto result, int rowIndex) throws Exception {
        try (Workbook log = new XSSFWorkbook(new ByteArrayInputStream(Base64.getDecoder().decode(result.getFileContent())))) {
            Sheet sheet = log.getSheetAt(0);
            int detailCol = sheet.getRow(0).getLastCellNum() - 1;
            return sheet.getRow(rowIndex).getCell(detailCol).getStringCellValue();
        }
    }

    /** Một dòng dữ liệu theo thứ tự {@link #HEADERS}: MST, Tên, Loại, Ngày hiệu lực, Trạng thái (các cột bắt buộc còn lại điền sẵn). */
    private static String[] row(String taxCode, String name, String orgTypes, String effective, String status) {
        return new String[]{taxCode, name, orgTypes, "Nguyễn Văn A", "001087012345", "Hà Nội", "Phường Ba Đình",
                "1 Phố Huế", "024.3825.1234", "1024/GCN", effective, "01/01/1990", status};
    }

    private static final String[] HEADERS = {"Mã tổ chức (MST)", "Tên tổ chức", "Loại tổ chức", "Người đại diện",
            "Số CCCD người đại diện", "Tỉnh/Thành phố", "Phường/Xã", "Địa chỉ chi tiết", "Số điện thoại",
            "Số văn bản/Số GCN đăng ký hoạt động", "Ngày hiệu lực", "Ngày thành lập", "Trạng thái"};

    private static byte[] workbook(List<String[]> rows, String... extraHeaders) throws Exception {
        try (Workbook wb = new XSSFWorkbook()) {
            Sheet sheet = wb.createSheet("S");
            Row header = sheet.createRow(0);
            for (int i = 0; i < HEADERS.length; i++) {
                header.createCell(i).setCellValue(HEADERS[i]);
            }
            for (int i = 0; i < extraHeaders.length; i++) {
                header.createCell(HEADERS.length + i).setCellValue(extraHeaders[i]);
            }
            for (int r = 0; r < rows.size(); r++) {
                Row row = sheet.createRow(r + 1);
                String[] cells = rows.get(r);
                for (int c = 0; c < cells.length; c++) {
                    if (!cells[c].isEmpty()) {
                        row.createCell(c).setCellValue(cells[c]);
                    }
                }
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            wb.write(out);
            return out.toByteArray();
        }
    }
}
