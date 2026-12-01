package com.fis.category.service.impl;

import com.business.common.service.support.DocExecutionConfig;
import com.fis.category.dto.partner.PartnerExportDecisionLineDto;
import com.fis.category.repository.partner.PartnerCatalogRepository;
import com.fis.category.repository.partner.PartnerExportDecisionRepository;
import com.fis.category.service.PartnerExportDecisionService;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static com.fis.category.service.impl.PartnerValues.first;
import static com.fis.category.service.impl.PartnerValues.multiply;
import static com.fis.category.service.impl.PartnerValues.str;
import static com.fis.category.service.impl.PartnerValues.toDate;
import static com.fis.category.service.impl.PartnerValues.toDecimal;
import static com.fis.category.service.impl.PartnerValues.toInt;
import static com.fis.category.service.impl.PartnerValues.toLong;

/**
 * Dữ liệu xuất cấp — API 6 cung cấp cho Liên danh. BA chốt 22/10: mỗi dòng = 1 dòng hàng của PHIẾU XUẤT KHO ĐÃ DUYỆT
 * thuộc quyết định (số lượng thực xuất). Thông tin chung lấy ở Quyết định xuất hàng đã duyệt cùng số.
 *
 * <p>Đơn vị xuất = Chi cục ({@code BRANCH_UNIT_ID}); Kho = Nhà kho ở phần đầu phiếu; Đơn vị nhận = {@code RECEIVER_ORG}.
 * Ngày kết thúc = Thời gian thực hiện đến ngày của quyết định. Mặt hàng: lưới PXK chưa cấu hình {@code GOODS_ID} ⇒ có ID thì tra danh mục, không thì đọc
 * {@code GOODS_CODE} ghi trên dòng. Năm ban hành = năm của quyết định; không tìm thấy quyết định thì
 * so với ngày xuất kho của phiếu.</p>
 *
 * @since 22/10/2026
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PartnerExportDecisionServiceImpl implements PartnerExportDecisionService {

    /** DOC_EXECUTION_CONFIG: loại Quyết định xuất hàng (thông tin chung) và loại phiếu xuất kho (nguồn dòng hàng). */
    static final String DECISION_TYPES = "partner-export-decision-doc-types";
    static final String VOUCHER_TYPES = "export-issue-doc-types";
    private static final String DOC_DATE = "DOC_DATE";
    private static final String ISSUE_DATE = "ISSUE_DATE";
    private static final List<String> DECISION_KEYS = List.of(DOC_DATE, "INSPECTION_TO_DATE");
    private static final List<String> VOUCHER_KEYS = List.of(DOC_DATE, ISSUE_DATE, "BRANCH_UNIT_ID", "STOREHOUSE_ID",
            "RECEIVER_ORG");

    private final PartnerExportDecisionRepository repository;
    private final PartnerCatalogRepository catalogRepository;
    private final MessageHelper messageHelper;
    private final DocExecutionConfig executionConfig;

    @Override
    public List<PartnerExportDecisionLineDto> exportDecisionLines(String decisionNo, String yearText) {
        String no = str(decisionNo);
        if (no == null) {
            throw new ValidationException(messageHelper.getMessage("partner.exportDecision.decisionNo.required"));
        }
        Integer year = str(yearText) == null ? null : PartnerValues.parseYear(yearText, messageHelper);
        List<Object[]> decisions = repository.decisions(executionConfig.list(DECISION_TYPES), no);
        List<Object[]> vouchers = repository.vouchers(executionConfig.list(VOUCHER_TYPES), no);
        if (vouchers.isEmpty()) {
            log.info("Liên danh lấy dữ liệu xuất cấp: QĐ={}, năm={}, chưa có phiếu xuất kho đã duyệt", no, year);
            return List.of();
        }
        Set<Long> ids = new LinkedHashSet<>();
        Stream.concat(decisions.stream(), vouchers.stream()).forEach(h -> ids.add(toLong(h[0])));
        Map<Long, Map<String, String>> attrs = new HashMap<>();
        repository.attrs(ids, union(DECISION_KEYS, VOUCHER_KEYS)).forEach(a -> attrs
                .computeIfAbsent(toLong(a[0]), k -> new HashMap<>()).put(str(a[1]), str(a[2])));
        Map<Long, Map<Integer, Map<String, String>>> grid = new LinkedHashMap<>();
        repository.gridCells(vouchers.stream().map(v -> toLong(v[0])).toList()).forEach(c -> grid
                .computeIfAbsent(toLong(c[0]), k -> new LinkedHashMap<>())
                .computeIfAbsent(toInt(c[1]), k -> new HashMap<>()).put(str(c[2]), str(c[3])));

        Decision decision = decision(decisions, attrs);
        PartnerLookupNames names = PartnerLookupNames.load(catalogRepository, attrs, grid);
        List<PartnerExportDecisionLineDto> result = new ArrayList<>();
        for (Object[] v : vouchers) {
            Long id = toLong(v[0]);
            Map<String, String> h = attrs.getOrDefault(id, Map.of());
            LocalDate exportDate = first(PartnerValues::toDate, h.get(ISSUE_DATE), v[2], h.get(DOC_DATE));
            LocalDate yearDate = decision.issueDate() != null ? decision.issueDate() : exportDate;
            if (year != null && (yearDate == null || yearDate.getYear() != year)) {
                continue;
            }
            grid.getOrDefault(id, Map.of()).values().forEach(cells -> result.add(line(decision, h, cells, names)));
        }
        log.info("Liên danh lấy dữ liệu xuất cấp: QĐ={}, năm={}, {} phiếu, {} dòng", no, year, vouchers.size(),
                result.size());
        return result;
    }

    /** Phần chung của quyết định cần cho API: ngày ban hành (lọc năm) + ngày kết thúc. */
    private record Decision(LocalDate issueDate, LocalDate endDate) {
    }

    /** Quyết định đã duyệt đầu tiên cùng số; không có thì 2 ngày đều null. */
    private static Decision decision(List<Object[]> decisions, Map<Long, Map<String, String>> attrs) {
        if (decisions.isEmpty()) {
            return new Decision(null, null);
        }
        Object[] d = decisions.get(0);
        Map<String, String> a = attrs.getOrDefault(toLong(d[0]), Map.of());
        return new Decision(first(PartnerValues::toDate, d[3], a.get(DOC_DATE)),
                toDate(a.get("INSPECTION_TO_DATE")));
    }

    private static PartnerExportDecisionLineDto line(Decision d, Map<String, String> h, Map<String, String> c,
                                                     PartnerLookupNames n) {
        String[] branch = n.warehouse(h.get("BRANCH_UNIT_ID"));
        String[] storehouse = n.warehouse(h.get("STOREHOUSE_ID"));
        String[] goods = n.goods(c.get("GOODS_ID"));
        BigDecimal docQty = toDecimal(c.get("DOC_QTY"));
        BigDecimal qty = toDecimal(c.get("ACTUAL_QTY")) != null ? toDecimal(c.get("ACTUAL_QTY")) : docQty;
        BigDecimal price = toDecimal(c.get("UNIT_PRICE"));
        BigDecimal amount = toDecimal(c.get("AMOUNT"));
        return PartnerExportDecisionLineDto.builder()
                .warehouseCode(part(storehouse, 0)).warehouseName(part(storehouse, 1))
                .goodsCode(goods != null ? goods[0] : str(c.get("GOODS_CODE")))
                .quantity(qty).unitPrice(price).uom(n.uom(c.get("UOM")))
                .amount(amount != null ? amount : multiply(qty, price))
                .endDate(d.endDate())
                .exportUnitCode(part(branch, 0)).exportUnitName(part(branch, 1))
                .receiverOrgName(h.get("RECEIVER_ORG"))
                .build();
    }

    private static List<String> union(List<String> a, List<String> b) {
        return new ArrayList<>(new LinkedHashSet<>(Stream.concat(a.stream(), b.stream()).toList()));
    }

    private static String part(String[] codeName, int index) {
        return codeName == null ? null : codeName[index];
    }
}
