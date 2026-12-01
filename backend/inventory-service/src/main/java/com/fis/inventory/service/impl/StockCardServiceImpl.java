package com.fis.inventory.service.impl;

import com.fis.common.constants.ZoneIdConstants;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.data.service.impl.BaseServiceImpl;
import com.fis.data.util.JpaOrderUtils;
import com.fis.datapermission.context.DataScopeContext;
import com.fis.inventory.constants.AppConstants;
import com.fis.inventory.dto.StockCardDto;
import com.fis.inventory.dto.StockLedgerDto;
import com.fis.inventory.entity.Goods;
import com.fis.inventory.entity.StockCard;
import com.fis.inventory.entity.StockLedger;
import com.fis.inventory.entity.Warehouse;
import com.fis.inventory.model.mapper.StockCardMapper;
import com.fis.inventory.model.mapper.StockLedgerMapper;
import com.fis.inventory.model.request.DocSubmitRequestDto;
import com.fis.inventory.model.repo.StockQtySum;
import com.fis.inventory.model.request.StockCardFilterRequest;
import com.fis.inventory.repository.GoodsCategoryRepository;
import com.fis.inventory.repository.GoodsRepository;
import com.fis.inventory.repository.StockCardRepository;
import com.fis.inventory.repository.StockLedgerRepository;
import com.fis.inventory.repository.WarehouseRepository;
import com.fis.inventory.service.StockCardService;
import com.fis.inventory.service.DocNoSequenceGenerator;
import com.fis.inventory.specification.StockCardSpecification;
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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.fis.inventory.service.impl.WarehouseTreeHelper.idAt;
import static com.fis.inventory.service.impl.WarehouseTreeHelper.nameAt;

