package com.fis.configengine.service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Luật kiểm tra file nhập serial của Xuất hàng theo serial (xuat-hang-theo-serial.md §3 — "sai một dòng là chặn cả file").
 * Thuần logic, không đụng CSDL: dữ liệu tồn và serial đã dùng do {@link DocGridSerialService} nạp rồi truyền vào.
 */
public final class DocSerialImportValidator {

    /** Một dòng của file. Mã hàng/ngăn/lô để trống = không đối chiếu (cột không bắt buộc). */
    public record Line(String serialNo, String goodsCode, String compartmentCode, String lotCode) {
    }

    /** Serial còn trong kho: thuộc hàng nào, có nằm trong vị trí kho của phiếu không, và ngăn/lô chứa nó. */
    public record StockSerial(String serialNo, Long goodsId, String goodsCode, boolean inLocation,
                              String compartmentCode, String lotCode) {
    }

    /** Ngữ cảnh phiếu: mặt hàng, số lượng theo phiếu (trần), số phiếu để ghi vào thông báo. */
    public record Context(Long goodsId, Integer required, String voucherNo) {
    }

    /** Lý do một dòng bị chặn; {@code key} tra thông báo, {@code arg} thay {0} (nếu có). */
    public record Issue(String serialNo, String reasonKey, String arg) {
    }

    /** Kết quả: lỗi vượt số lượng (nếu có, của cả file) + lỗi từng dòng, theo thứ tự dòng. */
    public record Result(Integer exceedCount, List<Issue> issues) {
        public boolean ok() {
            return exceedCount == null && issues.isEmpty();
        }
    }

    private DocSerialImportValidator() {
    }

    /**
     * @param stock         serial còn trong kho (chưa xuất) theo số serial — chỉ cần có các serial xuất hiện trong file
     * @param usedElsewhere serial đã lưu ở phiếu khác → số phiếu đó
     */
    public static Result validate(List<Line> lines, Map<String, StockSerial> stock, Map<String, String> usedElsewhere,
                                  Context ctx) {
        Integer exceed = ctx.required() != null && lines.size() > ctx.required() ? lines.size() : null;
        List<Issue> issues = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Line line : lines) {
            String serial = line.serialNo();
            if (!seen.add(serial)) {
                issues.add(new Issue(serial, "docSerial.reason.duplicate", null));
                continue;
            }
            StockSerial inStock = stock.get(serial);
            if (inStock == null) {
                issues.add(new Issue(serial, "docSerial.reason.notInStock", null));
            } else if (ctx.goodsId() != null && !ctx.goodsId().equals(inStock.goodsId())) {
                issues.add(new Issue(serial, "docSerial.reason.otherGoods", null));
            } else if (!inStock.inLocation()) {
                issues.add(new Issue(serial, "docSerial.reason.otherLocation", null));
            } else if (mismatch(line.goodsCode(), inStock.goodsCode())) {
                issues.add(new Issue(serial, "docSerial.reason.goodsCode", null));
            } else if (mismatch(line.compartmentCode(), inStock.compartmentCode())) {
                issues.add(new Issue(serial, "docSerial.reason.compartmentCode", null));
            } else if (mismatch(line.lotCode(), inStock.lotCode())) {
                issues.add(new Issue(serial, "docSerial.reason.lotCode", null));
            } else if (usedElsewhere.containsKey(serial)) {
                issues.add(new Issue(serial, "docSerial.reason.usedElsewhere", usedElsewhere.get(serial)));
            }
        }
        return new Result(exceed, issues);
    }

    /** Cột trong file có giá trị mà khác mã thật của serial. Cột để trống thì không đối chiếu. */
    private static boolean mismatch(String fromFile, String actual) {
        return fromFile != null && !fromFile.isBlank() && !fromFile.trim().equalsIgnoreCase(actual == null ? "" : actual.trim());
    }
}
