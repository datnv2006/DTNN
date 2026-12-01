package com.fis.inventory.service.impl;

import com.business.common.service.support.ApDomainCatalog;
import com.fis.inventory.dto.StockMovementDocumentDto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Thứ tự "bộ chứng từ" của một lần nhập/xuất ở tra cứu biến động — 4 chuỗi phẳng DOC_SETS của prototype (Lương thực·Muối /
 * Vật tư × Nhập / Xuất), không phụ thuộc ngày lập.
 *
 * <p>Nguồn: AP_DOMAIN {@code TYPE = 'STOCK_MOVEMENT_DOC_STAGE'} — mỗi dòng là MỘT mã chứng từ: {@code CODE} = mã loại chứng từ
 * (alias cũ như QD_NH, BBNQ… khai riêng), {@code NAME} = nhãn nhóm bước (các mã cùng nhóm cùng NAME), {@code VALUE} = vị trí
 * của nhóm trong từng chuỗi, dạng {@code KEY:vị trí,…} với KEY ∈ {@value #FOOD_IMPORT}, {@value #EQUIPMENT_IMPORT},
 * {@value #FOOD_EXPORT}, {@value #EQUIPMENT_EXPORT} (vị trí tính từ 0; chuỗi nào không liệt kê = nhóm không có trong chuỗi đó,
 * xếp sau mọi bước đã biết). Mã chưa khai xếp cuối như cũ.</p>
 *
 * <p>Còn là literal: nhận diện chuỗi Vật tư theo TÊN loại hàng chứa "vat tu" / "thiet bi" (đầu vào chỉ có tên, không có mã),
 * và nhóm "Quyết định" nhận mọi chứng từ có tên bắt đầu "Quyết định ".</p>
 */
@Component
@RequiredArgsConstructor
public class StockMovementDocumentOrder {

    public static final String TYPE = "STOCK_MOVEMENT_DOC_STAGE";
    static final String FOOD_IMPORT = "FOOD_IMPORT";
    static final String EQUIPMENT_IMPORT = "EQUIPMENT_IMPORT";
    static final String FOOD_EXPORT = "FOOD_EXPORT";
    static final String EQUIPMENT_EXPORT = "EQUIPMENT_EXPORT";
    /** Nhãn (đã chuẩn hoá) của nhóm nhận mọi chứng từ tên "Quyết định …". */
    private static final String DECISION_LABEL = "quyet dinh";

    private final ApDomainCatalog catalog;

    /** Vị trí nhóm theo chuỗi + số bước của từng chuỗi, dựng từ một lần đọc danh mục. */
    private record Stages(Map<String, Map<String, Integer>> byLabel, Map<String, Map<String, Integer>> byCode,
                          Map<String, Integer> sizes) { }

    public List<StockMovementDocumentDto> sort(List<StockMovementDocumentDto> documents, String categoryName,
            String movementType) {
        String category = normalize(categoryName);
        boolean equipment = category.contains("vat tu") || category.contains("thiet bi");
        String flow = flow(equipment, movementType);
        Stages stages = stages();
        return documents.stream().sorted(Comparator
                .comparingInt((StockMovementDocumentDto doc) -> rank(doc, flow, stages))
                .thenComparing(StockMovementDocumentDto::docDate, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(StockMovementDocumentDto::id)).toList();
    }

    private static String flow(boolean equipment, String movementType) {
        if ("EXPORT".equals(movementType)) {
            return equipment ? EQUIPMENT_EXPORT : FOOD_EXPORT;
        }
        return equipment ? EQUIPMENT_IMPORT : FOOD_IMPORT;
    }

    private Stages stages() {
        Map<String, Map<String, Integer>> byLabel = new HashMap<>();
        Map<String, Map<String, Integer>> byCode = new HashMap<>();
        Map<String, Integer> sizes = new HashMap<>();
        for (ApDomainCatalog.Entry entry : catalog.entries(TYPE)) {
            Map<String, Integer> ranks = parse(entry.value());
            byCode.put(entry.code().toUpperCase(Locale.ROOT), ranks);
            byLabel.putIfAbsent(normalize(entry.name()), ranks);
            ranks.forEach((flow, rank) -> sizes.merge(flow, rank + 1, Math::max));
        }
        return new Stages(byLabel, byCode, sizes);
    }

    private static Map<String, Integer> parse(String value) {
        Map<String, Integer> ranks = new HashMap<>();
        for (String part : Objects.toString(value, "").split(",")) {
            int colon = part.indexOf(':');
            if (colon < 1) {
                continue;
            }
            try {
                ranks.put(part.substring(0, colon).trim().toUpperCase(Locale.ROOT), Integer.parseInt(part.substring(colon + 1).trim()));
            } catch (NumberFormatException ignored) {
                // vị trí hỏng: bỏ khoá đó — nhóm coi như không có trong chuỗi ấy (xếp cuối), không làm hỏng tra cứu
            }
        }
        return ranks;
    }

    private static int rank(StockMovementDocumentDto document, String flow, Stages stages) {
        int size = stages.sizes().getOrDefault(flow, 0);
        String label = normalize(document.docTypeName());
        // Tên phân biệt kiểm tra kỹ thuật với kiểm tra chỉ tiêu chất lượng khi hai bên dùng chung mã cũ.
        Map<String, Integer> byName = stages.byLabel().get(label);
        if (byName == null && label.startsWith(DECISION_LABEL + " ")) {
            byName = stages.byLabel().get(DECISION_LABEL);
        }
        if (byName != null) {
            return byName.getOrDefault(flow, size);
        }
        String code = Objects.toString(document.docTypeCode(), "").toUpperCase(Locale.ROOT);
        Map<String, Integer> byCode = stages.byCode().get(code);
        // Chứng từ thật mà prototype không có: xếp sau các bước đã biết.
        return byCode == null ? size : byCode.getOrDefault(flow, size);
    }

    private static String normalize(String value) {
        return Normalizer.normalize(Objects.toString(value, ""), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").replace('đ', 'd').replace('Đ', 'D')
                .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
    }
}
