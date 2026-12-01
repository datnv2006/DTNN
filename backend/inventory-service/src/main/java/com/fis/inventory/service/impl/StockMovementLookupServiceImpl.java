package com.fis.inventory.service.impl;

import com.business.common.service.support.DocExecutionConfig;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.core.exception.BadRequestException;
import com.fis.core.exception.NotFoundException;
import com.fis.inventory.dto.StockMovementDto;
import com.fis.inventory.dto.StockMovementDocumentDto;
import com.fis.inventory.entity.Warehouse;
import com.fis.inventory.model.request.StockMovementFilterRequest;
import com.fis.inventory.repository.StockMovementLookupRepository;
import com.fis.inventory.service.StockMovementLookupService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import java.util.function.Function;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StockMovementLookupServiceImpl implements StockMovementLookupService {
    private static final int MAX_EXPORT = 50_000;
    private final StockMovementLookupRepository repository;
    private final WarehouseTreeHelper warehouseTree;
    private final StockMovementExcelHelper excel;
    private final StockMovementDocumentOrder documentOrder;
    private final DocExecutionConfig executionConfig;

    @Override
    public PageableResponse<StockMovementDto> search(SearchRequest<StockMovementFilterRequest> request) {
        int page = request == null || request.getPagination() == null ? 1 : request.getPagination().getPage();
        int size = request == null || request.getPagination() == null ? 10 : request.getPagination().getSize();
        if (page < 1 || size < 1 || size > 100 || (long) (page - 1) * size > Integer.MAX_VALUE)
            throw new BadRequestException("Phân trang không hợp lệ.");
        var criteria = criteria(request);
        long total = repository.count(criteria);
        List<StockMovementDto> rows = enrich(repository.search(criteria, (page - 1) * size, size));
        return PageableResponse.<StockMovementDto>builder().content(rows).pageNumber(page - 1).pageSize(size)
                .numberOfElements(rows.size()).totalElements(total).totalPages((int) Math.ceil((double) total / size)).build();
    }

    private StockMovementLookupRepository.Criteria criteria(SearchRequest<StockMovementFilterRequest> request) {
        StockMovementFilterRequest filter = request == null || request.getFilter() == null
                ? new StockMovementFilterRequest() : request.getFilter();
        validate(filter);
        Set<Long> completed = closure(new LinkedHashSet<>(repository.finishedDocuments()), repository::decisionChildren);
        boolean hasKeyword = filter.getKeyword() != null && !filter.getKeyword().isBlank();
        Map<Long, Warehouse> nodes = filter.getWarehouseId() != null || hasKeyword ? warehouseTree.allNodes() : Map.of();
        // Resolve descendants in memory: querying a broad parent frontier can exceed Oracle's IN limit.
        Set<Long> location = new LinkedHashSet<>();
        if (filter.getWarehouseId() != null) nodes.values().stream()
                .filter(node -> WarehouseTreeHelper.hasAncestor(node, filter.getWarehouseId(), nodes))
                .map(Warehouse::getId).forEach(location::add);
        Set<Long> keywordLocations = hasKeyword ? WarehouseTreeHelper.nodesMatchingName(filter.getKeyword(), nodes) : Set.of();
        return repository.criteria(filter, completed, location, keywordLocations);
    }

    private static void validate(StockMovementFilterRequest filter) {
        if (filter.getFromDate() != null && filter.getToDate() != null && filter.getFromDate().isAfter(filter.getToDate()))
            throw new BadRequestException("Từ ngày không được lớn hơn Đến ngày.");
        if (filter.getToDate() != null && filter.getToDate().getYear() > 9998)
            throw new BadRequestException("Ngày tra cứu không hợp lệ.");
        String direction = filter.getMovementType();
        if (direction != null && !direction.isBlank() && !Set.of("IMPORT", "EXPORT").contains(direction))
            throw new BadRequestException("Loại biến động phải là Nhập hoặc Xuất.");
        if (filter.getKeyword() != null && filter.getKeyword().length() > 255)
            throw new BadRequestException("Từ khóa không được vượt quá 255 ký tự.");
    }

    /** Batch graph traversal with cycle detection. Never silently return a truncated dossier. */
    private Set<Long> closure(Set<Long> initial, Function<Set<Long>, List<Long>> next) {
        Set<Long> result = new LinkedHashSet<>(initial);
        Set<Long> frontier = new LinkedHashSet<>(initial);
        for (int depth = 0; !frontier.isEmpty(); depth++) {
            if (depth >= 32 || result.size() > 50_000)
                throw new BadRequestException("Chuỗi liên kết chứng từ quá lớn. Hãy kiểm tra dữ liệu.");
            Set<Long> added = new LinkedHashSet<>(next.apply(frontier)); added.removeAll(result);
            result.addAll(added); frontier = added;
        }
        return result;
    }

    private List<StockMovementDto> enrich(List<Object[]> values) {
        List<Long> warehouseIds = values.stream().map(r -> number(r[1])).filter(Objects::nonNull).distinct().toList();
        Map<Long, Warehouse> nodes = new HashMap<>();
        for (int start = 0; start < warehouseIds.size(); start += 900)
            nodes.putAll(warehouseTree.ancestorsOf(warehouseIds.subList(start, Math.min(start + 900, warehouseIds.size()))));
        return values.stream().map(r -> {
            Warehouse node = nodes.get(number(r[1]));
            return new StockMovementDto(number(r[0]), number(r[1]), number(r[2]), text(r[3]), text(r[4]), text(r[5]),
                    WarehouseTreeHelper.nameAt(node, nodes, WarehouseTreeHelper.SITE),
                    WarehouseTreeHelper.nameAt(node, nodes, WarehouseTreeHelper.BUILDING),
                    WarehouseTreeHelper.nameAt(node, nodes, WarehouseTreeHelper.COMPARTMENT),
                    WarehouseTreeHelper.nameAt(node, nodes, WarehouseTreeHelper.LOT),
                    r[6] == null ? BigDecimal.ZERO : new BigDecimal(r[6].toString()).abs(), text(r[7]), text(r[8]),
                    date(r[9]), number(r[10]), text(r[11]), number(r[12]), number(r[13]), text(r[14]));
        }).toList();
    }

    @Override
    public List<StockMovementDocumentDto> documents(Long id) {
        if (id == null || id < 1) throw new NotFoundException("Không tìm thấy biến động hàng.");
        List<StockMovementDto> found = enrich(repository.byId(criteria(null), id));
        if (found.isEmpty()) throw new NotFoundException("Không tìm thấy biến động hàng trong phạm vi tra cứu.");
        StockMovementDto movement = found.getFirst();
        Long order = movement.orderId() != null ? movement.orderId() : repository.linkedId(movement.voucherId(), "ORDER");
        Set<Long> anchors = documentAnchors(movement, order);
        Set<Long> ancestors = closure(anchors, repository::sourceDocuments);
        List<StockMovementDocumentDto> documents = loadDossier(movement, order, anchors, ancestors).values().stream()
                .map(this::toDocumentDto).toList();
        return documentOrder.sort(documents, movement.goodsCategoryName(), movement.movementType());
    }

    /** Loại Phiếu nhập kho + Phiếu xuất kho (DOC_EXECUTION_CONFIG receipt-doc-types / export-issue-doc-types). */
    private List<String> voucherTypes() {
        List<String> types = new ArrayList<>(executionConfig.list("receipt-doc-types"));
        types.addAll(executionConfig.list("export-issue-doc-types"));
        return types;
    }

    private Set<Long> documentAnchors(StockMovementDto movement, Long order) {
        Long decision = movement.decisionId() != null ? movement.decisionId() : repository.linkedId(movement.voucherId(), "DECISION");
        if (decision == null && order != null) decision = repository.linkedId(order, "DECISION");
        Set<Long> anchors = new LinkedHashSet<>();
        anchors.add(movement.voucherId());
        if (order != null) {
            anchors.add(order);
        }
        if (decision != null) {
            anchors.add(decision);
        }
        return anchors;
    }

    private Map<Long, Object[]> loadDossier(StockMovementDto movement, Long order, Set<Long> anchors, Set<Long> ancestors) {
        String orderNo = repository.documentNo(order);
        Map<Long, Object[]> dossier = new LinkedHashMap<>();
        for (int depth = 0; depth < 32; depth++) {
            List<Object[]> documents = repository.documents(ancestors, anchors, movement.voucherId(), movement.voucherNo(),
                    movement.movementType(), orderNo, order, voucherTypes());
            boolean changed = false;
            for (Object[] document : documents) {
                Long docId = number(document[0]); dossier.put(docId, document);
                // Ancestor decisions are displayed but never expanded downward into other branches.
                if (!ancestors.contains(docId)) changed |= anchors.add(docId);
            }
            if (!changed) return dossier;
        }
        throw new BadRequestException("Bộ chứng từ có chuỗi liên kết quá sâu.");
    }

    private StockMovementDocumentDto toDocumentDto(Object[] row) {
        return new StockMovementDocumentDto(number(row[0]), text(row[1]), text(row[2]), text(row[3]),
                documentDate(row), text(row[7]));
    }

    private String documentDate(Object[] row) {
        if (row[4] != null) {
            return text(row[4]);
        }
        Object rawDate = row[5];
        if (rawDate == null) rawDate = row[6];
        LocalDate day = date(rawDate);
        return day == null ? null : day.toString();
    }

    @Override
    public byte[] export(SearchRequest<StockMovementFilterRequest> request) {
        var criteria = criteria(request);
        if (repository.count(criteria) > MAX_EXPORT)
            throw new BadRequestException("Danh sách vượt quá 50.000 dòng. Hãy thu hẹp điều kiện tra cứu trước khi xuất.");
        return excel.movements(enrich(repository.search(criteria, 0, MAX_EXPORT)));
    }

    @Override
    public byte[] exportDocuments(Long id) { return excel.documents(documents(id)); }

    private static Long number(Object value) { return value == null ? null : ((Number) value).longValue(); }
    private static String text(Object value) { return value == null ? null : value.toString(); }
    private static LocalDate date(Object value) {
        if (value == null) return null;
        if (value instanceof Timestamp ts) return ts.toLocalDateTime().toLocalDate();
        if (value instanceof java.sql.Date d) return d.toLocalDate();
        if (value instanceof LocalDate d) return d;
        if (value instanceof LocalDateTime d) return d.toLocalDate();
        if (value instanceof java.util.Date d) return d.toInstant().atZone(ZoneId.of("Asia/Ho_Chi_Minh")).toLocalDate();
        return LocalDate.parse(value.toString().substring(0, 10));
    }
}
