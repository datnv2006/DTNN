package com.fis.category.service.impl;

import com.fis.category.repository.partner.PartnerStockRepository;
import com.fis.datapermission.context.DataScopeContext;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.fis.category.service.impl.PartnerValues.first;
import static com.fis.category.service.impl.PartnerValues.str;
import static com.fis.category.service.impl.PartnerValues.toLong;

/**
 * Đợt cho API I.1 (hanx chốt 23/10): = ô <b>Đợt nhập</b> ghi trên Quyết định nhập hàng (qd-nhap-hang.md — chỉ có ở QĐ
 * cấp Cục, "Đợt 1" → "Đợt 5"). Phiếu nhập kho trỏ QĐ cấp dưới (vd cấp Chi cục) ⇒ đi ngược chuỗi "Số văn bản căn cứ" tới
 * QĐ gần nhất có ghi Đợt nhập. Không tìm thấy ⇒ null.
 *
 * <p>Tra bỏ phân quyền dữ liệu: cùng một phiếu phải ra cùng đợt với mọi người gọi, kể cả khi họ không thấy QĐ cấp trên.</p>
 *
 * @since 23/10/2026
 */
final class PartnerImportRounds {

    /** Chuỗi QĐ không sâu quá số cấp ban hành (Nhà nước › Bộ › Cục › Chi cục…) — chặn vòng lặp do dữ liệu lỗi. */
    private static final int MAX_DEPTH = 8;
    private static final Pattern NUMBER = Pattern.compile("(\\d+)");

    private PartnerImportRounds() {
    }

    /** ID phiếu nhập → số đợt. */
    static Map<Long, Integer> of(PartnerStockRepository repository, Collection<String> decisionTypes, Set<Long> voucherIds) {
        Map<Long, Integer> result = new HashMap<>();
        if (voucherIds.isEmpty()) {
            return result;
        }
        Map<Long, String> start = new HashMap<>();
        DataScopeContext.runUnscoped(() -> repository.voucherDecisions(voucherIds)).forEach(r -> {
            String no = first(PartnerValues::str, r[1], r[2]);
            if (no != null) {
                start.put(toLong(r[0]), no);
            }
        });
        Map<String, Integer> roundOf = resolve(repository, decisionTypes, new LinkedHashSet<>(start.values()));
        start.forEach((voucher, no) -> {
            Integer round = roundOf.get(no);
            if (round != null) {
                result.put(voucher, round);
            }
        });
        return result;
    }

    /** Số QĐ xuất phát → đợt của QĐ gần nhất trên chuỗi căn cứ có ghi Đợt nhập. */
    private static Map<String, Integer> resolve(PartnerStockRepository repository, Collection<String> decisionTypes,
            Set<String> starts) {
        Map<String, Integer> round = new HashMap<>();
        Map<String, String> parent = new HashMap<>();
        Set<String> wanted = new LinkedHashSet<>(starts);
        for (int depth = 0; depth < MAX_DEPTH && !wanted.isEmpty(); depth++) {
            Set<String> next = new LinkedHashSet<>();
            for (Object[] r : DataScopeContext.runUnscoped(() -> repository.importDecisions(decisionTypes, wanted))) {
                String no = str(r[0]);
                Integer value = parse(str(r[1]));
                String grandparent = str(r[2]);
                if (value != null) {
                    round.putIfAbsent(no, value);
                } else if (grandparent != null && parent.putIfAbsent(no, grandparent) == null) {
                    next.add(grandparent);
                }
            }
            next.removeAll(round.keySet());
            next.removeAll(parent.keySet());
            wanted.clear();
            wanted.addAll(next);
        }
        return nearestRounds(starts, round, parent);
    }

    /** Với mỗi số QĐ xuất phát, đi ngược chuỗi căn cứ tới QĐ đầu tiên có đợt. */
    private static Map<String, Integer> nearestRounds(Set<String> starts, Map<String, Integer> round,
                                                      Map<String, String> parent) {
        Map<String, Integer> byStart = new HashMap<>();
        for (String s : starts) {
            String no = s;
            for (int i = 0; no != null && i < MAX_DEPTH; i++) {
                if (round.containsKey(no)) {
                    byStart.put(s, round.get(no));
                    break;
                }
                no = parent.get(no);
            }
        }
        return byStart;
    }

    /** "Đợt 2" → 2; không có số ⇒ null. */
    static Integer parse(String value) {
        if (value == null) {
            return null;
        }
        Matcher m = NUMBER.matcher(value);
        return m.find() ? Integer.valueOf(m.group(1)) : null;
    }
}
