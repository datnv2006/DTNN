package com.business.common.service.impl;

import com.business.common.constants.AppConstants;
import com.business.common.dto.ApDomainDto;
import com.business.common.entity.ApDomain;
import com.business.common.model.mapper.ApDomainMapper;
import com.business.common.model.request.ApDomainFilterRequest;
import com.business.common.repository.ApDomainRepository;
import com.business.common.service.ApDomainService;
import com.business.common.specification.ApDomainSpecification;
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
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.io.ByteArrayOutputStream;
import java.time.ZoneId;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Set;

/**
 * @author system
 * @since 2025-01-30
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class ApDomainServiceImpl extends BaseServiceImpl<ApDomain, Long, ApDomainRepository>
        implements ApDomainService {

    private static final String MSG_NOT_FOUND_KEY = "apDomain.notFound";
    /** Trạng thái hợp lệ của dòng AP_DOMAIN: 1 Hiệu lực, 0 Hết hiệu lực, 3 Chưa hiệu lực (CAT_STATUS của sheet BA). */
    private static final Set<Integer> ALLOWED_STATUSES = Set.of(0, 1, 3);
    private static final String LOG_NOT_FOUND_BY_ID = "Không tìm thấy cấu hình ap_domain với ID: {}";

    private final MessageHelper messageHelper;
    private final ApDomainMapper apDomainMapper;

    @Override
    @CacheEvict(value = "apDomains", allEntries = true)
    public ApDomainDto addNewApDomain(ApDomainDto dto) {
        log.info("Bắt đầu tạo cấu hình ap_domain: {}", dto.getType());

        try {
            // Trạng thái KHÔNG còn là trường trên form (danh-muc-dung-chung.md §Biểu mẫu chi tiết):
            // bản ghi mới luôn Hiệu lực. Client cũ vẫn gửi status thì giữ nguyên giá trị nó gửi.
            if (dto.getStatus() == null) {
                dto.setStatus(Integer.parseInt(AppConstants.Status.ACTIVE));
            }
            validateApDomain(dto);

            ApDomain apDomain = apDomainMapper.toApDomainEntity(dto);
            apDomain.setCreatedAt(LocalDateTime.now(ZoneId.systemDefault()));
            apDomain.setCreatedBy(CoreUtils.getUsername());
            ApDomain savedApDomain = repo.save(apDomain);

            log.info("Tạo cấu hình ap_domain thành công: {}", savedApDomain.getType());
            return apDomainMapper.toApDomainDto(savedApDomain);

        } catch (Exception e) {
            log.error("Lỗi khi tạo cấu hình ap_domain: {}", e.getMessage(), e);
            throw e;
        }
    }

    @Override
    public PageableResponse<ApDomainDto> getAllApDomains(int page, int size) {
        log.info("Lấy danh sách cấu hình ap_domain - page: {}, size: {}", page, size);

        try {
            Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "type", "code"));
            Page<ApDomain> apDomains = repo.findAll(pageable);

            List<ApDomainDto> apDomainDtos = apDomains.getContent()
                    .stream()
                    .map(apDomainMapper::toApDomainDto)
                    .toList();

            log.info("Lấy danh sách cấu hình ap_domain thành công - tổng: {}", apDomains.getTotalElements());

            return PageableResponse.<ApDomainDto>builder()
                    .content(apDomainDtos)
                    .totalPages(apDomains.getTotalPages())
                    .totalElements(apDomains.getTotalElements())
                    .pageSize(size)
                    .numberOfElements(apDomains.getNumberOfElements())
                    .build();

        } catch (Exception e) {
            log.error("Lỗi khi lấy danh sách cấu hình ap_domain: {}", e.getMessage(), e);
            throw e;
        }
    }

    @Override
    @CacheEvict(value = "apDomains", allEntries = true)
    public void deleteApDomain(Long id) {
        log.info("Bắt đầu xóa cấu hình ap_domain: {}", id);

        try {
            ApDomain apDomain = repo.findById(id).orElse(null);
            if (apDomain != null) {
                // Assuming status 0 = INACTIVE
                apDomain.setStatus(Integer.parseInt(AppConstants.Status.INACTIVE));
                apDomain.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
                apDomain.setUpdatedBy(CoreUtils.getUsername());
                repo.save(apDomain);
                log.info("Xóa cấu hình ap_domain thành công: {}", id);
            } else {
                log.error(LOG_NOT_FOUND_BY_ID, id);
                throw new ValidationException(messageHelper.getMessage(MSG_NOT_FOUND_KEY));
            }
        } catch (Exception e) {
            log.error("Lỗi khi xóa cấu hình ap_domain: {}", e.getMessage(), e);
            throw e;
        }
    }

    @Override
    @CacheEvict(value = "apDomains", allEntries = true)
    public ApDomainDto updateApDomain(ApDomainDto dto) {
        log.info("Bắt đầu cập nhật cấu hình ap_domain: {}", dto.getId());

        if (dto.getId() == null) {
            log.error("ID không được null khi cập nhật");
            throw new ValidationException(messageHelper.getMessage("apDomain.validation.id.required"));
        }

        ApDomain existingApDomain = repo.findById(dto.getId())
                .orElseThrow(() -> {
                    log.error(LOG_NOT_FOUND_BY_ID, dto.getId());
                    return new ValidationException(messageHelper.getMessage(MSG_NOT_FOUND_KEY));
                });
        existingApDomain.setName(dto.getName());
        existingApDomain.setValue(dto.getValue());
        existingApDomain.setDescription(dto.getDescription());
        // Form không còn ô Trạng thái nên dto có thể không mang status — giữ giá trị đang có.
        // Gán thẳng dto.getStatus() khi nó null sẽ ghi NULL vào cột NOT NULL (ORA-01407).
        if (dto.getStatus() != null) {
            existingApDomain.setStatus(dto.getStatus());
        }
        existingApDomain.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        existingApDomain.setUpdatedBy(CoreUtils.getUsername());
        ApDomain updatedApDomain = repo.save(existingApDomain);

        log.info("Cập nhật cấu hình ap_domain thành công: {}", updatedApDomain.getId());
        return apDomainMapper.toApDomainDto(updatedApDomain);
    }

    @Override
    public PageableResponse<ApDomainDto> searchApDomains(SearchRequest<ApDomainFilterRequest> request) {
        log.info("Tìm kiếm cấu hình ap_domain với filter: {}", request.getFilter());

        try {
            Specification<ApDomain> specification = ApDomainSpecification
                    .hasType(request.getFilter().getType())
                    .and(ApDomainSpecification.hasName(request.getFilter().getName()))
                    .and(ApDomainSpecification.hasCode(request.getFilter().getCode()))
                    .and(ApDomainSpecification.hasStatus(request.getFilter().getStatus()))
                    // Tìm nhanh (OR type/code/name/value, bỏ dấu) — AND với lọc nâng cao ở trên.
                    .and(ApDomainSpecification.hasKeyword(request.getFilter().getKeyword()));

            int page = 0;
            int size = 10;
            if (request.getPagination() != null) {
                page = request.getPagination().getPage() - 1;
                if (page < 0)
                    page = 0;
                size = request.getPagination().getSize();
            }

            Pageable pageable = PageRequest.of(page, size);

            if (!CollectionUtils.isEmpty(request.getSorts())) {
                Sort sort = JpaOrderUtils.buildSort(request.getSorts());
                pageable = PageRequest.of(page, size, sort);
            }

            Page<ApDomain> apDomains = repo.findAll(specification, pageable);

            List<ApDomainDto> apDomainDtos = apDomains.getContent().stream()
                    .map(apDomainMapper::toApDomainDto)
                    .toList();

            log.info("Tìm kiếm cấu hình ap_domain thành công - tổng: {}", apDomains.getTotalElements());

            if (pageable.isUnpaged()) {
                return PageableResponse.<ApDomainDto>builder()
                        .content(apDomainDtos)
                        .totalElements(apDomains.getTotalElements())
                        .build();
            }

            return PageableResponse.<ApDomainDto>builder()
                    .content(apDomainDtos)
                    .pageNumber(apDomains.getNumber())
                    .totalPages(apDomains.getTotalPages())
                    .totalElements(apDomains.getTotalElements())
                    .pageSize(apDomains.getSize())
                    .numberOfElements(apDomains.getNumberOfElements())
                    .build();

        } catch (Exception e) {
            log.error("Lỗi khi tìm kiếm cấu hình ap_domain: {}", e.getMessage(), e);
            throw e;
        }
    }

    @Override
    @Transactional(readOnly = true)
    public ApDomainDto getApDomainById(Long id) {
        log.info("Lấy chi tiết cấu hình ap_domain: {}", id);

        try {
            ApDomain apDomain = repo.findById(id)
                    .orElseThrow(() -> new ValidationException(messageHelper.getMessage(MSG_NOT_FOUND_KEY)));

            log.info("Lấy chi tiết cấu hình ap_domain thành công: {}", id);
            return apDomainMapper.toApDomainDto(apDomain);

        } catch (Exception e) {
            log.error("Lỗi khi lấy chi tiết cấu hình ap_domain: {}", e.getMessage(), e);
            throw e;
        }
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(value = "apDomains", key = "#type + ':' + #status", sync = true)
    public List<ApDomainDto> getApDomainsByTypeAndStatus(String type, Integer status) {
        log.info("Lấy danh sách cấu hình ap_domain theo type: {} và status: {}", type, status);

        try {
            List<ApDomain> apDomains = repo.findByTypeAndStatusOrderByCodeAsc(type, status);
            List<ApDomainDto> result = apDomainMapper.toApDomainDtos(apDomains);

            log.info("Lấy danh sách cấu hình ap_domain thành công - tổng: {}", result.size());
            return result;

        } catch (Exception e) {
            log.error("Lỗi khi lấy danh sách cấu hình ap_domain theo type và status: {}", e.getMessage(), e);
            throw e;
        }
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(value = "apDomains", key = "#type + ':1'", sync = true)
    public List<ApDomainDto> getActiveApDomainsByType(String type) {
        log.info("Lấy danh sách cấu hình ap_domain hoạt động theo type: {}", type);

        try {
            List<ApDomain> apDomains = repo.findByTypeActive(type);
            List<ApDomainDto> result = apDomainMapper.toApDomainDtos(apDomains);

            log.info("Lấy danh sách cấu hình ap_domain hoạt động thành công - tổng: {}", result.size());
            return result;

        } catch (Exception e) {
            log.error("Lỗi khi lấy danh sách cấu hình ap_domain hoạt động: {}", e.getMessage(), e);
            throw e;
        }
    }

    @Override
    public byte[] exportApDomainToExcel(List<ApDomainDto> listData) {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("ApDomain Sheets");

            String[] headers = { "STT", "Loại tham số", "Mã tham số", "Tên tham số", "Giá trị", "Ngày tạo",
                    "Trạng thái" };
            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                headerRow.createCell(i).setCellValue(headers[i]);
            }

            DateTimeFormatter formatter = DateTimeFormatter.ofPattern("HH:mm:ss dd/MM/yyyy");
            int rowIdx = 1;
            int stt = 1;
            for (ApDomainDto w : listData) {
                LocalDateTime ldt = w.getCreatedAt();
                String ldtStr = "";
                if (ldt != null) {
                    ldtStr = ldt.format(formatter);
                }

                Row row = sheet.createRow(rowIdx++);
                row.createCell(0).setCellValue(stt++);
                row.createCell(1).setCellValue(w.getType());
                row.createCell(2).setCellValue(w.getCode());
                row.createCell(3).setCellValue(w.getName());
                row.createCell(4).setCellValue(w.getValue());
                row.createCell(5).setCellValue(ldtStr);

                String statusStr = "Không hoạt động";
                if (w.getStatus() != null && w.getStatus() == 1) {
                    statusStr = "Hoạt động";
                } else if (w.getStatus() != null && w.getStatus() == 3) {
                    statusStr = "Chưa hiệu lực";
                }
                row.createCell(6).setCellValue(statusStr);
            }

            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
            }

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            workbook.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException("Export Excel failed: " + e.getMessage(), e);
        }
    }

    private void validateApDomain(ApDomainDto dto) {
        if (ValidationUtils.isNullOrEmpty(dto.getType())) {
            log.error("Loại cấu hình không được để trống");
            throw new ValidationException(messageHelper.getMessage("apDomain.validation.type.required"));
        }

        if (ValidationUtils.isNullOrEmpty(dto.getCode())) {
            log.error("Mã cấu hình không được để trống");
            throw new ValidationException(messageHelper.getMessage("apDomain.validation.code.required"));
        }

        if (ValidationUtils.isNullOrEmpty(dto.getName())) {
            log.error("Tên cấu hình không được để trống");
            throw new ValidationException(messageHelper.getMessage("apDomain.validation.name.required"));
        }

        if (ValidationUtils.isNullOrEmpty(dto.getValue())) {
            log.error("Giá trị cấu hình không được để trống");
            throw new ValidationException(messageHelper.getMessage("apDomain.validation.value.required"));
        }

        // Sheet BA "Danh mục dùng chung" (CAT_STATUS): 1 Hiệu lực, 0 Hết hiệu lực, 3 Chưa hiệu lực.
        if (dto.getStatus() == null || !ALLOWED_STATUSES.contains(dto.getStatus())) {
            log.error("Trạng thái không hợp lệ: {}", dto.getStatus());
            throw new ValidationException(messageHelper.getMessage("apDomain.validation.status.invalid"));
        }

        // Check trùng: BỎ enforce phân quyền dữ liệu — nếu bị lọc thì bản ghi trùng của
        // người khác không thấy được -> INSERT -> vỡ unique constraint (500) thay vì báo nghiệp vụ.
        if (DataScopeContext.runUnscoped(() -> repo.existsByTypeAndCode(dto.getType(), dto.getCode()))) {
            log.error("Cấu hình với type {} và code {} đã tồn tại", dto.getType(), dto.getCode());
            throw new ValidationException(
                    messageHelper.getMessage("apDomain.validation.duplicate", dto.getType(), dto.getCode()));
        }
    }

    @Override
    @CacheEvict(value = "apDomains", allEntries = true)
    public void deleteMany(List<Long> ids) {
        log.info("Bắt đầu xóa nhiều cấu hình ap_domain: {}", ids);

        try {
            if (ids == null || ids.isEmpty()) {
                log.warn("Danh sách ID rỗng");
                return;
            }

            for (Long id : ids) {
                ApDomain apDomain = repo.findById(id).orElse(null);
                if (apDomain != null) {
                    apDomain.setStatus(Integer.parseInt(AppConstants.Status.INACTIVE));
                    repo.save(apDomain);
                } else {
                    log.warn(LOG_NOT_FOUND_BY_ID, id);
                }
            }

            log.info("Xóa nhiều cấu hình ap_domain thành công - số lượng: {}", ids.size());
        } catch (Exception e) {
            log.error("Lỗi khi xóa nhiều cấu hình ap_domain: {}", e.getMessage(), e);
            throw e;
        }
    }
}
