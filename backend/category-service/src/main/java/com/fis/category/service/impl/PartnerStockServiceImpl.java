package com.fis.category.service.impl;

import com.business.common.service.support.DocExecutionConfig;
import com.fis.category.dto.partner.PartnerStockLotDto;
import com.fis.category.repository.partner.PartnerCatalogRepository;
import com.fis.category.repository.partner.PartnerStockRepository;
import com.fis.category.service.PartnerStockService;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.fis.category.service.impl.PartnerValues.first;
import static com.fis.category.service.impl.PartnerValues.multiply;
import static com.fis.category.service.impl.PartnerValues.str;
import static com.fis.category.service.impl.PartnerValues.toDate;
import static com.fis.category.service.impl.PartnerValues.toDecimal;
import static com.fis.category.service.impl.PartnerValues.toInt;
import static com.fis.category.service.impl.PartnerValues.toLong;

/**
 * Tồn kho theo lô tại ngày — API 1 cung cấp cho Liên danh. Cách dựng lô: xem {@link PartnerStockRepository}.
 *
 * @since 22/10/2026
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PartnerStockServiceImpl implements PartnerStockService {

    /** DOC_EXECUTION_CONFIG: loại Quyết định nhập hàng — nguồn "Đợt nhập" của API tồn theo lô. */
    static final String PARTNER_IMPORT_DECISION_TYPES = "partner-import-decision-doc-types";
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final PartnerStockRepository stockRepository;
    private final PartnerCatalogRepository catalogRepository;
    private final MessageHelper messageHelper;
    private final DocExecutionConfig executionConfig;

    @Override
    public List<PartnerStockLotDto> stockLots(String warehouseCode, String goodsCode, String date) {
        LocalDate asOf = str(date) == null ? LocalDate.now(ZONE) : PartnerValues.parseDate(date, messageHelper);
        List<Object[]> links = catalogRepository.warehouseLinks();
        String warehouse = str(warehouseCode);
        // null = không lọc kho (mọi kho)
        Set<Long> branch = null;
        if (warehouse != null) {
            branch = branchOf(warehouse, links);
        }
        List<Object[]> rows = stockRepository.lots(branch, str(goodsCode), asOf);
        Map<String, String> years = manufactureYears(rows);
        Set<Long> vouchers = new LinkedHashSet<>();
        rows.forEach(r -> {
            if (toLong(r[19]) != null) {
                vouchers.add(toLong(r[19]));
            }
        });
        Map<Long, Integer> batches = PartnerImportRounds.of(stockRepository,
                executionConfig.list(PARTNER_IMPORT_DECISION_TYPES), vouchers);
        List<PartnerStockLotDto> result = rows.stream()
                .map(r -> toDto(r, asOf, years, batches.get(toLong(r[19])))).toList();
        log.info("Liên danh tra tồn theo lô: kho={}, hàng={}, ngày={}, {} lô", warehouseCode, goodsCode, asOf,
                result.size());
        return result;
    }

    /** Nút kho theo mã + mọi nút con. */
    private Set<Long> branchOf(String warehouseCode, List<Object[]> links) {
        List<Object[]> found = catalogRepository.warehouseByCode(warehouseCode);
        if (found.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("partner.warehouse.notFound", warehouseCode));
        }
        Map<Long, List<Long>> children = new HashMap<>();
        for (Object[] link : links) {
            Long parent = toLong(link[1]);
            if (parent != null) {
                children.computeIfAbsent(parent, k -> new ArrayList<>()).add(toLong(link[0]));
            }
        }
        Set<Long> branch = new LinkedHashSet<>();
        Deque<Long> queue = new ArrayDeque<>(List.of(toLong(found.get(0)[0])));
        while (!queue.isEmpty()) {
            Long id = queue.poll();
            if (branch.add(id)) {
                queue.addAll(children.getOrDefault(id, List.of()));
            }
        }
        return branch;
    }

    /** Năm sản xuất theo (số hợp đồng, mặt hàng) — 1 truy vấn cho cả trang. Khoá: {@code CONTRACT_NO|GOODS_ID}. */
    private Map<String, String> manufactureYears(List<Object[]> rows) {
        Set<String> contracts = new LinkedHashSet<>();
        rows.forEach(r -> {
            String contract = contractOf(r);
            if (contract != null) {
                contracts.add(contract);
            }
        });
        Map<String, String> years = new HashMap<>();
        if (!contracts.isEmpty()) {
            for (Object[] y : stockRepository.manufactureYears(contracts)) {
                years.put(str(y[0]) + "|" + toLong(y[1]), str(y[2]));
            }
        }
        return years;
    }

    private PartnerStockLotDto toDto(Object[] r, LocalDate asOf, Map<String, String> years, Integer batchNo) {
        BigDecimal qty = toDecimal(r[8]);
        BigDecimal price = first(PartnerValues::toDecimal, r[9], r[10]);
        LocalDate lotDate = toDate(r[12]);
        LocalDate deadline = deadline(toDate(r[11]), lotDate, toInt(r[13]));
        Integer planYear = first(PartnerValues::toInt, r[15], r[16]);
        String contract = contractOf(r);
        return PartnerStockLotDto.builder()
                .warehouseCode(str(r[2])).warehouseName(str(r[3])).goodsCode(str(r[5]))
                .quantity(qty).unitPrice(price).amount(multiply(qty, price))
                .planYear(planYear).batchNo(batchNo).contractNo(contract)
                .manufactureYear(contract == null ? null : years.get(contract + "|" + toLong(r[4])))
                .remainingStorageDays(deadline == null ? null : ChronoUnit.DAYS.between(asOf, deadline))
                .build();
    }

    private static String contractOf(Object[] r) {
        return first(PartnerValues::str, r[17], r[18]);
    }

    /** Hạn ghi trên lô; chưa ghi thì Ngày nhập + Thời gian lưu kho (tháng) của mặt hàng. */
    private static LocalDate deadline(LocalDate lotDeadline, LocalDate lotDate, Integer storageMonths) {
        if (lotDeadline != null) {
            return lotDeadline;
        }
        return lotDate == null || storageMonths == null ? null : lotDate.plusMonths(storageMonths);
    }
}
