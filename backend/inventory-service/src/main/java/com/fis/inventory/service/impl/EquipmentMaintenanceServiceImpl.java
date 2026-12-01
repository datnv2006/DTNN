package com.fis.inventory.service.impl;

import com.fis.inventory.constants.EquipmentServiceCodes;
import com.fis.inventory.dto.EquipmentMaintenanceDto;
import com.fis.inventory.dto.EquipmentMaintenancePartDto;
import com.fis.inventory.dto.WarrantyContractOptionDto;
import com.fis.inventory.dto.WarrantyLookupStatisticDto;
import com.fis.inventory.dto.WarrantyStockInfoDto;
import com.fis.inventory.entity.EquipmentMaintenance;
import com.fis.inventory.entity.EquipmentMaintenancePart;
import com.fis.inventory.entity.Goods;
import com.fis.inventory.entity.Warehouse;
import com.fis.inventory.model.WarrantyState;
import com.fis.inventory.model.mapper.EquipmentMaintenanceMapper;
import com.fis.inventory.model.request.EquipmentMaintenanceFilterRequest;
import com.fis.inventory.repository.EquipmentMaintenancePartRepository;
import com.fis.inventory.repository.EquipmentMaintenanceRepository;
import com.fis.inventory.repository.GoodsCategoryRepository;
import com.fis.inventory.repository.GoodsRepository;
import com.fis.inventory.repository.WarehouseRepository;
import com.fis.inventory.model.response.DocumentRes;
import com.fis.inventory.service.DocumentService;
import com.fis.inventory.service.EquipmentMaintenanceService;
import com.fis.inventory.specification.EquipmentMaintenanceSpecification;
import com.fis.common.constants.ZoneIdConstants;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.common.util.ValidationUtils;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.data.util.JpaOrderUtils;
import com.fis.datapermission.context.DataScopeContext;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Nghiệp vụ Quản lý bảo hành, bảo dưỡng vật tư - thiết bị.
 * Đặc tả: docs/QL-chat-luong/4-Quan-ly-bh-bd/ · DB: database-design.md B9a.
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class EquipmentMaintenanceServiceImpl implements EquipmentMaintenanceService {
    private static final String MAINTENANCE_ID = "equipmentMaintenanceId";


    /** Chứng từ phân hệ chất lượng không thuộc chiều nhập hay xuất. */
    private static final String DIRECTION_NONE = "NONE";
    /** OBJECT_TYPE của DOCUMENT_LINK cho tài liệu đính kèm hồ sơ (FE gắn khi Lưu, Khung 3 đặc tả). */
    private static final String DOCUMENT_OBJECT_TYPE = "EQUIPMENT_MAINTENANCE";

    private static final String SERVICE_WARRANTY = "WARRANTY";
    /** Vị trí "chưa chọn" truyền vào {@code findStockWarranty} (không có kho nào id âm). */
    private static final Long NO_WAREHOUSE = -1L;
    private static final String SERVICE_MAINTENANCE = "MAINTENANCE";
    /** Cấp kho được chọn làm vị trí thiết bị ở tab Bảo hành (Ngăn, hoặc Lô nếu ngăn đã chia lô). */
    private static final Set<String> BIN_LEVELS = Set.of("COMPARTMENT", "LOT");
    private static final Map<String, String> DOC_NO_PREFIX = Map.of(SERVICE_WARRANTY, "BH", SERVICE_MAINTENANCE, "BD");
    /**
     * DOC_TYPE_CODE theo loại hồ sơ. Bảo dưỡng chưa có mã trong DOC_TYPE (BA chưa
     * cấp) nên không có
     * trong map -> ghi null. Khi BA thêm mã thì bổ sung một dòng ở đây.
     */
    private static final Map<String, String> DOC_TYPE_CODE = Map.of(SERVICE_WARRANTY, "BBKTBH");

    /** Kiểu quản lý serial (AP_DOMAIN TYPE=SERIAL_TYPE): 1 theo lô hàng · 2 theo thiết bị · 3 theo thiết bị và bộ phận. */
    private static final String SERIAL_BY_LOT = "1";
    private static final String SERIAL_BY_DEVICE = "2";
    private static final String SERIAL_BY_DEVICE_AND_PARTS = "3";
    private static final Set<String> SERIAL_TYPES = Set.of(SERIAL_BY_LOT, SERIAL_BY_DEVICE, SERIAL_BY_DEVICE_AND_PARTS);
    /** Độ dài tối đa Số serial (lô/tổng), Tên bộ phận, Số serial bộ phận — theo md bao-hanh-vt-tb.md dòng 83, 94-95. */
    private static final int MAX_SERIAL_LENGTH = 100;
    private static final int MAX_PART_NAME_LENGTH = 100;
    /** Hình thức gửi duyệt bên ngoài: không ký số, hồ sơ sang thẳng Đã duyệt. */
    private static final String SIGN_MODE_EXTERNAL = "EXTERNAL";

    private static final String STATUS_DRAFT = "DuThao";
    private static final String STATUS_PENDING = "ChoDuyet";
    private static final String STATUS_APPROVED = "DaDuyet";
    private static final String STATUS_REJECTED = "TuChoi";
    private static final String STATUS_CANCELLED = "DaHuy";

    /**
     * Cây kho DEPT → BRANCH → SITE → BUILDING → COMPARTMENT → LOT; chặn vòng lặp
     * nếu cây bị trỏ vòng.
     */
    private static final int MAX_WAREHOUSE_DEPTH = 8;

    /** Oracle giới hạn 1000 phần tử trong mệnh đề IN. */
    private static final int ORACLE_IN_LIMIT = 1000;

    private final EquipmentMaintenanceRepository repository;
    private final EquipmentMaintenanceMapper mapper;
    private final MessageHelper messageHelper;
    private final GoodsRepository goodsRepository;
    private final GoodsCategoryRepository goodsCategoryRepository;
    private final WarehouseRepository warehouseRepository;
    private final EquipmentMaintenanceExcelHelper excelHelper;
    private final DocumentService documentService;
    private final EquipmentMaintenancePartRepository partRepository;

    @Override
    @Transactional(readOnly = true)
    public PageableResponse<EquipmentMaintenanceDto> search(
            SearchRequest<EquipmentMaintenanceFilterRequest> request) {
        EquipmentMaintenanceFilterRequest filter = request.getFilter() != null
                ? request.getFilter()
                : new EquipmentMaintenanceFilterRequest();
        log.info("Tìm kiếm hồ sơ bảo hành, bảo dưỡng với filter: {}", filter);

        Specification<EquipmentMaintenance> specification = buildSpecification(filter);

        int page = 0;
        int size = 10;
        if (request.getPagination() != null) {
            // BẪY: FE gửi page 1-based, Pageable 0-based (backend/CLAUDE.md §13).
            page = Math.max(0, request.getPagination().getPage() - 1);
            size = request.getPagination().getSize();
        }
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, MAINTENANCE_ID));
        if (!CollectionUtils.isEmpty(request.getSorts())) {
            // Nối khóa chính làm sort phá hòa: hai bản ghi cùng giá trị cột sắp xếp mà
            // không có
            // tiêu chí phụ thì thứ tự giữa các trang không ổn định, dòng nhảy qua lại khi
            // lật trang.
            Sort sort = JpaOrderUtils.buildSort(request.getSorts())
                    .and(Sort.by(Sort.Direction.DESC, MAINTENANCE_ID));
            pageable = PageRequest.of(page, size, sort);
        }

        Page<EquipmentMaintenance> records = repository.findAll(specification, pageable);
        log.info("Tìm kiếm hồ sơ bảo hành, bảo dưỡng thành công - tổng: {}", records.getTotalElements());
        return PageableResponse.<EquipmentMaintenanceDto>builder()
                .content(toEnrichedDtos(records.getContent()))
                .pageNumber(records.getNumber())
                .pageSize(records.getSize())
                .totalPages(records.getTotalPages())
                .totalElements(records.getTotalElements())
                .numberOfElements(records.getNumberOfElements())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] exportWarranty(SearchRequest<EquipmentMaintenanceFilterRequest> request) {
        EquipmentMaintenanceFilterRequest filter = request != null && request.getFilter() != null
                ? request.getFilter()
                : new EquipmentMaintenanceFilterRequest();
        // Bộ cột file là của hồ sơ bảo hành — không để client xuất nhầm phiếu bảo dưỡng
        // ra khuôn này.
        filter.setServiceType(SERVICE_WARRANTY);
        log.info("Xuất danh sách hồ sơ bảo hành với filter: {}", filter);

        // Đúng điều kiện lọc của màn nhưng KHÔNG phân trang: "Xuất danh sách" là cả kết
        // quả lọc.
        List<EquipmentMaintenance> records = repository.findAll(buildSpecification(filter),
                Sort.by(Sort.Direction.DESC, MAINTENANCE_ID));
        List<EquipmentMaintenanceDto> rows = toEnrichedDtos(records);

        log.info("Xuất danh sách hồ sơ bảo hành: {} dòng", rows.size());
        return excelHelper.exportWarranty(rows);
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] exportMaintenance(SearchRequest<EquipmentMaintenanceFilterRequest> request) {
        EquipmentMaintenanceFilterRequest filter = request != null && request.getFilter() != null
                ? request.getFilter()
                : new EquipmentMaintenanceFilterRequest();
        filter.setServiceType(SERVICE_MAINTENANCE);
        log.info("Xuất danh sách hồ sơ bảo dưỡng với filter: {}", filter);

        List<EquipmentMaintenance> records = repository.findAll(buildSpecification(filter),
                Sort.by(Sort.Direction.DESC, MAINTENANCE_ID));
        List<EquipmentMaintenanceDto> rows = toEnrichedDtos(records);

        log.info("Xuất danh sách hồ sơ bảo dưỡng: {} dòng", rows.size());
        return excelHelper.exportMaintenance(rows);
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] exportWarrantyLookup(SearchRequest<EquipmentMaintenanceFilterRequest> request) {
        EquipmentMaintenanceFilterRequest filter = request != null && request.getFilter() != null
                ? request.getFilter()
                : new EquipmentMaintenanceFilterRequest();
        filter.setServiceType(SERVICE_WARRANTY);
        log.info("Xuất Excel tra cứu thông tin bảo hành với filter: {}", filter);

        List<EquipmentMaintenance> records = repository.findAll(buildSpecification(filter),
                Sort.by(Sort.Direction.DESC, MAINTENANCE_ID));
        List<EquipmentMaintenanceDto> rows = toEnrichedDtos(records);

        log.info("Xuất Excel tra cứu thông tin bảo hành: {} dòng", rows.size());
        return excelHelper.exportWarrantyLookup(rows);
    }

    @Override
    @Transactional(readOnly = true)
    public WarrantyLookupStatisticDto getWarrantyStatistics() {
        log.info("Tính 5 chỉ số thống kê bảo hành (thẻ KPI) toàn cục");
        LocalDate today = LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
        Specification<EquipmentMaintenance> baseSpec = EquipmentMaintenanceSpecification.ofQualityModule()
                .and(EquipmentMaintenanceSpecification.hasServiceType(SERVICE_WARRANTY));

        long total = repository.count(baseSpec);
        long notStarted = repository.count(baseSpec.and(
                EquipmentMaintenanceSpecification.hasWarrantyState(WarrantyState.NOT_STARTED, today)));
        long active = repository.count(baseSpec.and(
                EquipmentMaintenanceSpecification.hasWarrantyState(WarrantyState.ACTIVE, today)));
        long nearExpiry = repository.count(baseSpec.and(
                EquipmentMaintenanceSpecification.hasWarrantyState(WarrantyState.NEAR_EXPIRY, today)));
        long expired = repository.count(baseSpec.and(
                EquipmentMaintenanceSpecification.hasWarrantyState(WarrantyState.EXPIRED, today)));

        return WarrantyLookupStatisticDto.builder()
                .totalEquipment(total)
                .notStartedWarranty(notStarted)
                .activeWarranty(active)
                .nearExpiryWarranty(nearExpiry)
                .expiredWarranty(expired)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public WarrantyLookupStatisticDto countWarrantyTabs(SearchRequest<EquipmentMaintenanceFilterRequest> request) {
        EquipmentMaintenanceFilterRequest filter = request != null && request.getFilter() != null
                ? request.getFilter()
                : new EquipmentMaintenanceFilterRequest();
        filter.setServiceType(SERVICE_WARRANTY);
        // Không lọc theo warrantyState để đếm số lượng phân bố cho từng tab trạng thái trên tập lọc này
        filter.setWarrantyState(null);

        Specification<EquipmentMaintenance> baseSpec = buildSpecification(filter);
        LocalDate today = LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH);

        long total = repository.count(baseSpec);
        long notStarted = repository.count(baseSpec.and(
                EquipmentMaintenanceSpecification.hasWarrantyState(WarrantyState.NOT_STARTED, today)));
        long active = repository.count(baseSpec.and(
                EquipmentMaintenanceSpecification.hasWarrantyState(WarrantyState.ACTIVE, today)));
        long nearExpiry = repository.count(baseSpec.and(
                EquipmentMaintenanceSpecification.hasWarrantyState(WarrantyState.NEAR_EXPIRY, today)));
        long expired = repository.count(baseSpec.and(
                EquipmentMaintenanceSpecification.hasWarrantyState(WarrantyState.EXPIRED, today)));

        log.info(
                "Đếm số lượng 5 tab bảo hành theo bộ lọc: total={}, notStarted={}, active={}, nearExpiry={}, expired={}",
                total, notStarted, active, nearExpiry, expired);

        return WarrantyLookupStatisticDto.builder()
                .totalEquipment(total)
                .notStartedWarranty(notStarted)
                .activeWarranty(active)
                .nearExpiryWarranty(nearExpiry)
                .expiredWarranty(expired)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> getDistinctProviders(String serviceType) {
        String effectiveServiceType = (serviceType != null && !serviceType.isBlank()) ? serviceType : SERVICE_WARRANTY;
        log.info("Lấy danh sách nhà cung cấp (partnerOrg) distinct cho serviceType={}", effectiveServiceType);
        return repository.findDistinctPartnerOrgs(effectiveServiceType).stream()
                .filter(s -> s != null && !s.isBlank())
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<WarrantyContractOptionDto> getWarrantyContracts(String keyword) {
        String pattern = ValidationUtils.isNullOrBlank(keyword) ? null : "%" + keyword.trim().toUpperCase() + "%";
        List<WarrantyContractOptionDto> rows = repository.findWarrantyContracts(pattern).stream()
                .map(EquipmentMaintenanceServiceImpl::toContractOption)
                .toList();
        log.info("Tra hợp đồng cho màn Bảo hành, keyword={}: {} dòng", keyword, rows.size());
        return rows;
    }

    @Override
    @Transactional(readOnly = true)
    public WarrantyStockInfoDto getStockWarranty(Long warehouseId, Long goodsId, String serialNo) {
        return findStockWarranty(warehouseId, goodsId, serialNo);
    }

    private WarrantyStockInfoDto findStockWarranty(Long warehouseId, Long goodsId, String serialNo) {
        if (goodsId == null) {
            return null;
        }
        String serial = ValidationUtils.isNullOrBlank(serialNo) ? "-" : serialNo.trim();
        Long location = warehouseId == null ? NO_WAREHOUSE : warehouseId;
        // Tồn kho là dữ liệu tham chiếu của tên hàng — không lọc lại theo phân quyền dữ liệu của người lập.
        List<Object[]> rows = DataScopeContext.runUnscoped(() -> repository.findStockWarranty(location, goodsId, serial));
        if (rows.isEmpty()) {
            log.info("Không có ngày bảo hành trong tồn kho: warehouseId={}, goodsId={}", warehouseId, goodsId);
            return null;
        }
        Object[] row = rows.get(0);
        LocalDate start = toLocalDate(row[0]);
        LocalDate end = toLocalDate(row[1]);
        Integer months = start != null && end != null && !end.isBefore(start)
                ? (int) java.time.temporal.ChronoUnit.MONTHS.between(start, end) : null;
        return WarrantyStockInfoDto.builder()
                .warrantyStartDate(start)
                .warrantyEndDate(end)
                .warrantyMonths(months)
                .serialNo((String) row[2])
                .build();
    }

    /**
     * Tab Bảo hành: Thời hạn BH + Ngày bắt đầu BH "Tự điền" theo tồn kho (bao-hanh-vt-tb.md dòng 86-87) — lấy lại từ tồn kho
     * lúc lưu, không tin giá trị client gửi. Tồn kho chưa có ngày bảo hành thì giữ giá trị đang có của hồ sơ.
     */
    private void applyStockWarranty(EquipmentMaintenance entity) {
        if (!SERVICE_WARRANTY.equals(entity.getServiceType())) {
            return;
        }
        WarrantyStockInfoDto stock = findStockWarranty(entity.getWarehouseId(), entity.getGoodsId(), entity.getSerialNo());
        if (stock == null || stock.getWarrantyStartDate() == null) {
            return;
        }
        entity.setWarrantyStartDate(stock.getWarrantyStartDate());
        entity.setWarrantyMonths(stock.getWarrantyMonths());
        if (stock.getWarrantyEndDate() != null) {
            entity.setWarrantyEndDate(stock.getWarrantyEndDate());
        }
        entity.setWarrantyState(WarrantyState.derive(
                entity.getWarrantyStartDate(), entity.getWarrantyEndDate(),
                LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH)));
    }

    private static WarrantyContractOptionDto toContractOption(Object[] row) {
        return WarrantyContractOptionDto.builder()
                .contractNo((String) row[0])
                .contractSignDate(toLocalDate(row[1]))
                .contractName((String) row[2])
                .supplierName((String) row[3])
                .supplierAddress((String) row[4])
                .goodsCategoryId(toLong(row[5]))
                .goodsId(toLong(row[6]))
                .goodsName((String) row[7])
                .manufactureYear(row[8] == null ? null : ((Number) row[8]).intValue())
                .origin((String) row[9])
                .cropSeason((String) row[10])
                .build();
    }

    private static Long toLong(Object value) {
        return value == null ? null : ((Number) value).longValue();
    }

    /** Oracle DATE qua native query về {@link java.sql.Timestamp} hoặc {@link java.sql.Date} tùy driver. */
    private static LocalDate toLocalDate(Object value) {
        if (value instanceof java.sql.Timestamp ts) {
            return ts.toLocalDateTime().toLocalDate();
        }
        if (value instanceof java.sql.Date date) {
            return date.toLocalDate();
        }
        if (value instanceof LocalDateTime dateTime) {
            return dateTime.toLocalDate();
        }
        return value instanceof LocalDate date ? date : null;
    }

    /**
     * Điều kiện lọc dùng chung cho tìm kiếm và xuất danh sách — hai chỗ phải ra
     * cùng một tập bản ghi.
     */
    private Specification<EquipmentMaintenance> buildSpecification(EquipmentMaintenanceFilterRequest filter) {
        List<Long> siteWarehouseIds = filter.getSiteId() == null ? null : selfAndDescendantIds(filter.getSiteId());
        List<Long> buildingWarehouseIds = filter.getBuildingId() == null ? null
                : selfAndDescendantIds(filter.getBuildingId());
        List<Long> warehouseScopeIds = null;
        if (siteWarehouseIds != null && buildingWarehouseIds != null) {
            warehouseScopeIds = siteWarehouseIds.stream().filter(buildingWarehouseIds::contains).toList();
        } else if (siteWarehouseIds != null) {
            warehouseScopeIds = siteWarehouseIds;
        } else if (buildingWarehouseIds != null) {
            warehouseScopeIds = buildingWarehouseIds;
        }

        return EquipmentMaintenanceSpecification.ofQualityModule()
                .and(EquipmentMaintenanceSpecification.hasKeyword(filter.getKeyword()))
                .and(EquipmentMaintenanceSpecification.hasServiceType(filter.getServiceType()))
                .and(EquipmentMaintenanceSpecification.hasWarehouseId(filter.getWarehouseId()))
                .and(EquipmentMaintenanceSpecification.inWarehouses(warehouseScopeIds))
                .and(EquipmentMaintenanceSpecification.hasGoodsCategoryId(filter.getGoodsCategoryId()))
                .and(EquipmentMaintenanceSpecification.hasEquipmentTypeId(filter.getEquipmentTypeId()))
                .and(EquipmentMaintenanceSpecification.hasEquipmentCode(filter.getEquipmentCode()))
                .and(EquipmentMaintenanceSpecification.hasEquipmentName(filter.getEquipmentName()))
                .and(EquipmentMaintenanceSpecification.hasSerialNo(filter.getSerialNo()))
                .and(EquipmentMaintenanceSpecification.hasPartnerOrg(filter.getPartnerOrg()))
                .and(EquipmentMaintenanceSpecification.hasWarrantyType(filter.getServiceType(), filter.getWarrantyType()))
                .and(EquipmentMaintenanceSpecification.dateBetween("importDate", filter.getImportDateFrom(),
                        filter.getImportDateTo()))
                .and(EquipmentMaintenanceSpecification.dateBetween("warrantyStartDate",
                        filter.getWarrantyStartDateFrom(), filter.getWarrantyStartDateTo()))
                .and(EquipmentMaintenanceSpecification.dateBetween("warrantyEndDate", filter.getWarrantyEndDateFrom(),
                        filter.getWarrantyEndDateTo()))
                .and(EquipmentMaintenanceSpecification.hasWarrantyState(
                        filter.getWarrantyState(), LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH)))
                .and(EquipmentMaintenanceSpecification.hasApprovalStatus(filter.getApprovalStatus()))
                .and(EquipmentMaintenanceSpecification.inDateRange(
                        filter.getServiceType(), filter.getFromDate(), filter.getToDate()));
    }

    @Override
    @Transactional(readOnly = true)
    public EquipmentMaintenanceDto getById(Long id) {
        log.info("Lấy chi tiết hồ sơ bảo hành, bảo dưỡng: id={}", id);
        return toEnrichedDto(findOrThrow(id));
    }

    @Override
    public EquipmentMaintenanceDto create(EquipmentMaintenanceDto dto) {
        log.info("Bắt đầu tạo hồ sơ bảo hành, bảo dưỡng: serviceType={}", dto.getServiceType());
        if (!DOC_NO_PREFIX.containsKey(dto.getServiceType())) {
            throw new ValidationException(messageHelper.getMessage(
                    "equipmentMaintenance.validation.serviceType.invalid", dto.getServiceType()));
        }
        validate(dto, dto.getServiceType());

        EquipmentMaintenance entity = mapper.toEntity(dto);
        entity.setEquipmentMaintenanceId(null);
        // Loại bảo hành/bảo dưỡng: ghi mã MỚI theo sheet BA (FE cũ còn cache vẫn gửi mã cũ PERIODIC…).
        entity.setWarrantyType(EquipmentServiceCodes.normalize(dto.getServiceType(), dto.getWarrantyType()));
        // Ép cứng chiều: bỏ qua giá trị client gửi (backend/CLAUDE.md §1b điểm 2).
        entity.setDirection(DIRECTION_NONE);
        entity.setDocTypeCode(DOC_TYPE_CODE.get(dto.getServiceType()));
        // Trạng thái chỉ đổi qua các API gửi duyệt/phê duyệt — tạo mới luôn là Dự thảo.
        entity.setApprovalStatus(STATUS_DRAFT);
        entity.setApprovedDate(null);
        String docNo = ValidationUtils.isNullOrEmpty(dto.getDocNo())
                ? nextDocNo(dto.getServiceType())
                : dto.getDocNo().trim();
        ensureDocNoUnique(docNo, null);
        entity.setDocNo(docNo);
        applyWarrantyDates(entity);
        applyStockWarranty(entity);
        normalizeSerial(entity);
        entity.setCreatedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
        entity.setCreatedBy(CoreUtils.getUsername());
        EquipmentMaintenance saved = repository.save(entity);
        replaceParts(saved, dto.getParts());

        log.info("Tạo hồ sơ bảo hành, bảo dưỡng thành công: id={}, docNo={}",
                saved.getEquipmentMaintenanceId(), saved.getDocNo());
        return toEnrichedDto(saved);
    }

    @Override
    public EquipmentMaintenanceDto update(EquipmentMaintenanceDto dto) {
        log.info("Bắt đầu cập nhật hồ sơ bảo hành, bảo dưỡng: id={}", dto.getId());
        if (dto.getId() == null) {
            throw new ValidationException(messageHelper.getMessage("equipmentMaintenance.validation.id.required"));
        }
        EquipmentMaintenance existing = findOrThrow(dto.getId());
        requireStatus(existing, "equipmentMaintenance.validation.update.invalidStatus", STATUS_DRAFT);
        validate(dto, existing.getServiceType());

        String docNo = ValidationUtils.isNullOrEmpty(dto.getDocNo()) ? existing.getDocNo() : dto.getDocNo().trim();
        ensureDocNoUnique(docNo, existing.getEquipmentMaintenanceId());

        // Load-then-copy: giữ nguyên khóa chính, audit tạo, DIRECTION, SERVICE_TYPE và
        // trạng thái duyệt
        // (trạng thái chỉ đổi qua submit/approve/reject/cancel).
        existing.setDocNo(docNo);
        // Suy lại từ SERVICE_TYPE (không đổi được) — bù mã cho hồ sơ tạo trước khi có
        // cột DOC_TYPE_CODE.
        existing.setDocTypeCode(DOC_TYPE_CODE.get(existing.getServiceType()));
        existing.setDocDate(dto.getDocDate());
        existing.setPlanYear(dto.getPlanYear());
        existing.setOrgUnit(dto.getOrgUnit());
        existing.setPlanId(dto.getPlanId());
        existing.setDecisionId(dto.getDecisionId());
        existing.setOrderId(dto.getOrderId());
        existing.setDispatchNo(dto.getDispatchNo());
        existing.setContractNo(dto.getContractNo());
        existing.setContractSignDate(dto.getContractSignDate());
        existing.setGoodsCategoryId(dto.getGoodsCategoryId());
        existing.setGoodsId(dto.getGoodsId());
        existing.setEquipmentTypeId(dto.getEquipmentTypeId());
        existing.setEquipmentCode(dto.getEquipmentCode());
        existing.setSerialNo(trimToNull(dto.getSerialNo()));
        existing.setSerialType(trimToNull(dto.getSerialType()));
        existing.setLotQty(dto.getLotQty());
        existing.setWarehouseId(dto.getWarehouseId());
        existing.setImportDate(dto.getImportDate());
        existing.setWarrantyMonths(dto.getWarrantyMonths());
        existing.setWarrantyStartDate(dto.getWarrantyStartDate());
        existing.setWarrantyEndDate(dto.getWarrantyEndDate());
        existing.setWarrantyType(
                EquipmentServiceCodes.normalize(existing.getServiceType(), dto.getWarrantyType()));
        existing.setWarrantyForm(dto.getWarrantyForm());
        existing.setWarrantyCondition(dto.getWarrantyCondition());
        existing.setPartnerOrg(dto.getPartnerOrg());
        existing.setManagingOrg(dto.getManagingOrg());
        existing.setProviderOrg(dto.getProviderOrg());
        existing.setProviderAddress(dto.getProviderAddress());
        existing.setDefectDesc(dto.getDefectDesc());
        existing.setResultDesc(dto.getResultDesc());
        existing.setAcceptanceResult(dto.getAcceptanceResult());
        existing.setServiceFromDate(dto.getServiceFromDate());
        existing.setServiceToDate(dto.getServiceToDate());
        existing.setMaintenanceCycleMonths(dto.getMaintenanceCycleMonths());
        existing.setLastMaintenanceDate(dto.getLastMaintenanceDate());
        existing.setNextMaintenanceDate(dto.getNextMaintenanceDate());
        existing.setTotalQty(dto.getTotalQty());
        existing.setUnitPrice(dto.getUnitPrice());
        existing.setAbstractText(dto.getAbstractText());
        existing.setNote(dto.getNote());
        existing.setConclusion(dto.getConclusion());
        applyWarrantyDates(existing);
        applyStockWarranty(existing);
        normalizeSerial(existing);
        existing.setUpdatedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
        existing.setUpdatedBy(CoreUtils.getUsername());
        EquipmentMaintenance saved = repository.save(existing);
        replaceParts(saved, dto.getParts());

        log.info("Cập nhật hồ sơ bảo hành, bảo dưỡng thành công: id={}", saved.getEquipmentMaintenanceId());
        return toEnrichedDto(saved);
    }

    @Override
    public void delete(Long id) {
        log.info("Bắt đầu xóa hồ sơ bảo hành, bảo dưỡng: id={}", id);
        EquipmentMaintenance existing = findOrThrow(id);
        // Ẩn nút trên UI không chặn được request gọi thẳng — hồ sơ đã vào luồng duyệt
        // thì không xóa.
        requireStatus(existing, "equipmentMaintenance.validation.delete.invalidStatus", STATUS_DRAFT);
        // Dòng Bộ phận thiết bị chỉ thuộc hồ sơ này — xóa tường minh, không dựa vào ON DELETE CASCADE của DB.
        partRepository.deleteByMaintenanceId(id);
        repository.delete(existing);
        // Tài liệu đính kèm chỉ thuộc hồ sơ này — xóa theo để không để lại bản ghi/tệp mồ côi.
        for (DocumentRes document : documentService.getDocumentsByObject(DOCUMENT_OBJECT_TYPE, id, null)) {
            documentService.deleteDocument(document.getDocumentId());
        }
        log.info("Xóa hồ sơ bảo hành, bảo dưỡng thành công: id={}", id);
    }

    @Override
    public EquipmentMaintenanceDto submit(Long id, EquipmentMaintenanceDto dto) {
        log.info("Gửi duyệt hồ sơ bảo hành, bảo dưỡng: id={}", id);
        EquipmentMaintenance entity = findOrThrow(id);
        requireStatus(entity, "equipmentMaintenance.validation.submit.invalidStatus", STATUS_DRAFT);
        if (dto != null) {
            entity.setSignSubmitMode(dto.getSignSubmitMode());
            entity.setExtApprovalNo(dto.getExtApprovalNo());
            entity.setExtApprovalDate(dto.getExtApprovalDate());
        }
        // Hồ sơ bảo hành, gửi duyệt BÊN NGOÀI (bao-hanh-vt-tb.md 28/10): không ký số, không qua Chờ duyệt — sang thẳng
        // Đã duyệt. Bắt buộc Số văn bản + Ngày phê duyệt (file scan do FE đính kèm riêng).
        if (SERVICE_WARRANTY.equals(entity.getServiceType()) && dto != null
                && SIGN_MODE_EXTERNAL.equals(dto.getSignSubmitMode())) {
            requireExternalApproval(dto);
            entity.setApprovedDate(LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
            return changeStatus(entity, STATUS_APPROVED);
        }
        return changeStatus(entity, STATUS_PENDING);
    }

    @Override
    public EquipmentMaintenanceDto approve(Long id) {
        log.info("Phê duyệt hồ sơ bảo hành, bảo dưỡng: id={}", id);
        EquipmentMaintenance entity = findOrThrow(id);
        requireStatus(entity, "equipmentMaintenance.validation.approve.invalidStatus", STATUS_PENDING);
        entity.setApprovedDate(LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
        // Chưa đồng bộ WARRANTY_END_DATE / NEXT_MAINTENANCE_DATE xuống STOCK_INVENTORY khi Đã duyệt (database-design
        // B9a): md Bảo hành 01/10 không yêu cầu và khối tồn kho chưa có cột nhận — chờ BA chốt mới làm.
        return changeStatus(entity, STATUS_APPROVED);
    }

    @Override
    public EquipmentMaintenanceDto reject(Long id, String reason) {
        log.info("Từ chối hồ sơ bảo hành, bảo dưỡng: id={}", id);
        requireReason(reason);
        EquipmentMaintenance entity = findOrThrow(id);
        requireStatus(entity, "equipmentMaintenance.validation.reject.invalidStatus", STATUS_PENDING);
        // EQUIPMENT_MAINTENANCE chưa có cột REJECT_REASON (QUALITY_INSPECTION mới thêm
        // 2026-09-14) —
        // tạm ghi log để còn truy vết, chờ BA/DB bổ sung cột.
        log.info("Lý do từ chối hồ sơ id={}: {}", id, reason.trim());
        return changeStatus(entity, STATUS_REJECTED);
    }

    @Override
    public EquipmentMaintenanceDto cancel(Long id, String reason) {
        log.info("Hủy văn bản hồ sơ bảo hành, bảo dưỡng: id={}", id);
        requireReason(reason);
        EquipmentMaintenance entity = findOrThrow(id);
        requireStatus(entity, "equipmentMaintenance.validation.cancel.invalidStatus", STATUS_PENDING);
        log.info("Lý do hủy hồ sơ id={}: {}", id, reason.trim());
        return changeStatus(entity, STATUS_CANCELLED);
    }

    @Override
    @Transactional(readOnly = true)
    public List<EquipmentMaintenanceDto> getServiceLogs(Long id) {
        EquipmentMaintenance current = findOrThrow(id);
        if (ValidationUtils.isNullOrEmpty(current.getSerialNo())) {
            // Thiết bị chưa khai serial thì không nối được lịch sử — trả rỗng thay vì gom
            // nhầm.
            log.info("Hồ sơ id={} chưa có số serial, bỏ qua lịch sử bảo hành", id);
            return List.of();
        }
        List<EquipmentMaintenance> logs = repository
                .findBySerialNoOrderByServiceFromDateDescEquipmentMaintenanceIdDesc(current.getSerialNo());
        log.info("Lấy lịch sử bảo hành theo serial={}: {} bản ghi", current.getSerialNo(), logs.size());
        return toEnrichedDtos(logs);
    }

    @Override
    @Transactional(readOnly = true)
    public List<EquipmentMaintenanceDto> getWarrantyLogs(Long goodsCategoryId, Long excludeId) {
        if (goodsCategoryId == null) {
            return List.of();
        }
        List<EquipmentMaintenance> logs = repository
                .findByDirectionAndServiceTypeAndGoodsCategoryIdOrderByServiceFromDateDescEquipmentMaintenanceIdDesc(
                        DIRECTION_NONE, SERVICE_WARRANTY, goodsCategoryId)
                .stream()
                .filter(log -> !Objects.equals(log.getEquipmentMaintenanceId(), excludeId))
                .toList();
        log.info("Lấy nhật ký bảo hành theo loại hàng id={}: {} bản ghi", goodsCategoryId, logs.size());
        return toEnrichedDtos(logs);
    }

    // ===================== helpers =====================

    private EquipmentMaintenance findOrThrow(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage("equipmentMaintenance.notFound")));
    }

    private EquipmentMaintenanceDto changeStatus(EquipmentMaintenance entity, String status) {
        entity.setApprovalStatus(status);
        entity.setUpdatedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
        entity.setUpdatedBy(CoreUtils.getUsername());
        EquipmentMaintenance saved = repository.save(entity);
        log.info("Đổi trạng thái hồ sơ bảo hành, bảo dưỡng id={} -> {}", saved.getEquipmentMaintenanceId(), status);
        return toEnrichedDto(saved);
    }

    /** Hồ sơ cũ chưa có trạng thái coi như Dự thảo. */
    private void requireStatus(EquipmentMaintenance entity, String messageKey, String... allowed) {
        String current = ValidationUtils.isNullOrEmpty(entity.getApprovalStatus())
                ? STATUS_DRAFT
                : entity.getApprovalStatus();
        if (!Set.of(allowed).contains(current)) {
            throw new ValidationException(messageHelper.getMessage(messageKey));
        }
    }

    private void requireReason(String reason) {
        if (ValidationUtils.isNullOrEmpty(reason) || reason.isBlank()) {
            throw new ValidationException(messageHelper.getMessage("equipmentMaintenance.validation.reason.required"));
        }
    }

    /**
     * Ngày hết hạn BH = ngày bắt đầu + số tháng (đặc tả: trường tự tính, chỉ đọc).
     * Chỉ tính khi có đủ
     * 2 giá trị; thiếu thì giữ ngày hết hạn người dùng nhập. Trạng thái bảo hành
     * lưu kèm để index/báo cáo.
     */
    private void applyWarrantyDates(EquipmentMaintenance entity) {
        if (entity.getWarrantyStartDate() != null && entity.getWarrantyMonths() != null) {
            entity.setWarrantyEndDate(entity.getWarrantyStartDate().plusMonths(entity.getWarrantyMonths()));
        }
        entity.setWarrantyState(WarrantyState.derive(
                entity.getWarrantyStartDate(), entity.getWarrantyEndDate(),
                LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH)));
    }

    /**
     * Số hồ sơ kế tiếp dạng {@code BH-2026-0001}. Hai người lưu cùng lúc có thể ra
     * trùng số — UNIQUE
     * (DIRECTION, DOC_NO) sẽ chặn lại, người sau lưu lại là được số mới.
     */
    private String nextDocNo(String serviceType) {
        String prefix = DOC_NO_PREFIX.get(serviceType) + "-"
                + LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH).getYear() + "-";
        int next = DataScopeContext
                .runUnscoped(
                        () -> repository.findTopByDirectionAndDocNoStartingWithOrderByDocNoDesc(DIRECTION_NONE, prefix))
                .map(latest -> parseSequence(latest.getDocNo(), prefix) + 1)
                .orElse(1);
        return prefix + String.format("%04d", next);
    }

    private int parseSequence(String docNo, String prefix) {
        try {
            return Integer.parseInt(docNo.substring(prefix.length()));
        } catch (NumberFormatException | IndexOutOfBoundsException e) {
            return 0;
        }
    }

    private void ensureDocNoUnique(String docNo, Long currentId) {
        // Check trùng: BỎ enforce phân quyền dữ liệu — bị lọc thì bản ghi trùng của
        // người khác
        // không thấy được -> INSERT -> vỡ UNIQUE (500) thay vì báo lỗi nghiệp vụ.
        boolean duplicated = DataScopeContext.runUnscoped(() -> currentId == null
                ? repository.existsByDirectionAndDocNo(DIRECTION_NONE, docNo)
                : repository.existsByDirectionAndDocNoAndEquipmentMaintenanceIdNot(DIRECTION_NONE, docNo, currentId));
        if (duplicated) {
            throw new ValidationException(messageHelper.getMessage("equipmentMaintenance.validation.duplicate", docNo));
        }
    }

    /** Check tay + message key theo phong cách chủ đạo của dự án (§12). */
    private void validate(EquipmentMaintenanceDto dto, String serviceType) {
        if (SERVICE_WARRANTY.equals(serviceType)) {
            validateWarrantyRequired(dto);
            validateSerial(dto);
        }
        if (dto.getWarrantyMonths() != null && dto.getWarrantyMonths() < 0) {
            throw new ValidationException(
                    messageHelper.getMessage("equipmentMaintenance.validation.warrantyMonths.invalid"));
        }
        if (dto.getWarrantyStartDate() != null && dto.getWarrantyEndDate() != null
                && dto.getWarrantyEndDate().isBefore(dto.getWarrantyStartDate())) {
            throw new ValidationException(
                    messageHelper.getMessage("equipmentMaintenance.validation.warrantyDate.invalid"));
        }
        // KHÔNG ràng buộc "BH từ ngày" – "BH đến ngày": đặc tả 2-Chi-tiet.md không yêu
        // cầu (chốt 2026-09-14).
    }

    /**
     * Trường bắt buộc tab Bảo hành — đặc tả {@code bao-hanh-vt-tb.md} "Validate khi Lưu": Số hợp
     * đồng, Điểm kho, Kho, Ngăn, Lô, Loại bảo hành, Đơn vị bảo hành, Địa chỉ, Mô tả lỗi, Kết quả xử lý
     * (+ Tên hàng — khóa chính của thiết bị). Thiếu thì báo MỘT lần, liệt kê đủ tên trường.
     *
     * <p>Điểm kho/Kho/Ngăn/Lô gộp thành một kiểm tra: chỉ lưu {@code WAREHOUSE_ID} là nút sâu nhất,
     * nên đòi nút đó ở cấp Ngăn hoặc Lô (kho chưa chia lô thì Ngăn là cấp cuối).</p>
     */
    private void validateWarrantyRequired(EquipmentMaintenanceDto dto) {
        List<String> missing = new ArrayList<>();
        if (ValidationUtils.isNullOrBlank(dto.getContractNo())) {
            missing.add("equipmentMaintenance.field.contractNo");
        }
        if (ValidationUtils.isNullOrBlank(dto.getSerialType())) {
            missing.add("equipmentMaintenance.field.serialType");
        }
        if (ValidationUtils.isNullOrBlank(dto.getSerialNo())) {
            missing.add(serialNoFieldKey(dto.getSerialType()));
        }
        if (dto.getGoodsId() == null) {
            missing.add("equipmentMaintenance.field.goods");
        }
        if (!isBinLevel(dto.getWarehouseId())) {
            missing.add("equipmentMaintenance.field.warehouseBin");
        }
        if (ValidationUtils.isNullOrBlank(dto.getWarrantyType())) {
            missing.add("equipmentMaintenance.field.warrantyType");
        }
        if (ValidationUtils.isNullOrBlank(dto.getProviderOrg())) {
            missing.add("equipmentMaintenance.field.providerOrg");
        }
        if (ValidationUtils.isNullOrBlank(dto.getProviderAddress())) {
            missing.add("equipmentMaintenance.field.providerAddress");
        }
        if (ValidationUtils.isNullOrBlank(dto.getDefectDesc())) {
            missing.add("equipmentMaintenance.field.defectDesc");
        }
        if (ValidationUtils.isNullOrBlank(dto.getResultDesc())) {
            missing.add("equipmentMaintenance.field.resultDesc");
        }
        if (!missing.isEmpty()) {
            String fields = String.join(", ", missing.stream().map(messageHelper::getMessage).toList());
            throw new ValidationException(messageHelper.getMessage("equipmentMaintenance.validation.required", fields));
        }
    }

    /** Nhãn ô serial theo kiểu: 1 → "Số serial lô"; 2, 3 → "Số serial tổng"; chưa chọn → "Số serial". */
    private static String serialNoFieldKey(String serialType) {
        if (SERIAL_BY_LOT.equals(serialType)) {
            return "equipmentMaintenance.field.serialNoLot";
        }
        if (SERIAL_BY_DEVICE.equals(serialType) || SERIAL_BY_DEVICE_AND_PARTS.equals(serialType)) {
            return "equipmentMaintenance.field.serialNoTotal";
        }
        return "equipmentMaintenance.field.serialNo";
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /**
     * Kiểm Kiểu quản lý serial + Số lượng theo lô + Bộ phận thiết bị (bao-hanh-vt-tb.md dòng 82-84, 93-95, 116-120). Thiếu
     * Kiểu / Số serial đã báo ở {@link #validateWarrantyRequired}; ở đây là các luật còn lại theo thứ tự md:
     * kiểu hợp lệ → độ dài serial → Số lượng theo lô (kiểu 1) → serial bộ phận (kiểu 3: thiếu, rồi trùng).
     */
    private void validateSerial(EquipmentMaintenanceDto dto) {
        String serialType = trimToNull(dto.getSerialType());
        if (!SERIAL_TYPES.contains(serialType)) {
            throw new ValidationException(
                    messageHelper.getMessage("equipmentMaintenance.validation.serialType.invalid", serialType));
        }
        requireMaxLength(trimToNull(dto.getSerialNo()), MAX_SERIAL_LENGTH, serialNoFieldKey(serialType));
        if (SERIAL_BY_LOT.equals(serialType) && dto.getLotQty() != null && dto.getLotQty() <= 0) {
            throw new ValidationException(messageHelper.getMessage("equipmentMaintenance.validation.lotQty.invalid"));
        }
        if (SERIAL_BY_DEVICE_AND_PARTS.equals(serialType)) {
            validateParts(dto.getParts());
        }
    }

    /** Dòng bỏ trống cả 2 ô được bỏ qua; dòng có nhập mà thiếu serial → lỗi (STT = vị trí dòng người dùng đang thấy). */
    private void validateParts(List<EquipmentMaintenancePartDto> parts) {
        if (CollectionUtils.isEmpty(parts)) {
            return;
        }
        Map<String, String> seen = new LinkedHashMap<>();
        Set<String> duplicated = new LinkedHashSet<>();
        for (int i = 0; i < parts.size(); i++) {
            String name = trimToNull(parts.get(i).getPartName());
            String serial = trimToNull(parts.get(i).getPartSerialNo());
            if (name == null && serial == null) {
                continue;
            }
            if (serial == null) {
                throw new ValidationException(
                        messageHelper.getMessage("equipmentMaintenance.validation.partSerial.required", i + 1));
            }
            requireMaxLength(name, MAX_PART_NAME_LENGTH, "equipmentMaintenance.field.partName");
            requireMaxLength(serial, MAX_SERIAL_LENGTH, "equipmentMaintenance.field.partSerialNo");
            String previous = seen.putIfAbsent(serial.toUpperCase(Locale.ROOT), serial);
            if (previous != null) {
                duplicated.add(previous);
            }
        }
        if (!duplicated.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage(
                    "equipmentMaintenance.validation.partSerial.duplicate", String.join(", ", duplicated)));
        }
    }

    private void requireMaxLength(String value, int max, String fieldKey) {
        if (value != null && value.length() > max) {
            throw new ValidationException(messageHelper.getMessage(
                    "equipmentMaintenance.validation.maxLength", messageHelper.getMessage(fieldKey), max));
        }
    }

    /**
     * Chốt các cột phụ thuộc Kiểu quản lý serial: Số lượng theo lô chỉ giữ khi kiểu 1; phiếu bảo dưỡng không có serial
     * theo kiểu nên về null hết. Bộ phận (kiểu 3) xử lý ở {@link #replaceParts}.
     */
    private void normalizeSerial(EquipmentMaintenance entity) {
        if (!SERVICE_WARRANTY.equals(entity.getServiceType())) {
            entity.setSerialType(null);
            entity.setLotQty(null);
            return;
        }
        entity.setSerialType(trimToNull(entity.getSerialType()));
        if (!SERIAL_BY_LOT.equals(entity.getSerialType())) {
            entity.setLotQty(null);
        }
    }

    /**
     * Thay TOÀN BỘ dòng Bộ phận của hồ sơ: xóa hết rồi ghi lại theo danh sách gửi lên. Chỉ kiểu 3 mới có dòng — kiểu khác
     * (hoặc phiếu bảo dưỡng) thì sau lệnh này không còn dòng nào. Dòng bỏ trống cả 2 ô bị bỏ qua, STT đánh lại 1..n.
     */
    private void replaceParts(EquipmentMaintenance saved, List<EquipmentMaintenancePartDto> parts) {
        Long maintenanceId = saved.getEquipmentMaintenanceId();
        partRepository.deleteByMaintenanceId(maintenanceId);
        if (!SERVICE_WARRANTY.equals(saved.getServiceType()) || !SERIAL_BY_DEVICE_AND_PARTS.equals(saved.getSerialType())
                || CollectionUtils.isEmpty(parts)) {
            return;
        }
        LocalDateTime now = LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
        String user = CoreUtils.getUsername();
        List<EquipmentMaintenancePart> rows = new ArrayList<>();
        for (EquipmentMaintenancePartDto part : parts) {
            String name = trimToNull(part.getPartName());
            String serial = trimToNull(part.getPartSerialNo());
            if (name == null && serial == null) {
                continue;
            }
            rows.add(EquipmentMaintenancePart.builder()
                    .equipmentMaintenanceId(maintenanceId)
                    .rowNo(rows.size() + 1)
                    .partName(name)
                    .partSerialNo(serial)
                    .createdBy(user)
                    .createdAt(now)
                    .build());
        }
        if (!rows.isEmpty()) {
            partRepository.saveAll(rows);
        }
    }

    /** Gửi duyệt bên ngoài: Số văn bản + Ngày phê duyệt bắt buộc (bao-hanh-vt-tb.md dòng 135-136). */
    private void requireExternalApproval(EquipmentMaintenanceDto dto) {
        if (ValidationUtils.isNullOrBlank(dto.getExtApprovalNo())) {
            throw new ValidationException(messageHelper.getMessage("equipmentMaintenance.validation.extApprovalNo.required"));
        }
        if (dto.getExtApprovalDate() == null) {
            throw new ValidationException(messageHelper.getMessage("equipmentMaintenance.validation.extApprovalDate.required"));
        }
    }

    private boolean isBinLevel(Long warehouseId) {
        if (warehouseId == null) {
            return false;
        }
        return DataScopeContext.runUnscoped(() -> warehouseRepository.findById(warehouseId))
                .map(node -> BIN_LEVELS.contains(node.getWhLevel()))
                .orElse(false);
    }

    /** Điểm kho + mọi nút con của nó, duyệt theo từng tầng (1 query/tầng). */
    private List<Long> selfAndDescendantIds(Long rootId) {
        List<Long> result = new ArrayList<>();
        List<Long> level = List.of(rootId);
        for (int depth = 0; depth < MAX_WAREHOUSE_DEPTH && !level.isEmpty(); depth++) {
            result.addAll(level);
            List<Long> parents = level;
            // Danh mục kho dùng chung, không thuộc phạm vi dữ liệu của người dùng -> bỏ
            // enforce.
            level = DataScopeContext.runUnscoped(() -> warehouseRepository.findByParentIdIn(parents)).stream()
                    .map(Warehouse::getId)
                    .filter(id -> !result.contains(id))
                    .toList();
        }
        return result;
    }

    private EquipmentMaintenanceDto toEnrichedDto(EquipmentMaintenance entity) {
        return toEnrichedDtos(List.of(entity)).get(0);
    }

    /**
     * Bơm các trường chỉ đọc: tên hàng, tên loại hàng, tên các cấp kho + thủ kho,
     * trạng thái bảo hành
     * theo ngày xem, số lần bảo hành. Tra theo LÔ để trang 100 dòng không thành vài
     * trăm query.
     */
    private List<EquipmentMaintenanceDto> toEnrichedDtos(List<EquipmentMaintenance> entities) {
        if (CollectionUtils.isEmpty(entities)) {
            return new ArrayList<>();
        }
        List<EquipmentMaintenanceDto> rows = mapper.toDtos(entities);
        Map<Long, Goods> goodsById = loadGoods(rows);
        Map<Long, String> categoryNames = loadCategoryNames(rows);
        Map<Long, Warehouse> warehouses = loadWarehouseChains(rows);
        Map<Long, List<EquipmentMaintenancePartDto>> parts = loadParts(rows);
        LocalDate today = LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
        for (EquipmentMaintenanceDto row : rows) {
            // Luôn là danh sách (rỗng nếu kiểu khác 3) để FE không phải phân biệt null / rỗng.
            row.setParts(parts.getOrDefault(row.getId(), new ArrayList<>()));
            Goods goods = goodsById.get(row.getGoodsId());
            row.setGoodsName(goods == null ? null : goods.getGoodsName());
            row.setGoodsCode(goods == null ? null : goods.getGoodsCode());
            row.setGoodsCategoryName(categoryNames.get(row.getGoodsCategoryId()));
            applyWarehouseNames(row, warehouses);
            // Giá trị lưu trong DB là ảnh chụp lúc ghi — hiển thị phải theo ngày hôm nay.
            row.setWarrantyState(WarrantyState.derive(row.getWarrantyStartDate(), row.getWarrantyEndDate(), today));
            row.setServiceCount(ValidationUtils.isNullOrEmpty(row.getSerialNo())
                    ? 0L
                    : repository.countBySerialNo(row.getSerialNo()));
        }
        return rows;
    }

    /** Dòng Bộ phận của các hồ sơ kiểu 3 — tra theo LÔ (Oracle giới hạn 1000 phần tử IN), nhóm theo hồ sơ, đúng STT. */
    private Map<Long, List<EquipmentMaintenancePartDto>> loadParts(List<EquipmentMaintenanceDto> rows) {
        Map<Long, List<EquipmentMaintenancePartDto>> byMaintenance = new HashMap<>();
        List<Long> ids = rows.stream()
                .filter(row -> SERIAL_BY_DEVICE_AND_PARTS.equals(row.getSerialType()))
                .map(EquipmentMaintenanceDto::getId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        for (int from = 0; from < ids.size(); from += ORACLE_IN_LIMIT) {
            List<Long> chunk = ids.subList(from, Math.min(from + ORACLE_IN_LIMIT, ids.size()));
            // Bộ phận là dữ liệu con của hồ sơ người dùng đã xem được — không lọc lại theo phân quyền dữ liệu.
            List<EquipmentMaintenancePart> loaded = DataScopeContext.runUnscoped(() -> partRepository
                    .findByEquipmentMaintenanceIdInOrderByEquipmentMaintenanceIdAscRowNoAscEquipmentMaintenancePartIdAsc(chunk));
            for (EquipmentMaintenancePart part : loaded) {
                byMaintenance.computeIfAbsent(part.getEquipmentMaintenanceId(), key -> new ArrayList<>())
                        .add(mapper.toPartDto(part));
            }
        }
        return byMaintenance;
    }

    /** Hàng hóa của các hồ sơ (tên + mã) — tra theo lô, không lọc theo phân quyền dữ liệu (danh mục dùng chung). */
    private Map<Long, Goods> loadGoods(List<EquipmentMaintenanceDto> rows) {
        Map<Long, Goods> byId = new HashMap<>();
        List<Long> ids = rows.stream().map(EquipmentMaintenanceDto::getGoodsId)
                .filter(Objects::nonNull).distinct().toList();
        if (!ids.isEmpty()) {
            DataScopeContext.runUnscoped(() -> goodsRepository.findByGoodsIdIn(ids))
                    .forEach(goods -> byId.put(goods.getGoodsId(), goods));
        }
        return byId;
    }

    private Map<Long, String> loadCategoryNames(List<EquipmentMaintenanceDto> rows) {
        Map<Long, String> names = new HashMap<>();
        List<Long> ids = rows.stream().map(EquipmentMaintenanceDto::getGoodsCategoryId)
                .filter(Objects::nonNull).distinct().toList();
        if (!ids.isEmpty()) {
            DataScopeContext.runUnscoped(() -> goodsCategoryRepository.findByIdIn(ids))
                    .forEach(category -> names.put(category.getId(), category.getCategoryName()));
        }
        return names;
    }

    /** Nạp nút kho của các hồ sơ cùng toàn bộ tổ tiên — mỗi tầng 1 query. */
    private Map<Long, Warehouse> loadWarehouseChains(List<EquipmentMaintenanceDto> rows) {
        Map<Long, Warehouse> nodes = new HashMap<>();
        List<Long> pending = rows.stream().map(EquipmentMaintenanceDto::getWarehouseId)
                .filter(Objects::nonNull).distinct().toList();
        for (int depth = 0; depth < MAX_WAREHOUSE_DEPTH && !pending.isEmpty(); depth++) {
            List<Long> batch = pending;
            List<Warehouse> loaded = DataScopeContext.runUnscoped(() -> warehouseRepository.findByIdIn(batch));
            loaded.forEach(node -> nodes.put(node.getId(), node));
            pending = loaded.stream().map(Warehouse::getParentId)
                    .filter(Objects::nonNull)
                    .filter(parentId -> !nodes.containsKey(parentId))
                    .distinct()
                    .toList();
        }
        return nodes;
    }

    /**
     * Leo từ nút đã ghi lên gốc, gán tên theo cấp: Ngăn/Lô · Kho (+ thủ kho) · Điểm
     * kho · Chi cục.
     */
    private void applyWarehouseNames(EquipmentMaintenanceDto row, Map<Long, Warehouse> nodes) {
        Warehouse node = row.getWarehouseId() == null ? null : nodes.get(row.getWarehouseId());
        List<String> binParts = new ArrayList<>();
        for (int depth = 0; node != null && depth < MAX_WAREHOUSE_DEPTH; depth++) {
            switch (Objects.toString(node.getWhLevel(), "")) {
                case "LOT", "COMPARTMENT" -> binParts.add(0, node.getName());
                case "BUILDING" -> {
                    row.setBuildingId(node.getId());
                    row.setWarehouseName(node.getName());
                    row.setKeeper(node.getKeeper());
                }
                case "SITE" -> {
                    row.setSiteId(node.getId());
                    row.setSiteName(node.getName());
                }
                case "BRANCH" -> row.setBranchName(node.getName());
                default -> {
                    // DEPT: không hiển thị trên màn này.
                }
            }
            node = node.getParentId() == null ? null : nodes.get(node.getParentId());
        }
        row.setBinName(binParts.isEmpty() ? null : String.join(" / ", binParts));
    }
}