/**
 * Nghiệp vụ Thẻ kiểm kê — tài liệu `business/docs/nhap-hang/luu-kho/the-kiem-ke.md`.
 *
 * <p>Header ở STOCK_CARD (CARD_TYPE = COUNT_CARD), dòng ở STOCK_LEDGER; cả hai ghi trong MỘT
 * transaction. Chi cục / Điểm kho / Nhà kho / Ngăn / Lô suy ngược từ {@code WAREHOUSE_ID} (nút Lô, hoặc
 * Ngăn khi bỏ trống Lô) theo cây kho — cùng cách {@link WorkflowListEnricher} làm cho các chứng từ nhập hàng.</p>
 *
 * <p>Bảng chi tiết do hệ thống sinh từ nguồn tồn theo Ngăn/Lô + Đơn giá + Loại hàng (xem
 * {@code stockRows}); người dùng chỉ nhập Số lượng tồn (thực tế kiểm kê).</p>
 *
 * <p>Luồng duyệt được triển khai qua {@link StockCardWorkflowSupport}: 5 trạng thái (Dự thảo / Chờ duyệt / Đã duyệt / Từ chối / Đã hủy).</p>
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class StockCardServiceImpl extends BaseServiceImpl<StockCard, Long, StockCardRepository>
        implements StockCardService {

    private static final String CARD_TYPE = "COUNT_CARD";
    private static final String CARD_NO_PREFIX = "TKK";
    /**
     * Chiều dùng làm KHÓA bộ đếm số thẻ (DOC_NO_SEQUENCE: bảng + chiều + năm + tiền tố). Thẻ kiểm kê không có chiều
     * nhập/xuất thật; giữ IMPORT vì các thẻ đã cấp số theo bộ đếm này — ĐỔI giá trị sẽ tạo bộ đếm mới, đếm lại từ
     * 001 và có thể trùng CARD_NO (UNIQUE) của thẻ đã có.
     */
    private static final String CARD_NO_DIRECTION = AppConstants.Direction.IMPORT;
    private static final String TABLE = "STOCK_CARD";
    private static final String STATUS_DRAFT = AppConstants.ApprovalStatus.DRAFT;
    /** Tiền tố message key (§14 CLAUDE.md). */
    private static final String MSG = "stockCard";
    private static final int ACTIVE = 1;
    /** Xuất Excel không phân trang — chặn trên để 1 lần bấm không kéo cả bảng. */
    private static final int EXPORT_LIMIT = 5000;
    /** Diễn giải thẻ kiểm kê tối đa 1000 ký tự (cột STOCK_CARD.DESCRIPTION là CLOB, dùng chung với thẻ kho — thẻ kho 10000). */
    private static final int DESCRIPTION_MAX_LENGTH = 1000;
    /** the-kiem-ke.md: danh sách phân trang 10/20/50 dòng mỗi trang. */
    private static final Set<Integer> PAGE_SIZES = Set.of(10, 20, 50, 100);

    private final MessageHelper messageHelper;
    private final DocNoSequenceGenerator docNoGenerator;
    private final StockCardMapper stockCardMapper;
    private final StockLedgerMapper stockLedgerMapper;
    private final StockLedgerRepository stockLedgerRepository;
    private final WarehouseRepository warehouseRepository;
    private final GoodsRepository goodsRepository;
    private final UnitNameLookup unitNameLookup;
    private final GoodsCategoryRepository goodsCategoryRepository;
    private final DocWorkflowSupport workflow;
    private final StockCardExcelHelper stockCardExcelHelper;
    private final StockCardWorkflowSupport stockCardWorkflowSupport;
    private final WarehouseTreeHelper tree;

    @Override
    public StockCardDto createStockCard(StockCardDto dto) {
        log.info("Bắt đầu tạo thẻ kiểm kê: warehouseId={}", dto.getWarehouseId());
        try {
            List<BigDecimal> prices = validate(dto);
            List<StockLedgerDto> lines = buildLines(dto, prices);

            StockCard card = stockCardMapper.toEntity(dto);
            card.setStockCardId(null);
            card.setUnitPrice(prices.get(0));
            // Cột duyệt chỉ do luồng duyệt ghi — không nhận giá trị client gửi lên
            card.setApprovedBy(null);
            card.setCardType(CARD_TYPE);
            card.setCardNo(docNoGenerator.next(CARD_NO_PREFIX, TABLE, CARD_NO_DIRECTION, null));
            // Ngày lập thẻ = ngày hiện tại (ô readonly trên form); không nhận giá trị client gửi lên.
            card.setCardDate(LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
            card.setPeriodYear(card.getCardDate().getYear());
            card.setApprovalStatus(STATUS_DRAFT);
            card.setStatus(ACTIVE);
            card.setCreatedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
            card.setCreatedBy(CoreUtils.getUsername());
            StockCard saved = repo.save(card);

            replaceLines(saved.getStockCardId(), lines);
            saved = submitIfRequested(saved, dto.getSubmit());

            log.info("Tạo thẻ kiểm kê thành công: id={}, cardNo={}", saved.getStockCardId(), saved.getCardNo());
            return toDetailDto(saved);
        } catch (Exception e) {
            log.error("Lỗi khi tạo thẻ kiểm kê: {}", e.getMessage(), e);
            throw e;
        }
    }

    @Override
    public StockCardDto updateStockCard(StockCardDto dto) {
        log.info("Bắt đầu cập nhật thẻ kiểm kê: id={}", dto.getStockCardId());
        if (dto.getStockCardId() == null) {
            throw new ValidationException(messageHelper.getMessage("stockCard.validation.id.required"));
        }
        StockCard existing = loadOrThrow(dto.getStockCardId());
        // Tài liệu: nút Chỉnh sửa chỉ hiện với Dự thảo
        workflow.requireStatus(MSG, existing.getApprovalStatus(), STATUS_DRAFT);

        List<BigDecimal> prices = validate(dto);
        // Lấy lại tồn ở thời điểm lưu — dòng cũ bị thay hết
        List<StockLedgerDto> lines = buildLines(dto, prices);

        existing.setCutoffTime(dto.getCutoffTime());
        existing.setWarehouseId(dto.getWarehouseId());
        existing.setUnitPrice(prices.get(0));
        existing.setDescription(dto.getDescription());
        // CARD_NO / CARD_DATE giữ nguyên: sửa thẻ không đổi số và ngày lập
        existing.setUpdatedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
        existing.setUpdatedBy(CoreUtils.getUsername());
        StockCard saved = repo.save(existing);

        replaceLines(saved.getStockCardId(), lines);
        saved = submitIfRequested(saved, dto.getSubmit());

        log.info("Cập nhật thẻ kiểm kê thành công: id={}", saved.getStockCardId());
        return toDetailDto(saved);
    }

    /**
     * "Lưu và gửi duyệt" (the-kiem-ke.md): gửi duyệt ngay trong transaction đang lưu thẻ, nên lỗi gửi duyệt
     * (vd thiếu Số văn bản khi trình ký ngoài) làm cả thao tác lưu bị hủy — không để thẻ ở lại Dự thảo.
     * {@code submit} null = chỉ lưu Dự thảo.
     *
     * <p>Trình ký ngoài chuyển thẻ sang Đã duyệt ngay, nên phải chụp số tồn hệ thống tính ở đây (cùng
     * {@link #submitStockCard}); bỏ bước này thì thẻ Đã duyệt có BOOK_QTY rỗng và bị tính lại mỗi lần mở.</p>
     */
    private StockCard submitIfRequested(StockCard saved, DocSubmitRequestDto submit) {
        if (submit == null) {
            return saved;
        }
        stockCardWorkflowSupport.submit(saved, MSG, submit.getSignSubmitMode(), submit.getExtApprovalNo(),
                submit.getExtApprovalDate(), submit.getDocumentIds());
        StockCard submitted = repo.save(saved);
        freezeBookQtyIfApproved(submitted);
        return submitted;
    }

    @Override
    @Transactional(readOnly = true)
    public StockCardDto getStockCardById(Long id) {
        log.info("Lấy chi tiết thẻ kiểm kê: id={}", id);
        return toDetailDto(loadOrThrow(id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<BigDecimal> getLotPrices(Long warehouseId, Long goodsCategoryId) {
        // "Đang có tồn" = tồn tính đến HIỆN TẠI còn > 0; Thời điểm kiểm kê chỉ ảnh hưởng Bảng chi tiết
        return stockRows(new StockLookup(List.of(warehouseId)), warehouseId, goodsCategoryId,
                LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH)).stream()
                .filter(row -> row.qty() != null && row.qty().signum() > 0)
                .map(StockRow::unitPrice)
                .distinct()
                .sorted()
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<StockLedgerDto> getLotStock(Long warehouseId, Long goodsCategoryId, List<BigDecimal> unitPrices,
                                            LocalDateTime cutoffTime) {
        return findLotStock(warehouseId, goodsCategoryId, distinctPrices(unitPrices), cutoffTime);
    }

    /**
     * Thân của {@link #getLotStock}: gọi nội bộ (đã nằm trong transaction của caller) không qua proxy. Mỗi
     * (mặt hàng, đơn giá) một dòng — cùng mặt hàng ở hai đơn giá là hai dòng tồn độc lập.
     */
    private List<StockLedgerDto> findLotStock(Long warehouseId, Long goodsCategoryId, List<BigDecimal> unitPrices,
                                              LocalDateTime cutoffTime) {
        if (unitPrices.isEmpty()) {
            return List.of();
        }
        Map<String, String> unitNames = unitNameLookup.names();
        return stockRows(new StockLookup(List.of(warehouseId)), warehouseId, goodsCategoryId, cutoffTime).stream()
                // compareTo: client gửi 9200000, DB trả 9200000.00 — equals() của BigDecimal so cả scale
                .filter(row -> unitPrices.stream().anyMatch(price -> row.unitPrice().compareTo(price) == 0))
                // Spec: bảng chi tiết chỉ gồm hàng đang tồn — cùng tiêu chí với getLotPrices
                .filter(row -> row.qty() != null && row.qty().signum() > 0)
                .map(row -> StockLedgerDto.builder()
                        .goodsId(row.goods().getGoodsId())
                        .goodsName(row.goods().getGoodsName())
                        .goodsCode(row.goods().getGoodsCode())
                        .uom(row.goods().getUom())
                        .uomName(UnitNameLookup.name(unitNames, row.goods().getUom()))
                        .unitPrice(row.unitPrice())
                        .bookQty(row.qty())
                        .build())
                .toList();
    }

    /** Bỏ null + trùng giá trị (9200000 và 9200000.00 là một), giữ thứ tự client gửi. */
    private static List<BigDecimal> distinctPrices(List<BigDecimal> prices) {
        List<BigDecimal> result = new ArrayList<>();
        for (BigDecimal price : prices == null ? List.<BigDecimal>of() : prices) {
            if (price != null && result.stream().noneMatch(p -> p.compareTo(price) == 0)) {
                result.add(price);
            }
        }
        return result;
    }

    @Override
    public void deleteStockCard(Long id) {
        log.info("Bắt đầu xóa thẻ kiểm kê: id={}", id);
        StockCard existing = loadOrThrow(id);
        workflow.requireStatus(MSG, existing.getApprovalStatus(), STATUS_DRAFT);
        // Không có FK: xóa dòng trước để không để lại STOCK_LEDGER mồ côi
        stockLedgerRepository.deleteByStockCardId(id);
        repo.deleteById(id);
        log.info("Xóa thẻ kiểm kê thành công: id={}", id);
    }

    /**
     * Xóa hàng loạt (chỉ Dự thảo). Validate HẾT trước khi xóa bất kỳ id nào — 1 id sai trạng thái thì
     * chặn toàn batch, không xóa dở dang (FE chỉ cho chọn dòng Dự thảo, nhưng chặn ở FE là chặn hờ).
     */
    @Override
    public void deleteStockCards(List<Long> ids) {
        log.info("Bắt đầu xóa hàng loạt thẻ kiểm kê: ids={}", ids);
        if (CollectionUtils.isEmpty(ids)) {
            return;
        }
        ids = ids.stream().distinct().toList();
        List<StockCard> cards = repo.findAllById(ids).stream()
                .filter(card -> CARD_TYPE.equals(card.getCardType()))
                .toList();
        if (cards.size() != ids.size()) {
            throw new ValidationException(messageHelper.getMessage("stockCard.notFound"));
        }
        for (StockCard card : cards) {
            workflow.requireStatus(MSG, card.getApprovalStatus(), STATUS_DRAFT);
        }
        stockLedgerRepository.deleteByStockCardIdIn(ids);
        repo.deleteAllByIdInBatch(ids); // 1 câu DELETE; deleteAllById của Spring Data xóa từng id một
        log.info("Xóa hàng loạt thẻ kiểm kê thành công: ids={}", ids);
    }

    @Override
    public StockCardDto submitStockCard(Long id, DocSubmitRequestDto request) {
        log.info("Bắt đầu gửi duyệt thẻ kiểm kê: id={}", id);
        StockCard entity = loadOrThrow(id);
        stockCardWorkflowSupport.submit(entity, MSG,
                request == null ? null : request.getSignSubmitMode(),
                request == null ? null : request.getExtApprovalNo(),
                request == null ? null : request.getExtApprovalDate(),
                request == null ? null : request.getDocumentIds());
        entity.setUpdatedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
        entity.setUpdatedBy(CoreUtils.getUsername());
        StockCard saved = repo.save(entity);
        freezeBookQtyIfApproved(saved);
        log.info("Gửi duyệt thẻ kiểm kê thành công: id={}, trạng thái={}", id, saved.getApprovalStatus());
        return toDetailDto(saved);
    }

    @Override
    public StockCardDto approveStockCard(Long id, String pin) {
        log.info("Bắt đầu phê duyệt thẻ kiểm kê: id={}", id);
        StockCard entity = loadOrThrow(id);
        stockCardWorkflowSupport.approve(entity, MSG, pin);
        entity.setUpdatedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
        entity.setUpdatedBy(CoreUtils.getUsername());
        StockCard saved = repo.save(entity);
        freezeBookQtyIfApproved(saved);
        log.info("Phê duyệt thẻ kiểm kê thành công: id={}", id);
        return toDetailDto(saved);
    }

    @Override
    public StockCardDto rejectStockCard(Long id, String reason) {
        log.info("Bắt đầu từ chối thẻ kiểm kê: id={}", id);
        StockCard entity = loadOrThrow(id);
        stockCardWorkflowSupport.reject(entity, MSG, reason);
        entity.setUpdatedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
        entity.setUpdatedBy(CoreUtils.getUsername());
        StockCard saved = repo.save(entity);
        log.info("Từ chối thẻ kiểm kê thành công: id={}", id);
        return toDetailDto(saved);
    }

    @Override
    public StockCardDto cancelStockCard(Long id, String reason) {
        log.info("Bắt đầu hủy thẻ kiểm kê: id={}", id);
        StockCard entity = loadOrThrow(id);
        stockCardWorkflowSupport.cancel(entity, MSG, reason);
        entity.setUpdatedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
        entity.setUpdatedBy(CoreUtils.getUsername());
        StockCard saved = repo.save(entity);
        log.info("Hủy thẻ kiểm kê thành công: id={}", id);
        return toDetailDto(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public PageableResponse<StockCardDto> searchStockCards(SearchRequest<StockCardFilterRequest> request) {
        StockCardFilterRequest filter = filterOf(request);
        log.info("Tìm kiếm thẻ kiểm kê với filter: {}", filter);
        try {
            int page = 0;
            int size = 10;
            if (request != null && request.getPagination() != null) {
                // FE gửi 1-based (CLAUDE.md §13)
                page = Math.max(request.getPagination().getPage() - 1, 0);
                size = request.getPagination().getSize();
            }
            if (!PAGE_SIZES.contains(size)) {
                throw new ValidationException(messageHelper.getMessage("stockCard.validation.pagination.size"));
            }
            Pageable pageable = PageRequest.of(page, size, sortOf(request));

            Page<StockCard> cards = repo.findAll(buildSpec(filter), pageable);
            List<StockCardDto> content = enrich(cards.getContent());

            log.info("Tìm kiếm thẻ kiểm kê thành công - tổng: {}", cards.getTotalElements());
            return PageableResponse.<StockCardDto>builder()
                    .content(content)
                    .pageNumber(cards.getNumber())
                    .pageSize(cards.getSize())
                    .totalPages(cards.getTotalPages())
                    .totalElements(cards.getTotalElements())
                    .numberOfElements(cards.getNumberOfElements())
                    .build();
        } catch (Exception e) {
            log.error("Lỗi khi tìm kiếm thẻ kiểm kê: {}", e.getMessage(), e);
            throw e;
        }
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] exportStockCards(SearchRequest<StockCardFilterRequest> request) {
        StockCardFilterRequest filter = filterOf(request);
        log.info("Xuất danh sách thẻ kiểm kê với filter: {}", filter);
        Specification<StockCard> specification = buildSpec(filter);
        boolean showUsedArea = hasUsedAreaColumn(filter.getGoodsCategoryId());

        // Có pagination → xuất đúng trang đó (FE gửi 1-based); không có → xuất toàn bộ theo filter, chặn ở EXPORT_LIMIT.
        if (request != null && request.getPagination() != null) {
            int page = Math.max(request.getPagination().getPage() - 1, 0);
            int size = request.getPagination().getSize();
            if (!PAGE_SIZES.contains(size)) {
                throw new ValidationException(messageHelper.getMessage("stockCard.validation.pagination.size"));
            }
            Page<StockCard> cards = repo.findAll(specification, PageRequest.of(page, size, sortOf(request)));
            return stockCardExcelHelper.export(enrich(cards.getContent()), showUsedArea);
        }

        long total = repo.count(specification);
        if (total > EXPORT_LIMIT) {
            throw new ValidationException(messageHelper.getMessage("stockCard.validation.export.tooManyRows", EXPORT_LIMIT));
        }

        Page<StockCard> cards = repo.findAll(specification, PageRequest.of(0, EXPORT_LIMIT, sortOf(request)));
        // Chia lô: enrich dùng mệnh đề IN theo id thẻ — Oracle tối đa 1000 phần tử (ORA-01795)
        return stockCardExcelHelper.export(Chunks.apply(cards.getContent(), this::enrich), showUsedArea);
    }

    // ==== helpers ====

    /**
     * Loại hàng có Tích lượng kho sử dụng (m²) — mã loại hàng nằm trong tham số {@code AREA_CATEGORY_CODES} của màn Số
     * dư khởi tạo (cách nhau dấu phẩy), cùng nguồn với FE ({@code StockCardService.areaCategoryCodes}). Quyết định có cột
     * Tích lượng trong file Excel. Chưa khai tham số thì không có cột.
     */
    private boolean hasUsedAreaColumn(Long goodsCategoryId) {
        if (goodsCategoryId == null) {
            return false;
        }
        Set<String> areaCategoryCodes = stockLedgerRepository.activeParamValues(AppConstants.OpeningBalanceParam.TYPE,
                        AppConstants.OpeningBalanceParam.CODE_AREA_CATEGORY_CODES).stream()
                .filter(Objects::nonNull)
                .flatMap(value -> Arrays.stream(value.split(",")))
                .map(String::trim)
                .filter(code -> !code.isEmpty())
                .collect(Collectors.toSet());
        return !areaCategoryCodes.isEmpty() && goodsCategoryRepository.findById(goodsCategoryId)
                .map(category -> category.getCategoryCode() != null
                        && areaCategoryCodes.contains(category.getCategoryCode().trim()))
                .orElse(false);
    }

    private StockCard loadOrThrow(Long id) {
        return repo.findById(id)
                .filter(card -> CARD_TYPE.equals(card.getCardType()))
                .orElseThrow(() -> new ValidationException(messageHelper.getMessage("stockCard.notFound")));
    }

    private static StockCardFilterRequest filterOf(SearchRequest<StockCardFilterRequest> request) {
        return request != null && request.getFilter() != null ? request.getFilter() : new StockCardFilterRequest();
    }

    private static Sort sortOf(SearchRequest<StockCardFilterRequest> request) {
        if (request != null && !CollectionUtils.isEmpty(request.getSorts())) {
            return JpaOrderUtils.buildSort(request.getSorts());
        }
        return Sort.by(Sort.Direction.DESC, "stockCardId");
    }

    private Specification<StockCard> buildSpec(StockCardFilterRequest filter) {
        Long scopeNode = filter.getBuildingId() != null ? filter.getBuildingId() : filter.getSiteId();
        // Thẻ gắn Lô hoặc Ngăn (Lô bỏ trống) nên lọc theo MỌI nút con, không chỉ Lô
        Collection<Long> scopeNodes = scopeNode == null ? null : tree.nodesUnder(scopeNode);
        return StockCardSpecification.hasCardType(CARD_TYPE)
                .and(StockCardSpecification.hasGoodsCategory(filter.getGoodsCategoryId()))
                .and(StockCardSpecification.hasApprovalStatus(filter.getApprovalStatus()))
                .and(StockCardSpecification.inWarehouses(scopeNodes))
                .and(StockCardSpecification.cutoffFrom(filter.getCutoffFrom()))
                .and(StockCardSpecification.cutoffTo(filter.getCutoffTo()))
                .and(StockCardSpecification.hasLineGoodsName(filter.getGoodsName()))
                .and(StockCardSpecification.keywordLike(filter.getKeyword(),
                        keywordWarehouseIds(filter.getKeyword())));
    }

    /** Nút kho có tên khớp từ khóa tìm nhanh — chỉ tải cả cây kho khi người dùng thật sự nhập từ khóa. */
    private Set<Long> keywordWarehouseIds(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return Set.of();
        }
        return WarehouseTreeHelper.nodesMatchingName(keyword, tree.allNodes());
    }

    /** Kiểm tra form, trả về các đơn giá đã chọn (≥ 1, không trùng). */
    private List<BigDecimal> validate(StockCardDto dto) {
        if (dto.getCutoffTime() == null) {
            throw new ValidationException(messageHelper.getMessage("stockCard.validation.cutoffTime.required"));
        }
        if (dto.getGoodsCategoryId() == null) {
            throw new ValidationException(messageHelper.getMessage("stockCard.validation.goodsCategory.required"));
        }
        if (dto.getDescription() != null && dto.getDescription().length() > DESCRIPTION_MAX_LENGTH) {
            throw new ValidationException(messageHelper.getMessage("stockCard.validation.description.maxLength", DESCRIPTION_MAX_LENGTH));
        }
        if (dto.getWarehouseId() == null) {
            throw new ValidationException(messageHelper.getMessage("stockCard.validation.compartment.required"));
        }
        // Lô không bắt buộc: nút kho là Lô, hoặc Ngăn khi bỏ trống Lô; cấp khác là mất cột Ngăn/Lô.
        Warehouse node = warehouseRepository.findById(dto.getWarehouseId()).orElse(null);
        if (node == null || !(WarehouseTreeHelper.LOT.equals(node.getWhLevel())
                || WarehouseTreeHelper.COMPARTMENT.equals(node.getWhLevel()))) {
            throw new ValidationException(messageHelper.getMessage("stockCard.validation.warehouse.invalid"));
        }
        // Client chỉ gửi unitPrice (bản cũ) — coi như chọn 1 đơn giá
        List<BigDecimal> prices = distinctPrices(CollectionUtils.isEmpty(dto.getUnitPrices())
                ? Collections.singletonList(dto.getUnitPrice()) : dto.getUnitPrices());
        if (prices.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("stockCard.validation.unitPrice.required"));
        }
        return prices;
    }

    /**
     * Bảng chi tiết: danh sách hàng + Số lượng tồn (hệ thống tính) do BE lấy từ nguồn tồn; client chỉ
     * góp Số lượng tồn (thực tế kiểm kê), khớp theo ({@code goodsId}, {@code unitPrice}) — cùng mặt hàng ở hai đơn giá là hai
     * dòng. Không có dòng nào thì chặn — thẻ không có dòng thì không suy được Loại hàng, lưu xong sẽ không hiện ở
     * màn nào.
     */
    private List<StockLedgerDto> buildLines(StockCardDto dto, List<BigDecimal> prices) {
        List<StockLedgerDto> lines = findLotStock(dto.getWarehouseId(), dto.getGoodsCategoryId(), prices,
                dto.getCutoffTime());
        if (lines.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("stockCard.validation.lines.noStock"));
        }
        // Spec: chỉ được bỏ trống Lô (chọn Ngăn) khi mọi lô của ngăn cùng một mặt hàng
        if (lines.stream().map(StockLedgerDto::getGoodsId).distinct().count() > 1 && isCompartment(dto.getWarehouseId())) {
            throw new ValidationException(messageHelper.getMessage("stockCard.validation.lot.mixedGoods"));
        }
        Map<GoodsPrice, BigDecimal> actualByGoodsPrice = new HashMap<>();
        // Dòng client không ghi đơn giá: khớp theo mặt hàng
        Map<Long, BigDecimal> actualByGoods = new HashMap<>();
        for (StockLedgerDto line : dto.getLines() == null ? List.<StockLedgerDto>of() : dto.getLines()) {
            if (line == null || line.getGoodsId() == null || line.getActualQty() == null) {
                continue;
            }
            if (line.getUnitPrice() != null) {
                actualByGoodsPrice.putIfAbsent(GoodsPrice.of(line.getGoodsId(), line.getUnitPrice()),
                        line.getActualQty());
            } else {
                actualByGoods.putIfAbsent(line.getGoodsId(), line.getActualQty());
            }
        }
        for (int i = 0; i < lines.size(); i++) {
            StockLedgerDto line = lines.get(i);
            BigDecimal actual = actualByGoodsPrice.getOrDefault(GoodsPrice.of(line.getGoodsId(), line.getUnitPrice()),
                    actualByGoods.get(line.getGoodsId()));
            if (actual == null) {
                throw new ValidationException(
                        messageHelper.getMessage("stockCard.validation.line.actualQty.required", i + 1));
            }
            // Spec the-kiem-ke.md: "không nhận số âm" — 0 hợp lệ (đếm thực tế không còn hàng)
            if (actual.signum() < 0) {
                throw new ValidationException(
                        messageHelper.getMessage("stockCard.validation.line.actualQty.notPositive", i + 1));
            }
            line.setActualQty(actual);
        }
        return lines;
    }

    private boolean isCompartment(Long warehouseId) {
        return warehouseRepository.findById(warehouseId)
                .map(node -> WarehouseTreeHelper.COMPARTMENT.equals(node.getWhLevel()))
                .orElse(false);
    }

    /** Một dòng tồn (mặt hàng × đơn giá) trong phạm vi kho. */
    private record StockRow(Goods goods, BigDecimal unitPrice, BigDecimal qty) {
    }

    /** Khóa (mặt hàng, đơn giá) — stripTrailingZeros: 9200000.00 và 9200000 phải cùng một đơn giá. */
    private record GoodsPrice(Long goodsId, BigDecimal unitPrice) {
        static GoodsPrice of(Long goodsId, BigDecimal unitPrice) {
            return new GoodsPrice(goodsId, unitPrice == null ? null : unitPrice.stripTrailingZeros());
        }
    }

    /**
     * NGUỒN "Số lượng tồn (hệ thống tính)" — chỗ DUY NHẤT đọc tồn; đổi nguồn thì chỉ sửa method này.
     *
     * <p>Theo công thức của spec (the-kiem-ke.md "Công thức Số lượng tồn" + §Nguồn dữ liệu): tồn = Số dư khởi tạo
     * + Σ số lượng NHẬP − Σ số lượng XUẤT của các PHIẾU nhập/xuất kho ĐÃ DUYỆT có THỜI ĐIỂM DUYỆT ≤ Thời điểm kiểm
     * kê, tách riêng theo từng (mặt hàng, đơn giá). Phiếu ghi lùi ngày nhưng duyệt sau mốc thì không tính. Không
     * lấy từ Thẻ kho — trạng thái thẻ kho không ảnh hưởng số tồn. Cộng ngay ở DB trên sổ biến động
     * {@code STOCK_MOVEMENT}, không tải phiếu/dòng về bộ nhớ.</p>
     *
     * <p>Phạm vi vị trí: nút kho đang chọn và MỌI nút con (Lô bỏ trống = gộp mọi lô của ngăn). Chỉ tính hàng
     * thuộc Loại hàng đang chọn.</p>
     *
     * <p>Số dư khởi tạo (spec §"Số dư khởi tạo", DB: {@code STOCK_INVENTORY_DETAIL.OPENING_QTY/OPENING_DATE}) được
     * CỘNG vào tồn như chứng từ nhập đầu tiên của sổ, chỉ khi Ngày khởi tạo hệ thống ≤ ngày kiểm kê (xem openingSums); nên mặt hàng chỉ có
     * số dư khởi tạo (chưa có phiếu nào) vẫn lên dòng. Kiểm kê trước ngày khởi tạo thì không có dòng nào → tồn 0.
     * Việc NẠP số dư (chuyển đổi dữ liệu) nằm ngoài màn này.</p>
     */
    private List<StockRow> stockRows(StockLookup lookup, Long warehouseId, Long goodsCategoryId,
                                     LocalDateTime cutoffTime) {
        if (warehouseId == null || goodsCategoryId == null || cutoffTime == null) {
            return List.of();
        }
        return lookup.rows.computeIfAbsent(warehouseId + "|" + goodsCategoryId + "|" + cutoffTime,
                key -> loadStockRows(lookup, warehouseId, goodsCategoryId, cutoffTime));
    }

    private List<StockRow> loadStockRows(StockLookup lookup, Long warehouseId, Long goodsCategoryId,
                                         LocalDateTime cutoffTime) {
        Set<Long> scopeNodes = lookup.scope(warehouseId);
        if (scopeNodes.isEmpty()) {
            return List.of();
        }
        // Tính tồn — phiếu ngoài phạm vi dữ liệu của user vẫn phải tính (CLAUDE.md §16b)
        List<StockQtySum> sums = DataScopeContext.runUnscoped(() ->
                stockLedgerRepository.sumApprovedMovementQtyByGoodsAndPrice(scopeNodes, cutoffTime, goodsCategoryId));
        // Số dư khởi tạo — cộng như chứng từ nhập đầu tiên, cùng khóa (mặt hàng, đơn giá)
        List<StockQtySum> openings = openingSums(lookup, warehouseId, cutoffTime.toLocalDate(), goodsCategoryId);
        if (sums.isEmpty() && openings.isEmpty()) {
            return List.of();
        }
        List<StockQtySum> allSums = new ArrayList<>(sums);
        allSums.addAll(openings);
        Map<Long, Goods> goodsById = lookup.goods(allSums.stream().map(StockQtySum::goodsId).collect(Collectors.toSet()));

        Map<GoodsPrice, BigDecimal> qtyByGoodsPrice = new HashMap<>();
        for (StockQtySum sum : allSums) {
            if (goodsById.containsKey(sum.goodsId()) && sum.qty() != null && sum.unitPrice() != null) {
                qtyByGoodsPrice.merge(GoodsPrice.of(sum.goodsId(), sum.unitPrice()), sum.qty(), BigDecimal::add);
            }
        }
        return qtyByGoodsPrice.entrySet().stream()
                .map(entry -> new StockRow(goodsById.get(entry.getKey().goodsId()), entry.getKey().unitPrice(),
                        entry.getValue()))
                .sorted(Comparator.comparing((StockRow row) -> row.goods().getGoodsName(),
                                Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(StockRow::unitPrice))
                .toList();
    }

    /**
     * Số dư khởi tạo tính vào tồn. Spec (BA chốt vòng 9): mốc là <b>Ngày khởi tạo hệ thống</b> — MỘT tham số chung
     * toàn hệ thống (màn Số dư khởi tạo ghi vào AP_DOMAIN), không theo từng dòng: Ngày khởi tạo ≤ ngày kiểm kê thì cộng
     * mọi dòng số dư, ngược lại không cộng dòng nào. Chưa đặt tham số (dữ liệu cũ) thì lọc theo {@code OPENING_DATE}
     * của từng dòng như trước. Đã có tham số thì kết quả không phụ thuộc ngày kiểm kê nên các thẻ cùng vị trí dùng chung.
     */
    private List<StockQtySum> openingSums(StockLookup lookup, Long warehouseId, LocalDate cutoffDate,
                                          Long goodsCategoryId) {
        Set<Long> scopeNodes = lookup.scope(warehouseId);
        Optional<LocalDate> systemOpeningDate = lookup.systemOpeningDate();
        if (systemOpeningDate.isPresent()) {
            if (systemOpeningDate.get().isAfter(cutoffDate)) {
                return List.of();
            }
            return lookup.openings.computeIfAbsent(warehouseId + "|" + goodsCategoryId,
                    key -> DataScopeContext.runUnscoped(() ->
                            stockLedgerRepository.sumAllOpeningQtyByGoodsAndPrice(scopeNodes, goodsCategoryId)));
        }
        return lookup.openings.computeIfAbsent(warehouseId + "|" + goodsCategoryId + "|" + cutoffDate,
                key -> DataScopeContext.runUnscoped(() ->
                        stockLedgerRepository.sumOpeningQtyByGoodsAndPrice(scopeNodes, cutoffDate, goodsCategoryId)));
    }

    /** Ngày khởi tạo hệ thống; rỗng khi chưa đặt hoặc giá trị không phải ngày yyyy-MM-dd. */
    private Optional<LocalDate> loadSystemOpeningDate() {
        return stockLedgerRepository.activeParamValues(AppConstants.OpeningBalanceParam.TYPE,
                        AppConstants.OpeningBalanceParam.CODE_OPENING_DATE).stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .findFirst()
                .flatMap(value -> {
                    try {
                        return Optional.of(LocalDate.parse(value));
                    } catch (DateTimeParseException e) {
                        log.warn("Ngày khởi tạo hệ thống không hợp lệ: {}", value);
                        return Optional.empty();
                    }
                });
    }

    /**
     * Bộ nhớ đệm trong MỘT request cho phần tính tồn / tích lượng: cây con của mọi nút kho trên trang nạp một lượt
     * ({@link WarehouseTreeHelper#nodesUnderAll}), Ngày khởi tạo hệ thống đọc một lần, mặt hàng nạp dần không lặp,
     * số dư khởi tạo và dòng tồn gom theo khóa — thẻ cùng vị trí / loại hàng / thời điểm chỉ tính một lần. Không giữ
     * qua request (số tồn phải luôn mới).
     */
    private final class StockLookup {
        private final Map<Long, Set<Long>> scopes;
        private final Map<String, List<StockRow>> rows = new HashMap<>();
        private final Map<String, List<StockQtySum>> openings = new HashMap<>();
        private final Map<Long, Goods> goodsById = new HashMap<>();
        private final Set<Long> requestedGoodsIds = new HashSet<>();
        private Optional<LocalDate> systemOpeningDate;

        StockLookup(Collection<Long> warehouseIds) {
            this.scopes = new HashMap<>(tree.nodesUnderAll(warehouseIds));
        }

        Set<Long> scope(Long warehouseId) {
            return scopes.computeIfAbsent(warehouseId, tree::nodesUnder);
        }

        Optional<LocalDate> systemOpeningDate() {
            if (systemOpeningDate == null) {
                systemOpeningDate = loadSystemOpeningDate();
            }
            return systemOpeningDate;
        }

        /** Mặt hàng theo id — id đã hỏi rồi (kể cả không tồn tại) thì không gọi lại DB. */
        Map<Long, Goods> goods(Set<Long> ids) {
            Set<Long> missing = ids.stream().filter(id -> !requestedGoodsIds.contains(id)).collect(Collectors.toSet());
            if (!missing.isEmpty()) {
                requestedGoodsIds.addAll(missing);
                Chunks.apply(missing, goodsRepository::findAllById)
                        .forEach(item -> goodsById.put(item.getGoodsId(), item));
            }
            return goodsById;
        }

        /**
         * Tích lượng kho sử dụng theo nút kho của thẻ (nút + mọi nút con) — MỘT truy vấn gom theo nút cho cả trang,
         * rồi cộng theo nhánh ở bộ nhớ. Nhánh không có dòng nào mang tích lượng thì không có trong kết quả.
         */
        Map<Long, BigDecimal> usedAreaByWarehouse(Collection<Long> warehouseIds) {
            Set<Long> allNodes = new HashSet<>();
            warehouseIds.forEach(id -> allNodes.addAll(scope(id)));
            if (allNodes.isEmpty()) {
                return Map.of();
            }
            // Tồn ngoài phạm vi dữ liệu của user vẫn phải tính (CLAUDE.md §16b)
            Map<Long, BigDecimal> areaByNode = new HashMap<>();
            DataScopeContext.runUnscoped(() -> Chunks.apply(allNodes, stockLedgerRepository::sumUsedAreaByWarehouseRows))
                    .forEach(row -> areaByNode.merge(((Number) row[0]).longValue(), (BigDecimal) row[1], BigDecimal::add));
            Map<Long, BigDecimal> result = new HashMap<>();
            for (Long warehouseId : warehouseIds) {
                scope(warehouseId).stream()
                        .map(areaByNode::get)
                        .filter(Objects::nonNull)
                        .reduce(BigDecimal::add)
                        .ifPresent(area -> result.put(warehouseId, area));
            }
            return result;
        }
    }

    /** Xóa hết dòng cũ rồi ghi lại — lưới nhỏ, cùng cách {@code DocLineService.replaceLines}. */
    private void replaceLines(Long cardId, List<StockLedgerDto> lines) {
        stockLedgerRepository.deleteByStockCardId(cardId);
        LocalDateTime now = LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
        String user = CoreUtils.getUsername();
        List<StockLedger> entities = lines.stream().map(line -> {
            StockLedger entity = stockLedgerMapper.toEntity(line);
            entity.setLedgerId(null);
            entity.setStockCardId(cardId);
            entity.setGoodsName(trim(line.getGoodsName()));
            entity.setGoodsCode(trim(line.getGoodsCode()));
            // Thẻ chưa duyệt không lưu số hệ thống — tính lại mỗi lần đọc (xem enrich); chỉ chụp lúc duyệt (freezeBookQty)
            entity.setBookQty(null);
            entity.setCreatedAt(now);
            entity.setCreatedBy(user);
            return entity;
        }).toList();
        stockLedgerRepository.saveAll(entities);
    }

    /**
     * Spec: thẻ Đã duyệt giữ nguyên số tồn hệ thống tại lúc duyệt. Ghi số đang tính vào BOOK_QTY của từng dòng;
     * từ đó {@link #enrich} đọc lại số đã lưu. Không làm gì khi thẻ chưa sang Đã duyệt.
     */
    private void freezeBookQtyIfApproved(StockCard card) {
        if (!AppConstants.ApprovalStatus.APPROVED.equals(card.getApprovalStatus())) {
            return;
        }
        List<StockLedger> lines = stockLedgerRepository.findByStockCardIdInOrderByLedgerIdAsc(
                List.of(card.getStockCardId()));
        Long goodsCategoryId = lines.stream()
                .map(StockLedger::getGoodsId)
                .filter(Objects::nonNull)
                .findFirst()
                .flatMap(goodsRepository::findById)
                .map(Goods::getGoodsCategoryId)
                .orElse(null);
        Map<GoodsPrice, BigDecimal> systemQty = systemQtyByGoodsPrice(
                new StockLookup(List.of(card.getWarehouseId())), card, goodsCategoryId);
        for (StockLedger line : lines) {
            BigDecimal price = line.getUnitPrice() != null ? line.getUnitPrice() : card.getUnitPrice();
            line.setBookQty(systemQty.getOrDefault(GoodsPrice.of(line.getGoodsId(), price), BigDecimal.ZERO));
        }
        stockLedgerRepository.saveAll(lines);
    }

    private StockCardDto toDetailDto(StockCard entity) {
        return enrich(List.of(entity)).get(0);
    }

    /** Map + gắn lưới chi tiết + tên các cấp kho + cột tổng hợp của danh sách (batch, không N+1). */
    private List<StockCardDto> enrich(List<StockCard> cards) {
        if (cards.isEmpty()) {
            return List.of();
        }
        List<Long> ids = cards.stream().map(StockCard::getStockCardId).toList();
        List<StockLedger> allLines = stockLedgerRepository.findByStockCardIdInOrderByLedgerIdAsc(ids);
        Map<Long, List<StockLedger>> linesByCard = allLines.stream()
                .collect(Collectors.groupingBy(StockLedger::getStockCardId));
        // Chỉ nạp chuỗi tổ tiên của các nút kho trên trang này, không tải cả bảng WAREHOUSE
        List<Long> cardWarehouseIds = cards.stream().map(StockCard::getWarehouseId).filter(Objects::nonNull)
                .distinct().toList();
        Map<Long, Warehouse> warehouses = tree.ancestorsOf(cardWarehouseIds);
        Map<Long, String> budgetRelCodeByBranchWarehouseId = tree.budgetRelCodeByBranch(cardWarehouseIds, warehouses);

        // Bộ đệm cả trang: cây con, mặt hàng, số dư khởi tạo, dòng tồn (xem StockLookup)
        StockLookup lookup = new StockLookup(cardWarehouseIds);
        Map<Long, Goods> lineGoods = lookup.goods(allLines.stream()
                .map(StockLedger::getGoodsId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet()));
        Map<Long, BigDecimal> usedAreaByWarehouse = lookup.usedAreaByWarehouse(cardWarehouseIds);
        Map<String, String> unitNames = unitNameLookup.names();

        List<StockCardDto> result = new ArrayList<>(cards.size());
        for (StockCard card : cards) {
            StockCardDto dto = stockCardMapper.toDto(card);
            dto.setCancellable(StockCardWorkflowSupport.cancellable(card));
            List<StockLedgerDto> lines = stockLedgerMapper.toDtos(
                    linesByCard.getOrDefault(card.getStockCardId(), Collections.emptyList()));
            lines.forEach(line -> line.setUomName(UnitNameLookup.name(unitNames, line.getUom())));
            dto.setLines(lines);
            // Loại hàng suy qua dòng: mọi dòng cùng loại vì lấy từ tồn của Lô theo đúng loại đang chọn
            dto.setGoodsCategoryId(lines.stream()
                    .map(line -> lineGoods.get(line.getGoodsId()))
                    .filter(Objects::nonNull)
                    .map(Goods::getGoodsCategoryId)
                    .filter(Objects::nonNull)
                    .findFirst()
                    .orElse(null));
            // Thẻ lưu trước khi có nhiều đơn giá: dòng chưa ghi đơn giá = đơn giá của thẻ
            for (StockLedgerDto line : lines) {
                if (line.getUnitPrice() == null) {
                    line.setUnitPrice(card.getUnitPrice());
                }
            }
            List<BigDecimal> linePrices = distinctPrices(lines.stream().map(StockLedgerDto::getUnitPrice).toList());
            dto.setUnitPrices(linePrices.isEmpty() && card.getUnitPrice() != null
                    ? List.of(card.getUnitPrice()) : linePrices);
            // Thẻ chưa duyệt: số hệ thống luôn tính lại, dòng hết tồn hiển thị 0 (không mất dòng).
            // Thẻ đã duyệt: dùng số đã chụp lúc duyệt (freezeBookQty) — không đổi dù phiếu nguồn về sau bị hủy.
            // Thẻ duyệt trước khi có bản chụp (BOOK_QTY rỗng) vẫn tính lại.
            if (lines.stream().anyMatch(line -> line.getBookQty() == null)) {
                Map<GoodsPrice, BigDecimal> systemQty = systemQtyByGoodsPrice(lookup, card, dto.getGoodsCategoryId());
                for (StockLedgerDto line : lines) {
                    if (line.getBookQty() == null) {
                        line.setBookQty(systemQty.getOrDefault(GoodsPrice.of(line.getGoodsId(), line.getUnitPrice()),
                                BigDecimal.ZERO));
                    }
                }
            }
            if (!lines.isEmpty()) {
                dto.setGoodsName(lines.get(0).getGoodsName());
                dto.setUom(lines.get(0).getUom());
                dto.setUomName(lines.get(0).getUomName());
            }
            // Theo prototype: cộng thẳng các dòng, KHÔNG quy đổi khi các dòng khác ĐVT
            dto.setTotalBookQty(sum(lines, StockLedgerDto::getBookQty));
            dto.setTotalQty(sum(lines, StockLedgerDto::getActualQty));
            dto.setUsedArea(card.getWarehouseId() == null ? null : usedAreaByWarehouse.get(card.getWarehouseId()));

            Warehouse node = card.getWarehouseId() == null ? null : warehouses.get(card.getWarehouseId());
            if (node != null) {
                dto.setBranchName(nameAt(node, warehouses, WarehouseTreeHelper.BRANCH));
                dto.setSiteName(nameAt(node, warehouses, WarehouseTreeHelper.SITE));
                Warehouse site = WarehouseTreeHelper.nodeAt(node, warehouses, WarehouseTreeHelper.SITE);
                dto.setSiteCode(site == null ? null : site.getCode());
                dto.setBuildingName(nameAt(node, warehouses, WarehouseTreeHelper.BUILDING));
                dto.setCompartmentName(nameAt(node, warehouses, WarehouseTreeHelper.COMPARTMENT));
                dto.setLotName(nameAt(node, warehouses, WarehouseTreeHelper.LOT));
                dto.setSiteId(idAt(node, warehouses, WarehouseTreeHelper.SITE));
                dto.setBuildingId(idAt(node, warehouses, WarehouseTreeHelper.BUILDING));
                dto.setCompartmentId(idAt(node, warehouses, WarehouseTreeHelper.COMPARTMENT));
                dto.setLotId(idAt(node, warehouses, WarehouseTreeHelper.LOT));
                Long branchWarehouseId = idAt(node, warehouses, WarehouseTreeHelper.BRANCH);
                dto.setBudgetRelCode(budgetRelCodeByBranchWarehouseId.get(branchWarehouseId));
            }
            result.add(dto);
        }
        return result;
    }

    /**
     * Số lượng tồn (hệ thống tính) hiện tại theo (mặt hàng, đơn giá) tại nút kho + loại hàng của thẻ, tính đến
     * Thời điểm kiểm kê. Rỗng khi thẻ thiếu kho / loại hàng / thời điểm.
     */
    private Map<GoodsPrice, BigDecimal> systemQtyByGoodsPrice(StockLookup lookup, StockCard card,
                                                             Long goodsCategoryId) {
        List<StockRow> rows = stockRows(lookup, card.getWarehouseId(), goodsCategoryId, card.getCutoffTime());
        Map<GoodsPrice, BigDecimal> result = new HashMap<>();
        for (StockRow row : rows) {
            result.merge(GoodsPrice.of(row.goods().getGoodsId(), row.unitPrice()), row.qty(), BigDecimal::add);
        }
        return result;
    }

    private static BigDecimal sum(List<StockLedgerDto> lines, Function<StockLedgerDto, BigDecimal> field) {
        return lines.stream().map(field).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static String trim(String value) {
        return value == null ? null : value.trim();
    }
}
