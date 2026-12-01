package com.business.common.service.support;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Bảng quy mã cũ → mã mới của một danh mục AP_DOMAIN theo sheet BA "Danh mục dùng chung".
 *
 * <p>Quy tắc chuyển tiếp: ĐỌC/LỌC nhận cả mã cũ lẫn mã mới ({@link #codesOf}), GHI luôn mã mới ({@link #normalize}) —
 * để không có khoảng hỏng giữa lúc deploy code và lúc chuyển dữ liệu. Bỏ nhánh mã cũ sau 1 sprint (bước 6 kế hoạch).</p>
 */
public final class LegacyCodeAlias {

    /** Mã cũ VIẾT HOA (để so không phân biệt hoa thường) → mã mới. */
    private final Map<String, String> legacyToNew = new LinkedHashMap<>();
    /** Mã cũ viết HOA → đúng cách viết đã lưu trong DB (Oracle so chuỗi phân biệt hoa thường: da-mo ≠ DA-MO). */
    private final Map<String, String> legacySpelling = new LinkedHashMap<>();

    private LegacyCodeAlias(String... legacyNewPairs) {
        for (int i = 0; i + 1 < legacyNewPairs.length; i += 2) {
            legacyToNew.put(legacyNewPairs[i].toUpperCase(), legacyNewPairs[i + 1]);
            legacySpelling.put(legacyNewPairs[i].toUpperCase(), legacyNewPairs[i]);
        }
    }

    /** {@code of("NGAY", "0", "TUAN", "1")}: từng cặp (mã cũ, mã mới). */
    public static LegacyCodeAlias of(String... legacyNewPairs) {
        return new LegacyCodeAlias(legacyNewPairs);
    }

    /** Mã mới của {@code code} (mới hoặc cũ, không phân biệt hoa thường); mã lạ giữ nguyên (đã cắt trắng); rỗng → null. */
    public String normalize(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        String value = code.trim();
        return legacyToNew.getOrDefault(value.toUpperCase(), value);
    }

    /** {@code code} có cùng nghĩa với {@code newCode} (mã mới hoặc mã cũ tương ứng) hay không. */
    public boolean is(String code, String newCode) {
        return newCode.equals(normalize(code));
    }

    /** Mọi mã có thể nằm trong cột cho cùng nghĩa với {@code code}: mã mới + các mã cũ. Rỗng → danh sách rỗng. */
    public List<String> codesOf(String code) {
        String normalized = normalize(code);
        if (normalized == null) {
            return List.of();
        }
        List<String> all = new ArrayList<>();
        all.add(normalized);
        legacyToNew.forEach((legacy, mapped) -> {
            if (mapped.equals(normalized)) {
                all.add(legacySpelling.get(legacy));
            }
        });
        return all;
    }
}
