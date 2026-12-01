package com.fis.category.service.impl;

import com.fis.category.dto.WarehouseDto;
import com.fis.category.dto.WarehouseImportResult;
import com.fis.category.dto.WarehouseLookupDto;
import com.fis.category.dto.WarehouseMinistryDto;
import com.fis.category.dto.WarehouseTreeNode;
import com.fis.category.entity.Warehouse;
import com.fis.category.model.mapper.WarehouseMapper;
import com.fis.category.model.request.WarehouseFilterRequest;
import com.fis.category.repository.WarehouseRepository;
import com.fis.category.service.WarehouseService;
import com.fis.category.specification.WarehouseSpecification;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.core.helper.MessageHelper;
import com.fis.common.util.ValidationUtils;
import com.fis.core.util.CoreUtils;
import com.fis.data.service.impl.BaseServiceImpl;
import com.fis.data.util.JpaOrderUtils;
import com.fis.datapermission.context.DataScopeContext;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.springframework.web.multipart.MultipartFile;

import java.time.ZoneId;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class WarehouseServiceImpl extends BaseServiceImpl<Warehouse, Long, WarehouseRepository>
        implements WarehouseService {

    private static final String MSG_NOT_FOUND = "warehouse.notFound";

    private final MessageHelper messageHelper;
    private final WarehouseMapper warehouseMapper;
    private final WarehouseValidator validator;
    private final WarehouseExcelService excelService;
    private final WarehouseMinistryResolver ministryResolver;

    /** Trả về danh sách kho đang hoạt động, có thể lọc theo các cấp kho được yêu cầu. */
    @Override
    @Transactional(readOnly = true)
    public List<WarehouseLookupDto> lookup(List<String> levels) {
        java.util.Set<String> wanted = new java.util.HashSet<>();
        if (levels != null) {
            levels.stream()
                    .filter(Objects::nonNull)
                    .map(String::trim)
                    .filter(l -> !l.isEmpty())
                    .map(String::toUpperCase)
                    .forEach(wanted::add);
        }
        return repo.findAllByStatusOrderBySortOrderAscIdAsc(1).stream()
                .filter(w -> wanted.isEmpty()
                        || (w.getWhLevel() != null && wanted.contains(w.getWhLevel().toUpperCase())))
                .map(w -> WarehouseLookupDto.builder()
                        .id(w.getId())
                        .code(w.getCode())
                        .name(w.getName())
                        .whLevel(w.getWhLevel())
                        .build())
                .toList();
    }

    /** Danh sách Bộ/ngành cho combobox của màn Danh mục kho. */
    @Override
    @Transactional(readOnly = true)
    public List<WarehouseMinistryDto> getMinistries() {
        return ministryResolver.options();
    }
    /** Lấy danh sách kho và ghép thành cây theo quan hệ kho cha - kho con. */
    @Override
    @Transactional(readOnly = true)
    public List<WarehouseTreeNode> getTree() {
        log.info("Bắt đầu lấy cây kho");
        List<Warehouse> all = repo.findAllByOrderBySortOrderAscIdAsc();
        Map<Long, Warehouse> warehouseById = new LinkedHashMap<>();
        all.forEach(w -> warehouseById.put(w.getId(), w));
        Map<Long, WarehouseTreeNode> byId = new LinkedHashMap<>();
        all.forEach(w -> byId.put(w.getId(), toNode(w, ministryResolver.ministryOf(w, warehouseById))));
        List<WarehouseTreeNode> roots = new ArrayList<>();
        for (Warehouse warehouse : all) {
            WarehouseTreeNode node = byId.get(warehouse.getId());
            WarehouseTreeNode parent = warehouse.getParentId() == null ? null : byId.get(warehouse.getParentId());
            if (parent == null) {
                roots.add(node);
            } else {
                parent.getChildren().add(node);
            }
        }
        log.info("Lấy cây kho thành công: totalWarehouses={}, totalRoots={}", all.size(), roots.size());
        return roots;
    }

    /** Chuẩn hóa, kiểm tra và tạo mới một kho cùng thông tin người tạo. */
    @Override
    public WarehouseDto addNewWarehouse(WarehouseDto dto) {
        log.info("Bắt đầu tạo kho: code={}, level={}", dto.getCode(), dto.getWhLevel());
        validator.normalize(dto);
        validator.validateCommon(dto);
        validator.validateFieldsByLevel(dto);
        // Cục: cha do Bộ/ngành quyết định (BTC → không cha; Bộ khác → nút Bộ), bỏ qua parentId client gửi
        if (WarehouseValidator.LEVEL_DEPT.equals(dto.getWhLevel())) {
            dto.setParentId(parentIdOfMinistry(dto.getMinistryCode()));
        }
        validator.validateLevelAgainstParent(dto);
        if (Boolean.TRUE.equals(DataScopeContext.runUnscoped(() -> repo.existsByCode(dto.getCode())))) {
            throw new ValidationException(messageHelper.getMessage("warehouse.validation.code.duplicate", dto.getCode()));
        }
        Warehouse entity = warehouseMapper.toWarehouseEntity(dto);
        entity.setId(null);
        if (entity.getStatus() == null) entity.setStatus(1);
        entity.setCreatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        entity.setCreatedBy(CoreUtils.getUsername());
        Warehouse saved = repo.save(entity);
        log.info("Tạo kho thành công: id={}, code={}", saved.getId(), saved.getCode());
        return toDtoWithMinistry(saved);
    }

    /** Cập nhật thông tin được phép sửa của kho, giữ nguyên mã và phân cấp hiện có. */
    @Override
    public WarehouseDto updateWarehouse(WarehouseDto dto) {
        log.info("Bắt đầu cập nhật kho: id={}", dto.getId());
        if (dto.getId() == null) {
            throw new ValidationException(messageHelper.getMessage("warehouse.validation.id.required"));
        }
        Warehouse existing = repo.findById(dto.getId())
                .orElseThrow(() -> new ValidationException(messageHelper.getMessage(MSG_NOT_FOUND)));
        rejectMinistryNode(existing);
        if (Integer.valueOf(0).equals(existing.getStatus())) {
            throw new ValidationException(messageHelper.getMessage("warehouse.validation.inactive.cannotEdit"));
        }
        validator.normalize(dto);
        if (!existing.getCode().equals(dto.getCode())) {
            throw new ValidationException(messageHelper.getMessage("warehouse.validation.code.immutable"));
        }
        Long newParentId = resolveUpdatedParent(dto, existing);
        validator.validateCommon(dto);
        validator.validateFieldsByLevel(dto);
        copyEditableFields(dto, existing);
        existing.setParentId(newParentId);
        existing.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        existing.setUpdatedBy(CoreUtils.getUsername());
        Warehouse saved = repo.save(existing);
        log.info("Cập nhật kho thành công: id={}, code={}", saved.getId(), saved.getCode());
        return toDtoWithMinistry(saved);
    }

    /** Ngừng hiệu lực kho sau khi xác nhận kho không còn kho con đang hoạt động. */
    @Override
    public void deleteWarehouse(Long id) {
        log.info("Bắt đầu xóa kho: id={}", id);
        Warehouse existing = repo.findById(id)
                .orElseThrow(() -> new ValidationException(messageHelper.getMessage(MSG_NOT_FOUND)));
        rejectMinistryNode(existing);
        if (DataScopeContext.runUnscoped(() -> repo.countByParentIdAndStatus(existing.getId(), 1)) > 0) {
            throw new ValidationException(messageHelper.getMessage("warehouse.delete.hasChildren"));
        }
        existing.setStatus(0);
        existing.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        existing.setUpdatedBy(CoreUtils.getUsername());
        repo.save(existing);
        log.info("Xóa kho thành công: id={}, code={}", existing.getId(), existing.getCode());
    }

    /** Lấy thông tin chi tiết của kho và bổ sung tên, mã kho cha nếu có. */
    @Override
    @Transactional(readOnly = true)
    public WarehouseDto getWarehouseById(Long id) {
        log.info("Lấy chi tiết kho: id={}", id);
        Warehouse warehouse = repo.findById(id)
                .orElseThrow(() -> new ValidationException(messageHelper.getMessage(MSG_NOT_FOUND)));
        WarehouseDto dto = warehouseMapper.toWarehouseDto(warehouse);
        if (warehouse.getParentId() != null) {
            repo.findById(warehouse.getParentId()).ifPresent(parent -> {
                dto.setParentName(parent.getName());
                dto.setParentCode(parent.getCode());
            });
        }
        dto.setMinistryCode(ministryResolver.ministryOf(warehouse));
        return dto;
    }

    /** Tìm kiếm kho theo bộ lọc, phân trang và thứ tự sắp xếp được yêu cầu. */
    @Override
    @Transactional(readOnly = true)
    public PageableResponse<WarehouseDto> searchWarehouses(SearchRequest<WarehouseFilterRequest> request) {
        WarehouseFilterRequest filter = request.getFilter() == null
                ? new WarehouseFilterRequest() : request.getFilter();
        log.info("Bắt đầu tìm kiếm kho: filter={}", filter);
        Specification<Warehouse> specification = WarehouseSpecification.hasCode(filter.getCode())
                .and(WarehouseSpecification.hasName(filter.getName()))
                .and(WarehouseSpecification.hasLevel(filter.getWhLevel()))
                .and(WarehouseSpecification.hasStatus(filter.getStatus()))
                .and(WarehouseSpecification.hasKeyword(filter.getKeyword()));
        int page = request.getPagination() == null ? 0 : Math.max(0, request.getPagination().getPage() - 1);
        int size = request.getPagination() == null ? 10 : request.getPagination().getSize();
        Sort sort = CollectionUtils.isEmpty(request.getSorts())
                ? Sort.by(Sort.Direction.ASC, "sortOrder", "id")
                : JpaOrderUtils.buildSort(request.getSorts());
        Page<Warehouse> result = repo.findAll(specification, PageRequest.of(page, size, sort));
        log.info("Tìm kiếm kho thành công: total={}", result.getTotalElements());
        return PageableResponse.<WarehouseDto>builder()
                .content(result.getContent().stream().map(warehouseMapper::toWarehouseDto).toList())
                .pageNumber(result.getNumber()).totalPages(result.getTotalPages())
                .totalElements(result.getTotalElements()).pageSize(result.getSize())
                .numberOfElements(result.getNumberOfElements()).build();
    }

    /** Tạo và trả về file Excel mẫu nhập kho cho cấp kho đã chọn. */
    @Override
    public byte[] downloadImportTemplate(String level) {
        log.info("Bắt đầu tải file mẫu nhập kho: level={}", level);
        byte[] template = excelService.downloadImportTemplate(level);
        log.info("Tải file mẫu nhập kho thành công: level={}", level);
        return template;
    }

    /** Đọc file Excel để xem trước hoặc áp dụng dữ liệu nhập kho vào hệ thống. */
    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public WarehouseImportResult importExcel(String level, MultipartFile file, boolean apply) {
        log.info("Bắt đầu nhập kho từ Excel: level={}, apply={}", level, apply);
        WarehouseImportResult result = excelService.importExcel(level, file, apply);
        log.info("Nhập kho từ Excel thành công: level={}, apply={}", level, apply);
        return result;
    }

    /** Xuất danh mục kho của Bộ/ngành đang chọn (trống = Bộ Tài chính) theo từ khóa và tùy chọn hết hiệu lực. */
    @Override
    public byte[] exportToExcel(String keyword, boolean showInactive, String ministryCode) {
        String ministry = ministryCode == null || ministryCode.isBlank()
                ? WarehouseMinistryResolver.BTC : ministryCode.trim().toUpperCase(Locale.ROOT);
        log.info("Bắt đầu xuất cây kho ra Excel: keyword={}, showInactive={}, ministry={}", keyword, showInactive, ministry);
        byte[] data = excelService.exportToExcel(keyword, showInactive, ministry);
        log.info("Xuất cây kho ra Excel thành công: keyword={}, showInactive={}", keyword, showInactive);
        return data;
    }

    /** Id cha của Cục theo Bộ/ngành chọn: bắt buộc chọn (E-01), phải thuộc danh sách (E-02), Bộ phải có nút (E-12). */
    private Long parentIdOfMinistry(String ministryCode) {
        if (ValidationUtils.isNullOrEmpty(ministryCode) || ministryCode.isBlank()) {
            throw new ValidationException(messageHelper.getMessage("warehouse.validation.ministry.required"));
        }
        String code = ministryCode.trim().toUpperCase(Locale.ROOT);
        ministryResolver.requireOption(code);
        return ministryResolver.parentIdFor(code);
    }

    /**
     * Cha sau khi sửa: Cục được đổi cha qua đổi Bộ/ngành (FR-033); cấp khác giữ luật không đổi cấp/cha (FR-037).
     * Cục không gửi Bộ/ngành thì giữ cha hiện tại.
     */
    private Long resolveUpdatedParent(WarehouseDto dto, Warehouse existing) {
        if (!WarehouseValidator.LEVEL_DEPT.equals(existing.getWhLevel())) {
            validator.validateImmutableHierarchy(existing, dto.getWhLevel(), dto.getParentId());
            return existing.getParentId();
        }
        validator.validateImmutableHierarchy(existing, dto.getWhLevel(), existing.getParentId());
        if (ValidationUtils.isNullOrEmpty(dto.getMinistryCode())) {
            return existing.getParentId();
        }
        return parentIdOfMinistry(dto.getMinistryCode());
    }

    /** Nút Bộ/ngành không được sửa hay xóa từ màn Danh mục kho (E-05). */
    private void rejectMinistryNode(Warehouse warehouse) {
        if (WarehouseMinistryResolver.isMinistryNode(warehouse)) {
            throw new ValidationException(messageHelper.getMessage("warehouse.validation.ministry.readonly"));
        }
    }

    /** Chuyển entity vừa lưu sang DTO kèm Bộ/ngành để giao diện chuyển combobox đúng Bộ (FR-027, FR-036). */
    private WarehouseDto toDtoWithMinistry(Warehouse saved) {
        WarehouseDto result = warehouseMapper.toWarehouseDto(saved);
        result.setMinistryCode(ministryResolver.ministryOf(saved));
        return result;
    }

    /** Chuyển một entity kho thành node cây (kèm Bộ/ngành của nút) và khởi tạo danh sách kho con rỗng. */
    private WarehouseTreeNode toNode(Warehouse warehouse, String ministryCode) {
        return WarehouseTreeNode.builder().id(warehouse.getId()).code(warehouse.getCode())
                .name(warehouse.getName()).whLevel(warehouse.getWhLevel())
                .parentId(warehouse.getParentId()).sortOrder(warehouse.getSortOrder())
                .status(warehouse.getStatus()).ministryCode(ministryCode).children(new ArrayList<>()).build();
    }

    /** Sao chép các trường được phép cập nhật từ DTO sang entity kho hiện có. */
    private void copyEditableFields(WarehouseDto dto, Warehouse existing) {
        existing.setName(dto.getName());
        existing.setAddress(dto.getAddress());
        existing.setGpsLongitude(dto.getGpsLongitude());
        existing.setGpsLatitude(dto.getGpsLatitude());
        existing.setUsageState(dto.getUsageState());
        existing.setStructureType(dto.getStructureType());
        existing.setBuildArea(dto.getBuildArea());
        existing.setDesignCapacity(dto.getDesignCapacity());
        existing.setUsableCapacity(dto.getUsableCapacity());
        existing.setDesignCapacityArea(dto.getDesignCapacityArea());
        existing.setUsableCapacityArea(dto.getUsableCapacityArea());
        existing.setCapacity(dto.getCapacity());
        existing.setCompletionYear(dto.getCompletionYear());
        existing.setTechCondition(dto.getTechCondition());
        existing.setKeeper(dto.getKeeper());
        existing.setRowNo(dto.getRowNo());
        existing.setArea(dto.getArea());
        existing.setLotOccupancy(dto.getLotOccupancy());
        existing.setPreservationCondition(dto.getPreservationCondition());
        existing.setProvince(dto.getProvince());
        existing.setNote(dto.getNote());
        existing.setSortOrder(dto.getSortOrder());
        if (dto.getStatus() != null) existing.setStatus(dto.getStatus());
    }
}
