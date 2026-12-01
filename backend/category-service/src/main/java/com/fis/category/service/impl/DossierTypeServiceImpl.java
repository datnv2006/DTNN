package com.fis.category.service.impl;

import com.fis.category.dto.DossierTypeDocDto;
import com.fis.category.dto.DossierTypeDto;
import com.fis.category.entity.DossierType;
import com.fis.category.model.mapper.DossierTypeMapper;
import com.fis.category.model.request.DossierTypeFilterRequest;
import com.fis.category.repository.DossierTypeRepository;
import com.fis.category.service.DossierTypeService;
import com.fis.category.specification.DossierTypeSpecification;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.common.util.ValidationUtils;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.data.service.impl.BaseServiceImpl;
import com.fis.datapermission.context.DataScopeContext;
import com.fis.data.util.JpaOrderUtils;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.time.ZoneId;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * @author system
 * @since 2026-07-28
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class DossierTypeServiceImpl extends BaseServiceImpl<DossierType, Long, DossierTypeRepository>
        implements DossierTypeService {

    private static final String[] EXPORT_HEADERS = { "Mã", "Tên", "Quy trình áp dụng",
            "Đầu tài liệu bắt buộc (checklist)", "Trạng thái" };

    private final MessageHelper messageHelper;
    private final DossierTypeMapper dossierTypeMapper;
    private final DossierTypeDocSync docSync;
    private final DossierTypeRepository dossierTypeRepository;

    @Override
    @Transactional(readOnly = true)
    public DossierTypeDto getDossierTypeById(Long id) {
        DossierType entity = repo.findById(id)
                .orElseThrow(() -> new ValidationException(messageHelper.getMessage("dossierType.notFound", id)));
        DossierTypeDto dto = dossierTypeMapper.toDossierTypeDto(entity);
        dto.setDocs(docSync.load(entity.getDossierTypeId()));
        return dto;
    }

    @Override
    @Transactional(readOnly = true)
    public PageableResponse<DossierTypeDto> searchDossierTypes(SearchRequest<DossierTypeFilterRequest> request) {
        DossierTypeFilterRequest filter = request.getFilter() != null ? request.getFilter()
                : new DossierTypeFilterRequest();

        Specification<DossierType> specification = DossierTypeSpecification.hasCode(filter.getCode())
                .and(DossierTypeSpecification.hasName(filter.getName()))
                .and(DossierTypeSpecification.hasStatus(filter.getStatus()))
                .and(DossierTypeSpecification.hasKeyword(filter.getKeyword()));

        int page = 0;
        int size = 10;
        if (request.getPagination() != null) {
            page = Math.max(0, request.getPagination().getPage() - 1);
            size = request.getPagination().getSize();
        }

        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "code"));
        if (!CollectionUtils.isEmpty(request.getSorts())) {
            pageable = PageRequest.of(page, size, JpaOrderUtils.buildSort(request.getSorts()));
        }

        Page<DossierType> result = repo.findAll(specification, pageable);
        List<DossierTypeDto> content = result.getContent().stream().map(dossierTypeMapper::toDossierTypeDto).toList();
        Map<Long, List<DossierTypeDocDto>> docsByType = docSync
                .loadMany(content.stream().map(DossierTypeDto::getDossierTypeId).toList());
        content.forEach(dto -> dto.setDocs(docsByType.getOrDefault(dto.getDossierTypeId(), List.of())));

        return PageableResponse.<DossierTypeDto>builder()
                .content(content)
                .pageNumber(result.getNumber())
                .totalPages(result.getTotalPages())
                .totalElements(result.getTotalElements())
                .pageSize(result.getSize())
                .numberOfElements(result.getNumberOfElements())
                .build();
    }

    @Override
    public DossierTypeDto addNewDossierType(DossierTypeDto dto) {
        log.info("Bắt đầu tạo loại hồ sơ: {}", dto.getCode());

        validateCommon(dto);

        // Check trùng: BỎ enforce phân quyền dữ liệu — nếu bị lọc thì bản ghi trùng của
        // người khác không thấy được -> INSERT -> vỡ unique constraint (500) thay vì báo nghiệp vụ.
        if (Boolean.TRUE.equals(DataScopeContext.runUnscoped(() -> repo.existsByCode(dto.getCode())))) {
            throw new ValidationException(
                    messageHelper.getMessage("dossierType.validation.code.duplicate", dto.getCode()));
        }

        DossierType entity = dossierTypeMapper.toDossierTypeEntity(dto);
        entity.setDossierTypeId(null);
        entity.setCreatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        entity.setCreatedBy(CoreUtils.getUsername());
        DossierType saved = repo.save(entity);
        docSync.replace(saved.getDossierTypeId(), dto.getDocs());

        log.info("Tạo loại hồ sơ thành công: {}", saved.getDossierTypeId());
        DossierTypeDto result = dossierTypeMapper.toDossierTypeDto(saved);
        result.setDocs(docSync.load(saved.getDossierTypeId()));
        return result;
    }

    @Override
    public DossierTypeDto updateDossierType(DossierTypeDto dto) {
        log.info("Bắt đầu cập nhật loại hồ sơ: {}", dto.getDossierTypeId());

        if (dto.getDossierTypeId() == null) {
            throw new ValidationException(messageHelper.getMessage("dossierType.validation.id.required"));
        }
        validateCommon(dto);

        DossierType existing = repo.findById(dto.getDossierTypeId())
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage("dossierType.notFound", dto.getDossierTypeId())));

        // Check trùng: BỎ enforce phân quyền dữ liệu — nếu bị lọc thì bản ghi trùng của
        // người khác không thấy được -> INSERT -> vỡ unique constraint (500) thay vì báo nghiệp vụ.
        if (Boolean.TRUE.equals(
                DataScopeContext.runUnscoped(() -> repo.existsByCodeAndIdNot(dto.getCode(), dto.getDossierTypeId())))) {
            throw new ValidationException(
                    messageHelper.getMessage("dossierType.validation.code.duplicate", dto.getCode()));
        }

        // Mã (code) readonly khi update — KHÔNG set lại existing.setCode(...)
        existing.setName(dto.getName());
        existing.setProcessCode(dto.getProcessCode());
        existing.setStatus(dto.getStatus());
        existing.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        existing.setUpdatedBy(CoreUtils.getUsername());

        DossierType updated = repo.save(existing);
        docSync.replace(updated.getDossierTypeId(), dto.getDocs());

        log.info("Cập nhật loại hồ sơ thành công: {}", updated.getDossierTypeId());
        DossierTypeDto result = dossierTypeMapper.toDossierTypeDto(updated);
        result.setDocs(docSync.load(updated.getDossierTypeId()));
        return result;
    }

    @Override
    @Transactional
    public void deleteDossierType(Long id) {
        DossierType entity = dossierTypeRepository.findById(id)
                .orElseThrow(() ->
                        new RuntimeException("Không tìm thấy loại hồ sơ"));

        // Xóa mềm: chỉ chuyển sang Hết hiệu lực
        entity.setStatus(0);

        dossierTypeRepository.save(entity);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DossierTypeDto> getActiveDossierTypes() {
        log.info("Lấy danh sách loại hồ sơ đang hoạt động");
        List<DossierType> list = repo.findByStatusOrderByCodeAsc(1);
        return dossierTypeMapper.toDossierTypeDtos(list);
    }

    @Override
    public List<DossierTypeDto> importExcel(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("dossierType.validation.file.required"));
        }
        String filename = file.getOriginalFilename();
        if (filename == null || !filename.toLowerCase().endsWith(".xlsx")) {
            throw new ValidationException(messageHelper.getMessage("dossierType.validation.file.invalidFormat"));
        }

        List<DossierType> toSave = new ArrayList<>();
        Map<String, List<DossierTypeDocDto>> checklistByCode = new LinkedHashMap<>();
        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            Sheet sheet = workbook.getSheetAt(0);
            DataFormatter formatter = new DataFormatter();
            String username = CoreUtils.getUsername();
            LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());

            for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                readImportRow(sheet.getRow(i), formatter, username, now, toSave, checklistByCode);
            }
        } catch (ValidationException ve) {
            throw ve;
        } catch (Exception e) {
            log.error("Lỗi khi import Excel loại hồ sơ: {}", e.getMessage(), e);
            throw new ValidationException(messageHelper.getMessage("dossierType.validation.file.invalidFormat"));
        }

        List<DossierType> saved = repo.saveAll(toSave);
        // Chỉ ghi lại checklist cho dòng Excel CÓ cột checklist; ô trống -> giữ nguyên dữ liệu cũ.
        saved.forEach(e -> {
            List<DossierTypeDocDto> docs = checklistByCode.get(e.getCode());
            if (!CollectionUtils.isEmpty(docs)) {
                docSync.replace(e.getDossierTypeId(), docs);
            }
        });
        log.info("Import Excel loại hồ sơ thành công - số lượng: {}", saved.size());
        return dossierTypeMapper.toDossierTypeDtos(saved);
    }

    /** Đọc 1 dòng Excel: bỏ qua dòng rỗng / thiếu mã; còn lại gom entity + checklist vào 2 tập đích. */
    private void readImportRow(Row row, DataFormatter formatter, String username, LocalDateTime now,
                               List<DossierType> toSave, Map<String, List<DossierTypeDocDto>> checklistByCode) {
        if (row == null) {
            return;
        }
        String code = formatter.formatCellValue(row.getCell(0)).trim();
        if (ValidationUtils.isNullOrEmpty(code)) {
            return;
        }
        String name = formatter.formatCellValue(row.getCell(1)).trim();
        String processCode = formatter.formatCellValue(row.getCell(2)).trim();
        String checklistRaw = formatter.formatCellValue(row.getCell(3)).trim();
        Integer status = parseStatus(formatter.formatCellValue(row.getCell(4)).trim());

        DossierType entity = repo.findByCode(code).orElse(null);
        if (entity == null) {
            entity = DossierType.builder()
                    .code(code)
                    .status(status != null ? status : 1)
                    .createdAt(now)
                    .createdBy(username)
                    .build();
        } else {
            entity.setUpdatedAt(now);
            entity.setUpdatedBy(username);
            if (status != null) {
                entity.setStatus(status);
            }
        }
        entity.setName(name);
        entity.setProcessCode(processCode);
        toSave.add(entity);
        checklistByCode.put(code, DossierTypeDocSync.fromFlatText(checklistRaw));
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] exportToExcel(List<DossierTypeDto> listData) {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("DossierType");

            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < EXPORT_HEADERS.length; i++) {
                headerRow.createCell(i).setCellValue(EXPORT_HEADERS[i]);
            }

            int rowIdx = 1;
            for (DossierTypeDto dto : listData) {
                Row row = sheet.createRow(rowIdx++);
                row.createCell(0).setCellValue(dto.getCode());
                row.createCell(1).setCellValue(dto.getName());
                row.createCell(2).setCellValue(dto.getProcessCode());
                row.createCell(3).setCellValue(DossierTypeDocSync.toFlatText(dto.getDocs()));
                row.createCell(4)
                        .setCellValue(dto.getStatus() != null && dto.getStatus() == 1 ? "Hoạt động" : "Không hoạt động");
            }

            for (int i = 0; i < EXPORT_HEADERS.length; i++) {
                sheet.autoSizeColumn(i);
            }

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            workbook.write(out);
            log.info("Xuất Excel loại hồ sơ thành công - số lượng: {}", listData.size());
            return out.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException("Export Excel failed: " + e.getMessage(), e);
        }
    }

    // ===================== helpers =====================

    /**
     * Kiểm tra các trường bắt buộc. {@code status} bắt buộc cho cả create và update.
     */
    private void validateCommon(DossierTypeDto dto) {
        if (ValidationUtils.isNullOrEmpty(dto.getCode())) {
            throw new ValidationException(messageHelper.getMessage("dossierType.validation.code.required"));
        }
        if (ValidationUtils.isNullOrEmpty(dto.getName())) {
            throw new ValidationException(messageHelper.getMessage("dossierType.validation.name.required"));
        }
        if (ValidationUtils.isNullOrEmpty(dto.getProcessCode())) {
            throw new ValidationException(messageHelper.getMessage("dossierType.validation.processCode.required"));
        }
        if (dto.getStatus() == null) {
            throw new ValidationException(messageHelper.getMessage("dossierType.validation.status.required"));
        }
        // BA loai-ho-so.md §Form dòng 4: "Đầu tài liệu bắt buộc (checklist)" có dấu (*).
        // null = client không gửi field (PUT một phần) -> giữ checklist cũ, xem DossierTypeDocSync.replace.
        if (dto.getDocs() != null && dto.getDocs().stream()
                .noneMatch(d -> d != null && !ValidationUtils.isNullOrEmpty(d.getDocName()))) {
            throw new ValidationException(messageHelper.getMessage("dossierType.validation.docs.required"));
        }
    }

    private Integer parseStatus(String raw) {
        if (ValidationUtils.isNullOrEmpty(raw)) {
            return null;
        }
        String v = raw.trim();
        if ("1".equals(v) || v.equalsIgnoreCase("Hoạt động") || v.equalsIgnoreCase("active")) {
            return 1;
        }
        if ("0".equals(v) || v.equalsIgnoreCase("Không hoạt động") || v.equalsIgnoreCase("inactive")) {
            return 0;
        }
        return null;
    }
}
