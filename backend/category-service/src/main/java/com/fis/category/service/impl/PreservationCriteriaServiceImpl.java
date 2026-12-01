package com.fis.category.service.impl;

import com.fis.category.dto.PreservationCriteriaDto;
import com.fis.category.dto.PreservationCriteriaValueDto;
import com.business.common.entity.ApDomain;
import com.business.common.repository.ApDomainRepository;
import com.business.common.service.support.LegacyCodeAlias;
import com.business.common.service.support.SheetLegacyCodes;
import com.fis.category.dto.RegulationPreviewDto;
import com.fis.category.entity.Goods;
import com.fis.category.entity.PreservationCriteria;
import com.fis.category.entity.PreservationCriteriaValue;
import com.fis.category.model.mapper.PreservationCriteriaMapper;
import com.fis.category.model.request.PreservationCriteriaFilterRequest;
import com.fis.category.repository.GoodsCategoryRepository;
import com.fis.category.repository.GoodsRepository;
import com.fis.category.repository.PreservationCriteriaRepository;
import com.fis.category.repository.RegulationTypeRepository;
import com.fis.category.repository.PreservationCriteriaValueRepository;
import com.fis.category.service.PreservationCriteriaService;
import com.fis.category.specification.PreservationCriteriaSpecification;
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
import org.apache.poi.ss.usermodel.*;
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
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Triển khai nghiệp vụ cho Danh mục chỉ tiêu sổ bảo quản (PRESERVATION_CRITERIA
 * + PRESERVATION_CRITERIA_VALUE).
 * DATA_TYPE thuộc {NUMBER, TEXT, DATE, BOOL, DROPDOWN, MULTISELECT, CHECKLIST}
 * (hoặc alias So/Chu/Ngay/Bool/Dropdown/Multiselect/Checklist).
 * PRESERVATION_CRITERIA_VALUE chỉ khai khi DATA_TYPE in {DROPDOWN, MULTISELECT,
 * CHECKLIST}.
 *
 * @author system
 * @since 2026-09-08
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class PreservationCriteriaServiceImpl
        extends BaseServiceImpl<PreservationCriteria, Long, PreservationCriteriaRepository>
        implements PreservationCriteriaService {

    private static final String MSG_CODE_DUPLICATE = "preservationCriteria.validation.code.duplicate";

    // Kiểu dữ liệu theo sheet BA (DATA_TYPE): SO · CHUOI · DATE · YES/NO · LIST-1 · LIST-N · CHECKBOX. Mã cũ vẫn đọc được
    // qua normalizeDataType; chỉ ghi mã mới.
    private static final String TYPE_NUMBER = SheetLegacyCodes.DataType.NUMBER;
    private static final String TYPE_TEXT = SheetLegacyCodes.DataType.TEXT;
    private static final String TYPE_DATE = SheetLegacyCodes.DataType.DATE;
    private static final String TYPE_BOOL = SheetLegacyCodes.DataType.BOOL;
    private static final String TYPE_DROPDOWN = SheetLegacyCodes.DataType.DROPDOWN;
    private static final String TYPE_MULTISELECT = SheetLegacyCodes.DataType.MULTISELECT;
    private static final String TYPE_CHECKLIST = SheetLegacyCodes.DataType.CHECKLIST;

    private static final String MSG_NOT_FOUND = "preservationCriteria.notFound";
    private static final String MSG_CODE_MAX_BYTES = "preservationCriteria.validation.code.maxBytes";
    private static final String MSG_CHECK_TYPE_INVALID = "preservationCriteria.validation.checkType.invalid";
    private static final String MSG_INDICATOR_TYPE_INVALID = "preservationCriteria.validation.indicatorType.invalid";

    private static final String LABEL_ACTIVE = "Hiệu lực";
    private static final String LABEL_NO = "Không";

    public static final Set<String> VALUELIST_TYPES = Set.of(TYPE_DROPDOWN, TYPE_MULTISELECT, TYPE_CHECKLIST);

    public static final Set<String> ALLOWED_DATA_TYPES = Set.of(
            TYPE_NUMBER, TYPE_TEXT, TYPE_DATE, TYPE_BOOL, TYPE_DROPDOWN, TYPE_MULTISELECT, TYPE_CHECKLIST);

    /** 16 cột file xuất, đúng thứ tự chi_tieu_so_bq.md (nút Xuất danh sách); file mẫu nhập dùng chung dòng tiêu đề này. */
    private static final String[] EXPORT_HEADERS = {
            "Mã chỉ tiêu", "Tên chỉ tiêu", "Loại hàng", "Tên hàng", "Loại kiểm tra", "Loại chỉ tiêu", "Văn bản pháp lý",
            "Kiểu dữ liệu", "Giá trị", "Đơn vị đo", "Ngày cập nhật", "Người cập nhật", "Trạng thái", "Mô tả",
            "Bắt buộc", "Chỉ tiêu hệ thống"
    };

    private static final DateTimeFormatter EXPORT_DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

    /** Danh mục dùng chung của Loại kiểm tra (chi_tieu_so_bq.md: STORAGE_CHECK) và Loại chỉ tiêu (DB: INDICATOR_TYPE). */
    private static final List<String> CHECK_TYPE_DOMAINS = List.of("STORAGE_CHECK");
    /** Loại chỉ tiêu theo sheet BA: TYPE INDICATOR (0/1/2). TYPE cũ INDICATOR_TYPE còn dòng VI_SINH/DIEU_KIEN_BQ ⇒ đọc cả hai. */
    private static final List<String> INDICATOR_TYPE_DOMAINS = List.of("INDICATOR", "INDICATOR_TYPE");

    private static final Set<String> ALLOWED_HEADER_ALIASES = Set.of(
            "mã chỉ tiêu", "machitieu", "code", "criteria_code", "ma chi tieu",
            "tên chỉ tiêu", "tenchitieu", "name", "criteria_name", "ten chi tieu",
            "loại hàng", "loaihang", "goodsclassname", "goods_class_name", "loai hang",
            "tên hàng", "tenhang", "goodsname", "goods_name", "ten hang",
            "loại chỉ tiêu", "loaichitieu", "indicatortype", "indicator_type", "loai chi tieu",
            "loại kiểm tra", "loaikiemtra", "checktype", "check_type", "loai kiem tra",
            "văn bản pháp lý", "van ban phap ly", "vanbanphaply",
            "qcvn/tcvn", "qcvn_tcvn", "qcvntcvn", "qcvn tcvn",
            "kiểu dữ liệu", "kieudulieu", "datatype", "data_type", "kieu du lieu",
            "đơn vị đo", "donvido", "unit", "measureunit", "measure_unit", "don vi do",
            "trạng thái", "trangthai", "status", "trang thai",
            "mô tả", "mota", "description", "mo ta",
            "bắt buộc", "batbuoc", "isrequired", "required", "bat buoc",
            "chỉ tiêu hệ thống", "chitieuhethong", "issystem", "system", "chi tieu he thong",
            // 3 cột chỉ có ở file xuất / file mẫu: Giá trị, Ngày/Người cập nhật — nhận để file xuất nhập lại được, nhưng KHÔNG đọc dữ liệu
            "giá trị", "gia tri", "giatri", "values",
            "ngày cập nhật", "ngay cap nhat", "ngaycapnhat", "updatedat", "updated_at",
            "người cập nhật", "nguoi cap nhat", "nguoicapnhat", "updatedby", "updated_by",
            "stt", "no", "order");

    private final MessageHelper messageHelper;
    private final PreservationCriteriaMapper preservationCriteriaMapper;
    private final PreservationCriteriaValueRepository preservationCriteriaValueRepository;
    private final GoodsCategoryRepository goodsCategoryRepository;
    private final GoodsRepository goodsRepository;
    private final ApDomainRepository apDomainRepository;
    private final RegulationTypeRepository regulationTypeRepository;

    private Long resolveGoodsId(Long id, String name) {
        if (id != null) return id;
        if (name == null || name.trim().isEmpty()) return null;
        List<Long> ids = goodsRepository.findIdsByName(name.trim());
        return ids.isEmpty() ? null : ids.get(0);
    }

    /**
     * Loại hàng BẮT BUỘC (chi_tieu_so_bq.md) và phải có trong danh mục — trước đây tên lạ bị bỏ qua im lặng và
     * chỉ tiêu thành "áp cho mọi hàng". Trả về TẬP id vì có thể có nhiều loại hàng Hiệu lực cùng tên.
     * `className` chỉ dùng để dựng thông báo lỗi.
     */
    private Set<Long> requireGoodsCategoryIds(Long id, String className) {
        if (id != null) {
            return Set.of(id);
        }
        List<Long> ids = ValidationUtils.isNullOrBlank(className)
                ? List.of()
                : goodsCategoryRepository.findIdsByTen(className.trim());
        if (ids.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage(
                    ValidationUtils.isNullOrBlank(className) ? "preservationCriteria.validation.goodsClass.required"
                            : "preservationCriteria.validation.goodsClass.invalid",
                    className == null ? "" : className.trim()));
        }
        return new HashSet<>(ids);
    }

    /**
     * Tên hàng BẮT BUỘC, phải có trong danh mục và phải THUỘC Loại hàng đã chọn (`categoryIds`). Hai hàng cùng tên ở hai
     * loại khác nhau thì chọn hàng nằm trong loại đó (trước đây lấy id đầu tiên nên có thể gán nhầm).
     */
    private Goods requireGoodsInCategories(Long id, String goodsName, Set<Long> categoryIds) {
        List<Long> candidates;
        if (id != null) {
            candidates = List.of(id);
        } else if (ValidationUtils.isNullOrBlank(goodsName)) {
            candidates = List.of();
        } else {
            candidates = goodsRepository.findIdsByName(goodsName.trim());
        }
        String shown = goodsName == null ? "" : goodsName.trim();
        if (candidates.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage(
                    ValidationUtils.isNullOrBlank(goodsName) ? "preservationCriteria.validation.goods.required"
                            : "preservationCriteria.validation.goods.invalid",
                    shown));
        }
        return goodsRepository.findAllById(candidates).stream()
                .filter(g -> categoryIds.contains(g.getGoodsCategoryId()))
                .findFirst()
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage("preservationCriteria.validation.goods.notInCategory", shown)));
    }

    /**
     * Quy giá trị người dùng nhập (mã hoặc tên, không phân biệt hoa thường) về MÃ trong danh mục dùng chung (chỉ bản ghi
     * Hiệu lực). Rỗng → null; không có trong danh mục → báo lỗi nghiệp vụ.
     *
     * <p>Chuyển mã theo sheet BA: duyệt TYPE theo thứ tự (TYPE mới trước); mỗi TYPE thử giá trị nhập rồi các mã cùng nghĩa
     * ({@code alias}: nhập mã cũ NGAY… vẫn ra mã mới 0… khi danh mục đã bật mã mới, và ngược lại). Mã cũ KHÔNG có mã mới
     * (VI_SINH, DIEU_KIEN_BQ) vẫn được giữ nếu còn dòng ở TYPE cuối (mọi trạng thái) — bản ghi cũ sửa lại không bị chặn.</p>
     */
    private String resolveDomainCode(List<String> domainTypes, LegacyCodeAlias alias, String codeOrName,
            String invalidMessageKey) {
        if (codeOrName == null || codeOrName.trim().isEmpty()) {
            return null;
        }
        String value = codeOrName.trim();
        List<String> candidates = new ArrayList<>(List.of(value));
        if (alias != null) {
            candidates.addAll(alias.codesOf(value));
        }
        String activeCode = findActiveCode(domainTypes, candidates);
        if (activeCode != null) {
            return activeCode;
        }
        String legacyType = domainTypes.get(domainTypes.size() - 1);
        String upper = value.toUpperCase(Locale.ROOT);
        if (alias != null && domainTypes.size() > 1 && upper.equals(alias.normalize(upper))
                && apDomainRepository.existsByTypeAndCode(legacyType, upper)) {
            return upper;
        }
        throw new ValidationException(messageHelper.getMessage(invalidMessageKey, value));
    }

    /** Mã của dòng đang hiệu lực khớp (không phân biệt hoa/thường) mã hoặc tên với một ứng viên; duyệt TYPE rồi ứng viên theo thứ tự. */
    private String findActiveCode(List<String> domainTypes, List<String> candidates) {
        for (String domainType : domainTypes) {
            List<ApDomain> active = apDomainRepository.findByTypeActive(domainType);
            for (String candidate : candidates) {
                for (ApDomain d : active) {
                    if (candidate.equalsIgnoreCase(d.getCode()) || candidate.equalsIgnoreCase(d.getName())) {
                        return d.getCode();
                    }
                }
            }
        }
        return null;
    }

    /** QCVN/TCVN tự điền theo "Quy chuẩn, tiêu chuẩn" của hàng đã chọn; chưa chọn hàng / hàng chưa khai → null. */
    private Long resolveRegulationTypeId(Long goodsId) {
        if (goodsId == null) {
            return null;
        }
        return goodsRepository.findById(goodsId).map(Goods::getRegulationTypeId).orElse(null);
    }

    @Override
    @Transactional(readOnly = true)
    public RegulationPreviewDto previewRegulation(Long goodsId, String goodsName) {
        Long regulationTypeId = resolveRegulationTypeId(resolveGoodsId(goodsId, goodsName));
        if (regulationTypeId == null) {
            return RegulationPreviewDto.builder().build();
        }
        String name = regulationTypeRepository.findById(regulationTypeId)
                .map(r -> r.getDocCode() + " — " + r.getDocName())
                .orElse(null);
        return RegulationPreviewDto.builder().regulationTypeId(regulationTypeId).regulationName(name).build();
    }

    /** Quy mọi cách viết (mã cũ NUMBER…, chữ tiếng Việt, mã mới SO…) về MÃ MỚI của DATA_TYPE (sheet BA). */
    public static String normalizeDataType(String type) {
        return SheetLegacyCodes.DataType.normalize(type);
    }

    public static boolean isValuelistType(String dataType) {
        if (dataType == null)
            return false;
        return VALUELIST_TYPES.contains(normalizeDataType(dataType));
    }

    public static String formatDataType(String normType) {
        if (normType == null)
            return "Chuỗi";
        String norm = normalizeDataType(normType);
        return switch (norm) {
            case TYPE_NUMBER -> "Số";
            case TYPE_TEXT -> "Chuỗi";
            case TYPE_DATE -> "Ngày";
            case TYPE_BOOL -> "Có/Không";
            case TYPE_DROPDOWN -> "Danh sách (chọn 1)";
            case TYPE_MULTISELECT -> "Danh sách (chọn nhiều)";
            case TYPE_CHECKLIST -> "Checklistbox";
            default -> normType;
        };
    }

    private void populateMetadata(PreservationCriteria entity, PreservationCriteriaDto dto) {
        dto.setIsRequired(entity.getIsRequired() != null ? entity.getIsRequired() : 0);
        dto.setIsSystem(entity.getIsSystem() != null ? entity.getIsSystem() : 0);
        dto.setDataType(normalizeDataType(entity.getDataType()));
    }

    @Override
    @Transactional(readOnly = true)
    public PreservationCriteriaDto getPreservationCriteriaById(Long id) {
        return loadPreservationCriteria(id);
    }

    /** Thân của {@link #getPreservationCriteriaById}; tách riêng để add/update gọi nội bộ mà không qua {@code this} proxy. */
    private PreservationCriteriaDto loadPreservationCriteria(Long id) {
        PreservationCriteria entity = repo.findById(id)
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage(MSG_NOT_FOUND, id)));

        PreservationCriteriaDto dto = preservationCriteriaMapper.toDto(entity);
        populateMetadata(entity, dto);

        if (isValuelistType(entity.getDataType())) {
            List<PreservationCriteriaValue> values = preservationCriteriaValueRepository
                    .findByCriteriaIdAndStatusOrderBySortOrderAsc(id, 1);
            dto.setValues(preservationCriteriaMapper.toValueDtos(values));
        }

        return dto;
    }

    @Override
    @Transactional(readOnly = true)
    public PageableResponse<PreservationCriteriaDto> searchPreservationCriteria(
            SearchRequest<PreservationCriteriaFilterRequest> request) {

        PreservationCriteriaFilterRequest filter = request.getFilter() != null
                ? request.getFilter()
                : new PreservationCriteriaFilterRequest();

        Specification<PreservationCriteria> specification = buildSpecification(filter);

        int page = 0;
        int size = 10;
        if (request.getPagination() != null) {
            int p = request.getPagination().getPage();
            page = p > 0 ? p - 1 : 0;
            size = request.getPagination().getSize() > 0 ? request.getPagination().getSize() : 10;
        }

        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        if (!CollectionUtils.isEmpty(request.getSorts())) {
            pageable = PageRequest.of(page, size, JpaOrderUtils.buildSort(request.getSorts()));
        }

        Page<PreservationCriteria> result = repo.findAll(specification, pageable);

        List<PreservationCriteriaDto> content = toDtoListWithValues(result.getContent());

        return PageableResponse.<PreservationCriteriaDto>builder()
                .content(content)
                .pageNumber(result.getNumber())
                .totalPages(result.getTotalPages())
                .totalElements(result.getTotalElements())
                .pageSize(result.getSize())
                .numberOfElements(result.getNumberOfElements())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public List<PreservationCriteriaDto> findAllPreservationCriteriaForExport(
            SearchRequest<PreservationCriteriaFilterRequest> request) {

        PreservationCriteriaFilterRequest filter = request.getFilter() != null
                ? request.getFilter()
                : new PreservationCriteriaFilterRequest();

        Specification<PreservationCriteria> specification = buildSpecification(filter);

        Sort sort = CollectionUtils.isEmpty(request.getSorts())
                ? Sort.by(Sort.Direction.DESC, "createdAt")
                : JpaOrderUtils.buildSort(request.getSorts());

        List<PreservationCriteria> entities = repo.findAll(specification, sort);

        return toDtoListWithValues(entities);
    }

    private Specification<PreservationCriteria> buildSpecification(PreservationCriteriaFilterRequest filter) {
        String searchDataType = filter.getDataType() != null ? normalizeDataType(filter.getDataType()) : null;

        return PreservationCriteriaSpecification.hasCode(filter.getCode())
                .and(PreservationCriteriaSpecification.hasName(filter.getName()))
                .and(PreservationCriteriaSpecification.hasGoodsCategoryId(filter.getGoodsCategoryId()))
                .and(PreservationCriteriaSpecification.hasGoodsId(filter.getGoodsId()))
                .and(PreservationCriteriaSpecification.hasGoodsClassName(filter.getGoodsClassName()))
                .and(PreservationCriteriaSpecification.hasGoodsName(filter.getGoodsName()))
                .and(PreservationCriteriaSpecification.hasDataType(searchDataType))
                .and(PreservationCriteriaSpecification.hasCheckType(filter.getCheckType()))
                .and(PreservationCriteriaSpecification.hasIndicatorType(filter.getIndicatorType()))
                .and(PreservationCriteriaSpecification.hasStatus(filter.getStatus()))
                .and(PreservationCriteriaSpecification.hasKeyword(filter.getEffectiveKeyword()));
    }

    private List<PreservationCriteriaDto> toDtoListWithValues(List<PreservationCriteria> entities) {
        List<PreservationCriteriaDto> content = entities.stream()
                .map(entity -> {
                    PreservationCriteriaDto dto = preservationCriteriaMapper.toDto(entity);
                    populateMetadata(entity, dto);
                    return dto;
                })
                .toList();

        if (!content.isEmpty()) {
            List<Long> criteriaIds = content.stream().map(PreservationCriteriaDto::getId).filter(Objects::nonNull)
                    .toList();
            if (!criteriaIds.isEmpty()) {
                List<PreservationCriteriaValue> allValues = preservationCriteriaValueRepository
                        .findByCriteriaIdInAndStatusOrderBySortOrderAsc(criteriaIds, 1);
                Map<Long, List<PreservationCriteriaValueDto>> valueMap = allValues.stream()
                        .collect(Collectors.groupingBy(
                                PreservationCriteriaValue::getCriteriaId,
                                Collectors.mapping(preservationCriteriaMapper::toValueDto, Collectors.toList())));

                content.forEach(dto -> {
                    if (dto.getId() != null && valueMap.containsKey(dto.getId())) {
                        dto.setValues(valueMap.get(dto.getId()));
                    }
                });
            }
        }

        return content;
    }

    @Override
    public PreservationCriteriaDto addNewPreservationCriteria(PreservationCriteriaDto dto) {
        validateCommon(dto);

        String code = dto.getCriteriaCode() != null ? dto.getCriteriaCode().trim().toUpperCase() : "";
        dto.setCriteriaCode(code);
        requireMaxBytes(code, 50, MSG_CODE_MAX_BYTES); // sau toUpperCase độ dài byte có thể đổi
        log.info("Bắt đầu tạo chỉ tiêu sổ bảo quản: {}", code);

        // Kiểm tra trùng mã: BỎ enforce phân quyền dữ liệu — nếu bị lọc thì bản ghi
        // trùng của người khác
        // không thấy được -> INSERT -> vỡ unique constraint (500) thay vì báo nghiệp
        // vụ.
        if (Boolean.TRUE.equals(DataScopeContext.runUnscoped(() -> repo.existsByCriteriaCode(code)))) {
            throw new ValidationException(
                    messageHelper.getMessage(MSG_CODE_DUPLICATE, code));
        }

        String normDataType = normalizeDataType(dto.getDataType());

        PreservationCriteria entity = preservationCriteriaMapper.toEntity(dto);
        entity.setId(null);
        entity.setDataType(normDataType);
        Goods goods = requireGoodsInCategories(dto.getGoodsId(), dto.getGoodsName(),
                requireGoodsCategoryIds(dto.getGoodsCategoryId(), dto.getGoodsClassName()));
        entity.setGoodsCategoryId(goods.getGoodsCategoryId());
        entity.setGoodsId(goods.getGoodsId());
        entity.setCheckType(resolveDomainCode(CHECK_TYPE_DOMAINS, SheetLegacyCodes.StorageCheck.ALIAS, dto.getCheckType(),
                MSG_CHECK_TYPE_INVALID));
        entity.setIndicatorType(resolveDomainCode(INDICATOR_TYPE_DOMAINS, SheetLegacyCodes.Indicator.ALIAS, dto.getIndicatorType(),
                MSG_INDICATOR_TYPE_INVALID));
        entity.setRegulationTypeId(resolveRegulationTypeId(entity.getGoodsId()));
        if (entity.getStatus() == null) {
            entity.setStatus(1); // Mặc định Hiệu lực
        }
        entity.setIsRequired(toFlag(dto.getIsRequired()));
        entity.setIsSystem(toFlag(dto.getIsSystem()));
        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());
        String username = CoreUtils.getUsername();
        entity.setCreatedAt(now);
        entity.setCreatedBy(username);
        entity.setUpdatedAt(now);
        entity.setUpdatedBy(username);
        PreservationCriteria saved = repo.save(entity);

        // Bảng PRESERVATION_CRITERIA_VALUE: chỉ lưu khi DATA_TYPE thuộc nhóm
        // DROPDOWN / MULTISELECT / CHECKLIST
        if (isValuelistType(normDataType)) {
            List<PreservationCriteriaValueDto> valueDtos = dto.getValues();
            validateValues(valueDtos);
            saveNewValues(saved.getId(), valueDtos, now, username);
        }

        log.info("Tạo chỉ tiêu sổ bảo quản thành công: ID={}", saved.getId());
        return loadPreservationCriteria(saved.getId());
    }

    /** Dạng cờ 1/0 của một giá trị Integer (null hoặc khác 1 → 0). */
    private static int toFlag(Integer value) {
        return value != null && value == 1 ? 1 : 0;
    }

    private void saveNewValues(Long criteriaId, List<PreservationCriteriaValueDto> valueDtos,
            LocalDateTime now, String username) {
        if (CollectionUtils.isEmpty(valueDtos)) {
            return;
        }
        List<PreservationCriteriaValue> valueEntities = new ArrayList<>();
        for (int i = 0; i < valueDtos.size(); i++) {
            PreservationCriteriaValueDto vDto = valueDtos.get(i);
            PreservationCriteriaValue vEntity = preservationCriteriaMapper.toValueEntity(vDto);
            vEntity.setId(null);
            vEntity.setCriteriaId(criteriaId);
            vEntity.setSortOrder(vEntity.getSortOrder() != null ? vEntity.getSortOrder() : i + 1);
            vEntity.setStatus(vEntity.getStatus() != null ? vEntity.getStatus() : 1);
            vEntity.setCreatedAt(now);
            vEntity.setCreatedBy(username);
            vEntity.setUpdatedAt(now);
            vEntity.setUpdatedBy(username);
            valueEntities.add(vEntity);
        }
        preservationCriteriaValueRepository.saveAll(valueEntities);
    }

    @Override
    public PreservationCriteriaDto updatePreservationCriteria(PreservationCriteriaDto dto) {
        log.info("Bắt đầu cập nhật chỉ tiêu sổ bảo quản: ID={}", dto.getId());
        if (dto.getId() == null) {
            throw new ValidationException(messageHelper.getMessage("preservationCriteria.validation.id.required"));
        }
        validateCommon(dto);

        PreservationCriteria existing = repo.findById(dto.getId())
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage(MSG_NOT_FOUND, dto.getId())));

        String code = dto.getCriteriaCode() != null ? dto.getCriteriaCode().trim().toUpperCase()
                : existing.getCriteriaCode();
        dto.setCriteriaCode(code);

        // Kiểm tra trùng mã trên bản ghi khác (loại trừ ID hiện tại)
        if (Boolean.TRUE.equals(DataScopeContext.runUnscoped(() -> repo.existsByCriteriaCodeAndIdNot(code, dto.getId())))) {
            throw new ValidationException(
                    messageHelper.getMessage(MSG_CODE_DUPLICATE, code));
        }

        // BR4c: Không cho phép sửa chỉ tiêu đã hết hiệu lực (chỉ được xem)
        if (existing.getStatus() != null && existing.getStatus() == 0) {
            throw new ValidationException("Chỉ tiêu đã hết hiệu lực không được phép sửa");
        }

        String normDataType = normalizeDataType(dto.getDataType());

        // Mã chỉ tiêu giữ nguyên khi cập nhật (BR2 — PK)
        existing.setCriteriaName(dto.getCriteriaName());
        existing.setDataType(normDataType);
        Goods goods = requireGoodsInCategories(dto.getGoodsId(), dto.getGoodsName(),
                requireGoodsCategoryIds(dto.getGoodsCategoryId(), dto.getGoodsClassName()));
        existing.setGoodsCategoryId(goods.getGoodsCategoryId());
        existing.setGoodsId(goods.getGoodsId());
        existing.setCheckType(resolveDomainCode(CHECK_TYPE_DOMAINS, SheetLegacyCodes.StorageCheck.ALIAS, dto.getCheckType(),
                MSG_CHECK_TYPE_INVALID));
        existing.setIndicatorType(resolveDomainCode(INDICATOR_TYPE_DOMAINS, SheetLegacyCodes.Indicator.ALIAS, dto.getIndicatorType(),
                MSG_INDICATOR_TYPE_INVALID));
        existing.setRegulationTypeId(resolveRegulationTypeId(existing.getGoodsId()));
        existing.setMeasureUnit(dto.getMeasureUnit());
        existing.setDescription(dto.getDescription());
        existing.setIsRequired(toFlag(dto.getIsRequired()));
        existing.setIsSystem(toFlag(dto.getIsSystem()));
        if (dto.getStatus() != null) {
            existing.setStatus(dto.getStatus());
        }
        existing.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        existing.setUpdatedBy(CoreUtils.getUsername());
        PreservationCriteria updated = repo.save(existing);

        syncValues(updated.getId(), normDataType, dto.getValues());

        log.info("Cập nhật chỉ tiêu sổ bảo quản thành công: ID={}", updated.getId());
        return loadPreservationCriteria(updated.getId());
    }

    /**
     * Đồng bộ danh sách giá trị con (PRESERVATION_CRITERIA_VALUE) - Xóa mềm (đặt STATUS về 0)
     * và giữ nguyên tính toàn vẹn.
     */
    private void syncValues(Long criteriaId, String normDataType, List<PreservationCriteriaValueDto> valueDtos) {
        List<PreservationCriteriaValue> existingValues = preservationCriteriaValueRepository
                .findByCriteriaIdOrderBySortOrderAsc(criteriaId);

        List<PreservationCriteriaValue> valuesToSave = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());
        String currentUsername = CoreUtils.getUsername();

        if (isValuelistType(normDataType)) {
            validateValues(valueDtos);
            Set<String> incomingCodes = upsertIncomingValues(criteriaId, valueDtos, existingValues, now,
                    currentUsername, valuesToSave);
            for (PreservationCriteriaValue oldVal : existingValues) {
                if (oldVal.getValueCode() != null
                        && !incomingCodes.contains(oldVal.getValueCode().trim().toUpperCase())
                        && isActiveValue(oldVal)) {
                    markInactive(oldVal, now, currentUsername);
                    valuesToSave.add(oldVal);
                }
            }
        } else {
            for (PreservationCriteriaValue oldVal : existingValues) {
                if (isActiveValue(oldVal)) {
                    markInactive(oldVal, now, currentUsername);
                    valuesToSave.add(oldVal);
                }
            }
        }

        if (!valuesToSave.isEmpty()) {
            preservationCriteriaValueRepository.saveAll(valuesToSave);
        }
    }

    /** Cập nhật/thêm các giá trị con gửi lên, thêm vào {@code valuesToSave}; trả về tập mã (UPPER) đã gửi. */
    private Set<String> upsertIncomingValues(Long criteriaId, List<PreservationCriteriaValueDto> valueDtos,
            List<PreservationCriteriaValue> existingValues, LocalDateTime now, String username,
            List<PreservationCriteriaValue> valuesToSave) {
        Set<String> incomingCodes = new HashSet<>();
        if (CollectionUtils.isEmpty(valueDtos)) {
            return incomingCodes;
        }
        Map<String, PreservationCriteriaValue> existingValueMap = existingValues.stream()
                .filter(v -> v.getValueCode() != null)
                .collect(Collectors.toMap(
                        v -> v.getValueCode().trim().toUpperCase(),
                        v -> v,
                        (v1, v2) -> v1));

        int sortOrder = 1;
        for (PreservationCriteriaValueDto vDto : valueDtos) {
            if (isBlankValueDto(vDto)) {
                continue;
            }
            String vCode = vDto.getValueCode() != null ? vDto.getValueCode().trim() : "";
            String vLabel = vDto.getValueLabel() != null ? vDto.getValueLabel().trim() : "";

            String codeUpper = vCode.toUpperCase();
            incomingCodes.add(codeUpper);

            PreservationCriteriaValue existingVal = existingValueMap.get(codeUpper);
            if (existingVal != null) {
                existingVal.setValueLabel(vLabel);
                existingVal.setSortOrder(sortOrder++);
                existingVal.setStatus(1);
                existingVal.setUpdatedAt(now);
                existingVal.setUpdatedBy(username);
                valuesToSave.add(existingVal);
            } else {
                PreservationCriteriaValue newVal = PreservationCriteriaValue.builder()
                        .criteriaId(criteriaId)
                        .valueCode(vCode)
                        .valueLabel(vLabel)
                        .sortOrder(sortOrder++)
                        .status(1)
                        .createdAt(now)
                        .createdBy(username)
                        .updatedAt(now)
                        .updatedBy(username)
                        .build();
                valuesToSave.add(newVal);
            }
        }
        return incomingCodes;
    }

    /** Giá trị con rỗng hoàn toàn (null, hoặc cả mã lẫn tên đều trống) — bỏ qua khi đồng bộ. */
    private static boolean isBlankValueDto(PreservationCriteriaValueDto vDto) {
        if (vDto == null) {
            return true;
        }
        String vCode = vDto.getValueCode() != null ? vDto.getValueCode().trim() : "";
        String vLabel = vDto.getValueLabel() != null ? vDto.getValueLabel().trim() : "";
        return vCode.isEmpty() && vLabel.isEmpty();
    }

    private static boolean isActiveValue(PreservationCriteriaValue value) {
        return value.getStatus() == null || value.getStatus() == 1;
    }

    private static void markInactive(PreservationCriteriaValue value, LocalDateTime now, String username) {
        value.setStatus(0);
        value.setUpdatedAt(now);
        value.setUpdatedBy(username);
    }

    @Override
    public void deletePreservationCriteria(Long id) {
        log.info("Bắt đầu xóa mềm chỉ tiêu sổ bảo quản: ID={}", id);
        PreservationCriteria existing = repo.findById(id)
                .orElseThrow(
                        () -> new ValidationException(messageHelper.getMessage(MSG_NOT_FOUND, id)));

        // BR4c: Bản ghi đã hết hiệu lực không xóa lại
        if (existing.getStatus() != null && existing.getStatus() == 0) {
            throw new ValidationException("Chỉ tiêu đã ở trạng thái hết hiệu lực");
        }

        // Xóa mềm (BR4b): chuyển STATUS = 0
        existing.setStatus(0);
        existing.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        existing.setUpdatedBy(CoreUtils.getUsername());
        repo.save(existing);

        List<PreservationCriteriaValue> values = preservationCriteriaValueRepository
                .findByCriteriaIdOrderBySortOrderAsc(id);
        if (!values.isEmpty()) {
            values.forEach(v -> {
                v.setStatus(0);
                v.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
                v.setUpdatedBy(CoreUtils.getUsername());
            });
            preservationCriteriaValueRepository.saveAll(values);
        }

        log.info("Xóa mềm chỉ tiêu sổ bảo quản thành công: ID={}", id);
    }

    /** Vị trí các cột trong file nhập (0-based); cột tuỳ chọn không có trong file thì {@code null}. */
    private record ImportColumns(int codeCol, int nameCol, int typeCol, Integer classCol, Integer goodsNameCol,
            Integer unitCol, Integer statusCol, Integer descCol, Integer reqCol, Integer sysCol,
            Integer indicatorCol, Integer checkCol) {
    }

    /** Dữ liệu một dòng nhập đã kiểm tra hợp lệ, sẵn sàng ghi vào PRESERVATION_CRITERIA. */
    private record ImportedCriteria(String code, String name, String dataType, Long goodsCategoryId, Long goodsId,
            boolean hasIndicatorColumn, String indicatorCode, String checkCode, String unit, String description,
            int required, int system, int status) {
    }

    /** Bộ đếm kết quả của lượt nhập file. */
    private static final class ImportStats {
        private boolean hasError;
        /** Có dòng ném lỗi KHÔNG phải kiểm tra dữ liệu (DB/hệ thống) → session có thể hỏng, phải rollback cả file. */
        private boolean hasSystemError;
        private int dataRowCount;
        private int created;
        private int updated;
        private int failed;
        private final List<Cell[]> successCells = new ArrayList<>();
    }

    @Override
    public ImportResultDto importExcel(MultipartFile file) {
        validateImportFile(file);

        try (Workbook workbook = WorkbookFactory.create(file.getInputStream());
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.getSheetAt(0);
            if (sheet == null || sheet.getLastRowNum() < 1) {
                throw new ValidationException(messageHelper.getMessage("preservationCriteria.validation.file.empty"));
            }

            DataFormatter formatter = new DataFormatter();
            Row headerRow = sheet.getRow(0);
            if (headerRow == null) {
                throw new ValidationException(
                        messageHelper.getMessage("preservationCriteria.validation.file.invalidFormat"));
            }

            ImportColumns cols = resolveImportColumns(readImportHeader(headerRow, formatter));

            int headerCount = headerRow.getLastCellNum();
            int resultStatusColIdx = headerCount;
            int resultLogColIdx = headerCount + 1;

            Cell statusHeaderCell = headerRow.createCell(resultStatusColIdx);
            statusHeaderCell.setCellValue(messageHelper.getMessage("preservationCriteria.import.header.status"));
            Cell logHeaderCell = headerRow.createCell(resultLogColIdx);
            logHeaderCell.setCellValue(messageHelper.getMessage("preservationCriteria.import.header.errorDetail"));

            ImportStats stats = processImportRows(sheet, formatter, cols, resultStatusColIdx, resultLogColIdx);

            if (stats.dataRowCount == 0) {
                throw new ValidationException(messageHelper.getMessage("preservationCriteria.validation.file.empty"));
            }

            // Dòng hợp lệ được nhập, dòng lỗi chỉ báo trong file kết quả (không chặn cả file).
            // Ngoại lệ: lỗi hệ thống/DB ở 1 dòng có thể làm hỏng giao dịch chung → rollback cả file cho an toàn.
            if (stats.hasSystemError) {
                markImportRolledBack(stats);
            }

            // Ghi tổng kết vào header của cột Trạng thái
            CellStyle headerStyle = workbook.createCellStyle();
            headerStyle.setVerticalAlignment(org.apache.poi.ss.usermodel.VerticalAlignment.CENTER);
            headerStyle.setAlignment(org.apache.poi.ss.usermodel.HorizontalAlignment.CENTER);
            statusHeaderCell.setCellStyle(headerStyle);

            sheet.autoSizeColumn(resultStatusColIdx);
            sheet.autoSizeColumn(resultLogColIdx);
            workbook.write(out);
            return new ImportResultDto(out.toByteArray(), stats.hasError, stats.created, stats.updated, stats.failed);
        } catch (ValidationException ve) {
            throw ve;
        } catch (Exception ex) {
            log.error("Lỗi khi đọc file Excel: ", ex);
            throw new ValidationException("Lỗi đọc file Excel: " + ex.getMessage());
        }
    }

    private void validateImportFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("preservationCriteria.validation.file.required"));
        }
        String filename = file.getOriginalFilename();
        if (filename == null || (!filename.toLowerCase().endsWith(".xlsx") && !filename.toLowerCase().endsWith(".xls"))) {
            throw new ValidationException(
                    messageHelper.getMessage("preservationCriteria.validation.file.invalidFormat"));
        }
    }

    /** Đọc dòng tiêu đề: map tên cột (lower-case) → vị trí; báo lỗi nếu có cột lạ. */
    private Map<String, Integer> readImportHeader(Row headerRow, DataFormatter formatter) {
        Map<String, Integer> colMap = new HashMap<>();
        List<String> invalidHeaders = new ArrayList<>();
        for (Cell cell : headerRow) {
            String raw = formatter.formatCellValue(cell).trim();
            if (raw.isEmpty()) {
                continue;
            }
            String val = raw.toLowerCase();
            colMap.put(val, cell.getColumnIndex());

            boolean matched = ALLOWED_HEADER_ALIASES.contains(val) || val.startsWith("stt");
            if (!matched) {
                invalidHeaders.add(raw);
            }
        }

        if (!invalidHeaders.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("preservationCriteria.import.invalidColumn",
                    String.join(", ", invalidHeaders)));
        }
        return colMap;
    }

    /**
     * Xác định vị trí các cột; thiếu cột bắt buộc thì báo "File chưa đúng định dạng. Thiếu cột bắt buộc: …" và không nhập dòng nào
     * (chi_tieu_so_bq.md): Mã chỉ tiêu, Tên chỉ tiêu, Loại hàng, Tên hàng, Loại kiểm tra, Kiểu dữ liệu — liệt kê theo thứ tự đó.
     */
    private ImportColumns resolveImportColumns(Map<String, Integer> colMap) {
        String codeHeader = findColKey(colMap, "mã chỉ tiêu", "machitieu", "code");
        String nameHeader = findColKey(colMap, "tên chỉ tiêu", "tenchitieu", "name");
        Integer classCol = findColIndex(colMap, "loại hàng", "loaihang", "goodsclassname");
        Integer goodsNameCol = findColIndex(colMap, "tên hàng", "tenhang", "goodsname");
        Integer checkCol = findColIndex(colMap, "loại kiểm tra", "loaikiemtra", "checktype", "check_type");
        String typeHeader = findColKey(colMap, "kiểu dữ liệu", "kieudulieu", "datatype");

        List<String> missing = new ArrayList<>();
        if (codeHeader == null)
            missing.add(messageHelper.getMessage("preservationCriteria.import.missingColumn.code"));
        if (nameHeader == null)
            missing.add(messageHelper.getMessage("preservationCriteria.import.missingColumn.name"));
        if (classCol == null)
            missing.add(messageHelper.getMessage("preservationCriteria.import.missingColumn.goodsClass"));
        if (goodsNameCol == null)
            missing.add(messageHelper.getMessage("preservationCriteria.import.missingColumn.goodsName"));
        if (checkCol == null)
            missing.add(messageHelper.getMessage("preservationCriteria.import.missingColumn.checkType"));
        if (typeHeader == null)
            missing.add(messageHelper.getMessage("preservationCriteria.import.missingColumn.type"));
        if (!missing.isEmpty()) {
            throw new ValidationException(
                    messageHelper.getMessage("preservationCriteria.import.missingColumns",
                            String.join(", ", missing)));
        }

        return new ImportColumns(
                colMap.get(codeHeader),
                colMap.get(nameHeader),
                colMap.get(typeHeader),
                classCol,
                goodsNameCol,
                findColIndex(colMap, "đơn vị đo", "donvido", "unit", "measureunit"),
                findColIndex(colMap, "trạng thái", "trangthai", "status"),
                findColIndex(colMap, "mô tả", "mota", "description"),
                findColIndex(colMap, "bắt buộc", "batbuoc", "isrequired", "required"),
                findColIndex(colMap, "chỉ tiêu hệ thống", "chitieuhethong", "issystem", "system"),
                findColIndex(colMap, "loại chỉ tiêu", "loaichitieu", "indicatortype", "indicator_type"),
                checkCol);
    }

    /** Xử lý lần lượt từng dòng dữ liệu, ghi kết quả vào hai cột log; dòng lỗi không dừng cả file. */
    private ImportStats processImportRows(Sheet sheet, DataFormatter formatter, ImportColumns cols,
            int resultStatusColIdx, int resultLogColIdx) {
        ImportStats stats = new ImportStats();
        Set<String> seenCodesInFile = new HashSet<>();

        for (int r = 1; r <= sheet.getLastRowNum(); r++) {
            Row row = sheet.getRow(r);
            if (isSkippedImportRow(row, formatter, cols)) {
                continue;
            }
            stats.dataRowCount++;

            Cell statusCell = row.createCell(resultStatusColIdx);
            Cell logCell = row.createCell(resultLogColIdx);

            try {
                importRow(row, formatter, cols, seenCodesInFile);
                stats.created++;
                // Thành công: cột "Chi tiết lỗi" để trống; số bản ghi đã nhập báo ở thông báo.
                statusCell.setCellValue(messageHelper.getMessage("preservationCriteria.import.status.rowSuccess"));
                stats.successCells.add(new Cell[] { statusCell, logCell });
            } catch (Exception e) {
                stats.hasError = true;
                stats.failed++;
                if (!(e instanceof ValidationException)) {
                    stats.hasSystemError = true;
                }
                String msg = e instanceof ValidationException ? e.getMessage() : messageHelper.getMessage("preservationCriteria.import.systemError", e.getMessage());
                statusCell.setCellValue(messageHelper.getMessage("preservationCriteria.import.status.rowFailed"));
                logCell.setCellValue(msg);
            }
        }
        return stats;
    }

    /**
     * Dòng không tồn tại hoặc không có Mã chỉ tiêu → bỏ qua, không tính vào số dòng, không là dòng lỗi
     * (chi_tieu_so_bq.md: "Dòng không có Mã chỉ tiêu bị bỏ qua"). {@link #cellText} đã trim nên Mã toàn khoảng trắng cũng là rỗng.
     * Dòng có Mã mà thiếu Tên / Kiểu dữ liệu thì KHÔNG bị bỏ qua — {@link #importRow} báo lỗi dòng đó.
     */
    private static boolean isSkippedImportRow(Row row, DataFormatter formatter, ImportColumns cols) {
        return row == null || cellText(row, formatter, cols.codeCol(), "").isEmpty();
    }

    /** Giá trị ô (đã trim) ở cột {@code col}; cột không có trong file → {@code defaultValue}. */
    private static String cellText(Row row, DataFormatter formatter, Integer col, String defaultValue) {
        return col != null ? formatter.formatCellValue(row.getCell(col)).trim() : defaultValue;
    }

    /** Kiểm tra và ghi một dòng thành bản ghi mới; dòng không hợp lệ (kể cả trùng mã đã có) ném {@link ValidationException}. */
    private void importRow(Row row, DataFormatter formatter, ImportColumns cols, Set<String> seenCodesInFile) {
        String code = cellText(row, formatter, cols.codeCol(), "").toUpperCase();
        String name = cellText(row, formatter, cols.nameCol(), "");
        String rawType = cellText(row, formatter, cols.typeCol(), "");

        if (code.isEmpty() || name.isEmpty() || rawType.isEmpty()) {
            throw new ValidationException(
                    messageHelper.getMessage("preservationCriteria.import.missingRequiredData"));
        }
        requireMaxBytes(code, 50, MSG_CODE_MAX_BYTES);
        requireMaxBytes(name, 100, "preservationCriteria.validation.name.maxBytes");

        String normType = normalizeDataType(rawType);
        if (!ALLOWED_DATA_TYPES.contains(normType)) {
            throw new ValidationException(
                    messageHelper.getMessage("preservationCriteria.validation.dataType.invalid", rawType));
        }
        String goodsClass = cellText(row, formatter, cols.classCol(), "");
        String goodsName = cellText(row, formatter, cols.goodsNameCol(), "");
        Goods rowGoods = requireGoodsInCategories(null, goodsName, requireGoodsCategoryIds(null, goodsClass));
        String unit = cellText(row, formatter, cols.unitCol(), "");
        requireMaxBytes(unit, 50, "preservationCriteria.validation.measureUnit.maxBytes");

        String statusRaw = cellText(row, formatter, cols.statusCol(), LABEL_ACTIVE);
        String desc = cellText(row, formatter, cols.descCol(), "");
        requireMaxBytes(desc, 1000, "preservationCriteria.validation.description.maxBytes");

        // Loại chỉ tiêu / Loại kiểm tra: nhận mã hoặc tên. Loại chỉ tiêu: cột không có trong file thì giữ nguyên
        // giá trị cũ. Loại kiểm tra BẮT BUỘC (chi_tieu_so_bq.md) — thiếu cột hoặc ô trống đều báo lỗi dòng.
        // Văn bản pháp lý không nhập từ file — luôn tự điền theo hàng đã chọn.
        String indicatorCode = cols.indicatorCol() != null
                ? resolveDomainCode(INDICATOR_TYPE_DOMAINS, SheetLegacyCodes.Indicator.ALIAS, cellText(row, formatter, cols.indicatorCol(), ""),
                        MSG_INDICATOR_TYPE_INVALID)
                : null;
        String checkCode = cols.checkCol() != null
                ? resolveDomainCode(CHECK_TYPE_DOMAINS, SheetLegacyCodes.StorageCheck.ALIAS, cellText(row, formatter, cols.checkCol(), ""),
                        MSG_CHECK_TYPE_INVALID)
                : null;
        if (checkCode == null) {
            throw new ValidationException(
                    messageHelper.getMessage("preservationCriteria.validation.checkType.required"));
        }

        String reqStr = cellText(row, formatter, cols.reqCol(), "0");
        String sysStr = cellText(row, formatter, cols.sysCol(), "0");

        if (!seenCodesInFile.add(code)) {
            throw new ValidationException(messageHelper.getMessage("preservationCriteria.import.code.duplicateInFile", code));
        }

        createImportedCriteria(new ImportedCriteria(code, name, normType,
                rowGoods.getGoodsCategoryId(), rowGoods.getGoodsId(), cols.indicatorCol() != null, indicatorCode,
                checkCode, unit, desc, isTruthy(reqStr) ? 1 : 0, isTruthy(sysStr) ? 1 : 0,
                parseImportStatus(statusRaw)));
    }

    /**
     * Cột Trạng thái của file: chứa "chưa"/"chua" hoặc "3" → 3 (Chưa hiệu lực); chứa "hết"/"het" hoặc "0" → 0 (Hết hiệu
     * lực); còn lại → 1. Kiểm "chưa" trước để file xuất nhập lại không biến Chưa hiệu lực thành Hiệu lực.
     */
    private static int parseImportStatus(String statusRaw) {
        String statusLower = statusRaw.toLowerCase();
        if (statusLower.contains("chưa") || statusLower.contains("chua") || "3".equals(statusRaw.trim())) {
            return SheetLegacyCodes.CatStatus.NOT_YET_EFFECTIVE;
        }
        return statusLower.contains("hết") || statusLower.contains("het") || "0".equals(statusRaw) ? 0 : 1;
    }

    /**
     * Ghi một dòng đã hợp lệ thành bản ghi mới. Trùng Mã chỉ tiêu đã có (kể cả Hết hiệu lực) → dòng lỗi, không ghi đè
     * bản ghi cũ (chi_tieu_so_bq.md, nút Nhập từ file).
     */
    private void createImportedCriteria(ImportedCriteria in) {
        String code = in.code();
        // Bỏ enforce data-scope: bản ghi của user khác không thấy được thì sẽ INSERT trùng (CLAUDE.md §16b).
        if (DataScopeContext.runUnscoped(() -> repo.findByCriteriaCode(code)).isPresent()) {
            throw new ValidationException(
                    messageHelper.getMessage(MSG_CODE_DUPLICATE, code));
        }

        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());
        String username = CoreUtils.getUsername();
        PreservationCriteria entity = PreservationCriteria.builder()
                .criteriaCode(code)
                .createdAt(now)
                .createdBy(username)
                .build();

        entity.setCriteriaName(in.name());
        entity.setGoodsCategoryId(in.goodsCategoryId());
        entity.setGoodsId(in.goodsId());
        if (in.hasIndicatorColumn()) {
            entity.setIndicatorType(in.indicatorCode());
        }
        entity.setCheckType(in.checkCode());
        entity.setRegulationTypeId(resolveRegulationTypeId(in.goodsId()));
        entity.setDataType(in.dataType());
        entity.setMeasureUnit(in.unit());
        entity.setDescription(in.description());
        entity.setIsRequired(in.required());
        entity.setIsSystem(in.system());
        entity.setStatus(in.status());
        entity.setUpdatedAt(now);
        entity.setUpdatedBy(username);

        repo.save(entity);
    }

    /** Có lỗi hệ thống → rollback cả giao dịch và sửa log các dòng đã hợp lệ thành "không được nhập". */
    private void markImportRolledBack(ImportStats stats) {
        org.springframework.transaction.interceptor.TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
        for (Cell[] cells : stats.successCells) {
            cells[0].setCellValue(messageHelper.getMessage("preservationCriteria.import.status.rowNotImported"));
            cells[1].setCellValue(messageHelper.getMessage("preservationCriteria.import.row.rolledBack"));
        }
        stats.created = 0;
        stats.updated = 0;
    }

    private String findColKey(Map<String, Integer> colMap, String... aliases) {
        for (String a : aliases) {
            if (colMap.containsKey(a.toLowerCase()))
                return a.toLowerCase();
        }
        return null;
    }

    private Integer findColIndex(Map<String, Integer> colMap, String... aliases) {
        for (String a : aliases) {
            Integer idx = colMap.get(a.toLowerCase());
            if (idx != null)
                return idx;
        }
        return null;
    }

    private boolean isTruthy(String str) {
        if (str == null)
            return false;
        String s = str.trim().toLowerCase();
        return "1".equals(s) || "true".equals(s) || "có".equals(s) || "yes".equals(s);
    }

    @Override
    public byte[] exportToExcel(List<PreservationCriteriaDto> listData) {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Chi_tieu_so_BQ");

            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setColor(IndexedColors.WHITE.getIndex());

            CellStyle headerCellStyle = workbook.createCellStyle();
            headerCellStyle.setFont(headerFont);
            headerCellStyle.setFillForegroundColor(IndexedColors.DARK_RED.getIndex());
            headerCellStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            headerCellStyle.setAlignment(HorizontalAlignment.CENTER);
            headerCellStyle.setVerticalAlignment(VerticalAlignment.CENTER);

            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < EXPORT_HEADERS.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(EXPORT_HEADERS[i]);
                cell.setCellStyle(headerCellStyle);
            }

            int rowIdx = 1;
            for (PreservationCriteriaDto dto : listData) {
                writeExportRow(sheet.createRow(rowIdx++), dto);
            }

            for (int i = 0; i < EXPORT_HEADERS.length; i++) {
                sheet.autoSizeColumn(i);
            }

            workbook.write(out);
            return out.toByteArray();
        } catch (Exception ex) {
            log.error("Lỗi khi xuất file Excel: ", ex);
            throw new ValidationException("Lỗi xuất Excel: " + ex.getMessage());
        }
    }

    private static void writeExportRow(Row row, PreservationCriteriaDto dto) {
        writeCells(row,
                orEmpty(dto.getCriteriaCode()),
                orEmpty(dto.getCriteriaName()),
                orEmpty(dto.getGoodsClassName()),
                orEmpty(dto.getGoodsName()),
                orEmpty(dto.getCheckTypeName()),
                orEmpty(dto.getIndicatorTypeName()),
                orEmpty(dto.getRegulationName()),
                formatDataType(dto.getDataType()),
                formatExportValues(dto.getValues()),
                orEmpty(dto.getMeasureUnit()),
                dto.getUpdatedAt() != null ? dto.getUpdatedAt().format(EXPORT_DATE_TIME) : "",
                orEmpty(dto.getUpdatedBy()),
                SheetLegacyCodes.CatStatus.label(dto.getStatus()),
                orEmpty(dto.getDescription()),
                toFlag(dto.getIsRequired()) == 1 ? "Có" : LABEL_NO,
                toFlag(dto.getIsSystem()) == 1 ? "Có" : LABEL_NO);
    }

    /** Ghi lần lượt các giá trị vào ô 0..n — thứ tự phải khớp {@link #EXPORT_HEADERS}. */
    private static void writeCells(Row row, String... values) {
        for (int i = 0; i < values.length; i++) {
            row.createCell(i).setCellValue(values[i]);
        }
    }

    /** Cột Giá trị: "Mã: Giá trị; Mã: Giá trị" theo thứ tự sắp xếp; bỏ giá trị đã Hết hiệu lực. */
    private static String formatExportValues(List<PreservationCriteriaValueDto> values) {
        if (values == null || values.isEmpty()) {
            return "";
        }
        return values.stream()
                .filter(v -> v.getStatus() == null || v.getStatus() == 1)
                .sorted(Comparator.comparing(PreservationCriteriaValueDto::getSortOrder,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .map(v -> orEmpty(v.getValueCode()) + ": " + orEmpty(v.getValueLabel()))
                .collect(Collectors.joining("; "));
    }

    private static String orEmpty(String value) {
        return value != null ? value : "";
    }

    @Override
    public byte[] generateTemplateExcel() {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Mau_nhap");

            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setColor(IndexedColors.WHITE.getIndex());

            CellStyle headerCellStyle = workbook.createCellStyle();
            headerCellStyle.setFont(headerFont);
            headerCellStyle.setFillForegroundColor(IndexedColors.DARK_RED.getIndex());
            headerCellStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            headerCellStyle.setAlignment(HorizontalAlignment.CENTER);
            headerCellStyle.setVerticalAlignment(VerticalAlignment.CENTER);

            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < EXPORT_HEADERS.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(EXPORT_HEADERS[i]);
                cell.setCellStyle(headerCellStyle);
            }

            // chi_tieu_so_bq.md: file mẫu chỉ có 1 dòng tiêu đề (các cột như file xuất), không kèm dòng ví dụ.

            for (int i = 0; i < EXPORT_HEADERS.length; i++) {
                sheet.autoSizeColumn(i);
            }

            workbook.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            log.error("Lỗi tạo file Excel mẫu: ", e);
            throw new ValidationException("Lỗi tạo file mẫu: " + e.getMessage());
        }
    }

    private void validateCommon(PreservationCriteriaDto dto) {
        // Not Null tính cả chuỗi chỉ có khoảng trắng (chi_tieu_so_bq.md): isNullOrEmpty cho "   " đi qua nên dùng isNullOrBlank.
        if (ValidationUtils.isNullOrBlank(dto.getCriteriaCode())) {
            throw new ValidationException(messageHelper.getMessage("preservationCriteria.validation.code.required"));
        }
        requireMaxBytes(dto.getCriteriaCode(), 50, MSG_CODE_MAX_BYTES);
        if (ValidationUtils.isNullOrBlank(dto.getCriteriaName())) {
            throw new ValidationException(messageHelper.getMessage("preservationCriteria.validation.name.required"));
        }
        requireMaxBytes(dto.getCriteriaName(), 100, "preservationCriteria.validation.name.maxBytes");
        if (ValidationUtils.isNullOrBlank(dto.getDataType())) {
            throw new ValidationException(
                    messageHelper.getMessage("preservationCriteria.validation.dataType.required"));
        }
        String normDataType = normalizeDataType(dto.getDataType());
        if (!ALLOWED_DATA_TYPES.contains(normDataType)) {
            throw new ValidationException(
                    messageHelper.getMessage("preservationCriteria.validation.dataType.invalid", dto.getDataType()));
        }
        requireMaxBytes(dto.getMeasureUnit(), 50, "preservationCriteria.validation.measureUnit.maxBytes");
        requireMaxBytes(dto.getDescription(), 1000, "preservationCriteria.validation.description.maxBytes");
        // Loại kiểm tra bắt buộc (chi_tieu_so_bq.md); giá trị phải có trong danh mục dùng chung
        if (ValidationUtils.isNullOrBlank(dto.getCheckType())) {
            throw new ValidationException(
                    messageHelper.getMessage("preservationCriteria.validation.checkType.required"));
        }
    }

    /**
     * Cột VARCHAR2 của bảng này tính theo BYTE (NLS_LENGTH_SEMANTICS = BYTE, AL32UTF8): chữ có dấu chiếm 2-3 byte,
     * nên kiểm theo số ký tự vẫn lọt chuỗi vượt cột và INSERT nổ ORA-12899 (500). Kiểm đúng đơn vị của cột.
     */
    private static int utf8Bytes(String value) {
        return value == null ? 0 : value.getBytes(StandardCharsets.UTF_8).length;
    }

    private void requireMaxBytes(String value, int maxBytes, String messageKey) {
        if (value != null && utf8Bytes(value.trim()) > maxBytes) {
            throw new ValidationException(messageHelper.getMessage(messageKey, maxBytes));
        }
    }

    private void validateValues(List<PreservationCriteriaValueDto> valueDtos) {
        if (CollectionUtils.isEmpty(valueDtos))
            return;
        Set<String> seenCodes = new HashSet<>();
        for (PreservationCriteriaValueDto v : valueDtos) {
            if (ValidationUtils.isNullOrBlank(v.getValueCode())) {
                throw new ValidationException("Mã giá trị không được để trống");
            }
            if (ValidationUtils.isNullOrBlank(v.getValueLabel())) {
                throw new ValidationException("Tên giá trị không được để trống");
            }
            requireMaxBytes(v.getValueCode(), 100, "preservationCriteria.validation.value.maxBytes");
            requireMaxBytes(v.getValueLabel(), 100, "preservationCriteria.validation.value.maxBytes");
            String codeUpper = v.getValueCode().trim().toUpperCase();
            if (!seenCodes.add(codeUpper)) {
                throw new ValidationException("Mã giá trị bị trùng lặp: " + v.getValueCode());
            }
        }
    }
}
