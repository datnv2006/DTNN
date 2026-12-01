package com.fis.configengine.service;

import com.fis.configengine.entity.DocTypeGrid;
import com.fis.configengine.entity.DocTypeSection;

import java.util.Collection;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Khối chứa từng lưới của một chứng từ. Từ 29/10 lưới gắn khối qua {@code DOC_TYPE_GRID.SECTION_CODE} (một khối trộn
 * trường + nhiều lưới); dòng chưa có thì lùi về khối kiểu cũ {@code KIND=GRID} trỏ {@code GRID_KEY}.
 */
public final class GridSectionResolver {

    private GridSectionResolver() {
    }

    /**
     * @param sections khối ĐANG hiệu lực của chứng từ
     * @return GRID_KEY viết hoa → khối; lưới không thuộc khối nào thì không có mặt
     */
    public static Map<String, DocTypeSection> sectionByGridKey(Collection<DocTypeGrid> grids,
                                                               Collection<DocTypeSection> sections) {
        Map<String, DocTypeSection> byCode = new HashMap<>();
        Map<String, DocTypeSection> legacyByGrid = new HashMap<>();
        for (DocTypeSection s : sections) {
            byCode.putIfAbsent(upper(s.getSectionCode()), s);
            if ("GRID".equalsIgnoreCase(s.getKind()) && s.getGridKey() != null) {
                legacyByGrid.putIfAbsent(upper(s.getGridKey()), s);
            }
        }
        Map<String, DocTypeSection> result = new HashMap<>();
        for (DocTypeGrid g : grids) {
            String gridKey = upper(g.getGridKey());
            DocTypeSection section = g.getSectionCode() != null && !g.getSectionCode().isBlank()
                    ? byCode.get(upper(g.getSectionCode()))
                    : legacyByGrid.get(gridKey);
            if (section != null) {
                result.put(gridKey, section);
            }
        }
        return result;
    }

    /**
     * Điều kiện hiện thật của lưới = điều kiện của khối chứa nó VÀ điều kiện riêng của lưới ({@code DOC_TYPE_GRID.VISIBLE_WHEN}).
     * Ghép thành MỘT biểu thức để mọi nơi đang đọc {@code grid.visibleWhen} (FE, kiểm luật BE) áp đúng mà không đổi gì.
     */
    public static String visibleWhen(DocTypeSection section, DocTypeGrid grid) {
        String own = blankToNull(grid.getVisibleWhen());
        String block = section == null ? null : blankToNull(section.getVisibleWhen());
        if (own == null || block == null) {
            return own != null ? own : block;
        }
        return "(" + block + ") AND (" + own + ")";
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public static String upper(String value) {
        return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
    }
}
