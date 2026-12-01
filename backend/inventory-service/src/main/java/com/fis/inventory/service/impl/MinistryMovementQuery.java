package com.fis.inventory.service.impl;

import com.business.common.util.VietnameseText;
import com.fis.common.model.SortField;
import com.fis.common.model.request.SearchRequest;
import com.fis.core.helper.MessageHelper;
import com.fis.data.util.JpaOrderUtils;
import com.fis.inventory.dto.MinistryOptionDto;
import com.fis.inventory.dto.QualityOptionDto;
import com.fis.inventory.entity.Goods;
import com.fis.inventory.entity.GoodsCategory;
import com.fis.inventory.entity.StockMovement;
import com.fis.inventory.repository.GoodsCategoryRepository;
import com.fis.inventory.repository.GoodsRepository;
import com.fis.inventory.service.MinistryCatalogService;
import com.fis.inventory.service.StockLedgerService;
import com.fis.inventory.specification.MinistryMovementSpecification;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Dựng điều kiện + phân trang danh sách Nhập / Xuất hàng Bộ/Ngành — dùng chung hai màn: phạm vi kho của Bộ, các bộ lọc
 * nâng cao, tìm nhanh bỏ dấu theo Bộ/Ngành · Danh mục hàng DTQG · Tên hàng · Kho dự trữ, sắp xếp mặc định.
 */
@Component
@RequiredArgsConstructor
class MinistryMovementQuery {

    private static final String GOODS_SCOPE = "BO_NGANH";
    private static final String MOVEMENT_ID = "movementId";
    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final int MAX_PAGE_SIZE = 100;
    private static final int KEYWORD_MAX = 100;
    /** Trần số dòng Xuất danh sách (tránh nạp cả bảng vào bộ nhớ). */
    static final int MAX_EXPORT_ROWS = 50_000;
    /** Tên cột DTO → thuộc tính STOCK_MOVEMENT; cột nào không có ở đây thì không sắp xếp được và bị bỏ qua. */
    private static final Map<String, String> SORT_ALIAS = Map.of("id", MOVEMENT_ID, "importDate", "movementDate");
    private static final Set<String> SORT_ALLOWED = Set.of(MOVEMENT_ID, "movementDate", "method", "createdAt",
            "createdBy", "updatedAt", "updatedBy");

    private final MinistryScopeHelper scope;
    private final MinistryCatalogService catalog;
    private final GoodsRepository goodsRepository;
    private final GoodsCategoryRepository categoryRepository;
    private final MessageHelper messageHelper;

    /** Bộ lọc của một lần tìm; trống = không lọc theo trường đó. */
    record Criteria(MinistryDirection direction, String ministryCode, Long goodsCategoryId, Long goodsId,
                    Long warehouseId, String method, LocalDate dateFrom, LocalDate dateTo, String keyword) {
    }

    Specification<StockMovement> build(Criteria c) {
        if (c.keyword() != null && c.keyword().length() > KEYWORD_MAX) {
            throw new ValidationException(messageHelper.getMessage("ministry.validation.keyword.tooLong",
                    String.valueOf(KEYWORD_MAX)));
        }
        Map<Long, QualityOptionDto> warehouses = scope.warehouses(c.ministryCode());
        List<String> methods = catalog.getMethods(c.direction().methodDirection()).stream()
                .map(MinistryOptionDto::getCode).toList();
        Specification<StockMovement> spec = MinistryMovementSpecification
                .inScope(c.direction().ledgerType, StockLedgerService.STATUS_APPROVED, warehouses.keySet(), methods);
        if (c.goodsId() != null) {
            spec = spec.and(MinistryMovementSpecification.hasGoodsIn(Set.of(c.goodsId())));
        } else if (c.goodsCategoryId() != null) {
            List<Goods> ofCategory = goodsRepository.findByGoodsCategoryId(c.goodsCategoryId());
            spec = spec.and(MinistryMovementSpecification.hasGoodsIn(ofCategory.stream().map(Goods::getGoodsId).toList()));
        }
        return spec.and(MinistryMovementSpecification.hasWarehouse(c.warehouseId()))
                .and(MinistryMovementSpecification.hasMethod(c.method()))
                .and(MinistryMovementSpecification.inDateRange(c.dateFrom(), c.dateTo()))
                .and(quickSearch(c.keyword(), warehouses));
    }

