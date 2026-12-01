package com.fis.inventory.service.impl;

import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.core.exception.BadRequestException;
import com.fis.core.exception.NotFoundException;
import com.fis.core.helper.MessageHelper;
import com.fis.inventory.dto.StockInventoryDto;
import com.fis.inventory.dto.StockInventorySerialDto;
import com.fis.datapermission.context.DataScopeContext;
import com.fis.inventory.entity.Warehouse;
import com.fis.inventory.model.request.StockInventoryFilterRequest;
import com.fis.inventory.repository.StockInventoryLookupRepository;
import com.fis.inventory.service.StockInventoryLookupService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Tra cứu hàng tồn kho — đọc {@code STOCK_INVENTORY} / {@code STOCK_INVENTORY_DETAIL}, không ghi gì.
 *
 * <p>SL có thể xuất = SL tồn − SL tạm giữ, tính lúc đọc (database-design.md §Ba con số tồn).</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StockInventoryLookupServiceImpl implements StockInventoryLookupService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_EXPORT = 50_000;
    private static final int MAX_KEYWORD = 255;

    private final StockInventoryLookupRepository repository;
    private final WarehouseTreeHelper warehouseTree;
    private final StockInventoryExcelHelper excel;
    private final MessageHelper messageHelper;

    @Override
    public PageableResponse<StockInventoryDto> search(SearchRequest<StockInventoryFilterRequest> request) {
        int page = request == null || request.getPagination() == null ? 1 : request.getPagination().getPage();
        int size = request == null || request.getPagination() == null ? 10 : request.getPagination().getSize();
        validatePaging(page, size);
        log.info("Bắt đầu tra cứu hàng tồn kho: trang {}, cỡ {}", page, size);
        StockInventoryLookupRepository.Criteria criteria = criteria(request);
        long total = repository.count(criteria);
        List<StockInventoryDto> rows = enrich(repository.search(criteria, (page - 1) * size, size));
        log.info("Tra cứu hàng tồn kho thành công: {} dòng", total);
        return page(rows, page, size, total);
    }

    @Override
    public PageableResponse<StockInventorySerialDto> serials(Long stockInventoryId, int page, int size) {
        validatePaging(page, size);
        if (stockInventoryId == null || repository.byId(stockInventoryId).isEmpty()) {
            throw new NotFoundException(messageHelper.getMessage("stockInventory.notFound"));
        }
        long total = repository.countSerials(stockInventoryId);
        List<StockInventorySerialDto> rows = repository.serials(stockInventoryId, (page - 1) * size, size).stream()
                .map(StockInventoryLookupServiceImpl::toSerial)
                .toList();
        return page(rows, page, size, total);
    }

    @Override
    public byte[] export(SearchRequest<StockInventoryFilterRequest> request) {
        log.info("Bắt đầu xuất danh sách hàng tồn kho");
        StockInventoryLookupRepository.Criteria criteria = criteria(request);
        if (repository.count(criteria) > MAX_EXPORT) {
            throw new BadRequestException(messageHelper.getMessage("stockInventory.export.tooLarge", MAX_EXPORT));
        }
        return excel.build(enrich(repository.search(criteria, 0, MAX_EXPORT)));
    }

    private void validatePaging(int page, int size) {
        if (page < 1 || size < 1 || size > MAX_PAGE_SIZE || (long) (page - 1) * size > Integer.MAX_VALUE) {
            throw new BadRequestException(messageHelper.getMessage("stockInventory.validation.paging"));
        }
    }

    private StockInventoryLookupRepository.Criteria criteria(SearchRequest<StockInventoryFilterRequest> request) {
        StockInventoryFilterRequest filter = request == null || request.getFilter() == null
                ? new StockInventoryFilterRequest() : request.getFilter();
        boolean hasKeyword = filter.getKeyword() != null && !filter.getKeyword().isBlank();
        if (hasKeyword && filter.getKeyword().length() > MAX_KEYWORD) {
            throw new BadRequestException(messageHelper.getMessage("stockInventory.validation.keyword", MAX_KEYWORD));
        }
        Map<Long, Warehouse> nodes = filter.getWarehouseId() != null || hasKeyword ? warehouseTree.allNodes() : Map.of();
        // Gom nhánh con trong bộ nhớ: đi từng tầng bằng IN có thể vượt giới hạn 1000 phần tử của Oracle ở cấp Chi cục.
        Set<Long> location = null;
        if (filter.getWarehouseId() != null) {
            location = nodes.values().stream()
                    .filter(node -> WarehouseTreeHelper.hasAncestor(node, filter.getWarehouseId(), nodes))
                    .map(Warehouse::getId)
                    .collect(Collectors.toSet());
        }
        Set<Long> keywordLocations = hasKeyword
                ? WarehouseTreeHelper.nodesMatchingName(filter.getKeyword(), nodes) : Set.of();
        return repository.criteria(filter, location, keywordLocations, ministryWarehouses());
    }

    /**
     * Kho thuộc cây của các Bộ/Ngành = nút gốc ({@code PARENT_ID} NULL) có {@code WH_LEVEL} NULL và mọi nút con (hanx 21/10:
     * Bộ/Ngành là nút gốc ngang cấp Cục). Từ D8 (23/10) tồn của Bộ ghi chung {@code STOCK_*} ⇒ màn của Cục phải loại ra.
     * Quét bỏ phân quyền dữ liệu: người không được xem kho Bộ thì càng phải loại đủ, không để lọt vì cây bị cắt.
     */
    private Set<Long> ministryWarehouses() {
        Map<Long, Warehouse> all = DataScopeContext.runUnscoped(warehouseTree::allNodes);
        Set<Long> roots = all.values().stream()
                .filter(n -> n.getParentId() == null && n.getWhLevel() == null)
                .map(Warehouse::getId)
                .collect(Collectors.toSet());
        if (roots.isEmpty()) {
            return Set.of();
        }
        return all.values().stream()
                .filter(n -> roots.contains(n.getId()) || roots.stream().anyMatch(r -> WarehouseTreeHelper.hasAncestor(n, r, all)))
                .map(Warehouse::getId)
                .collect(Collectors.toSet());
    }

    /** Gắn tên 5 cấp kho (Chi cục → Lô) cho từng dòng — nạp tổ tiên một lượt cho cả trang. */
    private List<StockInventoryDto> enrich(List<Object[]> values) {
        List<Long> warehouseIds = values.stream()
                .map(row -> number(row[1]))
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, Warehouse> nodes = new HashMap<>();
        for (int start = 0; start < warehouseIds.size(); start += 900) {
            List<Long> chunk = warehouseIds.subList(start, Math.min(start + 900, warehouseIds.size()));
            nodes.putAll(warehouseTree.ancestorsOf(chunk));
        }
        return values.stream().map(row -> toDto(row, nodes)).toList();
    }

    private static StockInventoryDto toDto(Object[] row, Map<Long, Warehouse> nodes) {
        Warehouse node = nodes.get(number(row[1]));
        BigDecimal total = decimal(row[6]);
        BigDecimal hold = decimal(row[7]);
        Warehouse site = WarehouseTreeHelper.nodeAt(node, nodes, WarehouseTreeHelper.SITE);
        return new StockInventoryDto(number(row[0]), number(row[1]), number(row[2]), text(row[3]), text(row[4]),
                text(row[5]),
                WarehouseTreeHelper.nameAt(node, nodes, WarehouseTreeHelper.BRANCH),
                siteLabel(site),
                WarehouseTreeHelper.nameAt(node, nodes, WarehouseTreeHelper.BUILDING),
                WarehouseTreeHelper.nameAt(node, nodes, WarehouseTreeHelper.COMPARTMENT),
                WarehouseTreeHelper.nameAt(node, nodes, WarehouseTreeHelper.LOT),
                total, total.subtract(hold), hold, text(row[8]),
                row[9] != null && ((Number) row[9]).intValue() == 1);
    }

    /** Điểm kho hiện "Mã - Tên" (tra-cuu-hang-ton-kho.md §7.2 cột 4). */
    private static String siteLabel(Warehouse site) {
        if (site == null) {
            return null;
        }
        if (site.getCode() == null || site.getCode().isBlank()) {
            return site.getName();
        }
        return site.getCode() + " - " + site.getName();
    }

    private static StockInventorySerialDto toSerial(Object[] row) {
        String holdReason = text(row[4]);
        return new StockInventorySerialDto(number(row[0]), text(row[1]), date(row[2]), date(row[3]),
                holdReason == null, holdReason);
    }

    private static <T> PageableResponse<T> page(List<T> rows, int page, int size, long total) {
        return PageableResponse.<T>builder()
                .content(rows)
                .pageNumber(page - 1)
                .pageSize(size)
                .numberOfElements(rows.size())
                .totalElements(total)
                .totalPages((int) Math.ceil((double) total / size))
                .build();
    }

    private static Long number(Object value) {
        return value == null ? null : ((Number) value).longValue();
    }

    private static BigDecimal decimal(Object value) {
        return value == null ? BigDecimal.ZERO : new BigDecimal(value.toString());
    }

    private static String text(Object value) {
        return value == null ? null : value.toString();
    }

    private static LocalDate date(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Timestamp ts) {
            return ts.toLocalDateTime().toLocalDate();
        }
        if (value instanceof java.sql.Date d) {
            return d.toLocalDate();
        }
        if (value instanceof LocalDateTime d) {
            return d.toLocalDate();
        }
        if (value instanceof LocalDate d) {
            return d;
        }
        return LocalDate.parse(value.toString().substring(0, 10));
    }
}
