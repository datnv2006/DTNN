package com.fis.category.service.impl;

import com.business.common.entity.ApDomain;
import com.business.common.repository.ApDomainRepository;
import com.business.common.util.VietnameseText;
import com.fis.category.dto.InspectionOrgDto;
import com.fis.category.dto.InspectionOrgImportResultDto;
import com.fis.category.dto.SyncAreaOptionDto;
import com.fis.category.entity.Document;
import com.fis.category.entity.DocumentFile;
import com.fis.category.entity.DocumentLink;
import com.fis.category.entity.InspectionOrg;
import com.fis.category.entity.InspectionOrgType;
import com.fis.category.model.mapper.InspectionOrgMapper;
import com.fis.category.model.request.InspectionOrgFilterRequest;
import com.fis.category.model.response.FileDownloadDto;
import com.fis.category.repository.DocumentFileRepository;
import com.fis.category.repository.DocumentLinkRepository;
import com.fis.category.repository.DocumentRepository;
import com.fis.category.repository.InspectionOrgRepository;
import com.fis.category.repository.InspectionOrgTypeRepository;
import com.fis.category.service.InspectionOrgService;
import com.fis.category.specification.InspectionOrgSpecification;
import com.fis.category.util.InspectionOrgExcelHelper;
import com.fis.category.util.InspectionOrgExcelHelper.ImportRow;
import com.fis.category.util.InspectionOrgExcelHelper.ImportSheet;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.core.exception.NotFoundException;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.data.service.impl.BaseServiceImpl;
import com.fis.data.util.JpaOrderUtils;
import com.fis.datapermission.context.DataScopeContext;
import com.fis.file.service.FileStorageManager;
import com.fis.file.service.FileStorageService;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Nghiệp vụ Tổ chức đánh giá sự phù hợp (INSPECTION_ORG) — màn Danh mục, spec docs/danh-muc/danh_muc_TCGD.md.
 *
 * <p>Quy tắc chính: Mã tổ chức = Mã số thuế, không trùng kể cả bản ghi Hết hiệu lực; Loại tổ chức chọn nhiều
 * (bảng con); xóa = chuyển Hết hiệu lực (xóa mềm) và bản Hết hiệu lực chỉ được xem; tài liệu đính kèm qua
 * DOCUMENT_LINK.</p>
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class InspectionOrgServiceImpl extends BaseServiceImpl<InspectionOrg, Long, InspectionOrgRepository>
        implements InspectionOrgService {

    private final MessageHelper messageHelper;
    private final InspectionOrgMapper inspectionOrgMapper;
    private final InspectionOrgTypeRepository inspectionOrgTypeRepository;
    private final DocumentLinkRepository documentLinkRepository;
    private final DocumentRepository documentRepository;
    private final DocumentFileRepository documentFileRepository;
    private final ApDomainRepository apDomainRepository;
    private final FileStorageManager fileStorageManager;
    private final InspectionOrgExcelHelper excelHelper;
    private final InspectionOrgAreaResolver areaResolver;

    private static final String MSG_NOT_FOUND = "inspectionOrg.notFound";
    private static final String DEFAULT_USERNAME = "admin";
    private static final String CATEGORY_PREFIX = "category/";

    public static final String OBJECT_TYPE_INSPECTION_ORG = "INSPECTION_ORG";
    public static final String LINK_ROLE_ATTACHMENT = "ATTACHMENT";

    /**
     * Danh mục AP_DOMAIN của Loại tổ chức (sheet BA 02/11: ORGANIZATION_TYPE 0..4, thay ORG_TYPE mã chữ) và mã "Khác"
     * (kéo theo ô Loại tổ chức (khác)) — nhận cả mã cũ "Khac" cho bản ghi chưa chuyển.
     */
    private static final String ORG_TYPE_DOMAIN = "ORGANIZATION_TYPE";
    private static final Set<String> ORG_TYPE_OTHER_CODES = Set.of("4", "Khac");

    private static final Pattern EMAIL = Pattern.compile("^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$");
    private static final Pattern PHONE = Pattern.compile("^[0-9+().\\-\\s]+$");

    private static String currentUsername() {
        String username = CoreUtils.getUsername();
        return username != null ? username : DEFAULT_USERNAME;
    }

    private static LocalDateTime now() {
        return LocalDateTime.now(ZoneId.systemDefault());
    }

    // ───────────────────────────── CRUD ─────────────────────────────

    @Override
    public InspectionOrgDto createInspectionOrg(InspectionOrgDto dto) {
        log.info("Bắt đầu tạo tổ chức đánh giá sự phù hợp: taxCode={}", dto.getTaxCode());
        normalize(dto);
        resolveOrgTypes(dto);
        throwFirst(collectAllErrors(dto));
        throwIfDuplicate(dto.getTaxCode(), null);

        InspectionOrg entity = inspectionOrgMapper.toEntity(dto);
        entity.setId(null);
        entity.setStatus(1);
        stampCreate(entity, currentUsername());

        InspectionOrg saved = repo.save(entity);
        saveOrgTypes(saved.getId(), dto.getOrgTypes(), currentUsername());
        saveAttachments(saved.getId(), dto.getAttachments());
        log.info("Tạo tổ chức đánh giá sự phù hợp thành công: id={}, taxCode={}", saved.getId(), saved.getTaxCode());
        return toDto(saved, dto.getOrgTypes(), loadAttachments(saved.getId()));
    }

    @Override
    public InspectionOrgDto updateInspectionOrg(InspectionOrgDto dto) {
        log.info("Bắt đầu cập nhật tổ chức đánh giá sự phù hợp: id={}", dto.getId());
        if (dto.getId() == null) {
            throw new ValidationException(messageHelper.getMessage("inspectionOrg.validation.id.required"));
        }
        InspectionOrg existing = repo.findById(dto.getId())
                .orElseThrow(() -> new ValidationException(messageHelper.getMessage(MSG_NOT_FOUND)));
        // Hết hiệu lực chỉ được xem (doc §3.1): chặn ở server, không chỉ ẩn nút Sửa ở giao diện.
        if (existing.getStatus() != null && existing.getStatus() == 0) {
            throw new ValidationException(messageHelper.getMessage("inspectionOrg.validation.inactiveReadonly"));
        }

        // Mã (MST) là khóa nghiệp vụ, khóa cứng khi Sửa: bỏ qua giá trị client gửi.
        dto.setTaxCode(existing.getTaxCode());
        normalize(dto);
        resolveOrgTypes(dto);
        throwFirst(collectAllErrors(dto));

        applyFields(existing, dto);
        stampUpdate(existing, currentUsername());
        InspectionOrg saved = repo.save(existing);

        replaceOrgTypes(saved.getId(), dto.getOrgTypes(), currentUsername());
        syncAttachments(saved.getId(), dto.getAttachments());
        log.info("Cập nhật tổ chức đánh giá sự phù hợp thành công: id={}", saved.getId());
        return toDto(saved, dto.getOrgTypes(), loadAttachments(saved.getId()));
    }

    @Override
    @Transactional(readOnly = true)
    public InspectionOrgDto getInspectionOrgById(Long id) {
        InspectionOrg entity = repo.findById(id)
                .orElseThrow(() -> new ValidationException(messageHelper.getMessage(MSG_NOT_FOUND)));
        List<String> types = inspectionOrgTypeRepository.findByInspectionOrgIdOrderBySortOrderAsc(id).stream()
                .map(InspectionOrgType::getOrgType).toList();
        return toDto(entity, types, loadAttachments(id));
    }

    @Override
    public void deleteInspectionOrg(Long id) {
        log.info("Bắt đầu xóa (chuyển Hết hiệu lực) tổ chức đánh giá sự phù hợp: id={}", id);
        InspectionOrg entity = repo.findById(id)
                .orElseThrow(() -> new ValidationException(messageHelper.getMessage(MSG_NOT_FOUND)));
        if (entity.getStatus() != null && entity.getStatus() == 0) {
            // Bấm Xóa hai lần liên tiếp: trạng thái đã đúng, không báo lỗi.
            log.info("Tổ chức id={} đã Hết hiệu lực, bỏ qua", id);
            return;
        }
        entity.setStatus(0);
        stampUpdate(entity, currentUsername());
        repo.save(entity);
        log.info("Đã chuyển Hết hiệu lực tổ chức id={}", id);
    }

    // ───────────────────────────── tìm kiếm ─────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public PageableResponse<InspectionOrgDto> searchInspectionOrg(SearchRequest<InspectionOrgFilterRequest> request) {
        InspectionOrgFilterRequest filter = request.getFilter() != null ? request.getFilter() : new InspectionOrgFilterRequest();
        log.info("Tìm kiếm tổ chức đánh giá sự phù hợp với filter: {}", filter);

        int page = 0;
        int size = 10;
        if (request.getPagination() != null) {
            page = Math.max(0, request.getPagination().getPage() - 1);   // FE gửi page 1-based
            size = request.getPagination().getSize();
        }
        Pageable pageable = PageRequest.of(page, size, resolveSort(request));
        Page<InspectionOrg> result = repo.findAll(buildSpecification(filter), pageable);

        List<Long> ids = result.getContent().stream().map(InspectionOrg::getId).toList();
        Map<Long, List<String>> typeMap = loadOrgTypes(ids);
        Map<Long, List<InspectionOrgDto.AttachmentDto>> attachmentMap = batchLoadAttachments(ids);

        List<InspectionOrgDto> content = result.getContent().stream()
                .map(e -> toDto(e, typeMap.getOrDefault(e.getId(), List.of()),
                        attachmentMap.getOrDefault(e.getId(), new ArrayList<>())))
                .toList();

        return PageableResponse.<InspectionOrgDto>builder()
                .content(content)
                .pageNumber(result.getNumber())
                .pageSize(result.getSize())
                .totalPages(result.getTotalPages())
                .totalElements(result.getTotalElements())
                .numberOfElements(result.getNumberOfElements())
                .build();
    }

    private Specification<InspectionOrg> buildSpecification(InspectionOrgFilterRequest f) {
        return InspectionOrgSpecification.hasKeyword(f.getKeyword())
                .and(InspectionOrgSpecification.containsText("shortName", f.getShortName()))
                .and(InspectionOrgSpecification.hasOrgType(f.getOrgType()))
                .and(InspectionOrgSpecification.containsText("representative", f.getRepresentative()))
                .and(InspectionOrgSpecification.containsText("representativeIdNo", f.getRepresentativeIdNo()))
                .and(InspectionOrgSpecification.equalsText("province", f.getProvince()))
                .and(InspectionOrgSpecification.equalsText("ward", f.getWard()))
                .and(InspectionOrgSpecification.containsText("registrationNo", f.getRegistrationNo()))
                .and(InspectionOrgSpecification.containsText("phone", f.getPhone()))
                .and(InspectionOrgSpecification.containsText("email", f.getEmail()))
                .and(InspectionOrgSpecification.dateBetween("registrationEffectiveDate",
                        f.getRegistrationEffectiveFrom(), f.getRegistrationEffectiveTo()))
                .and(InspectionOrgSpecification.dateBetween("registrationExpiryDate",
                        f.getRegistrationExpiryFrom(), f.getRegistrationExpiryTo()))
                .and(InspectionOrgSpecification.dateBetween("foundedDate", f.getFoundedFrom(), f.getFoundedTo()))
                .and(InspectionOrgSpecification.updatedBetween(f.getUpdatedFrom(), f.getUpdatedTo()))
                .and(InspectionOrgSpecification.containsText("updatedBy", f.getUpdatedBy()))
                .and(InspectionOrgSpecification.hasStatus(f.getStatus()));
    }

    private Sort resolveSort(SearchRequest<InspectionOrgFilterRequest> request) {
        if (!CollectionUtils.isEmpty(request.getSorts())) {
            return JpaOrderUtils.buildSort(request.getSorts()).and(Sort.by(Sort.Direction.DESC, "id"));
        }
        return Sort.by(Sort.Direction.DESC, "createdAt", "id");
    }

    @Override
    @Transactional(readOnly = true)
    public List<SyncAreaOptionDto> listAreas(String level) {
        return areaResolver.listAreas(level);
    }

    // ───────────────────────────── import / export ─────────────────────────────

    @Override
    public InspectionOrgImportResultDto importExcel(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("inspectionOrg.validation.file.required"));
        }
        String filename = file.getOriginalFilename();
        if (filename == null || (!filename.toLowerCase().endsWith(".xlsx") && !filename.toLowerCase().endsWith(".xls"))) {
            throw new ValidationException(messageHelper.getMessage("inspectionOrg.validation.file.invalidFormat"));
        }

        InspectionOrgImportResultDto result = new InspectionOrgImportResultDto();
        String stamp = LocalDateTime.now(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
        result.setFileName("log_import_to_chuc_danh_gia_su_phu_hop_" + stamp + ".xlsx");

        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            ImportSheet sheet = excelHelper.openForImport(workbook);
            Set<String> seenTaxCodes = new HashSet<>();
            for (int i = 1; i <= sheet.lastRowNum(); i++) {
                ImportRow row = sheet.readRow(i);
                if (row == null) {
                    continue;
                }
                result.setTotalRows(result.getTotalRows() + 1);
                processImportRow(sheet, row, seenTaxCodes, result);
            }
            if (result.getTotalRows() == 0) {
                throw new ValidationException(messageHelper.getMessage("inspectionOrg.validation.file.empty"));
            }
            result.setFileContent(sheet.toBase64());
        } catch (ValidationException ve) {
            throw ve;
        } catch (Exception e) {
            log.error("Import Excel tổ chức đánh giá sự phù hợp thất bại", e);
            throw new ValidationException(messageHelper.getMessage("inspectionOrg.validation.file.readError",
                    e.getMessage() != null ? e.getMessage() : ""));
        }
        log.info("Import tổ chức đánh giá sự phù hợp xong: total={}, success={}, error={}",
                result.getTotalRows(), result.getSuccessCount(), result.getErrorCount());
        return result;
    }

    /**
     * Một dòng import: gom MỌI lỗi (cú pháp ngày, loại tổ chức không có trong danh mục, trường bắt buộc/độ dài…)
     * rồi mới ghi. Trùng MST với bản ghi sẵn có là GHI ĐÈ (doc §3.1) và giữ nguyên trạng thái cũ, trừ khi file có
     * cột Trạng thái; không đụng tới tài liệu đính kèm.
     */
    private void processImportRow(ImportSheet sheet, ImportRow row, Set<String> seenTaxCodes,
                                  InspectionOrgImportResultDto result) {
        InspectionOrgDto dto = row.dto();
        normalize(dto);

        List<String> errors = new ArrayList<>(row.errors());
        if (dto.getTaxCode() != null && !seenTaxCodes.add(dto.getTaxCode().toUpperCase(Locale.ROOT))) {
            errors.add(messageHelper.getMessage("inspectionOrg.validation.file.duplicateCodeInFile",
                    row.rowNum(), dto.getTaxCode()));
        }
        List<String> unknown = new ArrayList<>();
        dto.setOrgTypes(resolveOrgTypeCodes(row.rawOrgTypes(), unknown));
        if (!unknown.isEmpty()) {
            errors.add(messageHelper.getMessage("inspectionOrg.validation.orgType.unknown", String.join(", ", unknown)));
        }
        if (dto.getOrgTypes().stream().noneMatch(ORG_TYPE_OTHER_CODES::contains)) {
            dto.setOrgTypeOther(null);
        }
        errors.addAll(areaResolver.resolve(dto));
        errors.addAll(collectFieldErrors(dto));

        if (!errors.isEmpty()) {
            recordImportFailure(sheet, row, String.join("; ", errors), result);
            return;
        }
        try {
            boolean updated = upsertImported(dto, row.status());
            sheet.markSuccess(row.rowNum(), updated);
            result.setSuccessCount(result.getSuccessCount() + 1);
        } catch (Exception ex) {
            log.error("Lỗi khi lưu dòng import {}", row.rowNum(), ex);
            recordImportFailure(sheet, row, messageHelper.getMessage("inspectionOrg.import.log.dbError",
                    ex.getMessage() != null ? ex.getMessage() : ""), result);
        }
    }

    private void recordImportFailure(ImportSheet sheet, ImportRow row, String detail,
                                     InspectionOrgImportResultDto result) {
        sheet.markFailure(row.rowNum(), detail);
        result.setErrorCount(result.getErrorCount() + 1);
        String codeSnippet = row.dto().getTaxCode() == null ? ""
                : messageHelper.getMessage("inspectionOrg.import.log.codeSnippet", row.dto().getTaxCode());
        result.getErrorDetails().add(messageHelper.getMessage("inspectionOrg.import.log.rowDetail",
                row.rowNum(), codeSnippet, detail));
    }

    /** @return true nếu cập nhật bản ghi sẵn có, false nếu tạo mới. */
    private boolean upsertImported(InspectionOrgDto dto, Integer importedStatus) {
        String user = currentUsername();
        // Tra trùng MST bỏ phân quyền dữ liệu: không thấy bản của người khác sẽ INSERT vỡ unique constraint.
        InspectionOrg existing = DataScopeContext.runUnscoped(() -> repo.findByTaxCode(dto.getTaxCode())).orElse(null);
        boolean update = existing != null;
        InspectionOrg entity;
        if (update) {
            entity = existing;
            applyFields(entity, dto);
            if (importedStatus != null) {
                entity.setStatus(importedStatus);
            }
            stampUpdate(entity, user);
        } else {
            entity = inspectionOrgMapper.toEntity(dto);
            entity.setId(null);
            entity.setStatus(importedStatus != null ? importedStatus : 1);
            stampCreate(entity, user);
        }
        InspectionOrg saved = repo.saveAndFlush(entity);
        replaceOrgTypes(saved.getId(), dto.getOrgTypes(), user);
        return update;
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] exportExcel(SearchRequest<InspectionOrgFilterRequest> request) {
        InspectionOrgFilterRequest filter = request.getFilter() != null ? request.getFilter() : new InspectionOrgFilterRequest();
        // Xuất TOÀN BỘ bản ghi khớp bộ lọc: cố ý KHÔNG dùng phân trang của request.
        List<InspectionOrg> all = repo.findAll(buildSpecification(filter), resolveSort(request));
        List<Long> ids = all.stream().map(InspectionOrg::getId).toList();
        Map<Long, List<String>> typeMap = loadOrgTypes(ids);
        List<InspectionOrgDto> dtos = all.stream()
                .map(e -> toDto(e, typeMap.getOrDefault(e.getId(), List.of()), new ArrayList<>()))
                .toList();
        try {
            byte[] bytes = excelHelper.buildExport(dtos, orgTypeLabels());
            log.info("Xuất Excel tổ chức đánh giá sự phù hợp thành công - số lượng: {}", dtos.size());
            return bytes;
        } catch (Exception e) {
            log.error("Export Excel thất bại", e);
            throw new RuntimeException(messageHelper.getMessage("inspectionOrg.export.failed") + ": " + e.getMessage(), e);
        }
    }

    @Override
    public byte[] downloadTemplate() {
        try {
            return excelHelper.buildTemplate();
        } catch (Exception e) {
            log.error("Tạo file mẫu Excel thất bại", e);
            throw new RuntimeException(messageHelper.getMessage("inspectionOrg.template.createFailed") + ": " + e.getMessage(), e);
        }
    }

    // ───────────────────────────── validate / chuẩn hoá ─────────────────────────────

    /** Trim mọi chuỗi, chuỗi rỗng -> null; loại trùng/rỗng trong orgTypes. */
    private void normalize(InspectionOrgDto d) {
        d.setTaxCode(trimToNull(d.getTaxCode()));
        d.setName(trimToNull(d.getName()));
        d.setShortName(trimToNull(d.getShortName()));
        d.setOrgTypeOther(trimToNull(d.getOrgTypeOther()));
        d.setRepresentative(trimToNull(d.getRepresentative()));
        d.setRepresentativeIdNo(trimToNull(d.getRepresentativeIdNo()));
        d.setProvince(trimToNull(d.getProvince()));
        d.setWard(trimToNull(d.getWard()));
        d.setAddress(trimToNull(d.getAddress()));
        d.setPhone(trimToNull(d.getPhone()));
        d.setEmail(trimToNull(d.getEmail()));
        d.setWebsite(trimToNull(d.getWebsite()));
        d.setRegistrationNo(trimToNull(d.getRegistrationNo()));
        d.setNote(trimToNull(d.getNote()));
    }

    private static String trimToNull(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    /**
     * Quy Loại tổ chức người dùng chọn về đúng mã AP_DOMAIN TYPE=ORGANIZATION_TYPE (nhận cả mã lẫn tên), loại trùng; không tra
     * được thì báo lỗi. Danh mục rỗng/không tải được thì cho qua nguyên trạng để không chặn mọi thao tác lưu.
     * Bỏ giá trị "Loại tổ chức (khác)" khi không tick "Khác".
     */
    private void resolveOrgTypes(InspectionOrgDto dto) {
        List<String> raw = dto.getOrgTypes() == null ? List.of() : dto.getOrgTypes().stream()
                .filter(Objects::nonNull).map(String::trim).filter(s -> !s.isEmpty()).distinct().toList();
        List<String> unknown = new ArrayList<>();
        List<String> resolved = resolveOrgTypeCodes(raw, unknown);
        if (!unknown.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("inspectionOrg.validation.orgType.unknown",
                    String.join(", ", unknown)));
        }
        dto.setOrgTypes(resolved);
        if (resolved.stream().noneMatch(ORG_TYPE_OTHER_CODES::contains)) {
            dto.setOrgTypeOther(null);
        }
    }

    private List<String> resolveOrgTypeCodes(List<String> raw, List<String> unknownOut) {
        if (raw == null || raw.isEmpty()) {
            return new ArrayList<>();
        }
        List<ApDomain> domains;
        try {
            domains = apDomainRepository.findByTypeActive(ORG_TYPE_DOMAIN);
        } catch (Exception e) {
            log.warn("Không tải được AP_DOMAIN {}, bỏ qua bước chuẩn hoá loại tổ chức: {}", ORG_TYPE_DOMAIN, e.getMessage());
            return raw.stream().distinct().collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        }
        if (domains == null || domains.isEmpty()) {
            log.warn("AP_DOMAIN {} rỗng — bỏ qua bước chuẩn hoá loại tổ chức", ORG_TYPE_DOMAIN);
            return raw.stream().distinct().collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        }
        Map<String, String> byKey = new HashMap<>();
        for (ApDomain d : domains) {
            if (d.getCode() == null) {
                continue;
            }
            byKey.put(VietnameseText.chuanHoa(d.getCode().trim()), d.getCode().trim());
            if (d.getName() != null) {
                byKey.putIfAbsent(VietnameseText.chuanHoa(d.getName().trim()), d.getCode().trim());
            }
        }
        List<String> resolved = new ArrayList<>();
        for (String r : raw) {
            String code = byKey.get(VietnameseText.chuanHoa(r.trim()));
            if (code == null) {
                unknownOut.add(r);
            } else if (!resolved.contains(code)) {
                resolved.add(code);
            }
        }
        return resolved;
    }

    /** Tỉnh/Phường-Xã theo danh mục SYNC_AREA (gắn ID, chuẩn tên) rồi mới tới các kiểm tra trường. */
    private List<String> collectAllErrors(InspectionOrgDto d) {
        List<String> errors = new ArrayList<>(areaResolver.resolve(d));
        errors.addAll(collectFieldErrors(d));
        return errors;
    }

    /**
     * Kiểm tra hợp lệ theo doc §5 — trả MỌI lỗi (không ném): bắt buộc, độ dài form, email, SĐT, thứ tự ngày.
     * Không kiểm trùng MST ở đây (import là upsert nên trùng là hợp lệ).
     */
    private List<String> collectFieldErrors(InspectionOrgDto d) {
        List<String> errors = new ArrayList<>();
        checkText(errors, d.getTaxCode(), "taxCode", 20, true);
        checkText(errors, d.getName(), "name", 200, true);
        checkText(errors, d.getShortName(), "shortName", 50, false);
        if (d.getOrgTypes() == null || d.getOrgTypes().isEmpty()) {
            errors.add(required("orgType"));
        }
        checkText(errors, d.getOrgTypeOther(), "orgTypeOther", 200, false);
        checkText(errors, d.getRepresentative(), "representative", 100, true);
        checkText(errors, d.getRepresentativeIdNo(), "representativeIdNo", 12, true);
        checkText(errors, d.getProvince(), "province", 30, true);
        checkText(errors, d.getWard(), "ward", 100, true);
        checkText(errors, d.getAddress(), "address", 300, true);
        checkText(errors, d.getPhone(), "phone", 20, true);
        if (d.getPhone() != null && !PHONE.matcher(d.getPhone()).matches()) {
            errors.add(messageHelper.getMessage("inspectionOrg.validation.phone.invalid"));
        }
        checkText(errors, d.getEmail(), "email", 100, false);
        if (d.getEmail() != null && !EMAIL.matcher(d.getEmail()).matches()) {
            errors.add(messageHelper.getMessage("inspectionOrg.validation.email.invalid"));
        }
        checkText(errors, d.getWebsite(), "website", 100, false);
        checkText(errors, d.getRegistrationNo(), "registrationNo", 50, true);
        if (d.getRegistrationEffectiveDate() == null) {
            errors.add(required("registrationEffectiveDate"));
        }
        if (d.getFoundedDate() == null) {
            errors.add(required("foundedDate"));
        }
        LocalDate eff = d.getRegistrationEffectiveDate();
        LocalDate exp = d.getRegistrationExpiryDate();
        if (eff != null && exp != null && exp.isBefore(eff)) {
            errors.add(messageHelper.getMessage("inspectionOrg.validation.expiryBeforeEffective"));
        }
        checkText(errors, d.getNote(), "note", 500, false);
        return errors;
    }

    private void checkText(List<String> errors, String value, String field, int max, boolean required) {
        if (value == null) {
            if (required) {
                errors.add(required(field));
            }
        } else if (value.length() > max) {
            errors.add(messageHelper.getMessage("inspectionOrg.validation.maxLength", label(field), max));
        }
    }

    private String required(String field) {
        return messageHelper.getMessage("inspectionOrg.validation.required", label(field));
    }

    private String label(String field) {
        return messageHelper.getMessage("inspectionOrg.field." + field);
    }

    private void throwFirst(List<String> errors) {
        if (!errors.isEmpty()) {
            throw new ValidationException(errors.get(0));
        }
    }

    /** Trùng MST với BẤT KỲ bản ghi nào (kể cả Hết hiệu lực), bỏ phân quyền dữ liệu (CLAUDE.md §16b). */
    private void throwIfDuplicate(String taxCode, Long excludeId) {
        boolean dup = DataScopeContext.runUnscoped(() -> excludeId == null
                ? repo.existsByTaxCode(taxCode)
                : repo.existsByTaxCodeAndIdNot(taxCode, excludeId));
        if (dup) {
            throw new ValidationException(messageHelper.getMessage("inspectionOrg.validation.taxCode.duplicate", taxCode));
        }
    }

    // ───────────────────────────── entity <-> dto, audit ─────────────────────────────

    /** Chép các trường được phép sửa; KHÔNG chép taxCode, status, audit, id. */
    private void applyFields(InspectionOrg e, InspectionOrgDto d) {
        e.setName(d.getName());
        e.setShortName(d.getShortName());
        e.setOrgTypeOther(d.getOrgTypeOther());
        e.setRepresentative(d.getRepresentative());
        e.setRepresentativeIdNo(d.getRepresentativeIdNo());
        e.setProvinceId(d.getProvinceId());
        e.setProvince(d.getProvince());
        e.setWardId(d.getWardId());
        e.setWard(d.getWard());
        e.setAddress(d.getAddress());
        e.setPhone(d.getPhone());
        e.setEmail(d.getEmail());
        e.setWebsite(d.getWebsite());
        e.setRegistrationNo(d.getRegistrationNo());
        e.setRegistrationEffectiveDate(d.getRegistrationEffectiveDate());
        e.setRegistrationExpiryDate(d.getRegistrationExpiryDate());
        e.setFoundedDate(d.getFoundedDate());
        e.setNote(d.getNote());
    }

    private static void stampCreate(InspectionOrg e, String user) {
        LocalDateTime t = now();
        e.setCreatedBy(user);
        e.setCreatedAt(t);
        e.setUpdatedBy(user);
        e.setUpdatedAt(t);
    }

    private static void stampUpdate(InspectionOrg e, String user) {
        e.setUpdatedBy(user);
        e.setUpdatedAt(now());
    }

    private InspectionOrgDto toDto(InspectionOrg e, List<String> orgTypes, List<InspectionOrgDto.AttachmentDto> attachments) {
        InspectionOrgDto dto = inspectionOrgMapper.toDto(e);
        dto.setOrgTypes(orgTypes != null ? new ArrayList<>(orgTypes) : new ArrayList<>());
        dto.setAttachments(attachments != null ? attachments : new ArrayList<>());
        return dto;
    }

    // ───────────────────────────── bảng con Loại tổ chức ─────────────────────────────

    private void saveOrgTypes(Long orgId, List<String> orgTypes, String user) {
        if (orgTypes == null || orgTypes.isEmpty()) {
            return;
        }
        LocalDateTime t = now();
        List<InspectionOrgType> rows = new ArrayList<>();
        int order = 1;
        for (String code : orgTypes.stream().distinct().toList()) {   // UNIQUE (ORG_ID, ORG_TYPE): chặn tick trùng
            rows.add(InspectionOrgType.builder()
                    .inspectionOrgId(orgId).orgType(code).sortOrder(order++)
                    .createdBy(user).createdAt(t).updatedBy(user).updatedAt(t)
                    .build());
        }
        inspectionOrgTypeRepository.saveAll(rows);
    }

    private void replaceOrgTypes(Long orgId, List<String> orgTypes, String user) {
        inspectionOrgTypeRepository.deleteByInspectionOrgId(orgId);
        inspectionOrgTypeRepository.flush();
        saveOrgTypes(orgId, orgTypes, user);
    }

    private Map<Long, List<String>> loadOrgTypes(List<Long> ids) {
        Map<Long, List<String>> map = new HashMap<>();
        if (ids.isEmpty()) {
            return map;
        }
        inspectionOrgTypeRepository.findByInspectionOrgIdIn(ids).stream()
                .sorted(Comparator.comparing(InspectionOrgType::getSortOrder, Comparator.nullsLast(Comparator.naturalOrder())))
                .forEach(t -> map.computeIfAbsent(t.getInspectionOrgId(), k -> new ArrayList<>()).add(t.getOrgType()));
        return map;
    }

    /** Mã loại tổ chức -> tên hiển thị cho file xuất; lỗi tải thì trả bảng rỗng (file vẫn xuất, in mã). */
    private Map<String, String> orgTypeLabels() {
        Map<String, String> labels = new HashMap<>();
        try {
            List<ApDomain> domains = apDomainRepository.findByTypeActive(ORG_TYPE_DOMAIN);
            if (domains != null) {
                for (ApDomain d : domains) {
                    if (d.getCode() != null && d.getName() != null) {
                        labels.put(d.getCode().trim(), d.getName().trim());
                    }
                }
            }
        } catch (Exception e) {
            log.warn("Không tải được AP_DOMAIN {}: {}", ORG_TYPE_DOMAIN, e.getMessage());
        }
        return labels;
    }

    // ───────────────────────────── tài liệu đính kèm ─────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public FileDownloadDto downloadAttachment(Long fileId, String path, String filename) {
        DocumentFile df = fileId == null ? null : documentFileRepository.findById(fileId).orElse(null);
        String actualKey = df != null && isBlank(path) ? df.getFilePath() : path;
        String resolvedName = df != null && isBlank(filename) ? df.getFileName() : filename;

        if (isBlank(actualKey)) {
            throw new ValidationException(messageHelper.getMessage("inspectionOrg.attachment.notFound"));
        }
        byte[] data = readStoredFile(actualKey);
        if (data == null) {
            throw new NotFoundException(messageHelper.getMessage("inspectionOrg.attachment.storageNotFound"));
        }
        if (isBlank(resolvedName)) {
            int slash = actualKey.lastIndexOf('/');
            resolvedName = slash >= 0 ? actualKey.substring(slash + 1) : actualKey;
        }
        return FileDownloadDto.builder().content(data).fileName(resolvedName).build();
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    /** Đọc tệp theo đúng key; không có thì thử lại với/không có tiền tố {@code category/}. Lỗi storage = coi như không thấy. */
    private byte[] readStoredFile(String actualKey) {
        byte[] data = null;
        try {
            FileStorageService storage = fileStorageManager.getDefault();
            data = storage.get(null, actualKey, null);
        } catch (Exception e) {
            log.debug("Không đọc được tệp theo key {}: {}", actualKey, e.getMessage());
        }
        if (data != null) {
            return data;
        }
        try {
            FileStorageService storage = fileStorageManager.getDefault();
            if (!actualKey.startsWith(CATEGORY_PREFIX) && !actualKey.startsWith("/category/")) {
                data = storage.get(null, CATEGORY_PREFIX + actualKey, null);
            } else if (actualKey.startsWith(CATEGORY_PREFIX)) {
                data = storage.get(null, actualKey.substring(CATEGORY_PREFIX.length()), null);
            }
        } catch (Exception e) {
            log.debug("Không đọc được tệp theo key thay thế của {}: {}", actualKey, e.getMessage());
        }
        return data;
    }

    private void saveAttachments(Long orgId, List<InspectionOrgDto.AttachmentDto> attachments) {
        if (CollectionUtils.isEmpty(attachments) || orgId == null) {
            return;
        }
        String username = currentUsername();
        LocalDateTime t = now();
        for (InspectionOrgDto.AttachmentDto att : attachments) {
            saveAttachment(orgId, att, username, t);
        }
    }

    private void saveAttachment(Long orgId, InspectionOrgDto.AttachmentDto att, String username, LocalDateTime t) {
        if (att == null) {
            return;
        }
        if (att.getDocumentId() != null) {
            linkExistingDocument(orgId, att, username, t);
            return;
        }
        String fileName = pickTrimmed(att.getFileName(), att.getName());
        String key = pickTrimmed(att.getFileUrl(), att.getKey());
        String content = att.getContent() != null ? att.getContent().trim() : "";
        if (fileName.isEmpty() && key.isEmpty() && content.isEmpty()) {
            return;   // dòng rỗng hoàn toàn: bỏ (doc: dòng không Nội dung lẫn Tên file không lưu)
        }

        Document doc = documentRepository.save(Document.builder()
                .documentName(fileName.isEmpty() ? "Attachment" : fileName)
                .documentType(LINK_ROLE_ATTACHMENT)
                .description(content)
                .status(1)
                .createdBy(username)
                .createdAt(t)
                .build());
        DocumentFile docFile = documentFileRepository.save(DocumentFile.builder()
                .documentId(doc.getDocumentId())
                .fileName(fileName)
                .filePath(key)
                .fileSize(resolveFileSize(att))
                .uploadedBy(username)
                .uploadedAt(t)
                .build());
        DocumentLink link = documentLinkRepository.save(DocumentLink.builder()
                .documentId(doc.getDocumentId())
                .objectType(OBJECT_TYPE_INSPECTION_ORG)
                .objectId(orgId)
                .linkRole(LINK_ROLE_ATTACHMENT)
                .createdBy(username)
                .createdAt(t)
                .build());

        att.setLinkId(link.getLinkId());
        att.setDocumentId(doc.getDocumentId());
        att.setFileId(docFile.getFileId());
        att.setContent(content);
    }

    private static long resolveFileSize(InspectionOrgDto.AttachmentDto att) {
        if (att.getFileSize() != null) {
            return att.getFileSize();
        }
        return att.getSize() != null ? att.getSize() : 0L;
    }

    /** Tệp đã có DOCUMENT sẵn: chỉ tạo thêm liên kết nếu tổ chức này chưa có. */
    private void linkExistingDocument(Long orgId, InspectionOrgDto.AttachmentDto att, String username, LocalDateTime t) {
        boolean linked = documentLinkRepository.findByObjectTypeAndObjectId(OBJECT_TYPE_INSPECTION_ORG, orgId).stream()
                .anyMatch(l -> att.getDocumentId().equals(l.getDocumentId()));
        if (!linked) {
            DocumentLink link = documentLinkRepository.save(DocumentLink.builder()
                    .documentId(att.getDocumentId())
                    .objectType(OBJECT_TYPE_INSPECTION_ORG)
                    .objectId(orgId)
                    .linkRole(LINK_ROLE_ATTACHMENT)
                    .createdBy(username)
                    .createdAt(t)
                    .build());
            att.setLinkId(link.getLinkId());
        }
    }

    private static String pickTrimmed(String primary, String fallback) {
        if (primary != null) {
            return primary.trim();
        }
        return fallback != null ? fallback.trim() : "";
    }

    private void syncAttachments(Long orgId, List<InspectionOrgDto.AttachmentDto> attachments) {
        if (orgId == null) {
            return;
        }
        List<DocumentLink> oldLinks = documentLinkRepository.findByObjectTypeAndObjectId(OBJECT_TYPE_INSPECTION_ORG, orgId);
        Set<Long> keptDocIds = collectKeptDocIds(attachments);

        for (DocumentLink link : oldLinks) {
            Long oldDocId = link.getDocumentId();
            if (oldDocId != null && !keptDocIds.contains(oldDocId)) {
                deleteAttachmentQuietly(link, oldDocId);
            }
        }
        if (!CollectionUtils.isEmpty(attachments)) {
            saveAttachments(orgId, attachments.stream().filter(a -> a != null && a.getDocumentId() == null).toList());
        }
    }

    /** Tập documentId được giữ lại; đồng thời cập nhật mô tả (Nội dung) của tài liệu nếu client gửi kèm. */
    private Set<Long> collectKeptDocIds(List<InspectionOrgDto.AttachmentDto> attachments) {
        Set<Long> kept = new HashSet<>();
        if (CollectionUtils.isEmpty(attachments)) {
            return kept;
        }
        for (InspectionOrgDto.AttachmentDto att : attachments) {
            if (att == null) {
                continue;
            }
            if (att.getDocumentId() != null) {
                kept.add(att.getDocumentId());
                updateDocumentDescription(att.getDocumentId(), att);
            } else if (att.getFileId() != null) {
                documentFileRepository.findById(att.getFileId()).ifPresent(df -> {
                    if (df.getDocumentId() != null) {
                        kept.add(df.getDocumentId());
                        att.setDocumentId(df.getDocumentId());
                        updateDocumentDescription(df.getDocumentId(), att);
                    }
                });
            }
        }
        return kept;
    }

    private void updateDocumentDescription(Long documentId, InspectionOrgDto.AttachmentDto att) {
        if (att.getContent() != null) {
            documentRepository.findById(documentId).ifPresent(d -> {
                d.setDescription(att.getContent().trim());
                documentRepository.save(d);
            });
        }
    }

    /** Gỡ liên kết + DOCUMENT_FILE + DOCUMENT (chỉ DB, không xóa object trên storage). Lỗi chỉ log để không chặn lưu. */
    private void deleteAttachmentQuietly(DocumentLink link, Long docId) {
        try {
            documentLinkRepository.delete(link);
            documentLinkRepository.flush();
            List<DocumentFile> files = documentFileRepository.findByDocumentId(docId);
            if (!files.isEmpty()) {
                documentFileRepository.deleteAll(files);
            }
            documentRepository.deleteById(docId);
        } catch (Exception e) {
            log.warn("Lỗi khi xóa document {}: {}", docId, e.getMessage());
        }
    }

    private List<InspectionOrgDto.AttachmentDto> loadAttachments(Long orgId) {
        if (orgId == null) {
            return new ArrayList<>();
        }
        return batchLoadAttachments(Collections.singletonList(orgId)).getOrDefault(orgId, new ArrayList<>());
    }

    private Map<Long, List<InspectionOrgDto.AttachmentDto>> batchLoadAttachments(List<Long> ids) {
        if (CollectionUtils.isEmpty(ids)) {
            return Collections.emptyMap();
        }
        List<DocumentLink> links = documentLinkRepository.findByObjectTypeAndObjectIdIn(OBJECT_TYPE_INSPECTION_ORG, ids);
        if (CollectionUtils.isEmpty(links)) {
            return Collections.emptyMap();
        }
        List<Long> docIds = links.stream().map(DocumentLink::getDocumentId).filter(Objects::nonNull).distinct().toList();
        if (docIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, Document> docMap = new HashMap<>();
        for (Document d : documentRepository.findAllById(docIds)) {
            docMap.put(d.getDocumentId(), d);
        }
        Map<Long, List<DocumentFile>> fileMap = new HashMap<>();
        for (Long docId : docIds) {
            List<DocumentFile> files = documentFileRepository.findByDocumentId(docId);
            if (files != null && !files.isEmpty()) {
                fileMap.put(docId, files);
            }
        }
        Map<Long, List<InspectionOrgDto.AttachmentDto>> result = new HashMap<>();
        for (DocumentLink link : links) {
            addLinkAttachments(link, docMap, fileMap, result);
        }
        return result;
    }

    /** Một liên kết -> 1 AttachmentDto cho mỗi tệp; tài liệu không có tệp thì 1 dòng theo tên tài liệu. */
    private void addLinkAttachments(DocumentLink link, Map<Long, Document> docMap, Map<Long, List<DocumentFile>> fileMap,
                                    Map<Long, List<InspectionOrgDto.AttachmentDto>> result) {
        Long docId = link.getDocumentId();
        Document doc = docMap.get(docId);
        String content = doc != null && doc.getDescription() != null ? doc.getDescription() : "";
        List<DocumentFile> files = fileMap.get(docId);
        if (files != null && !files.isEmpty()) {
            for (DocumentFile f : files) {
                result.computeIfAbsent(link.getObjectId(), k -> new ArrayList<>()).add(
                        InspectionOrgDto.AttachmentDto.builder()
                                .linkId(link.getLinkId()).documentId(docId).fileId(f.getFileId())
                                .content(content).fileName(f.getFileName()).fileUrl(f.getFilePath())
                                .fileSize(f.getFileSize()).contentType("application/octet-stream")
                                .build());
            }
        } else if (doc != null) {
            result.computeIfAbsent(link.getObjectId(), k -> new ArrayList<>()).add(
                    InspectionOrgDto.AttachmentDto.builder()
                            .linkId(link.getLinkId()).documentId(docId).content(content)
                            .fileName(doc.getDocumentName()).contentType("application/octet-stream")
                            .build());
        }
    }
}
