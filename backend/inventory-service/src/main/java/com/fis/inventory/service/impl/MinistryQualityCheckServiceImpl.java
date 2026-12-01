package com.fis.inventory.service.impl;

import com.fis.common.constants.ZoneIdConstants;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.core.exception.NotFoundException;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.data.util.JpaOrderUtils;
import com.fis.datapermission.context.DataScopeContext;
import com.fis.inventory.dto.MinistryQualityCheckAttachmentDto;
import com.fis.inventory.dto.MinistryQualityCheckDto;
import com.fis.inventory.dto.MinistryQualityCheckImportResultDto;
import com.fis.inventory.entity.Goods;
import com.fis.inventory.entity.GoodsCategory;
import com.fis.inventory.entity.GoodsCategoryMinistry;
import com.fis.inventory.entity.MinistryQualityCheck;
import com.fis.inventory.entity.Warehouse;
import com.fis.inventory.model.mapper.MinistryQualityCheckMapper;
import com.fis.inventory.model.repo.MinistryNameProjection;
import com.fis.inventory.model.repo.UomNameProjection;
import com.fis.inventory.model.request.DocumentReq;
import com.fis.inventory.model.request.MinistryQualityCheckFilterRequest;
import com.fis.inventory.model.response.DocumentFileRes;
import com.fis.inventory.model.response.DocumentRes;
import com.fis.inventory.model.response.MinistryQualityCheckImportOutcome;
import com.fis.inventory.repository.GoodsCategoryMinistryRepository;
import com.fis.inventory.repository.GoodsCategoryRepository;
import com.fis.inventory.repository.GoodsRepository;
import com.fis.inventory.repository.MinistryQualityCheckRepository;
import com.fis.inventory.repository.WarehouseRepository;
import com.fis.inventory.service.DocumentService;
import com.fis.inventory.service.MinistryQualityCheckService;
import com.fis.inventory.specification.MinistryQualityCheckSpecification;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.CollectionUtils;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** Tìm kiếm phân trang kết quả kiểm tra chất lượng hàng DTQG của bộ, ngành. */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class MinistryQualityCheckServiceImpl implements MinistryQualityCheckService {

    private static final String CHECK_ID = "checkId";
    private static final String MSG = "ministryQualityCheck";
    private static final String DOCUMENT_OBJECT_TYPE = "MINISTRY_QUALITY_CHECK";
    private static final String DOCUMENT_TYPE = "MINISTRY_QUALITY_CHECK";
    private static final String LINK_ROLE_ATTACHMENT = "ATTACHMENT";
    private static final String GOODS_SCOPE_MINISTRY = "BO_NGANH";
    private static final int ACTIVE = 1;
    private static final int DAYS_LIMIT = 7;
    private static final int MAX_WAREHOUSE_DEPTH = 10;
    private static final String RESULT_PASS = "PASS";
    private static final String RESULT_FAIL = "FAIL";
    private static final DateTimeFormatter EXCEL_DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter EXCEL_DATE_TIME_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

    private final MinistryQualityCheckRepository repository;
    private final MinistryQualityCheckMapper mapper;
    private final GoodsRepository goodsRepository;
    private final GoodsCategoryRepository goodsCategoryRepository;
    private final GoodsCategoryMinistryRepository goodsCategoryMinistryRepository;
    private final WarehouseRepository warehouseRepository;
    private final MessageHelper messageHelper;
    private final DocumentService documentService;
    private final MinistryQualityCheckExcelHelper excelHelper;
    private final PlatformTransactionManager transactionManager;

    @Override
    @Transactional(readOnly = true)
    public PageableResponse<MinistryQualityCheckDto> search(
            SearchRequest<MinistryQualityCheckFilterRequest> request) {
        MinistryQualityCheckFilterRequest filter = request.getFilter() != null
                ? request.getFilter()
                : new MinistryQualityCheckFilterRequest();
        log.info("Tìm kiếm kết quả kiểm tra chất lượng hàng DTQG của bộ, ngành: {}", filter);

        Specification<MinistryQualityCheck> specification = buildSpecification(filter);

        int page = 0;
        int size = 10;
        if (request.getPagination() != null) {
            // FE gửi page 1-based, còn Pageable dùng page 0-based.
            page = Math.max(0, request.getPagination().getPage() - 1);
            size = request.getPagination().getSize();
        }

        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, CHECK_ID));
        if (!CollectionUtils.isEmpty(request.getSorts())) {
            Sort sort = JpaOrderUtils.buildSort(request.getSorts())
                    .and(Sort.by(Sort.Direction.DESC, CHECK_ID));
            pageable = PageRequest.of(page, size, sort);
        }

        Page<MinistryQualityCheck> records = repository.findAll(specification, pageable);
        List<MinistryQualityCheckDto> content = mapper.toDtos(records.getContent());
        enrichSearchResults(content);
        log.info("Tìm kiếm kết quả kiểm tra chất lượng hàng DTQG thành công - tổng: {}",
                records.getTotalElements());
        return PageableResponse.<MinistryQualityCheckDto>builder()
                .content(content)
                .pageNumber(records.getNumber())
                .pageSize(records.getSize())
                .totalPages(records.getTotalPages())
                .totalElements(records.getTotalElements())
                .numberOfElements(records.getNumberOfElements())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] export(SearchRequest<MinistryQualityCheckFilterRequest> request) {
        MinistryQualityCheckFilterRequest filter = request == null || request.getFilter() == null
                ? new MinistryQualityCheckFilterRequest()
                : request.getFilter();
        List<MinistryQualityCheck> records = repository.findAll(
                buildSpecification(filter), Sort.by(Sort.Direction.DESC, CHECK_ID));
        List<MinistryQualityCheckDto> dtos = mapper.toDtos(records);
        enrichSearchResults(dtos);

        List<Long> goodsIds = records.stream()
                .map(MinistryQualityCheck::getGoodsId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        List<Long> warehouseIds = records.stream()
                .map(MinistryQualityCheck::getWarehouseId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        List<Long> categoryIds = dtos.stream()
                .map(MinistryQualityCheckDto::getGoodsCategoryId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, Goods> goodsById = new LinkedHashMap<>();
        goodsRepository.findByGoodsIdIn(goodsIds).forEach(goods -> goodsById.put(goods.getGoodsId(), goods));
        Map<Long, GoodsCategory> categoriesById = new LinkedHashMap<>();
        if (!categoryIds.isEmpty()) {
            goodsCategoryRepository.findByIdIn(categoryIds)
                    .forEach(category -> categoriesById.put(category.getId(), category));
        }
        Map<Long, Warehouse> warehousesById = new LinkedHashMap<>();
        if (!warehouseIds.isEmpty()) {
            warehouseRepository.findByIdIn(warehouseIds)
                    .forEach(warehouse -> warehousesById.put(warehouse.getId(), warehouse));
        }
        Map<String, String> inspectionNames = new LinkedHashMap<>();
        goodsCategoryMinistryRepository.findActiveInspectionKinds()
                .forEach(kind -> inspectionNames.put(normalizeCode(kind.getCode()), kind.getName()));

        List<MinistryQualityCheckExcelHelper.ExportRow> rows = new ArrayList<>(records.size());
        for (int index = 0; index < records.size(); index++) {
            MinistryQualityCheck record = records.get(index);
            MinistryQualityCheckDto dto = dtos.get(index);
            Goods goods = goodsById.get(record.getGoodsId());
            GoodsCategory category = categoriesById.get(dto.getGoodsCategoryId());
            Warehouse warehouse = warehousesById.get(record.getWarehouseId());
            String checkResult = RESULT_PASS.equalsIgnoreCase(record.getCheckResult())
                    ? "Đạt"
                    : RESULT_FAIL.equalsIgnoreCase(record.getCheckResult()) ? "Không đạt" : record.getCheckResult();
            rows.add(new MinistryQualityCheckExcelHelper.ExportRow(
                    dto.getMinistryCode(),
                    dto.getMinistryName(),
                    category == null ? null : category.getCategoryCode(),
                    dto.getGoodsCategoryName(),
                    goods == null ? null : goods.getGoodsCode(),
                    dto.getGoodsName(),
                    dto.getUom(),
                    warehouse == null ? null : warehouse.getCode(),
                    dto.getWarehouseName(),
                    record.getInspectionKind(),
                    inspectionNames.get(normalizeCode(record.getInspectionKind())),
                    record.getCheckDate() == null ? null : record.getCheckDate().format(EXCEL_DATE_FORMAT),
                    record.getInspectorName(),
                    record.getMinutesNo(),
                    checkResult,
                    record.getStatusDesc(),
                    record.getNote(),
                    record.getUpdatedBy(),
                    record.getUpdatedAt() == null ? null : record.getUpdatedAt().format(EXCEL_DATE_TIME_FORMAT)));
        }
        return excelHelper.export(rows);
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] importTemplate() {
        ReferenceData references = DataScopeContext.runUnscoped(this::loadReferenceData);
        return excelHelper.buildTemplate(references.sheets());
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public MinistryQualityCheckImportOutcome importFile(MultipartFile file) {
        List<MinistryQualityCheckExcelHelper.ImportRow> rows = excelHelper.read(file);
        ReferenceData references = DataScopeContext.runUnscoped(this::loadReferenceData);
        LocalDate today = LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
        LocalDateTime importedAt = LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
        String username = CoreUtils.getUsername();
        Set<String> seenFileMinutes = new HashSet<>();
        Map<Integer, String> errorsByLine = new LinkedHashMap<>();
        TransactionTemplate rowTransaction = new TransactionTemplate(transactionManager);
        rowTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        int imported = 0;

        for (MinistryQualityCheckExcelHelper.ImportRow row : rows) {
            MinistryNameProjection ministry = references.ministries().get(
                    normalizeCode(row.get(MinistryQualityCheckExcelHelper.Column.MINISTRY_CODE)));
            String minutesNo = row.get(MinistryQualityCheckExcelHelper.Column.MINUTES_NO).trim();
            boolean duplicateInFile = ministry != null && !minutesNo.isBlank()
                    && !seenFileMinutes.add(minutesKey(ministry.getCode(), minutesNo));
            ValidatedImportRow validated = validateImportRow(row, references, today, duplicateInFile);
            if (!validated.errors().isEmpty()) {
                errorsByLine.put(row.lineNumber(), String.join("; ", validated.errors()));
                continue;
            }

            MinistryQualityCheck entity = validated.entity();
            entity.setCreatedBy(username);
            entity.setCreatedAt(importedAt);
            entity.setUpdatedBy(username);
            entity.setUpdatedAt(importedAt);
            try {
                rowTransaction.execute(status -> repository.save(entity));
                imported++;
            } catch (RuntimeException e) {
                log.warn("Không thể lưu dòng {} của file import kiểm tra chất lượng", row.lineNumber(), e);
                errorsByLine.put(row.lineNumber(),
                        "Dòng " + row.lineNumber() + ": Không thể lưu dữ liệu kiểm tra chất lượng.");
            }
        }

        int errorCount = errorsByLine.size();
        String message = errorCount == 0
                ? String.format("Đã nhập %d/%d bản ghi.", imported, rows.size())
                : String.format("Đã nhập %d/%d bản ghi. %d dòng lỗi không được nhập — "
                        + "xem file \"kết quả nhập\" vừa tải về (cột Ghi chú lỗi).",
                        imported, rows.size(), errorCount);
        MinistryQualityCheckImportResultDto result = MinistryQualityCheckImportResultDto.builder()
                .imported(imported)
                .total(rows.size())
                .errorCount(errorCount)
                .message(message)
                .build();
        byte[] errorWorkbook = errorCount == 0 ? null : excelHelper.appendErrors(file, errorsByLine);
        return new MinistryQualityCheckImportOutcome(result, errorWorkbook);
    }

    private ValidatedImportRow validateImportRow(
            MinistryQualityCheckExcelHelper.ImportRow row,
            ReferenceData references,
            LocalDate today,
            boolean duplicateInFile) {
        int line = row.lineNumber();
        List<String> errors = new ArrayList<>();
        String ministryValue = row.get(MinistryQualityCheckExcelHelper.Column.MINISTRY_CODE).trim();
        String categoryValue = row.get(MinistryQualityCheckExcelHelper.Column.GOODS_CATEGORY_CODE).trim();
        String goodsValue = row.get(MinistryQualityCheckExcelHelper.Column.GOODS_CODE).trim();
        String warehouseValue = row.get(MinistryQualityCheckExcelHelper.Column.WAREHOUSE_CODE).trim();
        String inspectionValue = row.get(MinistryQualityCheckExcelHelper.Column.INSPECTION_KIND).trim();
        String inspector = row.get(MinistryQualityCheckExcelHelper.Column.INSPECTOR_NAME).trim();
        String minutesNo = row.get(MinistryQualityCheckExcelHelper.Column.MINUTES_NO).trim();
        String resultValue = row.get(MinistryQualityCheckExcelHelper.Column.CHECK_RESULT).trim();
        String statusDesc = row.get(MinistryQualityCheckExcelHelper.Column.STATUS_DESC).trim();
        String note = row.get(MinistryQualityCheckExcelHelper.Column.NOTE).trim();

        MinistryNameProjection ministry = references.ministries().get(normalizeCode(ministryValue));
        if (ministryValue.isBlank()) {
            errors.add("Dòng " + line + ": Thiếu Bộ/Ngành");
        } else if (ministry == null) {
            errors.add("Dòng " + line + ": Bộ/Ngành \"" + ministryValue
                    + "\" không hợp lệ (chỉ nhập Mã có trong danh sách).");
        }

        GoodsCategory category = ministry == null || categoryValue.isBlank()
                ? null
                : references.categories().get(new CategoryKey(
                        normalizeCode(ministry.getCode()), normalizeCode(categoryValue)));
        if (categoryValue.isBlank()) {
            errors.add("Dòng " + line + ": Thiếu Mã Danh mục hàng");
        } else if (ministry != null && category == null) {
            errors.add("Dòng " + line + ": Mã Danh mục hàng \"" + categoryValue
                    + "\" không hợp lệ hoặc không thuộc Bộ/Ngành \"" + ministryValue + "\".");
        }

        Goods goods = category == null || goodsValue.isBlank()
                ? null
                : references.goods().get(new GoodsKey(
                        normalizeCode(ministry.getCode()),
                        normalizeCode(category.getCategoryCode()),
                        normalizeCode(goodsValue)));
        if (goodsValue.isBlank()) {
            errors.add("Dòng " + line + ": Thiếu Mã hàng");
        } else if (category != null && goods == null) {
            errors.add("Dòng " + line + ": Mã hàng \"" + goodsValue
                    + "\" không hợp lệ hoặc không thuộc Danh mục hàng \"" + categoryValue + "\".");
        }

        Warehouse warehouse = ministry == null || warehouseValue.isBlank()
                ? null
                : references.warehouses().get(new WarehouseKey(
                        normalizeCode(ministry.getCode()), normalizeCode(warehouseValue)));
        if (warehouseValue.isBlank()) {
            errors.add("Dòng " + line + ": Thiếu Mã Kho dự trữ");
        } else if (ministry != null && warehouse == null) {
            errors.add("Dòng " + line + ": Mã Kho dự trữ \"" + warehouseValue
                    + "\" không hợp lệ hoặc không thuộc Bộ/Ngành \"" + ministryValue + "\".");
        }

        MinistryNameProjection inspectionKind =
                references.inspectionKinds().get(normalizeCode(inspectionValue));
        if (inspectionValue.isBlank()) {
            errors.add("Dòng " + line + ": Thiếu Loại kiểm tra chất lượng");
        } else if (inspectionKind == null) {
            String validCodes = references.inspectionKinds().values().stream()
                    .sorted(Comparator.comparing(MinistryNameProjection::getCode))
                    .map(kind -> kind.getCode() + " - " + kind.getName())
                    .collect(Collectors.joining(", "));
            errors.add("Dòng " + line + ": Loại kiểm tra chất lượng \"" + inspectionValue
                    + "\" không hợp lệ (các mã hợp lệ: " + validCodes + ").");
        }

        LocalDate checkDate = null;
        String dateValue = row.get(MinistryQualityCheckExcelHelper.Column.CHECK_DATE).trim();
        if (dateValue.isBlank()) {
            errors.add("Dòng " + line + ": Thiếu Ngày kiểm tra");
        } else {
            try {
                checkDate = MinistryQualityCheckExcelHelper.parseDate(dateValue);
                if (checkDate.isAfter(today) || checkDate.isBefore(today.minusDays(DAYS_LIMIT))) {
                    errors.add("Dòng " + line + ": Ngày kiểm tra phải nằm trong khoảng "
                            + today.minusDays(DAYS_LIMIT).format(EXCEL_DATE_FORMAT) + " đến "
                            + today.format(EXCEL_DATE_FORMAT) + ".");
                }
            } catch (IllegalArgumentException e) {
                errors.add("Dòng " + line + ": Ngày kiểm tra \"" + dateValue
                        + "\" không đúng định dạng dd/mm/yyyy hoặc yyyy-mm-dd.");
            }
        }

        if (inspector.isBlank()) {
            errors.add("Dòng " + line + ": Thiếu Người kiểm tra");
        } else if (inspector.length() > 300) {
            errors.add("Dòng " + line + ": Người kiểm tra vượt quá 300 ký tự.");
        }
        if (minutesNo.isBlank()) {
            errors.add("Dòng " + line + ": Thiếu Số biên bản kiểm tra");
        } else if (minutesNo.length() > 300) {
            errors.add("Dòng " + line + ": Số biên bản kiểm tra vượt quá 300 ký tự.");
        }

        String checkResult = switchResult(resultValue);
        if (resultValue.isBlank()) {
            errors.add("Dòng " + line + ": Thiếu Kết quả kiểm tra");
        } else if (checkResult == null) {
            errors.add("Dòng " + line + ": Kết quả kiểm tra \"" + resultValue
                    + "\" không hợp lệ (chỉ nhận Đạt hoặc Không đạt).");
        }
        if (RESULT_FAIL.equals(checkResult) && statusDesc.isBlank()) {
            errors.add("Dòng " + line
                    + ": Kết quả kiểm tra Không đạt nhưng thiếu Mô tả trạng thái");
        }
        if (RESULT_FAIL.equals(checkResult) && statusDesc.length() > 1000) {
            errors.add("Dòng " + line + ": Mô tả trạng thái vượt quá 1000 ký tự.");
        }
        if (note.length() > 1000) {
            errors.add("Dòng " + line + ": Ghi chú vượt quá 1000 ký tự.");
        }

        if (ministry != null && !minutesNo.isBlank() && minutesNo.length() <= 300) {
            boolean duplicateInDatabase = DataScopeContext.runUnscoped(
                    () -> repository.countByMinutesNoAndMinistryCode(minutesNo, ministry.getCode(), null) > 0);
            if (duplicateInFile || duplicateInDatabase) {
                errors.add("Dòng " + line + ": Số biên bản kiểm tra \"" + minutesNo
                        + "\" đã tồn tại trong Bộ/Ngành \"" + ministry.getCode() + "\".");
            }
        }

        if (!errors.isEmpty()) {
            return new ValidatedImportRow(null, errors);
        }
        MinistryQualityCheck entity = MinistryQualityCheck.builder()
                .goodsId(goods.getGoodsId())
                .warehouseId(warehouse.getId())
                .inspectionKind(inspectionKind.getCode())
                .checkDate(checkDate)
                .inspectorName(inspector)
                .minutesNo(minutesNo)
                .checkResult(checkResult)
                .statusDesc(RESULT_FAIL.equals(checkResult) ? statusDesc : null)
                .note(note.isBlank() ? null : note)
                .build();
        return new ValidatedImportRow(entity, List.of());
    }

    private String switchResult(String value) {
        return switch (MinistryQualityCheckExcelHelper.normalizeValue(value)) {
            case "dat" -> RESULT_PASS;
            case "khong dat" -> RESULT_FAIL;
            default -> null;
        };
    }

    private String minutesKey(String ministryCode, String minutesNo) {
        String normalizedMinutes = minutesNo == null ? "" : minutesNo.trim().toUpperCase(Locale.ROOT);
        return normalizeCode(ministryCode) + "|" + normalizedMinutes;
    }

    private String normalizeCode(String value) {
        return value == null ? "" : MinistryQualityCheckExcelHelper.normalizeValue(value);
    }

    private ReferenceData loadReferenceData() {
        List<MinistryNameProjection> ministries = goodsCategoryMinistryRepository.findActiveDtqgMinistries();
        Map<String, MinistryNameProjection> ministriesByCode = new LinkedHashMap<>();
        ministries.forEach(item -> ministriesByCode.put(normalizeCode(item.getCode()), item));
        List<String> ministryCodes = ministries.stream().map(MinistryNameProjection::getCode).toList();

        List<GoodsCategoryMinistry> links = ministryCodes.isEmpty()
                ? List.of()
                : goodsCategoryMinistryRepository.findByMinistryCodeIn(ministryCodes);
        List<Long> categoryIds = links.stream()
                .map(GoodsCategoryMinistry::getGoodsCategoryId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        List<GoodsCategory> categories = categoryIds.isEmpty()
                ? List.of()
                : goodsCategoryRepository.findByIdInAndStatusOrderByCategoryNameAsc(categoryIds, ACTIVE);
        Map<Long, GoodsCategory> categoriesById = categories.stream()
                .collect(Collectors.toMap(GoodsCategory::getId, category -> category, (left, right) -> left));
        Map<CategoryKey, GoodsCategory> allowedCategories = new LinkedHashMap<>();
        for (GoodsCategoryMinistry link : links) {
            GoodsCategory category = categoriesById.get(link.getGoodsCategoryId());
            if (category != null) {
                allowedCategories.put(new CategoryKey(
                        normalizeCode(link.getMinistryCode()), normalizeCode(category.getCategoryCode())), category);
            }
        }

        List<Goods> goods = categoryIds.isEmpty()
                ? List.of()
                : goodsRepository.findByGoodsCategoryIdInAndScopeAndStatusOrderByGoodsNameAsc(
                        categoryIds, GOODS_SCOPE_MINISTRY, ACTIVE);
        Map<GoodsKey, Goods> allowedGoods = new LinkedHashMap<>();
        Map<Long, List<GoodsCategoryMinistry>> linksByCategoryId = links.stream()
                .collect(Collectors.groupingBy(GoodsCategoryMinistry::getGoodsCategoryId));
        for (Goods item : goods) {
            GoodsCategory category = categoriesById.get(item.getGoodsCategoryId());
            if (category == null) {
                continue;
            }
            for (GoodsCategoryMinistry link :
                    linksByCategoryId.getOrDefault(item.getGoodsCategoryId(), List.of())) {
                allowedGoods.put(new GoodsKey(
                        normalizeCode(link.getMinistryCode()),
                        normalizeCode(category.getCategoryCode()),
                        normalizeCode(item.getGoodsCode())), item);
            }
        }

        List<Warehouse> warehouses = warehouseRepository.findAll().stream()
                .filter(warehouse -> Objects.equals(warehouse.getStatus(), ACTIVE))
                .toList();
        Map<Long, Warehouse> warehousesById = warehouses.stream()
                .collect(Collectors.toMap(Warehouse::getId, warehouse -> warehouse, (left, right) -> left));
        Map<String, Long> rootIdsByMinistry = new HashMap<>();
        for (Warehouse warehouse : warehouses) {
            if (warehouse.getParentId() == null && warehouse.getWhLevel() == null
                    && ministriesByCode.containsKey(normalizeCode(warehouse.getCode()))) {
                rootIdsByMinistry.put(normalizeCode(warehouse.getCode()), warehouse.getId());
            }
        }
        Map<WarehouseKey, Warehouse> allowedWarehouses = new LinkedHashMap<>();
        for (Warehouse warehouse : warehouses) {
            Long rootId = findMinistryRootId(warehouse, warehousesById);
            if (rootId == null || rootId.equals(warehouse.getId())) {
                continue;
            }
            String ministryCode = warehousesById.get(rootId).getCode();
            if (rootIdsByMinistry.containsKey(normalizeCode(ministryCode))) {
                allowedWarehouses.put(new WarehouseKey(
                        normalizeCode(ministryCode), normalizeCode(warehouse.getCode())), warehouse);
            }
        }

        List<MinistryNameProjection> inspectionKinds =
                goodsCategoryMinistryRepository.findActiveInspectionKinds();
        Map<String, MinistryNameProjection> inspectionKindsByCode = new LinkedHashMap<>();
        inspectionKinds.forEach(kind -> inspectionKindsByCode.put(normalizeCode(kind.getCode()), kind));

        List<String> uomCodes = goods.stream().map(Goods::getUom)
                .filter(code -> code != null && !code.isBlank()).distinct().toList();
        Map<String, String> uomNames = new HashMap<>();
        if (!uomCodes.isEmpty()) {
            goodsRepository.findUomNamesByCodeIn(uomCodes)
                    .forEach(uom -> uomNames.put(normalizeCode(uom.getCode()), uom.getName()));
        }

        List<List<String>> ministryRows = ministries.stream()
                .map(item -> List.of(item.getCode(), text(item.getName())))
                .toList();
        List<List<String>> categoryRows = new ArrayList<>();
        for (GoodsCategoryMinistry link : links) {
            GoodsCategory category = categoriesById.get(link.getGoodsCategoryId());
            if (category != null) {
                categoryRows.add(List.of(link.getMinistryCode(), category.getCategoryCode(),
                        category.getCategoryName()));
            }
        }
        List<List<String>> goodsRows = new ArrayList<>();
        Set<String> seenGoods = new HashSet<>();
        for (Goods item : goods) {
            GoodsCategory category = categoriesById.get(item.getGoodsCategoryId());
            if (category == null) {
                continue;
            }
            String key = normalizeCode(category.getCategoryCode()) + "|" + normalizeCode(item.getGoodsCode());
            if (seenGoods.add(key)) {
                String uom = item.getUom() == null ? "" : uomNames.getOrDefault(
                        normalizeCode(item.getUom()), item.getUom());
                goodsRows.add(List.of(category.getCategoryCode(), item.getGoodsCode(),
                        item.getGoodsName(), uom));
            }
        }
        List<List<String>> warehouseRows = allowedWarehouses.entrySet().stream()
                .map(entry -> List.of(
                        text(warehousesById.get(rootIdsByMinistry.get(entry.getKey().ministryCode())).getCode()),
                        text(entry.getValue().getCode()), text(entry.getValue().getName())))
                .sorted(Comparator.comparing(values -> values.get(0) + values.get(1)))
                .toList();
        List<List<String>> inspectionRows = inspectionKinds.stream()
                .map(kind -> List.of(kind.getCode(), text(kind.getName())))
                .toList();

        MinistryQualityCheckExcelHelper.ReferenceSheets sheets =
                new MinistryQualityCheckExcelHelper.ReferenceSheets(
                        ministryRows, categoryRows, goodsRows, warehouseRows, inspectionRows);
        return new ReferenceData(ministriesByCode, allowedCategories, allowedGoods, allowedWarehouses,
                inspectionKindsByCode, sheets);
    }

    private Long findMinistryRootId(Warehouse warehouse, Map<Long, Warehouse> warehousesById) {
        Warehouse current = warehouse;
        for (int depth = 0; depth <= MAX_WAREHOUSE_DEPTH; depth++) {
            if (current.getParentId() == null) {
                return current.getWhLevel() == null ? current.getId() : null;
            }
            current = warehousesById.get(current.getParentId());
            if (current == null) {
                return null;
            }
        }
        return null;
    }

    private String text(String value) {
        return value == null ? "" : value;
    }

    private void enrichSearchResults(List<MinistryQualityCheckDto> content) {
        List<Long> warehouseIds = content.stream()
                .map(MinistryQualityCheckDto::getWarehouseId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, Warehouse> warehousesById = new LinkedHashMap<>();
        if (!warehouseIds.isEmpty()) {
            warehouseRepository.findByIdIn(warehouseIds)
                    .forEach(warehouse -> warehousesById.put(warehouse.getId(), warehouse));
        }
        for (MinistryQualityCheckDto dto : content) {
            Warehouse warehouse = warehousesById.get(dto.getWarehouseId());
            if (warehouse != null) {
                dto.setWarehouseName(warehouse.getName());
            }
        }

        Map<Long, String> ministryCodesByWarehouse = resolveMinistryCodes(warehousesById);
        List<String> ministryCodes = ministryCodesByWarehouse.values().stream().distinct().toList();
        Map<String, String> ministryNames = new LinkedHashMap<>();
        if (!ministryCodes.isEmpty()) {
            for (MinistryNameProjection ministry :
                    goodsCategoryMinistryRepository.findMinistryNamesByCodes(ministryCodes)) {
                ministryNames.put(ministry.getCode(), ministry.getName());
            }
        }
        for (MinistryQualityCheckDto dto : content) {
            String ministryCode = ministryCodesByWarehouse.get(dto.getWarehouseId());
            dto.setMinistryCode(ministryCode);
            dto.setMinistryName(ministryCode == null ? null : ministryNames.get(ministryCode));
        }

        List<Long> goodsIds = content.stream()
                .map(MinistryQualityCheckDto::getGoodsId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (goodsIds.isEmpty()) {
            return;
        }

        Map<Long, Goods> goodsById = new LinkedHashMap<>();
        goodsRepository.findByGoodsIdIn(goodsIds).forEach(goods -> goodsById.put(goods.getGoodsId(), goods));
        List<String> uomCodes = goodsById.values().stream()
                .map(Goods::getUom)
                .filter(code -> code != null && !code.isBlank())
                .distinct()
                .toList();
        Map<String, String> uomNames = new LinkedHashMap<>();
        if (!uomCodes.isEmpty()) {
            for (UomNameProjection uom : goodsRepository.findUomNamesByCodeIn(uomCodes)) {
                uomNames.put(uom.getCode(), uom.getName());
            }
        }
        List<Long> categoryIds = goodsById.values().stream()
                .map(Goods::getGoodsCategoryId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        Map<Long, String> categoryNames = new LinkedHashMap<>();
        if (!categoryIds.isEmpty()) {
            goodsCategoryRepository.findByIdIn(categoryIds).forEach(category ->
                    categoryNames.put(category.getId(), category.getCategoryName()));
        }

        for (MinistryQualityCheckDto dto : content) {
            Goods goods = goodsById.get(dto.getGoodsId());
            if (goods == null) {
                continue;
            }
            dto.setGoodsName(goods.getGoodsName());
            dto.setUom(goods.getUom() == null ? null : uomNames.getOrDefault(goods.getUom(), goods.getUom()));
            if (goods.getGoodsCategoryId() == null) {
                continue;
            }
            Long categoryId = goods.getGoodsCategoryId();
            dto.setGoodsCategoryId(categoryId);
            dto.setGoodsCategoryName(categoryNames.get(categoryId));
        }
    }

    private Map<Long, String> resolveMinistryCodes(Map<Long, Warehouse> warehousesById) {
        if (warehousesById.isEmpty()) {
            return Map.of();
        }

        Map<Long, Warehouse> currentWarehouses = new LinkedHashMap<>(warehousesById);
        Set<Long> unresolvedWarehouses = new LinkedHashSet<>(currentWarehouses.keySet());
        Map<Long, String> ministryCodes = new LinkedHashMap<>();

        for (int depth = 0; depth < MAX_WAREHOUSE_DEPTH && !unresolvedWarehouses.isEmpty(); depth++) {
            Map<Long, Long> parentIdsByWarehouse = new LinkedHashMap<>();
            Set<Long> nextUnresolvedWarehouses = new LinkedHashSet<>();
            for (Long warehouseId : unresolvedWarehouses) {
                Warehouse warehouse = currentWarehouses.get(warehouseId);
                if (warehouse.getParentId() == null) {
                    if (warehouse.getWhLevel() == null) {
                        ministryCodes.put(warehouseId, warehouse.getCode());
                    }
                } else {
                    parentIdsByWarehouse.put(warehouseId, warehouse.getParentId());
                    nextUnresolvedWarehouses.add(warehouseId);
                }
            }

            List<Long> parentIds = parentIdsByWarehouse.values().stream().distinct().toList();
            if (!parentIds.isEmpty()) {
                Map<Long, Warehouse> parentsById = new LinkedHashMap<>();
                warehouseRepository.findByIdIn(parentIds)
                        .forEach(warehouse -> parentsById.put(warehouse.getId(), warehouse));
                for (Map.Entry<Long, Long> entry : parentIdsByWarehouse.entrySet()) {
                    Warehouse parent = parentsById.get(entry.getValue());
                    if (parent == null) {
                        nextUnresolvedWarehouses.remove(entry.getKey());
                    } else {
                        currentWarehouses.put(entry.getKey(), parent);
                    }
                }
            }
            unresolvedWarehouses = nextUnresolvedWarehouses;
        }

        if (!unresolvedWarehouses.isEmpty()) {
            throw new IllegalStateException("Cây kho vượt quá độ sâu cho phép khi tra cứu Bộ/ngành.");
        }
        return ministryCodes;
    }

    @Override
    @Transactional(readOnly = true)
    public MinistryQualityCheckDto getById(Long id) {
        log.info("Lấy chi tiết kết quả kiểm tra chất lượng hàng DTQG của bộ, ngành: id={}", id);
        MinistryQualityCheck record = repository.findById(id)
                .orElseThrow(() -> new NotFoundException("Ministry quality check", "checkId", id));
        MinistryQualityCheckDto dto = mapper.toDto(record);
        if (record.getWarehouseId() != null) {
            warehouseRepository.findById(record.getWarehouseId())
                    .ifPresent(warehouse -> dto.setWarehouseName(warehouse.getName()));
        }
        if (record.getGoodsId() == null) {
            dto.setAttachments(loadAttachments(id));
            return dto;
        }

        goodsRepository.findById(record.getGoodsId()).ifPresent(goods -> enrichWithGoods(dto, goods));
        dto.setAttachments(loadAttachments(id));
        return dto;
    }

    private List<MinistryQualityCheckAttachmentDto> loadAttachments(Long checkId) {
        return DataScopeContext.runUnscoped(() -> documentService
                .getDocumentsByObject(DOCUMENT_OBJECT_TYPE, checkId, LINK_ROLE_ATTACHMENT))
                .stream()
                .flatMap(document -> (document.getFiles() == null ? List.<DocumentFileRes>of() : document.getFiles()).stream()
                        .map(file -> toAttachmentDto(document, file)))
                .toList();
    }

    private MinistryQualityCheckAttachmentDto toAttachmentDto(DocumentRes document, DocumentFileRes file) {
        return MinistryQualityCheckAttachmentDto.builder()
                .documentId(document.getDocumentId())
                .fileId(file.getFileId())
                .content(document.getDescription())
                .fileName(file.getFileName())
                .uploadStatus(file.getUploadStatus())
                .downloadUrl("/inventory/api/documents/files/" + file.getFileId() + "/download")
                .build();
    }

    private void syncAttachments(
            Long checkId,
            List<MinistryQualityCheckAttachmentDto> requestedAttachments,
            List<MultipartFile> files,
            boolean update) {
        List<DocumentRes> existingDocuments = update
                ? DataScopeContext.runUnscoped(() -> documentService
                        .getDocumentsByObject(DOCUMENT_OBJECT_TYPE, checkId, LINK_ROLE_ATTACHMENT))
                : List.of();
        Set<Long> currentDocumentIds = existingDocuments.stream()
                .map(DocumentRes::getDocumentId)
                .collect(java.util.stream.Collectors.toSet());
        Set<Long> retainedDocumentIds = new HashSet<>();

        List<MinistryQualityCheckAttachmentDto> attachmentRequests = requestedAttachments == null
                ? List.of()
                : requestedAttachments;
        List<MultipartFile> uploadedFiles = files == null ? List.of() : files;
        validateAttachmentFiles(attachmentRequests, uploadedFiles);
        int nextFileIndex = 0;

        for (MinistryQualityCheckAttachmentDto attachment : attachmentRequests) {
            if (attachment == null) {
                throw validation("attachments.invalid");
            }
            if (attachment.getDocumentId() != null) {
                if (!currentDocumentIds.contains(attachment.getDocumentId())
                        || !retainedDocumentIds.add(attachment.getDocumentId())) {
                    throw validation("attachments.invalid");
                }
                if (attachment.getContent() != null) {
                    validateAttachmentContent(attachment.getContent());
                    DataScopeContext.runUnscoped(() -> documentService.updateDocumentDescription(
                            attachment.getDocumentId(), attachment.getContent()));
                }
            } else if (nextFileIndex >= uploadedFiles.size()) {
                throw validation("attachments.file.required");
            } else {
                uploadAttachment(checkId, uploadedFiles.get(nextFileIndex++), attachment.getContent());
            }
        }

        while (nextFileIndex < uploadedFiles.size()) {
            uploadAttachment(checkId, uploadedFiles.get(nextFileIndex++), null);
        }

        if (update) {
            for (DocumentRes document : existingDocuments) {
                if (!retainedDocumentIds.contains(document.getDocumentId())) {
                    documentService.deleteDocument(document.getDocumentId());
                }
            }
        }
    }

    private void validateAttachmentFiles(
            List<MinistryQualityCheckAttachmentDto> attachments,
            List<MultipartFile> files) {
        int newAttachmentCount = 0;
        for (MinistryQualityCheckAttachmentDto attachment : attachments) {
            if (attachment == null) {
                throw validation("attachments.invalid");
            }
            validateAttachmentContent(attachment.getContent());
            if (attachment.getDocumentId() == null) {
                newAttachmentCount++;
            }
        }
        if (newAttachmentCount > files.size()) {
            throw validation("attachments.file.required");
        }
        for (MultipartFile file : files) {
            if (file == null || file.isEmpty()) {
                throw validation("attachments.empty");
            }
            if (file.getOriginalFilename() == null || file.getOriginalFilename().isBlank()) {
                throw validation("attachments.name.required");
            }
        }
    }

    private void validateAttachmentContent(String content) {
        if (content != null && content.length() > 500) {
            throw validation("attachments.content.max");
        }
    }

    private void uploadAttachment(Long checkId, MultipartFile file, String content) {
        if (file == null || file.isEmpty()) {
            throw validation("attachments.empty");
        }
        validateAttachmentContent(content);
        String fileName = Objects.requireNonNullElse(file.getOriginalFilename(), "").trim();
        if (fileName.isBlank()) {
            throw validation("attachments.name.required");
        }
        if (fileName.length() > 500) {
            fileName = fileName.substring(0, 500);
        }
        DocumentReq document = DocumentReq.builder()
                .documentName(fileName)
                .documentType(DOCUMENT_TYPE)
                .status(1)
                .description(content)
                .build();
        DocumentRes created = documentService.createDocument(document, List.of(file));
        documentService.linkDocumentToObject(
                created.getDocumentId(), DOCUMENT_OBJECT_TYPE, checkId, LINK_ROLE_ATTACHMENT);
    }

    private void deleteAttachments(Long checkId) {
        List<DocumentRes> documents = DataScopeContext.runUnscoped(() -> documentService
                .getDocumentsByObject(DOCUMENT_OBJECT_TYPE, checkId, LINK_ROLE_ATTACHMENT));
        for (DocumentRes document : documents) {
            documentService.deleteDocument(document.getDocumentId());
        }
    }

    @Override
    public MinistryQualityCheckDto create(MinistryQualityCheckDto dto, List<MultipartFile> files) {
        log.info("Bắt đầu tạo kết quả kiểm tra chất lượng: minutesNo={}", dto.getMinutesNo());
        String ministryCode = validate(dto, null);

        MinistryQualityCheck entity = mapper.toEntity(dto);
        entity.setCheckId(null);
        LocalDateTime now = LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
        entity.setCreatedAt(now);
        entity.setCreatedBy(CoreUtils.getUsername());
        entity.setUpdatedAt(null);
        entity.setUpdatedBy(null);

        MinistryQualityCheck saved = repository.save(entity);
        syncAttachments(saved.getCheckId(), dto.getAttachments(), files, false);
        log.info("Tạo kết quả kiểm tra chất lượng thành công: id={}, ministryCode={}",
                saved.getCheckId(), ministryCode);
        return getById(saved.getCheckId());
    }

    @Override
    public MinistryQualityCheckDto update(MinistryQualityCheckDto dto, List<MultipartFile> files) {
        if (dto.getCheckId() == null) {
            throw validation("id.required");
        }
        log.info("Bắt đầu cập nhật kết quả kiểm tra chất lượng: id={}", dto.getCheckId());

        MinistryQualityCheck existing = findOrThrow(dto.getCheckId());
        ensureEditable(existing);
        String ministryCode = validate(dto, existing.getCheckId());

        existing.setGoodsId(dto.getGoodsId());
        existing.setWarehouseId(dto.getWarehouseId());
        existing.setInspectionKind(dto.getInspectionKind());
        existing.setCheckDate(dto.getCheckDate());
        existing.setInspectorName(dto.getInspectorName());
        existing.setMinutesNo(dto.getMinutesNo());
        existing.setCheckResult(dto.getCheckResult());
        existing.setStatusDesc(dto.getStatusDesc());
        existing.setNote(dto.getNote());
        existing.setUpdatedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
        existing.setUpdatedBy(CoreUtils.getUsername());

        MinistryQualityCheck saved = repository.save(existing);
        syncAttachments(saved.getCheckId(), dto.getAttachments(), files, true);
        log.info("Cập nhật kết quả kiểm tra chất lượng thành công: id={}, ministryCode={}",
                saved.getCheckId(), ministryCode);
        return getById(saved.getCheckId());
    }

    @Override
    public void delete(Long id) {
        log.info("Bắt đầu xóa kết quả kiểm tra chất lượng: id={}", id);
        MinistryQualityCheck existing = findOrThrow(id);
        ensureEditable(existing);
        repository.delete(existing);
        deleteAttachments(id);
        log.info("Xóa kết quả kiểm tra chất lượng thành công: id={}", id);
    }

    private void enrichWithGoods(MinistryQualityCheckDto dto, Goods goods) {
        Long goodsCategoryId = goods.getGoodsCategoryId();
        dto.setGoodsCategoryId(goodsCategoryId);
        if (goodsCategoryId != null) {
            goodsCategoryMinistryRepository
                    .findFirstByGoodsCategoryIdOrderBySortOrderAscIdAsc(goodsCategoryId)
                    .ifPresent(categoryMinistry -> dto.setMinistryCode(categoryMinistry.getMinistryCode()));
        }
        dto.setUom(goodsRepository.findUomNameByCode(goods.getUom()));
    }

    private MinistryQualityCheck findOrThrow(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new NotFoundException("Ministry quality check", "checkId", id));
    }

    private String validate(MinistryQualityCheckDto dto, Long excludeCheckId) {
        if (dto.getGoodsId() == null) {
            throw validation("goods.required");
        }
        Goods goods = goodsRepository.findByGoodsIdAndScopeAndStatus(
                        dto.getGoodsId(), GOODS_SCOPE_MINISTRY, ACTIVE)
                .orElseThrow(() -> validation("goods.invalid"));

        String ministryCode = resolveMinistryCode(dto, goods);
        if (ministryCode == null
                || !goodsCategoryMinistryRepository.existsByGoodsCategoryIdAndMinistryCode(
                        goods.getGoodsCategoryId(), ministryCode)) {
            throw validation("ministry.invalid");
        }
        if (dto.getWarehouseId() == null) {
            throw validation("warehouse.required");
        }
        if (!isWarehouseInMinistry(dto.getWarehouseId(), ministryCode)) {
            throw validation("warehouse.invalid");
        }
        if (dto.getInspectionKind() == null || dto.getInspectionKind().isBlank()) {
            throw validation("inspectionKind.required");
        }
        if (dto.getCheckDate() == null) {
            throw validation("checkDate.required");
        }

        LocalDate today = LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
        if (dto.getCheckDate().isAfter(today)
                || dto.getCheckDate().isBefore(today.minusDays(DAYS_LIMIT))) {
            throw validation("checkDate.outOfRange", DAYS_LIMIT);
        }
        if (dto.getInspectorName() == null || dto.getInspectorName().isBlank()) {
            throw validation("inspectorName.required");
        }
        if (dto.getMinutesNo() == null || dto.getMinutesNo().isBlank()) {
            throw validation("minutesNo.required");
        }
        if (dto.getCheckResult() == null || dto.getCheckResult().isBlank()) {
            throw validation("checkResult.required");
        }

        String checkResult = dto.getCheckResult().trim().toUpperCase(Locale.ROOT);
        if (!RESULT_PASS.equals(checkResult) && !RESULT_FAIL.equals(checkResult)) {
            throw validation("checkResult.invalid");
        }
        dto.setCheckResult(checkResult);
        dto.setInspectionKind(dto.getInspectionKind().trim());
        dto.setInspectorName(dto.getInspectorName().trim());
        dto.setMinutesNo(dto.getMinutesNo().trim());
        if (RESULT_FAIL.equals(checkResult)) {
            if (dto.getStatusDesc() == null || dto.getStatusDesc().isBlank()) {
                throw validation("statusDesc.required");
            }
            dto.setStatusDesc(dto.getStatusDesc().trim());
        } else {
            dto.setStatusDesc(null);
        }
        if (dto.getNote() != null) {
            dto.setNote(dto.getNote().trim());
        }

        boolean duplicate = DataScopeContext.runUnscoped(
                () -> repository.countByMinutesNoAndMinistryCode(
                        dto.getMinutesNo(), ministryCode, excludeCheckId) > 0);
        if (duplicate) {
            throw validation("minutesNo.duplicate", dto.getMinutesNo(), ministryCode);
        }
        return ministryCode;
    }

    private String resolveMinistryCode(MinistryQualityCheckDto dto, Goods goods) {
        if (dto.getMinistryCode() != null && !dto.getMinistryCode().isBlank()) {
            return dto.getMinistryCode().trim();
        }
        return goodsCategoryMinistryRepository
                .findFirstByGoodsCategoryIdOrderBySortOrderAscIdAsc(goods.getGoodsCategoryId())
                .map(GoodsCategoryMinistry::getMinistryCode)
                .orElse(null);
    }

    private boolean isWarehouseInMinistry(Long warehouseId, String ministryCode) {
        Warehouse root = warehouseRepository
                .findFirstByCodeAndWhLevelIsNullAndParentIdIsNull(ministryCode)
                .orElse(null);
        Warehouse warehouse = warehouseRepository.findById(warehouseId).orElse(null);
        if (root == null || warehouse == null || root.getId().equals(warehouse.getId())) {
            return false;
        }

        Long parentId = warehouse.getParentId();
        for (int depth = 0; depth < MAX_WAREHOUSE_DEPTH && parentId != null; depth++) {
            if (root.getId().equals(parentId)) {
                return true;
            }
            Warehouse parent = warehouseRepository.findById(parentId).orElse(null);
            if (parent == null) {
                return false;
            }
            parentId = parent.getParentId();
        }
        return false;
    }

    private void ensureEditable(MinistryQualityCheck record) {
        LocalDate today = LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
        if (record.getCreatedAt() == null
                || record.getCreatedAt().toLocalDate().isBefore(today.minusDays(DAYS_LIMIT))) {
            throw validation("editDelete.expired", DAYS_LIMIT);
        }
    }

    private ValidationException validation(String key, Object... args) {
        return new ValidationException(messageHelper.getMessage(MSG + ".validation." + key, args));
    }

    private Specification<MinistryQualityCheck> buildSpecification(MinistryQualityCheckFilterRequest filter) {
        return MinistryQualityCheckSpecification.hasKeyword(filter.getKeyword())
                .and(MinistryQualityCheckSpecification.hasMinistryCode(filter.getMinistryCode()))
                .and(MinistryQualityCheckSpecification.hasGoodsCategoryId(filter.getGoodsCategoryId()))
                .and(MinistryQualityCheckSpecification.hasGoodsId(filter.getGoodsId()))
                .and(MinistryQualityCheckSpecification.hasWarehouseId(filter.getWarehouseId()))
                .and(MinistryQualityCheckSpecification.hasInspectionKind(filter.getInspectionKind()))
                .and(MinistryQualityCheckSpecification.inCheckDateRange(
                        filter.getCheckDateFrom(), filter.getCheckDateTo()))
                .and(MinistryQualityCheckSpecification.hasInspectorName(filter.getInspectorName()))
                .and(MinistryQualityCheckSpecification.hasMinutesNo(filter.getMinutesNo()))
                .and(MinistryQualityCheckSpecification.hasCheckResult(filter.getCheckResult()));
    }

    private record CategoryKey(String ministryCode, String categoryCode) {
    }

    private record GoodsKey(String ministryCode, String categoryCode, String goodsCode) {
    }

    private record WarehouseKey(String ministryCode, String warehouseCode) {
    }

    private record ReferenceData(
            Map<String, MinistryNameProjection> ministries,
            Map<CategoryKey, GoodsCategory> categories,
            Map<GoodsKey, Goods> goods,
            Map<WarehouseKey, Warehouse> warehouses,
            Map<String, MinistryNameProjection> inspectionKinds,
            MinistryQualityCheckExcelHelper.ReferenceSheets sheets) {
    }

    private record ValidatedImportRow(
            MinistryQualityCheck entity,
            List<String> errors) {
    }
}
