package com.business.common.service.impl;

import com.business.common.entity.SyncArea;
import com.business.common.entity.SyncContract;
import com.business.common.entity.SyncContractCriteria;
import com.business.common.entity.SyncContractGoods;
import com.business.common.entity.SyncDecision;
import com.business.common.entity.SyncDecisionDetail;
import com.business.common.entity.SyncOrgUnit;
import com.business.common.entity.SyncPosition;
import com.business.common.entity.SyncSupplier;
import com.business.common.entity.SyncUser;
import com.business.common.enums.DecisionType;
import com.business.common.enums.SyncType;
import com.business.common.model.response.*;
import com.business.common.repository.SyncAreaRepository;
import com.business.common.repository.SyncContractCriteriaRepository;
import com.business.common.repository.SyncContractGoodsRepository;
import com.business.common.repository.SyncContractRepository;
import com.business.common.repository.SyncDecisionDetailRepository;
import com.business.common.repository.SyncDecisionRepository;
import com.business.common.repository.SyncOrgUnitRepository;
import com.business.common.repository.SyncPositionRepository;
import com.business.common.repository.SyncSupplierRepository;
import com.business.common.repository.SyncUserRepository;
import com.business.common.service.SyncService;
import com.fis.core.exception.NotFoundException;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * @author system
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SyncServiceImpl implements SyncService {

    private final SyncUserRepository syncUserRepository;
    private final SyncOrgUnitRepository syncOrgUnitRepository;
    private final SyncPositionRepository syncPositionRepository;
    private final SyncAreaRepository syncAreaRepository;
    private final SyncSupplierRepository syncSupplierRepository;
    private final SyncContractRepository syncContractRepository;
    private final SyncContractGoodsRepository syncContractGoodsRepository;
    private final SyncContractCriteriaRepository syncContractCriteriaRepository;
    private final com.business.common.repository.SyncContractSiteRepository syncContractSiteRepository;
    private final SyncDecisionRepository syncDecisionRepository;
    private final SyncDecisionDetailRepository syncDecisionDetailRepository;
    private final com.business.common.service.support.WarehouseRefReader warehouseRefReader;
    private final MessageHelper messageHelper;

    @Override
    public List<Object> getAll(SyncType type) {
        log.info("Lấy tất cả dữ liệu đồng bộ type={}", type);
        return switch (type) {
            case USER -> List.copyOf(findAllUsersEnriched());
            case ORG_UNIT -> List.copyOf(syncOrgUnitRepository.findAll());
            case POSITION -> List.copyOf(syncPositionRepository.findAll());
            case AREA -> List.copyOf(findAllAreasWithParent());
            case SUPPLIER -> List.copyOf(findAllSuppliers());
            case CONTRACT -> List.copyOf(findAllContracts());
            case DECISION, DECISION_DETAIL -> List.copyOf(findAllDecisionsWithDetails());
            default -> throw new ValidationException(
                    messageHelper.getMessage("sync.unsupportedType", type.name(), type.getTableName()));
        };
    }

    @Override
    public Object getById(SyncType type, Long id) {
        log.info("Lấy dữ liệu đồng bộ type={} id={}", type, id);
        return switch (type) {
            case USER -> {
                SyncUser user = syncUserRepository.findById(id)
                        .orElseThrow(() -> notFound(type, id));
                yield toUserResponse(user,
                        lookupPosition(user.getPositionId()),
                        lookupOrgUnit(user.getOrgUnitId()),
                        lookupWarehouse(user.getWarehouseId()));
            }
            case ORG_UNIT -> syncOrgUnitRepository.findById(id)
                    .orElseThrow(() -> notFound(type, id));
            case POSITION -> syncPositionRepository.findById(id)
                    .orElseThrow(() -> notFound(type, id));
            case AREA -> syncAreaRepository.findById(id)
                    .map(this::toAreaResponse)
                    .orElseThrow(() -> notFound(type, id));
            case SUPPLIER -> syncSupplierRepository.findById(id)
                    .map(this::toSupplierResponse)
                    .orElseThrow(() -> notFound(type, id));
            case CONTRACT -> {
                SyncContract contract = syncContractRepository.findById(id)
                        .orElseThrow(() -> notFound(type, id));
                SyncContractResponse response = toContractResponse(contract,
                        syncContractGoodsRepository.findByContractId(id),
                        syncContractCriteriaRepository.findByContractId(id));
                response.setSites(syncContractSiteRepository.findByContractIdOrderBySeqNoAscContractSiteIdAsc(id)
                        .stream().map(this::toContractSiteDto).toList());
                yield response;
            }
            case DECISION -> {
                SyncDecision decision = syncDecisionRepository.findById(id)
                        .orElseThrow(() -> notFound(type, id));
                List<SyncDecisionDetail> details = syncDecisionDetailRepository.findByDecisionId(id);
                yield toDecisionResponse(decision, details);
            }
            case DECISION_DETAIL -> {
                SyncDecisionDetail detail = syncDecisionDetailRepository.findById(id)
                        .orElseThrow(() -> notFound(SyncType.DECISION_DETAIL, id));
                SyncDecision decision = syncDecisionRepository.findById(detail.getDecisionId())
                        .orElseThrow(() -> notFound(SyncType.DECISION, detail.getDecisionId()));
                List<SyncDecisionDetail> details = syncDecisionDetailRepository.findByDecisionId(decision.getDecisionId());
                yield toDecisionResponse(decision, details);
            }
            default -> throw new ValidationException(
                    messageHelper.getMessage("sync.unsupportedType", type.name(), type.getTableName()));
        };
    }

    @Override
    public Map<String, com.business.common.dto.SyncContractDto> findContractsByNo(
            java.util.Collection<String> contractNos) {
        Set<String> nos = contractNos == null ? Set.of() : contractNos.stream()
                .filter(no -> no != null && !no.isBlank())
                .collect(Collectors.toSet());
        if (nos.isEmpty()) {
            return Map.of();
        }
        return syncContractRepository.findAll((root, query, cb) -> root.get("contractNo").in(nos)).stream()
                .map(this::toContractResponse)
                .map(SyncContractResponse::getContract)
                .collect(Collectors.toMap(com.business.common.dto.SyncContractDto::getContractNo,
                        Function.identity(), (a, b) -> a));
    }

    /**
     * Lấy toàn bộ {@code SYNC_USER} kèm thông tin liên quan (chức vụ, đơn vị, kho) — chống N+1
     * bằng 3 truy vấn batch cho {@code SYNC_POSITION} + {@code SYNC_ORG_UNIT} + {@code WAREHOUSE}
     * sau khi đã gom {@code positionIds}/{@code orgUnitIds}/{@code warehouseIds} distinct từ
     * danh sách user.
     */
    private List<SyncUserResponse> findAllUsersEnriched() {
        List<SyncUser> users = syncUserRepository.findAll();
        if (users.isEmpty()) {
            return Collections.emptyList();
        }

        Set<Long> positionIds = users.stream()
                .map(SyncUser::getPositionId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Set<Long> orgUnitIds = users.stream()
                .map(SyncUser::getOrgUnitId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Set<Long> warehouseIds = users.stream()
                .map(SyncUser::getWarehouseId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        Map<Long, SyncPosition> positionsById = positionIds.isEmpty()
                ? Map.of()
                : syncPositionRepository.findByPositionIdIn(positionIds).stream()
                        .filter(p -> p.getPositionId() != null)
                        .collect(Collectors.toMap(SyncPosition::getPositionId, Function.identity()));
        Map<Long, SyncOrgUnit> orgUnitsById = orgUnitIds.isEmpty()
                ? Map.of()
                : syncOrgUnitRepository.findByOrgUnitIdIn(orgUnitIds).stream()
                        .filter(o -> o.getOrgUnitId() != null)
                        .collect(Collectors.toMap(SyncOrgUnit::getOrgUnitId, Function.identity()));
        Map<Long, SyncUserResponse.RelatedRef> warehousesById = warehouseRefReader.findByIds(warehouseIds);

        return users.stream()
                .map(u -> toUserResponse(u,
                        positionsById.get(u.getPositionId()),
                        orgUnitsById.get(u.getOrgUnitId()),
                        warehousesById.get(u.getWarehouseId())))
                .collect(Collectors.toList());
    }

    /** Lookup 1 chức vụ theo id — dùng cho endpoint đơn lẻ. */
    private SyncPosition lookupPosition(Long positionId) {
        return positionId == null ? null : syncPositionRepository.findById(positionId).orElse(null);
    }

    /** Lookup 1 đơn vị theo id — dùng cho endpoint đơn lẻ. */
    private SyncOrgUnit lookupOrgUnit(Long orgUnitId) {
        return orgUnitId == null ? null : syncOrgUnitRepository.findById(orgUnitId).orElse(null);
    }

    /** Lookup 1 kho theo id — dùng cho endpoint đơn lẻ. */
    private SyncUserResponse.RelatedRef lookupWarehouse(Long warehouseId) {
        return warehouseRefReader.findById(warehouseId);
    }

    private SyncUserResponse toUserResponse(SyncUser user,
                                            SyncPosition position,
                                            SyncOrgUnit orgUnit,
                                            SyncUserResponse.RelatedRef warehouse) {
        return SyncUserResponse.builder()
                .user(com.business.common.dto.SyncUserDto.builder()
                        .userId(user.getUserId())
                        .username(user.getUsername())
                        .keycloakId(user.getKeycloakId())
                        .fullName(user.getFullName())
                        .employeeCode(user.getEmployeeCode())
                        .warehouseId(user.getWarehouseId())
                        .email(user.getEmail())
                        .phone(user.getPhone())
                        .status(user.getStatus())
                        .createdBy(user.getCreatedBy())
                        .createdAt(user.getCreatedAt())
                        .updatedBy(user.getUpdatedBy())
                        .updatedAt(user.getUpdatedAt())
                        .build())
                .position(toRef(user.getPositionId(), position == null ? null : position.getCode(), position == null ? null : position.getName()))
                .orgUnit(toRef(user.getOrgUnitId(), orgUnit == null ? null : orgUnit.getCode(), orgUnit == null ? null : orgUnit.getName()))
                .warehouse(toWarehouseRef(user.getWarehouseId(), warehouse))
                .build();
    }

    /**
     * Build {@link SyncUserResponse.RelatedRef} cho {@code position}/{@code orgUnit} — quyết định có
     * trả object hay null dựa trên FK raw:
     */
    private static SyncUserResponse.RelatedRef toRef(Long fkId, String code, String name) {
        if (fkId == null) {
            return null;
        }
        return SyncUserResponse.RelatedRef.builder()
                .id(fkId)
                .code(code)
                .name(name)
                .build();
    }

    /**
     * Build {@link SyncUserResponse.RelatedRef} cho {@code warehouse} — dùng ref đã lookup qua
     * {@link com.business.common.service.support.WarehouseRefReader} (cùng schema, qua JDBC).
     *
     * <p>Quy tắc giống {@link #toRef}: FK null → null; FK có mà lookup không thấy → trả object
     * rỗng (id có, code/name null) để FE nhận biết bản ghi đã mất.</p>
     */
    private static SyncUserResponse.RelatedRef toWarehouseRef(Long fkId, SyncUserResponse.RelatedRef looked) {
        if (fkId == null) {
            return null;
        }
        if (looked != null) {
            return looked;
        }
        return SyncUserResponse.RelatedRef.builder().id(fkId).build();
    }

    /**
     * Lấy toàn bộ {@code SYNC_AREA} kèm tên/mã cha — tránh N+1 bằng cách batch lookup cha 1 lần.
     */
    private List<SyncAreaResponse> findAllAreasWithParent() {
        List<SyncArea> areas = syncAreaRepository.findAll();
        if (areas.isEmpty()) {
            return Collections.emptyList();
        }
        Map<Long, SyncArea> byId = areas.stream()
                .filter(a -> a.getAreaId() != null)
                .collect(Collectors.toMap(SyncArea::getAreaId, Function.identity()));
        return areas.stream().map(a -> toAreaResponse(a, byId)).toList();
    }

    /**
     * Lấy toàn bộ {@code SYNC_SUPPLIER} bọc trong response — bảng phẳng, không cần lookup cha.
     */
    private List<SyncSupplierResponse> findAllSuppliers() {
        return syncSupplierRepository.findAll().stream()
                .map(this::toSupplierResponse)
                .toList();
    }

    /**
     * Lấy toàn bộ {@code SYNC_CONTRACT} — bảng phẳng, không cần lookup cha.
     * CCCD người đại diện được mask ở {@link #toContractResponse}.
     */
    private List<SyncContractResponse> findAllContracts() {
        List<SyncContract> contracts = syncContractRepository.findAll();
        if (contracts.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> contractIds = contracts.stream()
                .map(SyncContract::getContractId)
                .collect(Collectors.toList());
        List<SyncContractGoods> goods = syncContractGoodsRepository
                .findByContractIdInOrderByContractIdAscSeqNoAscContractGoodsIdAsc(contractIds);
        List<SyncContractCriteria> criteria = syncContractCriteriaRepository
                .findByContractIdInOrderByContractIdAscSeqNoAscContractCriteriaIdAsc(contractIds);

        Map<Long, List<SyncContractGoods>> goodsByContract = goods.stream()
                .collect(Collectors.groupingBy(SyncContractGoods::getContractId));
        Map<Long, List<SyncContractCriteria>> criteriaByContract = criteria.stream()
                .collect(Collectors.groupingBy(SyncContractCriteria::getContractId));
        Map<Long, List<com.business.common.dto.SyncContractSiteDto>> sitesByContract = syncContractSiteRepository
                .findByContractIdInOrderByContractIdAscSeqNoAscContractSiteIdAsc(contractIds).stream()
                .map(this::toContractSiteDto)
                .collect(Collectors.groupingBy(com.business.common.dto.SyncContractSiteDto::getContractId));

        return contracts.stream()
                .map(contract -> {
                    SyncContractResponse response = toContractResponse(contract,
                            goodsByContract.getOrDefault(contract.getContractId(), List.of()),
                            criteriaByContract.getOrDefault(contract.getContractId(), List.of()));
                    response.setSites(sitesByContract.getOrDefault(contract.getContractId(), List.of()));
                    return response;
                })
                .collect(Collectors.toList());
    }

    private SyncAreaResponse toAreaResponse(SyncArea area) {
        return toAreaResponse(area, Map.of());
    }

    private SyncAreaResponse toAreaResponse(SyncArea area, Map<Long, SyncArea> byId) {
        SyncArea parent = area.getParentId() == null ? null : byId.get(area.getParentId());
        return SyncAreaResponse.builder()
                .area(com.business.common.dto.SyncAreaDto.builder()
                        .areaId(area.getAreaId())
                        .code(area.getCode())
                        .name(area.getName())
                        .parentId(area.getParentId())
                        .areaLevel(area.getAreaLevel())
                        .sortOrder(area.getSortOrder())
                        .syncedAt(area.getSyncedAt())
                        .status(area.getStatus())
                        .createdBy(area.getCreatedBy())
                        .createdAt(area.getCreatedAt())
                        .updatedBy(area.getUpdatedBy())
                        .updatedAt(area.getUpdatedAt())
                        .build())
                .parentName(parent == null ? null : parent.getName())
                .parentCode(parent == null ? null : parent.getCode())
                .build();
    }

    /**
     * Lấy toàn bộ {@code SYNC_DECISION} kèm dòng giao kho — chống N+1 bằng 2 truy vấn
     * (1 cho header, 1 batch lookup detail theo {@code decisionIds}). Cùng phục vụ
     * {@code type=DECISION} và {@code type=DECISION_DETAIL} (cả 2 đều trả cùng cấu trúc
     * cây để FE render).
     */
    private List<SyncDecisionResponse> findAllDecisionsWithDetails() {
        List<SyncDecision> decisions = syncDecisionRepository.findAll();
        if (decisions.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> decisionIds = decisions.stream()
                .map(SyncDecision::getDecisionId)
                .collect(Collectors.toList());
        List<SyncDecisionDetail> details = syncDecisionDetailRepository
                .findByDecisionIdInOrderBySeqNoAscDecisionDetailIdAsc(decisionIds);

        Map<Long, List<SyncDecisionDetail>> detailsByDecision = details.stream()
                .collect(Collectors.groupingBy(SyncDecisionDetail::getDecisionId));

        return decisions.stream()
                .map(d -> toDecisionResponse(d, detailsByDecision.getOrDefault(d.getDecisionId(), List.of())))
                .collect(Collectors.toList());
    }

    private SyncDecisionResponse toDecisionResponse(SyncDecision decision) {
        return toDecisionResponse(decision, List.of());
    }

    private SyncDecisionResponse toDecisionResponse(SyncDecision decision, List<SyncDecisionDetail> details) {
        return SyncDecisionResponse.builder()
                .decision(com.business.common.dto.SyncDecisionDto.builder()
                        .decisionId(decision.getDecisionId())
                        .decisionType(decision.getDecisionType())
                        .decisionNo(decision.getDecisionNo())
                        .issueDate(decision.getIssueDate())
                        .issueOrgUnitId(decision.getIssueOrgUnitId())
                        .issueOrgName(decision.getIssueOrgName())
                        .summary(decision.getSummary())
                        .issuerLevel(decision.getIssuerLevel())
                        .execFromDate(decision.getExecFromDate())
                        .execToDate(decision.getExecToDate())
                        .syncedAt(decision.getSyncedAt())
                        .status(decision.getStatus())
                        .createdBy(decision.getCreatedBy())
                        .createdAt(decision.getCreatedAt())
                        .updatedBy(decision.getUpdatedBy())
                        .updatedAt(decision.getUpdatedAt())
                        .build())
                .decisionType(decision.getDecisionType())
                .decisionTypeLabel(resolveDecisionTypeLabel(decision.getDecisionType()))
                .details(details.stream().map(this::toDetailDto).toList())
                .build();
    }

    private com.business.common.dto.SyncDecisionDetailDto toDetailDto(SyncDecisionDetail d) {
        return com.business.common.dto.SyncDecisionDetailDto.builder()
                .decisionDetailId(d.getDecisionDetailId())
                .decisionId(d.getDecisionId())
                .seqNo(d.getSeqNo())
                .warehouseId(d.getWarehouseId())
                .goodsCategoryId(d.getGoodsCategoryId())
                .goodsId(d.getGoodsId())
                .quantity(d.getQuantity())
                .uom(d.getUom())
                .provinceCode(d.getProvinceCode())
                .communeCode(d.getCommuneCode())
                .createdBy(d.getCreatedBy())
                .createdAt(d.getCreatedAt())
                .updatedBy(d.getUpdatedBy())
                .updatedAt(d.getUpdatedAt())
                .build();
    }

    /**
     * Nhãn tiếng Việt của {@code DECISION_TYPE} — trả {@code null} nếu nguồn thêm giá trị
     * ngoài 4 giá trị trong {@link DecisionType}, để FE không bị crash.
     */
    private String resolveDecisionTypeLabel(String code) {
        if (code == null) {
            return null;
        }
        try {
            return DecisionType.fromCode(code).getDescription();
        } catch (IllegalArgumentException ex) {
            log.warn("SYNC_DECISION.DECISION_TYPE chứa giá trị không nằm trong enum: {}", code);
            return null;
        }
    }

    private SyncSupplierResponse toSupplierResponse(SyncSupplier supplier) {
        return SyncSupplierResponse.builder()
                .supplier(com.business.common.dto.SyncSupplierDto.builder()
                        .supplierId(supplier.getSupplierId())
                        .supplierCode(supplier.getSupplierCode())
                        .supplierName(supplier.getSupplierName())
                        .taxCode(supplier.getTaxCode())
                        .address(supplier.getAddress())
                        .representative(supplier.getRepresentative())
                        .phone(supplier.getPhone())
                        .bankAccount(supplier.getBankAccount())
                        .bankName(supplier.getBankName())
                        .syncedAt(supplier.getSyncedAt())
                        .status(supplier.getStatus())
                        .createdBy(supplier.getCreatedBy())
                        .createdAt(supplier.getCreatedAt())
                        .updatedBy(supplier.getUpdatedBy())
                        .updatedAt(supplier.getUpdatedAt())
                        .build())
                .build();
    }

    /**
     * Build response cho {@code SYNC_CONTRACT}. Che giữa CCCD người đại diện
     * (xem {@link #maskPersonalId}) — vì response ở {@code common} là public, chỉ-đọc,
     * nên mặc định an toàn; phân quyền xem rõ thuộc controller/gateway.
     */
    private SyncContractResponse toContractResponse(SyncContract contract) {
        return toContractResponse(contract, List.of(), List.of());
    }

    /**
     * Build response cho {@code SYNC_CONTRACT} 
     */
    private SyncContractResponse toContractResponse(SyncContract contract,
                                                    List<SyncContractGoods> goods,
                                                    List<SyncContractCriteria> criteria) {
        return SyncContractResponse.builder()
                .contract(com.business.common.dto.SyncContractDto.builder()
                        .contractId(contract.getContractId())
                        .contractNo(contract.getContractNo())
                        .contractSignDate(contract.getContractSignDate())
                        .contractName(contract.getContractName())
                        .bidPackageNo(contract.getBidPackageNo())
                        .bidPackageName(contract.getBidPackageName())
                        .contractType(contract.getContractType())
                        .paymentMethod(contract.getPaymentMethod())
                        .authLetterNo(contract.getAuthLetterNo())
                        .authLetterDate(contract.getAuthLetterDate())
                        .authLetterSigner(contract.getAuthLetterSigner())
                        .supplierId(contract.getSupplierId())
                        .supplierName(contract.getSupplierName())
                        .repName(contract.getRepName())
                        .repIdNo(maskPersonalId(contract.getRepIdNo()))
                        .repIdIssueDate(contract.getRepIdIssueDate())
                        .repIdIssuePlace(contract.getRepIdIssuePlace())
                        .receiverOrgName(contract.getReceiverOrgName())
                        .receiverAddress(contract.getReceiverAddress())
                        .carrierName(contract.getCarrierName())
                        .carrierAddress(contract.getCarrierAddress())
                        .decisionNo(contract.getDecisionNo())
                        .syncedAt(contract.getSyncedAt())
                        .status(contract.getStatus())
                        .createdBy(contract.getCreatedBy())
                        .createdAt(contract.getCreatedAt())
                        .updatedBy(contract.getUpdatedBy())
                        .updatedAt(contract.getUpdatedAt())
                        .build())
                .goods(goods.stream().map(this::toContractGoodsDto).toList())
                .criteria(criteria.stream().map(this::toContractCriteriaDto).toList())
                .build();
    }

    private com.business.common.dto.SyncContractGoodsDto toContractGoodsDto(SyncContractGoods g) {
        return com.business.common.dto.SyncContractGoodsDto.builder()
                .contractGoodsId(g.getContractGoodsId())
                .contractId(g.getContractId())
                .seqNo(g.getSeqNo())
                .goodsCategoryId(g.getGoodsCategoryId())
                .goodsId(g.getGoodsId())
                .goodsName(g.getGoodsName())
                .manufactureYear(g.getManufactureYear())
                .origin(g.getOrigin())
                .cropSeason(g.getCropSeason())
                .unitPrice(g.getUnitPrice())
                .uom(g.getUom())
                .brokenRatio(g.getBrokenRatio())
                .quantity(g.getQuantity())
                .requestedQty(g.getRequestedQty())
                .amount(g.getAmount())
                .createdBy(g.getCreatedBy())
                .createdAt(g.getCreatedAt())
                .updatedBy(g.getUpdatedBy())
                .updatedAt(g.getUpdatedAt())
                .build();
    }

    private com.business.common.dto.SyncContractSiteDto toContractSiteDto(com.business.common.entity.SyncContractSite s) {
        return com.business.common.dto.SyncContractSiteDto.builder()
                .contractSiteId(s.getContractSiteId())
                .contractId(s.getContractId())
                .seqNo(s.getSeqNo())
                .warehouseId(s.getWarehouseId())
                .siteCode(s.getSiteCode())
                .siteName(s.getSiteName())
                .build();
    }

    private com.business.common.dto.SyncContractCriteriaDto toContractCriteriaDto(SyncContractCriteria c) {
        return com.business.common.dto.SyncContractCriteriaDto.builder()
                .contractCriteriaId(c.getContractCriteriaId())
                .contractId(c.getContractId())
                .contractGoodsId(c.getContractGoodsId())
                .seqNo(c.getSeqNo())
                .criteriaName(c.getCriteriaName())
                .requirement(c.getRequirement())
                .createdBy(c.getCreatedBy())
                .createdAt(c.getCreatedAt())
                .updatedBy(c.getUpdatedBy())
                .updatedAt(c.getUpdatedAt())
                .build();
    }

    /**
     * Che giữa số CCCD/CMND — {@code 123456789012 → 123****9012}.
     */
    static String maskPersonalId(String id) {
        if (id == null || id.isEmpty()) {
            return id;
        }
        int len = id.length();
        if (len <= 4) {
            return "*".repeat(len);
        }
        if (len <= 6) {
            return id.substring(0, 2) + "****" + id.substring(len - 4);
        }
        return id.substring(0, 3) + "****" + id.substring(len - 4);
    }

    /**
     * Build {@link NotFoundException} với thông báo đa ngôn ngữ: "{label} không tồn tại với id '{id}'".
     */
    private NotFoundException notFound(SyncType type, Long id) {
        String label;
        try {
            label = messageHelper.getMessage(type.getLabelKey());
        } catch (Exception ex) {
            log.warn("Không resolve được nhãn cho {}: {}", type, ex.getMessage());
            label = type.name();
        }
        return new NotFoundException(messageHelper.getMessage("sync.notFound", label, id));
    }
}
