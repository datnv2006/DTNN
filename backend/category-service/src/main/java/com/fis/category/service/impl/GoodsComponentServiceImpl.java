package com.fis.category.service.impl;

import com.business.common.service.support.EquipmentGoodsCategories;
import com.business.common.service.support.SheetLegacyCodes;
import com.fis.category.constants.AppConstants;
import com.fis.category.dto.GoodsComponentDto;
import com.fis.category.dto.GoodsComponentImportResultDto;
import com.fis.category.dto.GoodsComponentTreeNode;
import com.fis.category.entity.Goods;
import com.fis.category.entity.GoodsCategory;
import com.fis.category.entity.GoodsComponent;
import com.fis.category.model.mapper.GoodsComponentMapper;
import com.fis.category.model.request.GoodsComponentFilterRequest;
import com.fis.category.repository.GoodsCategoryRepository;
import com.fis.category.repository.GoodsComponentRepository;
import com.fis.category.repository.GoodsRepository;
import com.fis.category.service.GoodsComponentService;
import com.fis.category.specification.GoodsComponentSpecification;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.core.helper.MessageHelper;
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
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class GoodsComponentServiceImpl extends BaseServiceImpl<GoodsComponent, Long, GoodsComponentRepository>
        implements GoodsComponentService {

    private static final int MAX_CODE_LENGTH = 50;
    private static final int MAX_NAME_LENGTH = 200;
    private static final int MAX_IMPORT_ERRORS = 20;
    private static final String MSG_NOT_FOUND = "goodsComponent.notFound";

    private final MessageHelper messageHelper;
    private final GoodsComponentMapper mapper;
    private final GoodsRepository goodsRepository;
    private final GoodsCategoryRepository goodsCategoryRepository;
    private final EquipmentGoodsCategories equipmentGoodsCategories;
    private final GoodsComponentExcelService excelService;

    /** Loại hàng thiết bị / vật tư đang hiệu lực — mã lấy từ AP_DOMAIN EQUIPMENT_GOODS_CATEGORY (chưa khai ⇒ rỗng). */
    private List<GoodsCategory> equipmentCategories() {
        return goodsCategoryRepository.findActiveByUpperCodesOrEmpty(equipmentGoodsCategories.codeList());
    }

    // ------------------------------------------------------------------ cây

    @Override
    @Transactional(readOnly = true)
    public List<GoodsComponentTreeNode> getTree(String type) {
        String componentType = requireType(type);
        log.info("Bắt đầu lấy cây hàng hóa vật tư cho bộ phận/phụ kiện: type={}", componentType);
        List<GoodsCategory> categories = equipmentCategories();
        List<GoodsComponentTreeNode> roots = new ArrayList<>();
        if (categories.isEmpty()) {
            return roots;
        }
        Map<Long, Long> ownCount = repo.countByGoods(componentType).stream()
                .collect(Collectors.toMap(GoodsComponentRepository.GoodsCountRow::getGoodsId,
                        GoodsComponentRepository.GoodsCountRow::getTotal, Long::sum));
        List<Goods> allGoods = goodsRepository.findAllByGoodsCategoryIdInOrderBySortOrderAscGoodsIdAsc(
                categories.stream().map(GoodsCategory::getId).toList()).stream()
                .filter(g -> !Objects.equals(g.getStatus(), 0))
                .toList();
        Map<Long, GoodsComponentTreeNode> nodeByGoodsId = new LinkedHashMap<>();
        for (Goods g : allGoods) {
            nodeByGoodsId.put(g.getGoodsId(), GoodsComponentTreeNode.builder()
                    .id(g.getGoodsId()).nodeType(GoodsComponentTreeNode.GOODS)
                    .code(g.getGoodsCode()).name(g.getGoodsName())
                    .count(ownCount.getOrDefault(g.getGoodsId(), 0L)).build());
        }
        Map<Long, List<GoodsComponentTreeNode>> rootsByCategory = new HashMap<>();
        for (Goods g : allGoods) {
            GoodsComponentTreeNode node = nodeByGoodsId.get(g.getGoodsId());
            if (g.getParentId() == null) {
                rootsByCategory.computeIfAbsent(g.getGoodsCategoryId(), k -> new ArrayList<>()).add(node);
                continue;
            }
            GoodsComponentTreeNode parent = nodeByGoodsId.get(g.getParentId());
            if (parent != null) { // cha ngừng hiệu lực / khác nhóm -> bỏ nhánh
                parent.getChildren().add(node);
                parent.setCount(parent.getCount() + node.getCount());
            }
        }
        for (GoodsCategory cat : categories) {
            List<GoodsComponentTreeNode> children = rootsByCategory.getOrDefault(cat.getId(), List.of());
            roots.add(GoodsComponentTreeNode.builder()
                    .id(cat.getId()).nodeType(GoodsComponentTreeNode.CATEGORY)
                    .code(cat.getCategoryCode()).name(cat.getCategoryName())
                    .count(children.stream().mapToLong(GoodsComponentTreeNode::getCount).sum())
                    .children(new ArrayList<>(children)).build());
        }
        return roots;
    }

    // ------------------------------------------------------------------ đọc

    @Override
    @Transactional(readOnly = true)
    public PageableResponse<GoodsComponentDto> search(SearchRequest<GoodsComponentFilterRequest> request) {
        GoodsComponentFilterRequest filter = request.getFilter() == null
                ? new GoodsComponentFilterRequest() : request.getFilter();
        String type = requireType(filter.getComponentType());
        log.info("Bắt đầu tìm kiếm bộ phận/phụ kiện: filter={}", filter);
        Specification<GoodsComponent> goodsScope = resolveGoodsScope(filter)
                .map(GoodsComponentSpecification::inGoodsIds)
                .orElse((root, query, cb) -> cb.conjunction());
        Specification<GoodsComponent> spec = GoodsComponentSpecification.hasType(type)
                .and(goodsScope)
                .and(GoodsComponentSpecification.hasStatus(filter.getStatus()))
                .and(GoodsComponentSpecification.hasKeyword(filter.getKeyword()))
                .and(GoodsComponentSpecification.updatedFrom(filter.getUpdatedFrom()))
                .and(GoodsComponentSpecification.updatedTo(filter.getUpdatedTo()));
        int page = request.getPagination() == null ? 0 : Math.max(0, request.getPagination().getPage() - 1);
        int size = request.getPagination() == null ? 10 : request.getPagination().getSize();
        Sort sort = CollectionUtils.isEmpty(request.getSorts())
                ? Sort.by(Sort.Direction.ASC, "code", "componentId")
                : JpaOrderUtils.buildSort(request.getSorts());
        Page<GoodsComponent> result = repo.findAll(spec, PageRequest.of(page, size, sort));
        List<GoodsComponentDto> content = enrich(mapper.toDtos(result.getContent()));
        log.info("Tìm kiếm bộ phận/phụ kiện thành công: total={}", result.getTotalElements());
        return PageableResponse.<GoodsComponentDto>builder()
                .content(content)
                .pageNumber(result.getNumber()).totalPages(result.getTotalPages())
                .totalElements(result.getTotalElements()).pageSize(result.getSize())
                .numberOfElements(result.getNumberOfElements()).build();
    }

    @Override
    @Transactional(readOnly = true)
    public GoodsComponentDto getById(Long id) {
        GoodsComponent entity = repo.findById(id)
                .orElseThrow(() -> new ValidationException(messageHelper.getMessage(MSG_NOT_FOUND)));
        return enrich(List.of(mapper.toDto(entity))).get(0);
    }

    // ------------------------------------------------------------------ ghi

    @Override
    public GoodsComponentDto create(GoodsComponentDto dto) {
        log.info("Bắt đầu thêm mới bộ phận/phụ kiện: type={}, code={}", dto.getComponentType(), dto.getCode());
        String type = requireType(dto.getComponentType());
        requireVtGoods(dto.getGoodsId());
        String code = validateCode(dto.getCode());
        String name = validateName(dto.getName());
        if (Boolean.TRUE.equals(DataScopeContext.runUnscoped(
                () -> repo.existsByComponentTypeAndCodeIgnoreCase(type, code)))) {
            throw new ValidationException(messageHelper.getMessage("goodsComponent.validation.code.duplicate", code));
        }
        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());
        String user = CoreUtils.getUsername();
        GoodsComponent saved = repo.save(GoodsComponent.builder()
                .componentType(type).goodsId(dto.getGoodsId()).code(code).name(name)
                .status(1) // thêm mới luôn Hiệu lực, không nhận từ client
                .createdBy(user).createdAt(now).updatedBy(user).updatedAt(now).build());
        log.info("Thêm mới bộ phận/phụ kiện thành công: id={}, code={}", saved.getComponentId(), saved.getCode());
        return enrich(List.of(mapper.toDto(saved))).get(0);
    }

    @Override
    public GoodsComponentDto update(GoodsComponentDto dto) {
        log.info("Bắt đầu cập nhật bộ phận/phụ kiện: id={}", dto.getId());
        if (dto.getId() == null) {
            throw new ValidationException(messageHelper.getMessage("goodsComponent.validation.id.required"));
        }
        GoodsComponent existing = repo.findById(dto.getId())
                .orElseThrow(() -> new ValidationException(messageHelper.getMessage(MSG_NOT_FOUND)));
        // Chỉ Hết hiệu lực (0) bị khóa; Chưa hiệu lực (3, sheet BA) sửa được như Hiệu lực.
        if (!SheetLegacyCodes.CatStatus.isEditable(existing.getStatus())) {
            throw new ValidationException(messageHelper.getMessage("goodsComponent.update.inactive"));
        }
        // Mã, loại và hàng hóa bị khóa sau khi lưu; trạng thái do thao tác Xóa quyết định.
        if (dto.getCode() != null && !existing.getCode().equals(dto.getCode().trim())) {
            throw new ValidationException(messageHelper.getMessage("goodsComponent.validation.code.immutable"));
        }
        if ((dto.getComponentType() != null && !existing.getComponentType().equals(dto.getComponentType()))
                || (dto.getGoodsId() != null && !existing.getGoodsId().equals(dto.getGoodsId()))) {
            throw new ValidationException(messageHelper.getMessage("goodsComponent.validation.scope.immutable"));
        }
        existing.setName(validateName(dto.getName()));
        existing.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        existing.setUpdatedBy(CoreUtils.getUsername());
        GoodsComponent saved = repo.save(existing);
        log.info("Cập nhật bộ phận/phụ kiện thành công: id={}, code={}", saved.getComponentId(), saved.getCode());
        return enrich(List.of(mapper.toDto(saved))).get(0);
    }

    @Override
    public void delete(Long id) {
        log.info("Bắt đầu xóa bộ phận/phụ kiện: id={}", id);
        GoodsComponent existing = repo.findById(id)
                .orElseThrow(() -> new ValidationException(messageHelper.getMessage(MSG_NOT_FOUND)));
        if (!SheetLegacyCodes.CatStatus.isEditable(existing.getStatus())) {
            throw new ValidationException(messageHelper.getMessage("goodsComponent.delete.alreadyInactive"));
        }
        existing.setStatus(0);
        existing.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        existing.setUpdatedBy(CoreUtils.getUsername());
        repo.save(existing);
        log.info("Xóa bộ phận/phụ kiện thành công: id={}, code={}", existing.getComponentId(), existing.getCode());
    }

    // ------------------------------------------------------------------ Excel

    @Override
    @Transactional(readOnly = true)
    public byte[] downloadImportTemplate(String type) {
        requireType(type);
        return excelService.buildTemplate(new ArrayList<>(loadVtGoods().values()));
    }

    @Override
    public GoodsComponentImportResultDto importExcel(String type, MultipartFile file) {
        String componentType = requireType(type);
        log.info("Bắt đầu nhập bộ phận/phụ kiện từ Excel: type={}", componentType);
        requireExcelFile(file);
        GoodsComponentExcelService.ParsedFile parsed = excelService.read(file);
        if (!parsed.headerErrors().isEmpty()) {
            return importResult(0, 0, 1, parsed.headerErrors());
        }
        if (parsed.rows().isEmpty()) {
            return importResult(0, 0, 1, List.of(messageHelper.getMessage("goodsComponent.import.noData")));
        }

        Map<String, Goods> goodsByCode = loadVtGoods();
        Set<String> existingCodes = new HashSet<>(DataScopeContext.runUnscoped(
                () -> repo.findUpperCodesByType(componentType)));
        Map<String, Integer> firstLineByCode = new HashMap<>();
        List<String> errors = new ArrayList<>();
        List<GoodsComponent> toSave = new ArrayList<>();
        int errorRows = 0;
        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());
        String user = CoreUtils.getUsername();

        for (GoodsComponentExcelService.DataRow row : parsed.rows()) {
            RowCheck check = checkImportRow(row, goodsByCode, existingCodes, firstLineByCode);
            if (!check.errors().isEmpty()) {
                errorRows++;
                errors.addAll(check.errors());
                continue;
            }
            toSave.add(GoodsComponent.builder()
                    .componentType(componentType).goodsId(check.goods().getGoodsId())
                    .code(row.code()).name(row.name()).status(1)
                    .createdBy(user).createdAt(now).updatedBy(user).updatedAt(now).build());
        }

        if (errorRows > 0) {
            log.warn("Nhập bộ phận/phụ kiện bị từ chối: totalRows={}, errorRows={}", parsed.rows().size(), errorRows);
            return importResult(parsed.rows().size(), 0, errorRows, errors);
        }
        repo.saveAll(toSave);
        log.info("Nhập bộ phận/phụ kiện từ Excel thành công: type={}, rows={}", componentType, toSave.size());
        return importResult(parsed.rows().size(), toSave.size(), 0, List.of());
    }

    /** File phải có và là .xlsx/.xls. */
    private void requireExcelFile(MultipartFile file) {
        String fileName = file == null ? null : file.getOriginalFilename();
        String lower = fileName == null ? "" : fileName.toLowerCase(Locale.ROOT);
        if (file == null || file.isEmpty() || !(lower.endsWith(".xlsx") || lower.endsWith(".xls"))) {
            throw new ValidationException(messageHelper.getMessage("goodsComponent.import.invalidFile"));
        }
    }

    /** Kết quả kiểm một dòng import: hàng hóa tra được (chỉ dùng khi không có lỗi) và danh sách lỗi của dòng. */
    private record RowCheck(Goods goods, List<String> errors) {
    }

    private RowCheck checkImportRow(GoodsComponentExcelService.DataRow row, Map<String, Goods> goodsByCode,
                                    Set<String> existingCodes, Map<String, Integer> firstLineByCode) {
        List<String> errors = new ArrayList<>();
        Goods goods = checkGoodsCode(row, goodsByCode, errors);
        checkComponentCode(row, existingCodes, firstLineByCode, errors);
        checkComponentName(row, errors);
        return new RowCheck(goods, errors);
    }

    private Goods checkGoodsCode(GoodsComponentExcelService.DataRow row, Map<String, Goods> goodsByCode,
                                 List<String> errors) {
        if (row.goodsCode().isEmpty()) {
            errors.add(messageHelper.getMessage("goodsComponent.import.row.goodsCode.required", row.line()));
            return null;
        }
        Goods goods = goodsByCode.get(row.goodsCode().toUpperCase(Locale.ROOT));
        if (goods == null) {
            errors.add(messageHelper.getMessage("goodsComponent.import.row.goodsCode.notFound",
                    row.line(), row.goodsCode()));
        }
        return goods;
    }

    private void checkComponentCode(GoodsComponentExcelService.DataRow row, Set<String> existingCodes,
                                    Map<String, Integer> firstLineByCode, List<String> errors) {
        if (row.code().isEmpty()) {
            errors.add(messageHelper.getMessage("goodsComponent.import.row.code.required", row.line()));
            return;
        }
        if (row.code().length() > MAX_CODE_LENGTH) {
            errors.add(messageHelper.getMessage("goodsComponent.import.row.code.tooLong", row.line()));
            return;
        }
        String codeKey = row.code().toUpperCase(Locale.ROOT);
        Integer firstLine = firstLineByCode.putIfAbsent(codeKey, row.line());
        if (firstLine != null) {
            errors.add(messageHelper.getMessage("goodsComponent.import.row.code.duplicateInFile",
                    row.line(), row.code(), firstLine));
        } else if (existingCodes.contains(codeKey)) {
            errors.add(messageHelper.getMessage("goodsComponent.import.row.code.exists", row.line(), row.code()));
        }
    }

    private void checkComponentName(GoodsComponentExcelService.DataRow row, List<String> errors) {
        if (row.name().isEmpty()) {
            errors.add(messageHelper.getMessage("goodsComponent.import.row.name.required", row.line()));
        } else if (row.name().length() > MAX_NAME_LENGTH) {
            errors.add(messageHelper.getMessage("goodsComponent.import.row.name.tooLong", row.line()));
        }
    }

    // ------------------------------------------------------------------ helper

    private GoodsComponentImportResultDto importResult(int total, int ok, int errorRows, List<String> errors) {
        return GoodsComponentImportResultDto.builder().totalRows(total).successRows(ok).errorRows(errorRows)
                .errors(new ArrayList<>(errors.size() > MAX_IMPORT_ERRORS ? errors.subList(0, MAX_IMPORT_ERRORS) : errors))
                .build();
    }

    /** Hàng hóa của các loại hàng nhóm VT, khóa theo mã HOA — chính là tập nút của cây. */
    private Map<String, Goods> loadVtGoods() {
        List<Long> categoryIds = equipmentCategories().stream()
                .map(GoodsCategory::getId).toList();
        if (categoryIds.isEmpty()) {
            return new LinkedHashMap<>();
        }
        return goodsRepository.findAllByGoodsCategoryIdInOrderBySortOrderAscGoodsIdAsc(categoryIds).stream()
                .filter(g -> !Objects.equals(g.getStatus(), 0) && g.getGoodsCode() != null)
                .collect(Collectors.toMap(g -> g.getGoodsCode().toUpperCase(Locale.ROOT), Function.identity(),
                        (a, b) -> a, LinkedHashMap::new));
    }

    /**
     * Tập GOODS_ID cần lọc: nút được chọn + nút con; hoặc cả loại hàng. {@code Optional.empty()} = không giới hạn
     * (khác tập RỖNG = không hàng hóa nào khớp, kết quả rỗng) — vì vậy không trả null/tập rỗng thay cho "không giới hạn".
     */
    private Optional<Set<Long>> resolveGoodsScope(GoodsComponentFilterRequest filter) {
        if (filter.getGoodsId() != null) {
            Set<Long> ids = new LinkedHashSet<>();
            ids.add(filter.getGoodsId());
            goodsRepository.findAllByParentIdOrderBySortOrderAscGoodsIdAsc(filter.getGoodsId())
                    .forEach(g -> ids.add(g.getGoodsId()));
            return Optional.of(ids);
        }
        if (filter.getGoodsCategoryId() != null) {
            return Optional.of(new LinkedHashSet<>(goodsRepository.findIdsByGoodsCategoryId(filter.getGoodsCategoryId())));
        }
        return Optional.empty();
    }

    private Goods requireVtGoods(Long goodsId) {
        if (goodsId == null) {
            throw new ValidationException(messageHelper.getMessage("goodsComponent.validation.goods.required"));
        }
        Goods goods = goodsRepository.findById(goodsId).orElse(null);
        boolean valid = goods != null && !Objects.equals(goods.getStatus(), 0)
                && equipmentCategories().stream()
                .anyMatch(c -> Objects.equals(c.getId(), goods.getGoodsCategoryId()));
        if (!valid) {
            throw new ValidationException(messageHelper.getMessage("goodsComponent.validation.goods.invalid"));
        }
        return goods;
    }

    private String requireType(String type) {
        String t = type == null ? "" : type.trim().toUpperCase(Locale.ROOT);
        if (!AppConstants.ComponentType.ACCESSORY.equals(t) && !AppConstants.ComponentType.PART.equals(t)) {
            throw new ValidationException(messageHelper.getMessage("goodsComponent.validation.type.invalid"));
        }
        return t;
    }

    private String validateCode(String code) {
        String c = code == null ? "" : code.trim();
        if (c.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("goodsComponent.validation.code.required"));
        }
        if (c.length() > MAX_CODE_LENGTH) {
            throw new ValidationException(messageHelper.getMessage("goodsComponent.validation.code.tooLong",
                    MAX_CODE_LENGTH));
        }
        return c;
    }

    private String validateName(String name) {
        String n = name == null ? "" : name.trim();
        if (n.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("goodsComponent.validation.name.required"));
        }
        if (n.length() > MAX_NAME_LENGTH) {
            throw new ValidationException(messageHelper.getMessage("goodsComponent.validation.name.tooLong",
                    MAX_NAME_LENGTH));
        }
        return n;
    }

    /** Bổ sung mã/tên hàng hóa (chỉ đọc) bằng 1 truy vấn cho cả trang. */
    private List<GoodsComponentDto> enrich(List<GoodsComponentDto> dtos) {
        Set<Long> ids = dtos.stream().map(GoodsComponentDto::getGoodsId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return dtos;
        }
        Map<Long, Goods> goodsById = goodsRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Goods::getGoodsId, Function.identity(), (a, b) -> a));
        dtos.forEach(d -> {
            Goods g = goodsById.get(d.getGoodsId());
            if (g != null) {
                d.setGoodsCode(g.getGoodsCode());
                d.setGoodsName(g.getGoodsName());
            }
        });
        return dtos;
    }
}