    /** Xuất danh sách vượt trần thì từ chối, yêu cầu thu hẹp điều kiện lọc. */
    void assertExportSize(long rows) {
        if (rows > MAX_EXPORT_ROWS) {
            throw new ValidationException(messageHelper.getMessage("ministry.export.tooManyRows",
                    String.valueOf(MAX_EXPORT_ROWS)));
        }
    }

    /** Giá trị người dùng nhập đưa vào log: bỏ xuống dòng để không giả mạo dòng log. */
    static String logSafe(String value) {
        return value == null ? null : value.replaceAll("[\\r\\n]+", " ");
    }

    /** Trang theo yêu cầu (FE gửi page 1-based); mặc định Ngày tạo mới nhất trước, rồi mã giảm dần. */
    Pageable pageable(SearchRequest<?> request) {
        int page = 0;
        int size = DEFAULT_PAGE_SIZE;
        if (request.getPagination() != null) {
            page = Math.max(0, request.getPagination().getPage() - 1);
            size = request.getPagination().getSize() <= 0 ? DEFAULT_PAGE_SIZE
                    : Math.min(request.getPagination().getSize(), MAX_PAGE_SIZE);
        }
        return PageRequest.of(page, size, sort(request.getSorts()));
    }

    /** Sắp xếp client gửi (nếu có) rồi khóa phụ movementId để lật trang không trùng/mất dòng; không có thì mặc định. */
    Sort sort(List<SortField> sorts) {
        Sort byId = Sort.by(Sort.Direction.DESC, MOVEMENT_ID);
        Sort requested = JpaOrderUtils.buildSort(sorts, SORT_ALIAS, SORT_ALLOWED);
        if (requested.isUnsorted()) {
            return Sort.by(Sort.Direction.DESC, "createdAt").and(byId);
        }
        return requested.and(byId);
    }

    private Specification<StockMovement> quickSearch(String keyword, Map<Long, QualityOptionDto> warehouses) {
        if (keyword == null || keyword.isBlank()) {
            return (root, query, cb) -> cb.conjunction();
        }
        QuickSearchHits hits = resolveQuickSearch(keyword, warehouses);
        return MinistryMovementSpecification.matchesQuickSearch(hits.warehouseIds(), hits.goodsIds());
    }

    /** Kho và hàng khớp từ khóa tìm nhanh. */
    record QuickSearchHits(Set<Long> warehouseIds, Set<Long> goodsIds) {
    }

    /**
     * Tìm nhanh: từ khóa khớp (bỏ dấu, chứa) Mã/Tên của Bộ/Ngành, Danh mục hàng, Tên hàng hoặc Kho dự trữ. Khớp Bộ ⇒ mọi
     * kho của Bộ; khớp Danh mục ⇒ mọi hàng của danh mục. Loại nhập/xuất KHÔNG nằm trong tìm nhanh (md Bo_nganh/1).
     */
    QuickSearchHits resolveQuickSearch(String keyword, Map<Long, QualityOptionDto> warehouses) {
        String key = VietnameseText.chuanHoa(keyword.trim());
        Set<Long> warehouseIds = new HashSet<>();
        warehouses.forEach((id, w) -> {
            if (matches(key, w.getCode(), w.getLabel())) {
                warehouseIds.add(id);
            }
        });
        for (MinistryOptionDto ministry : catalog.getMinistries()) {
            if (matches(key, ministry.getCode(), ministry.getName())) {
                scope.warehouses(ministry.getCode()).keySet().stream().filter(warehouses::containsKey)
                        .forEach(warehouseIds::add);
            }
        }
        Set<Long> categoryIds = new HashSet<>();
        for (GoodsCategory category : categoryRepository.findAll()) {
            if (matches(key, category.getCategoryCode(), category.getCategoryName())) {
                categoryIds.add(category.getId());
            }
        }
        Set<Long> goodsIds = new HashSet<>();
        for (Goods goods : goodsRepository.findByScope(GOODS_SCOPE)) {
            if (categoryIds.contains(goods.getGoodsCategoryId()) || matches(key, goods.getGoodsCode(), goods.getGoodsName())) {
                goodsIds.add(goods.getGoodsId());
            }
        }
        return new QuickSearchHits(warehouseIds, goodsIds);
    }

    private static boolean matches(String key, String code, String name) {
        return contains(key, code) || contains(key, name);
    }

    private static boolean contains(String key, String text) {
        return text != null && VietnameseText.chuanHoa(text).contains(key);
    }
}
