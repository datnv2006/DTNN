package com.fis.inventory.service.impl;

import com.business.common.entity.ApDomain;
import com.business.common.repository.ApDomainRepository;
import com.fis.inventory.constants.AppConstants;
import com.fis.inventory.dto.OpeningStockDto;
import com.fis.inventory.dto.OpeningStockGoodsOptionDto;
import com.fis.inventory.dto.OpeningStockImportResultDto;
import com.fis.inventory.dto.OpeningStockMinistryNodeDto;
import com.fis.inventory.dto.QualityOptionDto;
import com.fis.inventory.entity.Goods;
import com.fis.inventory.entity.GoodsCategory;
import com.fis.inventory.entity.OpeningStock;
import com.fis.inventory.entity.Warehouse;
import com.fis.inventory.model.mapper.OpeningStockMapper;
import com.fis.inventory.model.request.OpeningStockFilterRequest;
import com.fis.inventory.model.response.DocumentRes;
import com.fis.inventory.repository.GoodsCategoryMinistryRepository;
import com.fis.inventory.repository.GoodsCategoryRepository;
import com.fis.inventory.repository.GoodsRepository;
import com.fis.inventory.repository.OpeningStockRepository;
import com.fis.inventory.repository.WarehouseRepository;
import com.fis.inventory.service.DocumentService;
import com.fis.inventory.service.OpeningStockService;
import com.fis.inventory.specification.OpeningStockSpecification;
import com.fis.common.constants.ZoneIdConstants;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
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
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Nghiệp vụ Tồn kho ban đầu của Bộ/Ngành.
 * Đặc tả: 0-ton-kho-ban-dau-bo-nganh.md (BA xác nhận 26/10/2026) · DB: OPENING_STOCK (D4, đổi tên 23/10).
 *
 * <p>Bộ/Ngành KHÔNG có cột riêng: là nút gốc cây kho ({@code PARENT_ID} NULL, {@code WH_LEVEL} NULL) chứa
 * {@code WAREHOUSE_ID}. Liên kết Bộ ↔ Danh mục hàng qua {@code GOODS_CATEGORY_MINISTRY.MINISTRY_CODE} =
 * {@code WAREHOUSE.CODE} của nút gốc.</p>
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class OpeningStockServiceImpl implements OpeningStockService {

    private static final String OPENING_STOCK_ID = "id";
    /** OBJECT_TYPE của DOCUMENT_LINK cho File đính kèm (FE gắn qua DocumentController khi Lưu). */
    private static final String DOCUMENT_OBJECT_TYPE = "OPENING_STOCK";
    /** Số tồn kho / Đơn giá: số nguyên 1 – 99.999.999 (form tối đa 8 chữ số). */
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("99999999");
    private static final int NOTE_MAX_LENGTH = 1000;
    /** Chặn vòng lặp khi dữ liệu cây kho hỏng (cha trỏ ngược). */
    private static final int MAX_DEPTH = 10;
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");
    private static final List<DateTimeFormatter> IMPORT_DATE_FORMATS = List.of(
            DateTimeFormatter.ofPattern("d/M/uuuu").withResolverStyle(ResolverStyle.STRICT),
            DateTimeFormatter.ISO_LOCAL_DATE);

    private final OpeningStockRepository repository;
    private final OpeningStockMapper mapper;
    private final MessageHelper messageHelper;
    private final GoodsRepository goodsRepository;
    private final UnitNameLookup unitNameLookup;
    private final GoodsCategoryRepository goodsCategoryRepository;
    private final GoodsCategoryMinistryRepository goodsCategoryMinistryRepository;
    private final WarehouseRepository warehouseRepository;
    private final WarehouseTreeHelper warehouseTreeHelper;
    private final ApDomainRepository apDomainRepository;
    private final DocumentService documentService;
    private final OpeningStockExcelHelper excelHelper;
    private final OpeningStockLedger openingLedger;

    @Override
    @Transactional(readOnly = true)
    public PageableResponse<OpeningStockDto> search(SearchRequest<OpeningStockFilterRequest> request) {
        OpeningStockFilterRequest filter = request.getFilter() != null
                ? request.getFilter()
                : new OpeningStockFilterRequest();
        log.info("Tìm kiếm tồn kho ban đầu Bộ/Ngành với filter: {}", filter);

        int page = 0;
        int size = 10;
        if (request.getPagination() != null) {
            // BẪY: FE gửi page 1-based, Pageable 0-based (backend/CLAUDE.md §13).
            page = Math.max(0, request.getPagination().getPage() - 1);
            size = request.getPagination().getSize();
        }
        Pageable pageable = PageRequest.of(page, size, buildSort(request));

        Page<OpeningStock> records = repository.findAll(buildSpecification(filter), pageable);
        log.info("Tìm kiếm tồn kho ban đầu Bộ/Ngành thành công - tổng: {}", records.getTotalElements());
        return PageableResponse.<OpeningStockDto>builder()
                .content(toEnrichedDtos(records.getContent()))
                .pageNumber(records.getNumber())
                .pageSize(records.getSize())
                .totalPages(records.getTotalPages())
                .totalElements(records.getTotalElements())
                .numberOfElements(records.getNumberOfElements())
                .build();
    }

    private Specification<OpeningStock> buildSpecification(OpeningStockFilterRequest filter) {
        return OpeningStockSpecification
                .inWarehouses(subtreeOrNull(filter.getMinistryId()))
                .and(OpeningStockSpecification.inWarehouses(subtreeOrNull(filter.getWarehouseId())))
                .and(OpeningStockSpecification.hasGoodsCategoryId(filter.getGoodsCategoryId()))
                .and(OpeningStockSpecification.hasGoodsId(filter.getGoodsId()))
                .and(OpeningStockSpecification.openingDateFrom(filter.getOpeningDateFrom()))
                .and(OpeningStockSpecification.openingDateTo(filter.getOpeningDateTo()))
                .and(OpeningStockSpecification.hasKeyword(filter.getKeyword(), warehousesMatching(filter.getKeyword())));
    }

    private static Sort buildSort(SearchRequest<OpeningStockFilterRequest> request) {
        Sort sort = Sort.by(Sort.Direction.DESC, OPENING_STOCK_ID);
        if (!CollectionUtils.isEmpty(request.getSorts())) {
            // Nối khóa chính làm sort phá hòa để thứ tự giữa các trang ổn định.
            sort = JpaOrderUtils.buildSort(request.getSorts()).and(sort);
        }
        return sort;
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] exportList(SearchRequest<OpeningStockFilterRequest> request) {
        OpeningStockFilterRequest filter = request.getFilter() != null
                ? request.getFilter()
                : new OpeningStockFilterRequest();
        log.info("Xuất danh sách tồn kho ban đầu Bộ/Ngành với filter: {}", filter);
        List<OpeningStock> records = repository.findAll(buildSpecification(filter), buildSort(request));
        log.info("Xuất danh sách tồn kho ban đầu Bộ/Ngành: {} dòng", records.size());
        return excelHelper.export(toEnrichedDtos(records));
    }

    @Override
    @Transactional(readOnly = true)
    public OpeningStockDto getById(Long id) {
        log.info("Lấy chi tiết tồn kho ban đầu Bộ/Ngành: id={}", id);
        return toEnrichedDto(findOrThrow(id));
    }

    @Override
    public OpeningStockDto create(OpeningStockDto dto) {
        log.info("Bắt đầu tạo tồn kho ban đầu Bộ/Ngành: goodsId={}, warehouseId={}", dto.getGoodsId(), dto.getWarehouseId());
        validate(dto, null);

        OpeningStock entity = mapper.toEntity(dto);
        entity.setId(null);
        entity.setNote(trimToNull(dto.getNote()));
        // Ngày tạo = ngày nhập bản ghi lần đầu, mốc khóa M ngày. Người/Ngày cập nhật ghi ở MỌI lần Lưu, kể cả lần đầu.
        LocalDateTime now = LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
        String username = CoreUtils.getUsername();
        entity.setCreatedAt(now);
        entity.setCreatedBy(username);
        entity.setUpdatedAt(now);
        entity.setUpdatedBy(username);
        OpeningStock saved = repository.save(entity);
        // Ghi vào sổ kho chung để Tồn kho thực hiện (chặn xuất vượt) có tồn đầu.
        openingLedger.post(saved);

        log.info("Tạo tồn kho ban đầu Bộ/Ngành thành công: id={}", saved.getId());
        return toEnrichedDto(saved);
    }

    @Override
    public OpeningStockDto update(OpeningStockDto dto) {
        log.info("Bắt đầu cập nhật tồn kho ban đầu Bộ/Ngành: id={}", dto.getId());
        if (dto.getId() == null) {
            throw new ValidationException(messageHelper.getMessage("openingStock.validation.id.required"));
        }
        OpeningStock existing = findOrThrow(dto.getId());
        // Ẩn nút Sửa trên UI không chặn được request gọi thẳng — kiểm lại theo bản ghi GỐC.
        requireEditable(existing, "openingStock.validation.locked.update");
        validate(dto, existing.getId());

        // Ảnh chụp trước khi sửa: sổ kho cần biết (kho, hàng, số lượng, giá, ngày) cũ để hoàn tác đúng dòng.
        OpeningStock before = OpeningStock.builder().id(existing.getId()).openingDate(existing.getOpeningDate())
                .goodsId(existing.getGoodsId()).warehouseId(existing.getWarehouseId()).qty(existing.getQty())
                .unitPrice(existing.getUnitPrice()).note(existing.getNote()).build();

        // Load-then-copy: giữ nguyên khóa chính và Người/Ngày tạo.
        existing.setOpeningDate(dto.getOpeningDate());
        existing.setGoodsId(dto.getGoodsId());
        existing.setWarehouseId(dto.getWarehouseId());
        existing.setQty(dto.getQty());
        existing.setUnitPrice(dto.getUnitPrice());
        existing.setNote(trimToNull(dto.getNote()));
        existing.setUpdatedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
        existing.setUpdatedBy(CoreUtils.getUsername());
        OpeningStock saved = repository.save(existing);
        openingLedger.repost(before, saved);

        log.info("Cập nhật tồn kho ban đầu Bộ/Ngành thành công: id={}", saved.getId());
        return toEnrichedDto(saved);
    }

    @Override
    public void delete(Long id) {
        log.info("Bắt đầu xóa tồn kho ban đầu Bộ/Ngành: id={}", id);
        OpeningStock existing = findOrThrow(id);
        requireEditable(existing, "openingStock.validation.locked.delete");
        // Xóa cứng dòng sổ kho trước (chặn khi đã có nhập/xuất của kho × hàng này), rồi mới xóa bản ghi.
        openingLedger.remove(existing);
        repository.delete(existing);
        // File đính kèm chỉ thuộc bản ghi này — xóa theo để không để lại bản ghi/tệp mồ côi.
        for (DocumentRes document : documentService.getDocumentsByObject(DOCUMENT_OBJECT_TYPE, id, null)) {
            documentService.deleteDocument(document.getDocumentId());
        }
        log.info("Xóa tồn kho ban đầu Bộ/Ngành thành công: id={}", id);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Integer> getParams() {
        Map<String, Integer> params = new LinkedHashMap<>();
        params.put("dateRangeDays", dateRangeDays());
        params.put("lockDays", lockDays());
        return params;
    }

    @Override
    @Transactional(readOnly = true)
    public List<OpeningStockMinistryNodeDto> getMinistries() {
        // Bỏ phân quyền dữ liệu (CLAUDE.md §16b): cây kho bị cắt theo quyền thì mất các Bộ người dùng không được cấp,
        // trong khi lưới danh sách vẫn trả bản ghi của mọi Bộ.
        Map<Long, Warehouse> nodes = DataScopeContext.runUnscoped(warehouseTreeHelper::allNodes);
        Map<Long, List<Warehouse>> childrenByParent = nodes.values().stream()
                .filter(w -> w.getParentId() != null && isActiveWarehouse(w))
                .collect(Collectors.groupingBy(Warehouse::getParentId));
        List<OpeningStockMinistryNodeDto> ministries = nodes.values().stream()
                .filter(OpeningStockServiceImpl::isMinistryRoot)
                .filter(w -> w.getCode() != null && isActiveWarehouse(w))
                .sorted(java.util.Comparator.comparing(Warehouse::getCode))
                .map(root -> toMinistryNode(root, childrenByParent, 0))
                .toList();
        log.info("Lấy danh sách Bộ/Ngành kèm cây kho: {} Bộ", ministries.size());
        return ministries;
    }

    private static OpeningStockMinistryNodeDto toMinistryNode(Warehouse node, Map<Long, List<Warehouse>> childrenByParent,
                                                              int depth) {
        OpeningStockMinistryNodeDto dto = OpeningStockMinistryNodeDto.builder()
                .id(node.getId())
                .code(node.getCode())
                .name(node.getName())
                .parentId(node.getParentId())
                .build();
        if (depth < MAX_DEPTH) {
            childrenByParent.getOrDefault(node.getId(), List.of()).stream()
                    .sorted(java.util.Comparator
                            .comparing((Warehouse w) -> w.getSortOrder() == null ? Integer.MAX_VALUE : w.getSortOrder())
                            .thenComparing(Warehouse::getId))
                    .forEach(child -> dto.getChildren().add(toMinistryNode(child, childrenByParent, depth + 1)));
        }
        return dto;
    }

    /** Kho ngừng dùng (STATUS = 0) không cho chọn; thiếu STATUS coi như đang dùng. */
    private static boolean isActiveWarehouse(Warehouse node) {
        return node.getStatus() == null || node.getStatus() != 0;
    }

    @Override
    @Transactional(readOnly = true)
    public List<QualityOptionDto> getGoodsCategories(Long ministryId, boolean includeUsed) {
        Set<Long> categoryIds = categoryIdsOf(ministryId, includeUsed);
        if (categoryIds.isEmpty()) {
            return List.of();
        }
        return DataScopeContext.runUnscoped(() -> goodsCategoryRepository.findByIdIn(new ArrayList<>(categoryIds))).stream()
                .filter(c -> c.getCategoryCode() != null && isActive(c.getStatus()))
                .sorted(java.util.Comparator.comparing(GoodsCategory::getCategoryCode))
                .map(c -> QualityOptionDto.builder().value(c.getId()).label(c.getCategoryName()).code(c.getCategoryCode()).build())
                .toList();
    }

    /**
     * Tập GOODS_CATEGORY_ID thuộc Bộ {@code ministryId} (null ⇒ mọi Bộ): danh mục được Bộ quản lý (ánh xạ), cộng danh
     * mục của các bản ghi tồn kho đã có khi {@code includeUsed}. Bỏ phân quyền dữ liệu như {@link #getMinistries}: danh
     * sách lựa chọn phải đủ Bộ/danh mục mà lưới đang hiển thị.
     */
    private Set<Long> categoryIdsOf(Long ministryId, boolean includeUsed) {
        return DataScopeContext.runUnscoped(() -> {
            Set<Long> ids = new java.util.LinkedHashSet<>();
            if (ministryId == null) {
                goodsCategoryMinistryRepository.findAll().forEach(m -> ids.add(m.getGoodsCategoryId()));
            } else {
                Warehouse ministry = warehouseRepository.findById(ministryId)
                        .filter(OpeningStockServiceImpl::isMinistryRoot)
                        .orElse(null);
                if (ministry == null) {
                    return ids;
                }
                goodsCategoryMinistryRepository.findByMinistryCode(ministry.getCode())
                        .forEach(m -> ids.add(m.getGoodsCategoryId()));
            }
            if (includeUsed) {
                ids.addAll(usedCategoryIds(ministryId));
            }
            return ids;
        });
    }

    /**
     * Danh mục hàng của các bản ghi tồn kho ĐÃ CÓ trong Bộ {@code ministryId} (null ⇒ mọi Bộ). Gọi trong
     * {@code runUnscoped}. Lấy theo GOODS.GOODS_CATEGORY_ID của hàng, nên khớp đúng cột "Danh mục hàng DTQG" của lưới.
     */
    private Set<Long> usedCategoryIds(Long ministryId) {
        Set<Long> warehouseIds = subtreeOrNull(ministryId);
        if (warehouseIds != null && warehouseIds.isEmpty()) {
            return Set.of();
        }
        List<Long> goodsIds = repository.findAll(OpeningStockSpecification.inWarehouses(warehouseIds)).stream()
                .map(OpeningStock::getGoodsId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (goodsIds.isEmpty()) {
            return Set.of();
        }
        return goodsRepository.findByGoodsIdIn(goodsIds).stream()
                .map(Goods::getGoodsCategoryId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
    }

    @Override
    @Transactional(readOnly = true)
    public List<OpeningStockGoodsOptionDto> getGoods(Long ministryId, Long goodsCategoryId, boolean includeUsed) {
        // Chọn Danh mục ⇒ hàng của danh mục đó; để "Tất cả" ⇒ hàng của mọi danh mục thuộc Bộ (cùng tập với ô Danh mục).
        Set<Long> categoryIds = goodsCategoryId != null
                ? Set.of(goodsCategoryId)
                : categoryIdsOf(ministryId, includeUsed);
        if (categoryIds.isEmpty()) {
            return List.of();
        }
        Map<String, String> unitNames = unitNameLookup.names();
        return DataScopeContext.runUnscoped(() -> goodsRepository.findByGoodsCategoryIdIn(categoryIds)).stream()
                .filter(g -> g.getGoodsCode() != null && isActive(g.getStatus()))
                .sorted(java.util.Comparator.comparing(Goods::getGoodsCode))
                .map(g -> {
                    String uomName = UnitNameLookup.name(unitNames, g.getUom());
                    return new OpeningStockGoodsOptionDto(g.getGoodsId(), g.getGoodsName(), g.getGoodsCode(), uomName, uomName);
                })
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<QualityOptionDto> getWarehouses(Long ministryId, Long goodsCategoryId, Long goodsId) {
        // Bỏ phân quyền dữ liệu như getMinistries: danh sách lựa chọn phải đủ kho mà lưới đang hiển thị.
        return DataScopeContext.runUnscoped(() -> {
            Map<Long, Warehouse> nodes = warehouseTreeHelper.allNodes();
            // Kho thuộc cây của một Bộ (mọi cấp, kể cả nút gốc) — tránh lẫn nút ngoài cây Bộ/Ngành (vd Chi cục).
            Set<Long> inScope = nodes.values().stream()
                    .filter(w -> isActiveWarehouse(w) && w.getCode() != null)
                    .filter(w -> {
                        Warehouse root = rootOf(w, nodes);
                        return root != null && (ministryId == null || root.getId().equals(ministryId));
                    })
                    .map(Warehouse::getId)
                    .collect(Collectors.toCollection(java.util.LinkedHashSet::new));
            if (goodsCategoryId != null || goodsId != null) {
                // Có chọn danh mục / hàng ⇒ chỉ kho đã có tồn kho của chúng (trong phạm vi Bộ).
                Set<Long> withStock = repository.findAll(OpeningStockSpecification.inWarehouses(inScope)
                                .and(OpeningStockSpecification.hasGoodsCategoryId(goodsCategoryId))
                                .and(OpeningStockSpecification.hasGoodsId(goodsId))).stream()
                        .map(OpeningStock::getWarehouseId)
                        .filter(Objects::nonNull)
                        .collect(Collectors.toSet());
                inScope.retainAll(withStock);
            }
            return inScope.stream()
                    .map(nodes::get)
                    .sorted(java.util.Comparator.comparing(Warehouse::getCode))
                    .map(w -> QualityOptionDto.builder().value(w.getId()).label(w.getName()).code(w.getCode()).build())
                    .toList();
        });
    }

    // ------------------------------------------------------------------ nhập từ file

    @Override
    @Transactional(readOnly = true)
    public byte[] importTemplate() {
        ImportContext ctx = loadImportContext();
        List<Warehouse> ministries = ctx.ministryByCode().values().stream()
                .sorted(java.util.Comparator.comparing(Warehouse::getCode)).toList();
        Set<String> ministryCodes = ctx.ministryByCode().keySet();

        // Chỉ danh mục được ít nhất 1 Bộ/Ngành quản lý, và hàng thuộc các danh mục đó.
        List<GoodsCategory> categories = ctx.categoryByCode().values().stream()
                .filter(c -> ministryCodes.stream().anyMatch(m -> ctx.categoryMinistry().contains(c.getId() + "|" + m)))
                .sorted(java.util.Comparator.comparing(GoodsCategory::getCategoryCode)).toList();
        Map<Long, GoodsCategory> categoryById = categories.stream()
                .collect(Collectors.toMap(GoodsCategory::getId, Function.identity()));
        List<String[]> goodsRows = ctx.goodsByCode().values().stream()
                .filter(g -> categoryById.containsKey(g.getGoodsCategoryId()))
                .sorted(java.util.Comparator.comparing(Goods::getGoodsCode))
                .map(g -> {
                    GoodsCategory c = categoryById.get(g.getGoodsCategoryId());
                    return new String[]{g.getGoodsCode(), g.getGoodsName(), c.getCategoryCode(), c.getCategoryName()};
                })
                .toList();

        // Kho dự trữ = mọi nút trong cây của các Bộ/Ngành (chọn được ở mọi cấp, kể cả nút gốc).
        List<String[]> warehouseRows = ctx.nodes().values().stream()
                .filter(w -> rootOf(w, ctx.nodes()) != null)
                .sorted(java.util.Comparator.comparing(Warehouse::getCode))
                .map(w -> {
                    Warehouse parent = w.getParentId() == null ? null : ctx.nodes().get(w.getParentId());
                    return new String[]{w.getCode(), w.getName(), parent == null ? "" : parent.getName()};
                })
                .toList();

        return excelHelper.buildTemplate(
                ministries.stream().map(w -> new String[]{w.getCode(), w.getName()}).toList(),
                categories.stream().map(c -> new String[]{c.getCategoryCode(), c.getCategoryName()}).toList(),
                goodsRows,
                warehouseRows);
    }

    @Override
    public OpeningStockImportResultDto importFile(MultipartFile file) {
        if (file == null || file.isEmpty() || !OpeningStockExcelHelper.isSupported(file.getOriginalFilename())) {
            throw new ValidationException(messageHelper.getMessage("openingStock.import.file.unsupported"));
        }
        log.info("Bắt đầu nhập tồn kho ban đầu Bộ/Ngành từ file: {}", file.getOriginalFilename());
        byte[] content;
        List<OpeningStockExcelHelper.ImportRow> rows;
        try {
            content = file.getBytes();
            rows = excelHelper.read(content);
        } catch (IOException e) {
            throw new ValidationException(messageHelper.getMessage("openingStock.import.file.unreadable"));
        } catch (OpeningStockExcelHelper.ImportException e) {
            throw new ValidationException(messageHelper.getMessage(e.getMessageKey(), e.getArgs()));
        }
        if (rows.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("openingStock.import.file.empty"));
        }

        ImportContext ctx = loadImportContext();
        // Khóa (hàng|kho) → dòng đầu tiên NHẬP ĐƯỢC chiếm khóa. Dòng lỗi không chiếm khóa (đặc tả).
        Map<String, Integer> firstLineByKey = new HashMap<>();
        Map<Integer, String> errorsByRowIndex = new LinkedHashMap<>();
        List<String> errors = new ArrayList<>();
        List<OpeningStock> toSave = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
        String username = CoreUtils.getUsername();

        for (OpeningStockExcelHelper.ImportRow row : rows) {
            List<String> rowErrors = new ArrayList<>();
            OpeningStock entity = parseImportRow(row, ctx, firstLineByKey, rowErrors);
            if (entity == null) {
                String joined = String.join("; ", rowErrors);
                String withPrefix = messageHelper.getMessage("openingStock.import.row.prefix", String.valueOf(row.line()), joined);
                errorsByRowIndex.put(row.rowIndex(), withPrefix); // file kết quả cũng có tiền tố "Dòng N:"
                errors.add(withPrefix);
                continue;
            }
            entity.setCreatedAt(now);
            entity.setCreatedBy(username);
            entity.setUpdatedAt(now);
            entity.setUpdatedBy(username);
            toSave.add(entity);
        }
        List<OpeningStock> saved = repository.saveAll(toSave);
        saved.forEach(openingLedger::post);

        int total = rows.size();
        OpeningStockImportResultDto.OpeningStockImportResultDtoBuilder result = OpeningStockImportResultDto.builder()
                .total(total)
                .imported(toSave.size())
                .skipped(errors.size())
                .errors(errors);
        if (errors.isEmpty()) {
            result.message(messageHelper.getMessage("openingStock.import.result",
                    String.valueOf(toSave.size()), String.valueOf(total)));
        } else {
            result.message(messageHelper.getMessage("openingStock.import.resultWithErrors",
                            String.valueOf(toSave.size()), String.valueOf(total), String.valueOf(errors.size())))
                    .resultFileName(OpeningStockExcelHelper.resultFileName(content))
                    .resultFileBase64(Base64.getEncoder().encodeToString(excelHelper.buildResult(content, errorsByRowIndex)));
        }
        log.info("Nhập tồn kho ban đầu Bộ/Ngành xong: {}/{} dòng, {} dòng lỗi", toSave.size(), total, errors.size());
        return result.build();
    }

    /**
     * Kiểm tra 1 dòng theo thứ tự đặc tả: bắt buộc → Bộ/Ngành (khớp CHỈ theo Mã) → Danh mục / Tên hàng / Kho thuộc Bộ /
     * danh mục đã khớp → Thời điểm chốt trong khoảng N → Số tồn, Đơn giá → trùng trong file → trùng với hệ thống.
     *
     * @return entity sẵn sàng lưu, hoặc {@code null} khi dòng lỗi (lý do ghi vào {@code rowErrors})
     */
    private OpeningStock parseImportRow(OpeningStockExcelHelper.ImportRow row, ImportContext ctx,
                                        Map<String, Integer> firstLineByKey, List<String> rowErrors) {
        for (OpeningStockExcelHelper.ImportColumn column : OpeningStockExcelHelper.ImportColumn.values()) {
            if (column.required && row.cell(column).isBlank()) {
                rowErrors.add(messageHelper.getMessage("openingStock.import.row.required", column.label));
            }
        }
        if (!rowErrors.isEmpty()) {
            return null;
        }

        RowRefs refs = resolveRowRefs(row, ctx, rowErrors);
        RowValues values = parseRowValues(row, ctx, rowErrors);
        if (!rowErrors.isEmpty()) {
            return null;
        }
        return toOpeningStock(row, ctx, firstLineByKey, rowErrors, refs, values);
    }

    /** Bộ/Ngành, hàng hóa và kho của dòng — null ở mục nào thì lỗi tương ứng đã ghi vào {@code rowErrors}. */
    private RowRefs resolveRowRefs(OpeningStockExcelHelper.ImportRow row, ImportContext ctx, List<String> rowErrors) {
        String ministryCode = row.cell(OpeningStockExcelHelper.ImportColumn.MINISTRY);
        Warehouse ministry = ctx.ministryByCode().get(codeKey(ministryCode));
        if (ministry == null) {
            rowErrors.add(messageHelper.getMessage("openingStock.import.row.ministry.notFound", ministryCode));
        }
        GoodsCategory category = resolveCategory(row, ctx, ministry, rowErrors);
        Goods goods = resolveGoods(row, ctx, category, rowErrors);
        Warehouse warehouse = resolveWarehouse(row, ctx, ministry, rowErrors);
        return new RowRefs(ministry, goods, warehouse);
    }

    private GoodsCategory resolveCategory(OpeningStockExcelHelper.ImportRow row, ImportContext ctx,
                                          Warehouse ministry, List<String> rowErrors) {
        String categoryCode = row.cell(OpeningStockExcelHelper.ImportColumn.GOODS_CATEGORY_CODE);
        GoodsCategory category = ctx.categoryByCode().get(codeKey(categoryCode));
        if (category == null) {
            rowErrors.add(messageHelper.getMessage("openingStock.import.row.goodsCategory.notFound", categoryCode));
        } else if (ministry != null && !ctx.categoryMinistry().contains(category.getId() + "|" + codeKey(ministry.getCode()))) {
            rowErrors.add(messageHelper.getMessage("openingStock.import.row.goodsCategory.notInMinistry",
                    categoryCode, ministry.getName()));
        }
        return category;
    }

    private Goods resolveGoods(OpeningStockExcelHelper.ImportRow row, ImportContext ctx, GoodsCategory category,
                               List<String> rowErrors) {
        String goodsCode = row.cell(OpeningStockExcelHelper.ImportColumn.GOODS_CODE);
        Goods goods = ctx.goodsByCode().get(codeKey(goodsCode));
        if (goods == null) {
            rowErrors.add(messageHelper.getMessage("openingStock.import.row.goods.notFound", goodsCode));
        } else if (category != null && !category.getId().equals(goods.getGoodsCategoryId())) {
            String categoryCode = row.cell(OpeningStockExcelHelper.ImportColumn.GOODS_CATEGORY_CODE);
            rowErrors.add(messageHelper.getMessage("openingStock.import.row.goods.notInCategory", goodsCode, categoryCode));
        }
        return goods;
    }

    /** Kho: chỉ tra khi đã khớp được Bộ/Ngành (không có Bộ thì lỗi Bộ đã ghi rồi, không báo thêm lỗi kho). */
    private Warehouse resolveWarehouse(OpeningStockExcelHelper.ImportRow row, ImportContext ctx, Warehouse ministry,
                                       List<String> rowErrors) {
        if (ministry == null) {
            return null;
        }
        String warehouseCode = row.cell(OpeningStockExcelHelper.ImportColumn.WAREHOUSE_CODE);
        // Mã kho không bắt buộc duy nhất toàn bảng — chọn nút cùng mã nằm trong cây của đúng Bộ đã khớp.
        Warehouse warehouse = ctx.warehousesByCode().getOrDefault(codeKey(warehouseCode), List.of()).stream()
                .filter(w -> {
                    Warehouse root = rootOf(w, ctx.nodes());
                    return root != null && root.getId().equals(ministry.getId());
                })
                .findFirst().orElse(null);
        if (warehouse == null) {
            rowErrors.add(messageHelper.getMessage("openingStock.import.row.warehouse.notInMinistry",
                    warehouseCode, ministry.getName()));
        }
        return warehouse;
    }

    /** Thời điểm chốt, số tồn, đơn giá, ghi chú — giá trị lỗi để null và ghi lỗi vào {@code rowErrors}. */
    private RowValues parseRowValues(OpeningStockExcelHelper.ImportRow row, ImportContext ctx, List<String> rowErrors) {
        String dateText = row.cell(OpeningStockExcelHelper.ImportColumn.OPENING_DATE);
        LocalDate openingDate = parseDate(dateText);
        if (openingDate == null) {
            rowErrors.add(messageHelper.getMessage("openingStock.import.row.openingDate.invalid", dateText));
        } else if (openingDate.isBefore(ctx.dateFrom()) || openingDate.isAfter(ctx.dateTo())) {
            rowErrors.add(messageHelper.getMessage("openingStock.import.row.openingDate.range",
                    OpeningStockExcelHelper.formatDate(ctx.dateFrom()), OpeningStockExcelHelper.formatDate(ctx.dateTo())));
        }

        String qtyText = row.cell(OpeningStockExcelHelper.ImportColumn.QTY);
        BigDecimal qty = parseAmount(qtyText);
        if (qty == null) {
            rowErrors.add(messageHelper.getMessage("openingStock.import.row.qty.invalid", qtyText));
        }
        String priceText = row.cell(OpeningStockExcelHelper.ImportColumn.UNIT_PRICE);
        BigDecimal unitPrice = parseAmount(priceText);
        if (unitPrice == null) {
            rowErrors.add(messageHelper.getMessage("openingStock.import.row.unitPrice.invalid", priceText));
        }
        String note = trimToNull(row.cell(OpeningStockExcelHelper.ImportColumn.NOTE));
        if (note != null && note.length() > NOTE_MAX_LENGTH) {
            rowErrors.add(messageHelper.getMessage("openingStock.import.row.note.tooLong", String.valueOf(NOTE_MAX_LENGTH)));
        }
        return new RowValues(openingDate, qty, unitPrice, note);
    }

    /** Kiểm trùng trong file / với hệ thống rồi dựng entity; chỉ gọi khi dòng không còn lỗi nào. */
    private OpeningStock toOpeningStock(OpeningStockExcelHelper.ImportRow row, ImportContext ctx,
                                        Map<String, Integer> firstLineByKey, List<String> rowErrors,
                                        RowRefs refs, RowValues values) {
        // Không còn lỗi nghĩa là Bộ, hàng hóa và kho đều đã tra được (mọi nhánh null ở trên đều ghi lỗi vào rowErrors).
        // Khẳng định tường minh để nếu ai làm vỡ bất biến này thì nổ ngay tại đây thay vì NullPointerException khó hiểu.
        Warehouse ministry = Objects.requireNonNull(refs.ministry(), "ministry");
        Goods goods = Objects.requireNonNull(refs.goods(), "goods");
        Warehouse warehouse = Objects.requireNonNull(refs.warehouse(), "warehouse");

        String key = goods.getGoodsId() + "|" + warehouse.getId();
        Integer firstLine = firstLineByKey.get(key);
        if (firstLine != null) {
            rowErrors.add(messageHelper.getMessage("openingStock.import.row.duplicateInFile",
                    ministry.getName(), goods.getGoodsName(), warehouse.getName(), String.valueOf(firstLine)));
            return null;
        }
        if (ctx.existingKeys().contains(key)) {
            rowErrors.add(messageHelper.getMessage("openingStock.import.row.duplicateInDb",
                    ministry.getName(), goods.getGoodsName(), warehouse.getName()));
            return null;
        }
        firstLineByKey.put(key, row.line());

        return OpeningStock.builder()
                .openingDate(values.openingDate())
                .goodsId(goods.getGoodsId())
                .warehouseId(warehouse.getId())
                .qty(values.qty())
                .unitPrice(values.unitPrice())
                .note(values.note())
                .build();
    }

    /** Bộ/Ngành, hàng hóa, kho đã tra được của một dòng (mục nào không tra được thì null). */
    private record RowRefs(Warehouse ministry, Goods goods, Warehouse warehouse) {
    }

    /** Giá trị đã đọc của một dòng (mục nào lỗi thì null). */
    private record RowValues(LocalDate openingDate, BigDecimal qty, BigDecimal unitPrice, String note) {
    }

    /**
     * Danh mục tra cứu cho cả file nạp MỘT lần (không truy vấn theo từng dòng). Bỏ phân quyền dữ liệu: đây là kiểm tra
     * toàn vẹn — không thấy bản ghi của người khác thì check trùng sai (CLAUDE.md §16b).
     */
    private ImportContext loadImportContext() {
        return DataScopeContext.runUnscoped(() -> {
            Map<Long, Warehouse> nodes = warehouseTreeHelper.allNodes();
            Map<String, Warehouse> ministryByCode = nodes.values().stream()
                    .filter(OpeningStockServiceImpl::isMinistryRoot)
                    .filter(w -> w.getCode() != null)
                    .collect(Collectors.toMap(w -> codeKey(w.getCode()), Function.identity(), (a, b) -> a));
            Map<String, List<Warehouse>> warehousesByCode = nodes.values().stream()
                    .filter(w -> w.getCode() != null)
                    .collect(Collectors.groupingBy(w -> codeKey(w.getCode())));
            Map<String, GoodsCategory> categoryByCode = goodsCategoryRepository.findAll().stream()
                    .filter(c -> c.getCategoryCode() != null && isActive(c.getStatus()))
                    .collect(Collectors.toMap(c -> codeKey(c.getCategoryCode()), Function.identity(), (a, b) -> a));
            Set<String> categoryMinistry = goodsCategoryMinistryRepository.findAll().stream()
                    .filter(m -> m.getMinistryCode() != null)
                    .map(m -> m.getGoodsCategoryId() + "|" + codeKey(m.getMinistryCode()))
                    .collect(Collectors.toSet());
            Map<String, Goods> goodsByCode = goodsRepository.findAll().stream()
                    .filter(g -> g.getGoodsCode() != null && isActive(g.getStatus()))
                    .collect(Collectors.toMap(g -> codeKey(g.getGoodsCode()), Function.identity(), (a, b) -> a));
            Set<String> existingKeys = repository.findAll().stream()
                    .map(o -> o.getGoodsId() + "|" + o.getWarehouseId())
                    .collect(Collectors.toSet());
            LocalDate today = today();
            return new ImportContext(nodes, ministryByCode, warehousesByCode, categoryByCode, categoryMinistry,
                    goodsByCode, existingKeys, today.minusDays(dateRangeDays()), today);
        });
    }

    /** Dữ liệu tra cứu của một lượt nhập; khóa mã đã chuẩn hóa bằng {@link #codeKey}. */
    private record ImportContext(Map<Long, Warehouse> nodes,
                                 Map<String, Warehouse> ministryByCode,
                                 Map<String, List<Warehouse>> warehousesByCode,
                                 Map<String, GoodsCategory> categoryByCode,
                                 Set<String> categoryMinistry,
                                 Map<String, Goods> goodsByCode,
                                 Set<String> existingKeys,
                                 LocalDate dateFrom,
                                 LocalDate dateTo) {
    }

    private static String codeKey(String code) {
        return code == null ? "" : code.trim().toUpperCase(java.util.Locale.ROOT);
    }

    private static boolean isActive(Integer status) {
        return status == null || status == 1;
    }

    /** {@code dd/mm/yyyy} (chấp nhận 1 chữ số ngày/tháng) hoặc {@code yyyy-mm-dd}; ngày phải tồn tại. */
    private static LocalDate parseDate(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        for (DateTimeFormatter format : IMPORT_DATE_FORMATS) {
            try {
                return LocalDate.parse(text.trim(), format);
            } catch (DateTimeParseException ignored) {
                // thử định dạng kế tiếp
            }
        }
        return null;
    }

    /** Số nguyên 1 – 99.999.999, chấp nhận dấu {@code .} phân tách hàng nghìn. */
    private static BigDecimal parseAmount(String text) {
        if (text == null) {
            return null;
        }
        String digits = text.trim().replace(".", "").replace(" ", "");
        if (!digits.matches("\\d{1,9}")) {
            return null;
        }
        BigDecimal value = new BigDecimal(digits);
        return value.signum() > 0 && value.compareTo(MAX_AMOUNT) <= 0 ? value : null;
    }

    // ------------------------------------------------------------------ validate

    private void validate(OpeningStockDto dto, Long currentId) {
        requireField(dto.getMinistryId(), "openingStock.validation.ministry.required");
        requireField(dto.getOpeningDate(), "openingStock.validation.openingDate.required");
        requireField(dto.getGoodsCategoryId(), "openingStock.validation.goodsCategory.required");
        requireField(dto.getGoodsId(), "openingStock.validation.goods.required");
        requireField(dto.getQty(), "openingStock.validation.qty.required");
        requireField(dto.getUnitPrice(), "openingStock.validation.unitPrice.required");
        requireField(dto.getWarehouseId(), "openingStock.validation.warehouse.required");

        validateOpeningDate(dto.getOpeningDate());
        requireAmount(dto.getQty(), "openingStock.validation.qty.invalid");
        requireAmount(dto.getUnitPrice(), "openingStock.validation.unitPrice.invalid");
        if (dto.getNote() != null && dto.getNote().trim().length() > NOTE_MAX_LENGTH) {
            throw new ValidationException(messageHelper.getMessage(
                    "openingStock.validation.note.tooLong", String.valueOf(NOTE_MAX_LENGTH)));
        }

        // Kiểm tra toàn vẹn — bỏ phân quyền dữ liệu (CLAUDE.md §16b): cây kho bị cắt thì không suy được nút gốc.
        Warehouse ministry = DataScopeContext.runUnscoped(() -> warehouseRepository.findById(dto.getMinistryId()))
                .filter(OpeningStockServiceImpl::isMinistryRoot)
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage("openingStock.validation.ministry.invalid")));

        Warehouse warehouse = DataScopeContext.runUnscoped(() -> warehouseRepository.findById(dto.getWarehouseId()))
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage("openingStock.validation.warehouse.notFound")));
        Map<Long, Warehouse> ancestors = DataScopeContext.runUnscoped(
                () -> warehouseTreeHelper.ancestorsOf(Set.of(warehouse.getId())));
        Warehouse root = rootOf(warehouse, ancestors);
        if (root == null || !ministry.getId().equals(root.getId())) {
            throw new ValidationException(messageHelper.getMessage(
                    "openingStock.validation.warehouse.notInMinistry", ministry.getName()));
        }

        // Danh mục hợp lệ nếu Bộ được quản lý (GOODS_CATEGORY_MINISTRY) HOẶC Bộ đã có tồn kho thuộc danh mục đó — khớp
        // combobox Danh mục của form (getGoodsCategories với includeUsed), tránh chọn được mà Lưu lại bị chặn.
        boolean categoryOfMinistry = DataScopeContext.runUnscoped(() ->
                goodsCategoryMinistryRepository.existsByGoodsCategoryIdAndMinistryCode(
                        dto.getGoodsCategoryId(), ministry.getCode())
                        || usedCategoryIds(ministry.getId()).contains(dto.getGoodsCategoryId()));
        if (!categoryOfMinistry) {
            throw new ValidationException(messageHelper.getMessage(
                    "openingStock.validation.goodsCategory.notInMinistry", ministry.getName()));
        }

        Goods goods = DataScopeContext.runUnscoped(() -> goodsRepository.findById(dto.getGoodsId()))
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage("openingStock.validation.goods.notFound")));
        if (!dto.getGoodsCategoryId().equals(goods.getGoodsCategoryId())) {
            throw new ValidationException(messageHelper.getMessage("openingStock.validation.goods.notInCategory"));
        }

        // Mỗi mặt hàng tại mỗi kho chỉ 1 bản ghi (không tính Thời điểm chốt) — bỏ phân quyền để thấy cả bản ghi
        // người khác đã nhập, nếu không sẽ lọt xuống INSERT trùng.
        boolean duplicated = DataScopeContext.runUnscoped(() -> currentId == null
                ? repository.findFirstByGoodsIdAndWarehouseId(dto.getGoodsId(), dto.getWarehouseId()).isPresent()
                : repository.existsByGoodsIdAndWarehouseIdAndIdNot(dto.getGoodsId(), dto.getWarehouseId(), currentId));
        if (duplicated) {
            throw new ValidationException(messageHelper.getMessage(
                    "openingStock.validation.duplicate", ministry.getName(), warehouse.getName()));
        }
    }

    private void requireField(Object value, String messageKey) {
        if (value == null) {
            throw new ValidationException(messageHelper.getMessage(messageKey));
        }
    }

    /** Thời điểm chốt chỉ được trong [hôm nay − N, hôm nay], không cho ngày tương lai. */
    private void validateOpeningDate(LocalDate openingDate) {
        int days = dateRangeDays();
        LocalDate today = today();
        LocalDate from = today.minusDays(days);
        if (openingDate.isBefore(from) || openingDate.isAfter(today)) {
            throw new ValidationException(messageHelper.getMessage("openingStock.validation.openingDate.range",
                    from.format(DATE_FORMAT), today.format(DATE_FORMAT), String.valueOf(days)));
        }
    }

    /** Số nguyên dương 1 – 99.999.999 (BA 26/10: không cho nhập 0). */
    private void requireAmount(BigDecimal value, String messageKey) {
        boolean integer = value.signum() == 0 || value.stripTrailingZeros().scale() <= 0;
        if (value.signum() <= 0 || value.compareTo(MAX_AMOUNT) > 0 || !integer) {
            throw new ValidationException(messageHelper.getMessage(messageKey));
        }
    }

    /** Khóa Sửa/Xóa khi ngày nhập bản ghi lần đầu (CREATED_AT) &lt; hôm nay − M. */
    private void requireEditable(OpeningStock entity, String messageKey) {
        int days = lockDays();
        if (isLocked(entity, days)) {
            throw new ValidationException(messageHelper.getMessage(messageKey, String.valueOf(days)));
        }
    }

    private boolean isLocked(OpeningStock entity, int lockDays) {
        return entity.getCreatedAt() != null
                && entity.getCreatedAt().toLocalDate().isBefore(today().minusDays(lockDays));
    }

    // ------------------------------------------------------------------ tham số N / M

    private int dateRangeDays() {
        return readDays(AppConstants.MinistryParam.CODE_DATE_RANGE_DAYS);
    }

    private int lockDays() {
        return readDays(AppConstants.MinistryParam.CODE_LOCK_DAYS);
    }

    /** Đọc số ngày từ AP_DOMAIN.VALUE; thiếu cấu hình / sai định dạng ⇒ mặc định 7 (BA 26/10). */
    private int readDays(String code) {
        List<ApDomain> configs = DataScopeContext.runUnscoped(
                () -> apDomainRepository.findByTypeActive(AppConstants.MinistryParam.TYPE));
        return configs.stream()
                .filter(c -> code.equals(c.getCode()) && c.getValue() != null)
                .findFirst()
                .map(c -> {
                    try {
                        int days = Integer.parseInt(c.getValue().trim());
                        return days >= 0 ? days : AppConstants.MinistryParam.DEFAULT_DAYS;
                    } catch (NumberFormatException e) {
                        log.warn("Tham số {} = '{}' không phải số, dùng mặc định {}", code, c.getValue(),
                                AppConstants.MinistryParam.DEFAULT_DAYS);
                        return AppConstants.MinistryParam.DEFAULT_DAYS;
                    }
                })
                .orElse(AppConstants.MinistryParam.DEFAULT_DAYS);
    }

    // ------------------------------------------------------------------ cây kho

    /**
     * Nút và cả nhánh con; {@code null} khi không lọc. Bỏ phân quyền dữ liệu (CLAUDE.md §16b): combobox Bộ/Ngành liệt kê
     * mọi Bộ ({@link #getMinistries}), nên lọc theo một Bộ người dùng chưa được cấp quyền kho vẫn phải ra đúng nhánh —
     * nếu không {@code existsById} trả {@code false} và danh sách rỗng.
     */
    private Set<Long> subtreeOrNull(Long nodeId) {
        return nodeId == null ? null : DataScopeContext.runUnscoped(() -> warehouseTreeHelper.nodesUnder(nodeId));
    }

    /** Nút kho có tên (bỏ dấu, khớp chứa) chứa từ khóa — kèm mọi nút con ⇒ gõ tên Bộ ra hết kho của Bộ đó. */
    private Set<Long> warehousesMatching(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return Set.of();
        }
        String kw = normalize(keyword.trim());
        // Bỏ phân quyền dữ liệu như subtreeOrNull: tìm nhanh theo tên Bộ/kho phải thấy cả Bộ chưa được cấp quyền kho.
        Map<Long, Warehouse> all = DataScopeContext.runUnscoped(warehouseTreeHelper::allNodes);
        Set<Long> matched = all.values().stream()
                .filter(w -> w.getName() != null && normalize(w.getName()).contains(kw))
                .map(Warehouse::getId)
                .collect(Collectors.toSet());
        if (matched.isEmpty()) {
            return Set.of();
        }
        return all.values().stream()
                .filter(w -> matched.stream().anyMatch(id -> WarehouseTreeHelper.hasAncestor(w, id, all)))
                .map(Warehouse::getId)
                .collect(Collectors.toSet());
    }

    private static String normalize(String text) {
        String noAccent = DIACRITICS.matcher(Normalizer.normalize(text, Normalizer.Form.NFD)).replaceAll("");
        return noAccent.replace('đ', 'd').replace('Đ', 'D').toUpperCase();
    }

    /** Nút gốc Bộ/Ngành: không có cha và không có cấp (hanx 21/10, D6). */
    private static boolean isMinistryRoot(Warehouse node) {
        return node.getParentId() == null && node.getWhLevel() == null;
    }

    /** Đi ngược theo PARENT_ID tới nút gốc; {@code null} nếu nút gốc không phải Bộ/Ngành. */
    private static Warehouse rootOf(Warehouse node, Map<Long, Warehouse> nodes) {
        Warehouse cur = node;
        int guard = 0;
        while (cur != null && cur.getParentId() != null && guard++ < MAX_DEPTH) {
            cur = nodes.get(cur.getParentId());
        }
        return cur != null && isMinistryRoot(cur) ? cur : null;
    }

    // ------------------------------------------------------------------ enrich

    private OpeningStock findOrThrow(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ValidationException(messageHelper.getMessage("openingStock.notFound")));
    }

    private OpeningStockDto toEnrichedDto(OpeningStock entity) {
        return toEnrichedDtos(List.of(entity)).get(0);
    }

    /** Điền Bộ/Ngành, Danh mục, Tên hàng, ĐVT, Kho, Giá trị, cờ Sửa/Xóa — nạp theo LÔ, không N+1. */
    private List<OpeningStockDto> toEnrichedDtos(List<OpeningStock> entities) {
        if (entities.isEmpty()) {
            return new ArrayList<>();
        }
        Map<Long, Goods> goodsById = loadGoodsById(entities);
        Map<Long, GoodsCategory> categoryById = loadCategoryById(goodsById.values());

        Set<Long> warehouseIds = entities.stream().map(OpeningStock::getWarehouseId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, Warehouse> nodes = DataScopeContext.runUnscoped(() -> warehouseTreeHelper.ancestorsOf(warehouseIds));

        Map<String, String> unitNames = unitNameLookup.names();
        int lockDays = lockDays();
        List<OpeningStockDto> result = new ArrayList<>(entities.size());
        for (OpeningStock entity : entities) {
            OpeningStockDto dto = mapper.toDto(entity);
            fillGoods(dto, goodsById.get(entity.getGoodsId()), categoryById);
            fillWarehouse(dto, nodes.get(entity.getWarehouseId()), nodes);


            Goods goods = goodsById.get(entity.getGoodsId());
            if (goods != null) {
                dto.setGoodsCode(goods.getGoodsCode());
                dto.setGoodsName(goods.getGoodsName());
                // Giống màn Nhập hàng: `uom` trả TÊN ĐVT để FE bind uom là hiện tên; uomName giữ cho client đã dùng.
                String uomName = UnitNameLookup.name(unitNames, goods.getUom());
                dto.setUom(uomName);
                dto.setUomName(uomName);
                dto.setGoodsCategoryId(goods.getGoodsCategoryId());
                GoodsCategory category = categoryById.get(goods.getGoodsCategoryId());
                if (category != null) {
                    dto.setGoodsCategoryCode(category.getCategoryCode());
                    dto.setGoodsCategoryName(category.getCategoryName());
                }
            }

            Warehouse warehouse = nodes.get(entity.getWarehouseId());
            if (warehouse != null) {
                dto.setWarehouseCode(warehouse.getCode());
                dto.setWarehouseName(warehouse.getName());
                Warehouse ministry = rootOf(warehouse, nodes);
                if (ministry != null) {
                    dto.setMinistryId(ministry.getId());
                    dto.setMinistryCode(ministry.getCode());
                    dto.setMinistryName(ministry.getName());
                }
            }
            if (entity.getQty() != null && entity.getUnitPrice() != null) {
                dto.setTotalValue(entity.getQty().multiply(entity.getUnitPrice()));
            }
            dto.setEditable(!isLocked(entity, lockDays));
            result.add(dto);
        }
        return result;
    }

    private Map<Long, Goods> loadGoodsById(List<OpeningStock> entities) {
        List<Long> goodsIds = entities.stream().map(OpeningStock::getGoodsId).filter(Objects::nonNull).distinct().toList();
        if (goodsIds.isEmpty()) {
            return Map.of();
        }
        return DataScopeContext.runUnscoped(() -> goodsRepository.findByGoodsIdIn(goodsIds)).stream()
                .collect(Collectors.toMap(Goods::getGoodsId, Function.identity(), (a, b) -> a));
    }

    private Map<Long, GoodsCategory> loadCategoryById(Collection<Goods> goods) {
        List<Long> categoryIds = goods.stream()
                .map(Goods::getGoodsCategoryId).filter(Objects::nonNull).distinct().toList();
        if (categoryIds.isEmpty()) {
            return Map.of();
        }
        return DataScopeContext.runUnscoped(() -> goodsCategoryRepository.findByIdIn(categoryIds)).stream()
                .collect(Collectors.toMap(GoodsCategory::getId, Function.identity(), (a, b) -> a));
    }

    private static void fillGoods(OpeningStockDto dto, Goods goods, Map<Long, GoodsCategory> categoryById) {
        if (goods == null) {
            return;
        }
        dto.setGoodsCode(goods.getGoodsCode());
        dto.setGoodsName(goods.getGoodsName());
        dto.setUom(goods.getUom());
        dto.setGoodsCategoryId(goods.getGoodsCategoryId());
        GoodsCategory category = categoryById.get(goods.getGoodsCategoryId());
        if (category != null) {
            dto.setGoodsCategoryCode(category.getCategoryCode());
            dto.setGoodsCategoryName(category.getCategoryName());
        }
    }

    private static void fillWarehouse(OpeningStockDto dto, Warehouse warehouse, Map<Long, Warehouse> nodes) {
        if (warehouse == null) {
            return;
        }
        dto.setWarehouseCode(warehouse.getCode());
        dto.setWarehouseName(warehouse.getName());
        Warehouse ministry = rootOf(warehouse, nodes);
        if (ministry != null) {
            dto.setMinistryId(ministry.getId());
            dto.setMinistryCode(ministry.getCode());
            dto.setMinistryName(ministry.getName());
        }
    }

    private static LocalDate today() {
        return LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
