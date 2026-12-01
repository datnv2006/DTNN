package com.fis.configengine.service.impl;

import com.fis.configengine.repository.StockPostingRepository;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Đọc lưới hàng hóa (GOODS) của chứng từ thành các nhóm (vị trí kho × mặt hàng) để ghi sổ kho — cùng khoá hệ thống
 * mà {@code V_DOC_LINE} / {@code StockKeyRequirementValidator} quy định: GOODS_ID · WAREHOUSE_ID · ACTUAL_QTY.
 *
 * <p>Số lượng lấy {@code ACTUAL_QTY} (thực nhập/xuất), trống thì {@code DOC_QTY}. Vị trí kho trống trên dòng thì lấy
 * {@code WAREHOUSE_ID} ở phần đầu phiếu. Dòng có {@code SERIAL_NO} là một đơn vị serial.</p>
 */
final class StockDocLines {

    /** Một nhóm (kho × hàng): tổng SL, phần hàng rời và danh sách serial. */
    record Group(Long warehouseId, Long goodsId, String goodsName, BigDecimal qty, BigDecimal bulkQty,
                 BigDecimal unitPrice, List<String> serials) {
    }

    private StockDocLines() {
    }

    static List<Group> read(StockPostingRepository repository, Long docHeaderId, MessageHelper messages) {
        Long headerWarehouse = repository.headerAttr(docHeaderId, List.of("WAREHOUSE_ID"))
                .map(StockDocLines::toLong).orElse(null);
        Map<String, Group> groups = new LinkedHashMap<>();
        for (Object[] row : repository.goodsLines(docHeaderId)) {
            Long goodsId = toLong(row[1]);
            Long warehouseId = row[2] == null ? headerWarehouse : toLong(row[2]);
            BigDecimal qty = toDecimal(row[row[3] != null ? 3 : 4]); // ưu tiên cột 3, trống thì lấy cột 4
            if (goodsId == null && warehouseId == null && qty == null) {
                continue; // dòng trống của lưới
            }
            if (goodsId == null || warehouseId == null || qty == null || qty.signum() <= 0) {
                throw new ValidationException(messages.getMessage("stock.line.invalid", row[0]));
            }
            String serial = serialOf(row[6]);
            requireSingleUnit(row, qty, serial, messages);
            groups.merge(warehouseId + ":" + goodsId, newGroup(warehouseId, goodsId, row, qty, serial),
                    StockDocLines::merge);
        }
        // Khoá dòng tồn theo thứ tự cố định (kho, hàng): 2 phiếu liệt kê hàng ngược thứ tự không khoá chéo nhau.
        List<Group> sorted = new ArrayList<>(groups.values());
        sorted.sort(Comparator.comparing(Group::warehouseId).thenComparing(Group::goodsId));
        return sorted;
    }

    private static Group newGroup(Long warehouseId, Long goodsId, Object[] row, BigDecimal qty, String serial) {
        return new Group(warehouseId, goodsId, text(row[7]), qty, serial == null ? qty : BigDecimal.ZERO,
                toDecimal(row[5]), serial == null ? List.of() : List.of(serial));
    }

    private static String serialOf(Object cell) {
        return cell == null || String.valueOf(cell).isBlank() ? null : String.valueOf(cell).trim();
    }

    /** Một dòng serial = đúng một đơn vị; SL khác 1 là tổng tồn lệch số dòng chi tiết. */
    private static void requireSingleUnit(Object[] row, BigDecimal qty, String serial, MessageHelper messages) {
        if (serial != null && qty.compareTo(BigDecimal.ONE) != 0) {
            throw new ValidationException(messages.getMessage("stock.serial.qtyNotOne", row[0], serial));
        }
    }

    private static Group merge(Group a, Group b) {
        List<String> serials = new ArrayList<>(a.serials());
        serials.addAll(b.serials());
        return new Group(a.warehouseId(), a.goodsId(), a.goodsName() != null ? a.goodsName() : b.goodsName(),
                a.qty().add(b.qty()), a.bulkQty().add(b.bulkQty()),
                a.unitPrice() != null ? a.unitPrice() : b.unitPrice(), serials);
    }

    private static String text(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    static Long toLong(Object value) {
        BigDecimal number = toDecimal(value);
        return number == null ? null : number.longValue();
    }

    /** Giá trị lưới lưu chuỗi; chấp nhận cả dấu phẩy nghìn kiểu {@code 1,234.5}. */
    static BigDecimal toDecimal(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim().replace(",", "");
        if (text.isEmpty()) {
            return null;
        }
        try {
            return new BigDecimal(text);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
