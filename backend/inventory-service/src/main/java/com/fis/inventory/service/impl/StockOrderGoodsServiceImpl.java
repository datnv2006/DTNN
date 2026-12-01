package com.fis.inventory.service.impl;

import com.business.common.service.support.DocExecutionConfig;
import com.fis.common.constants.ZoneIdConstants;
import com.fis.core.exception.BadRequestException;
import com.fis.core.exception.NotFoundException;
import com.fis.core.helper.MessageHelper;
import com.fis.inventory.dto.StockOrderGoodsDto;
import com.fis.inventory.entity.Warehouse;
import com.fis.inventory.repository.StockOrderGoodsRepository;
import com.fis.inventory.service.StockOrderGoodsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Chi tiết hàng theo Lệnh nhập kho — đọc {@code STOCK_MOVEMENT} / {@code STOCK_INVENTORY_DETAIL}, không ghi gì.
 *
 * <p>Ba giá trị BA chưa có quy tắc, hanx chốt 17/10 "tự suy theo chứng từ":
 * <ul>
 *   <li><b>Hạn bảo quản</b>: {@code STORAGE_DEADLINE} đã ghi ở tồn chi tiết; trống thì ngày nhập + {@code GOODS.STORAGE_DURATION}
 *       (tháng);</li>
 *   <li><b>Chất lượng</b>: kết luận phiếu kiểm nghiệm / kiểm tra chất lượng đã duyệt mới nhất (gắn lệnh hoặc chính ngăn/lô);
 *       chưa có phiếu thì phẩm cấp đã ghi ở tồn chi tiết;</li>
 *   <li><b>Trạng thái hàng</b>: hết hàng trong kho → đang bảo hành (còn serial đi bảo hành) / đã xuất hết; còn hàng thì
 *       trạng thái đã ghi của phần còn trong kho (cảnh báo, sắp hết hạn) cộng suy: hết hạn → sắp hết hạn ({@code stock-lookup.near-expiry-days}, mặc định 90 ngày) → phiếu chất lượng không đạt → bình thường.</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StockOrderGoodsServiceImpl implements StockOrderGoodsService {

    /** DOC_EXECUTION_CONFIG: loại phiếu kiểm nghiệm / kiểm tra chất lượng gắn lệnh hoặc ngăn/lô của lần nhập. */
    static final String QUALITY_DOC_TYPES = "order-goods-quality-doc-types";
    /** DOC_EXECUTION_CONFIG: loại Lệnh nhập kho (nguồn "lệnh" của API hàng theo lệnh). */
    static final String IMPORT_ORDER_TYPES = "import-order-doc-types";
    private static final int MAX_ORDER_NO = 50;

    private final StockOrderGoodsRepository repository;
    private final WarehouseTreeHelper warehouseTree;
    private final MessageHelper messageHelper;
    private final DocExecutionConfig executionConfig;

    @Value("${stock-lookup.near-expiry-days:90}")
    private int nearExpiryDays;

    @Override
    public StockOrderGoodsDto byOrder(String orderNo) {
        if (orderNo == null || orderNo.isBlank() || orderNo.trim().length() > MAX_ORDER_NO) {
            throw new BadRequestException(messageHelper.getMessage("stockOrderGoods.validation.orderNo"));
        }
        List<Object[]> orders = repository.findOrder(orderNo.trim(), executionConfig.list(IMPORT_ORDER_TYPES));
        if (orders.isEmpty()) {
            throw new NotFoundException(messageHelper.getMessage("stockOrderGoods.orderNotFound", orderNo.trim()));
        }
        Long orderId = number(orders.get(0)[0]);
        List<Object[]> rows = repository.movementsOf(orderId, executionConfig.list(QUALITY_DOC_TYPES), executionConfig.list(IMPORT_ORDER_TYPES));
        Map<Long, Warehouse> nodes = warehouseTree.ancestorsOf(rows.stream()
                .map(r -> number(r[1])).filter(Objects::nonNull).distinct().toList());
        LocalDate today = LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
        List<StockOrderGoodsDto.Item> items = rows.stream().map(r -> toItem(r, nodes, today)).toList();
        log.info("Tra hàng theo lệnh nhập kho {}: {} lần nhập", orderNo, items.size());
        return new StockOrderGoodsDto(orderId, text(orders.get(0)[1]), items);
    }

    private StockOrderGoodsDto.Item toItem(Object[] r, Map<Long, Warehouse> nodes, LocalDate today) {
        Warehouse node = nodes.get(number(r[1]));
        LocalDate importDate = date(r[8]);
        BigDecimal imported = decimal(r[9]);
        // Lần nhập chưa có dòng tồn chi tiết (ghi sổ kiểu cũ): coi cả số nhập còn trong kho.
        BigDecimal remaining = number(r[10]) == 0 ? imported : decimal(r[11]);
        LocalDate recorded = date(r[12]);
        Long months = number(r[17]);
        LocalDate derived = importDate != null && months != null && months > 0 ? importDate.plusMonths(months) : null;
        LocalDate deadline = recorded != null ? recorded : derived;
        String source = null;
        if (recorded != null) {
            source = "RECORDED";
        } else if (deadline != null) {
            source = "DERIVED";
        }
        String conclusion = text(r[15]);
        String quality = conclusion != null && !conclusion.isBlank() ? conclusion.trim() : text(r[14]);
        boolean qualityFailed = number(r[16]) != null && number(r[16]) == 1;
        boolean outForService = number(r[19]) != null && number(r[19]) > 0;
        String condition = condition(number(r[13]), outForService, remaining, deadline, qualityFailed, today);
        return new StockOrderGoodsDto.Item(number(r[0]), text(r[7]), importDate, number(r[2]), text(r[3]), text(r[4]),
                text(r[5]), text(r[6]), number(r[1]),
                WarehouseTreeHelper.nameAt(node, nodes, WarehouseTreeHelper.BRANCH),
                WarehouseTreeHelper.nameAt(node, nodes, WarehouseTreeHelper.SITE),
                WarehouseTreeHelper.nameAt(node, nodes, WarehouseTreeHelper.BUILDING),
                WarehouseTreeHelper.nameAt(node, nodes, WarehouseTreeHelper.COMPARTMENT),
                WarehouseTreeHelper.nameAt(node, nodes, WarehouseTreeHelper.LOT),
                imported, remaining, condition, label(condition), quality, deadline, source, text(r[18]));
    }

    /**
     * Trạng thái hàng — xem javadoc lớp. {@code recordedRank} tính trên phần CÒN trong kho: 3 sắp hết hạn, 2 cảnh báo,
     * 1 bình thường. Hết hàng trong kho mà còn serial đang đi bảo hành / sửa chữa ⇒ đang bảo hành, không phải đã xuất hết.
     */
    String condition(Long recordedRank, boolean outForService, BigDecimal remaining, LocalDate deadline,
                     boolean qualityFailed, LocalDate today) {
        if (remaining != null && remaining.signum() <= 0) {
            return outForService ? "OUT_FOR_SERVICE" : "EXPORTED";
        }
        if (deadline != null && deadline.isBefore(today)) {
            return "EXPIRED";
        }
        if ((recordedRank != null && recordedRank == 3)
                || (deadline != null && !deadline.isAfter(today.plusDays(nearExpiryDays)))) {
            return "NEAR_EXPIRY";
        }
        if ((recordedRank != null && recordedRank == 2) || qualityFailed) {
            return "WARNING";
        }
        return "NORMAL";
    }

    private String label(String condition) {
        return messageHelper.getMessage("stockOrderGoods.condition." + condition);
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
