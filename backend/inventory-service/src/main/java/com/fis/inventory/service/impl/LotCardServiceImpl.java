package com.fis.inventory.service.impl;

import com.business.common.service.support.EquipmentGoodsCategories;
import com.fis.datapermission.context.DataScopeContext;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.core.exception.BadRequestException;
import com.fis.core.helper.MessageHelper;
import com.fis.inventory.dto.LotCardDto;
import com.fis.inventory.entity.GoodsCategory;
import com.fis.inventory.model.request.LotCardFilterRequest;
import com.fis.inventory.model.request.LotCardPrintRequest;
import com.fis.inventory.repository.GoodsCategoryRepository;
import com.fis.inventory.repository.LotCardRepository;
import com.fis.inventory.service.LotCardService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Thẻ lô hàng — Lương thực · Muối theo BB nhập đầy kho Đã duyệt, Vật tư theo sổ kho của Phiếu nhập kho Đã duyệt (the-lo-hang.md
 * §Phạm vi thẻ, BA chốt vòng 11 Q3). Chỉ đọc; không theo dõi đã in / chưa in.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LotCardServiceImpl implements LotCardService {

    static final int MAX_PAGE_SIZE = 100;
    static final int MAX_PRINT = 100;
    /** Trần số nhóm (lô × QĐ × mặt hàng) đọc khi In thẻ Vật tư — tích 3 tập có thể rộng hơn tổ hợp đã chọn. */
    private static final int MAX_PRINT_ROWS = 10_000;
    private static final Pattern FULL_STOCK_KEY = Pattern.compile("^B-(\\d{1,18})$");
    private static final Pattern RECEIPT_KEY = Pattern.compile("^V-(\\d{1,18})-(\\d{1,18})-(\\d{1,18})$");
    private static final String KEYS_INVALID = "lotCard.validation.printKeys";

    private final LotCardRepository repository;
    private final LotCardAssembler assembler;
    private final LotCardSettings settings;
    private final GoodsCategoryRepository goodsCategoryRepository;
    private final EquipmentGoodsCategories equipmentCategories;
    private final WarehouseTreeHelper tree;
    private final MessageHelper messageHelper;

    @Override
    public PageableResponse<LotCardDto> search(SearchRequest<LotCardFilterRequest> request) {
        int page = request == null || request.getPagination() == null ? 1 : request.getPagination().getPage();
        int size = request == null || request.getPagination() == null ? 10 : request.getPagination().getSize();
        if (page < 1 || size < 1 || size > MAX_PAGE_SIZE || (long) (page - 1) * size > Integer.MAX_VALUE) {
            throw bad("lotCard.validation.paging");
        }
        LotCardFilterRequest filter = request == null || request.getFilter() == null
                ? new LotCardFilterRequest() : request.getFilter();
        if (filter.getFromDate() != null && filter.getToDate() != null && filter.getFromDate().isAfter(filter.getToDate())) {
            throw bad("lotCard.validation.dateRange");
        }
        GoodsCategory category = category(filter.getGoodsCategoryId());
        boolean equipment = equipmentCategories.isEquipment(category.getCategoryCode());
        // Nhánh kho chỉ THU HẸP thêm; phạm vi được xem vẫn do luật V_NH_WAREHOUSE trong câu chính chặn ⇒ đọc cây không qua bộ lọc
        Set<Long> locations = filter.getWarehouseId() == null ? null
                : DataScopeContext.runUnscoped(() -> tree.nodesUnder(filter.getWarehouseId()));
        log.info("Tra cứu thẻ lô hàng: loại hàng {}, {} → {}, kho {}, trang {}", category.getCategoryCode(),
                filter.getFromDate(), filter.getToDate(), filter.getWarehouseId(), page);
        LotCardRepository.Criteria criteria = equipment
                ? repository.receipts(settings.receiptDocTypes(), category.getId(), filter.getFromDate(),
                filter.getToDate(), locations, null, null)
                : repository.fullStock(settings.fullStockDocTypes(), upper(category.getCategoryCode()),
                filter.getFromDate(), filter.getToDate(), locations, null);
        int offset = (page - 1) * size;
        List<Object[]> rows = repository.page(criteria, offset, size);
        long total = rows.isEmpty() ? (offset == 0 ? 0 : repository.count(criteria))
                : ((Number) rows.get(0)[rows.get(0).length - 1]).longValue();
        List<LotCardDto> cards = equipment ? assembler.receipts(rows, false) : assembler.fullStock(rows, false);
        return PageableResponse.<LotCardDto>builder()
                .content(cards).pageNumber(page - 1).pageSize(size).numberOfElements(cards.size())
                .totalElements(total).totalPages((int) Math.ceil((double) total / size))
                .build();
    }

    @Override
    public List<LotCardDto> print(LotCardPrintRequest request) {
        List<String> keys = request == null || request.getKeys() == null ? List.of()
                : new ArrayList<>(new LinkedHashSet<>(request.getKeys()));
        if (keys.isEmpty() || keys.size() > MAX_PRINT) {
            throw bad(KEYS_INVALID, MAX_PRINT);
        }
        GoodsCategory category = category(request.getGoodsCategoryId());
        boolean equipment = equipmentCategories.isEquipment(category.getCategoryCode());
        List<LotCardDto> cards = equipment ? printReceipts(category, keys) : printFullStock(category, keys);
        Map<String, LotCardDto> byKey = new LinkedHashMap<>();
        cards.forEach(card -> byKey.put(card.getKey(), card));
        log.info("In thẻ lô hàng: {} khoá, {} thẻ trong phạm vi", keys.size(), byKey.size());
        return keys.stream().map(byKey::get).filter(Objects::nonNull).toList();
    }

    private List<LotCardDto> printFullStock(GoodsCategory category, List<String> keys) {
        Set<Long> ids = new LinkedHashSet<>();
        for (String key : keys) {
            ids.add(Long.parseLong(match(FULL_STOCK_KEY, key).group(1)));
        }
        LotCardRepository.Criteria criteria = repository.fullStock(settings.fullStockDocTypes(),
                upper(category.getCategoryCode()), null, null, null, ids);
        return assembler.fullStock(repository.page(criteria, 0, ids.size()), true);
    }

    /** Lọc theo 3 tập (lô, QĐ, mặt hàng) rồi giữ đúng tổ hợp đã chọn. */
    private List<LotCardDto> printReceipts(GoodsCategory category, List<String> keys) {
        Set<Long> lots = new LinkedHashSet<>();
        Set<Long> decisions = new LinkedHashSet<>();
        Set<Long> goods = new LinkedHashSet<>();
        for (String key : keys) {
            Matcher m = match(RECEIPT_KEY, key);
            lots.add(Long.parseLong(m.group(1)));
            decisions.add(Long.parseLong(m.group(2)));
            goods.add(Long.parseLong(m.group(3)));
        }
        LotCardRepository.Criteria criteria = repository.receipts(settings.receiptDocTypes(), category.getId(), null,
                null, lots, decisions, goods);
        Set<String> wanted = new LinkedHashSet<>(keys);
        List<Object[]> rows = repository.page(criteria, 0, MAX_PRINT_ROWS).stream()
                .filter(row -> wanted.contains(LotCardAssembler.receiptKey(LotCardValues.id(row[0]),
                        LotCardValues.id(row[1]), LotCardValues.id(row[2]))))
                .toList();
        return assembler.receipts(rows, true);
    }

    private Matcher match(Pattern pattern, String key) {
        Matcher m = pattern.matcher(key == null ? "" : key);
        if (!m.matches()) {
            throw bad(KEYS_INVALID, MAX_PRINT);
        }
        return m;
    }

    private GoodsCategory category(Long id) {
        if (id == null) {
            throw bad("lotCard.validation.goodsCategory");
        }
        return goodsCategoryRepository.findById(id).orElseThrow(() -> bad("lotCard.validation.goodsCategory"));
    }

    private BadRequestException bad(String key, Object... args) {
        return new BadRequestException(messageHelper.getMessage(key, args));
    }

    private static String upper(String code) {
        return code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
    }
}
