package com.fis.configengine.service.impl;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Kiểm tên khoá {@code ACTION_POLICY} lúc CHẠY (config-engine). Khoá lạ (vd khoá FE mới chưa khai ở BE) ⇒ BỎ QUA + WARN
 * một lần cho mỗi cặp (loại chứng từ, khoá) thay vì làm hỏng mọi thao tác của loại chứng từ đó; khoá lạ không có tác
 * dụng gì ở BE nên không nới được quyền. Khoá chỉ khác HOA/thường với khoá đã biết (vd {@code ReadOnlyRecord}) ⇒ vẫn
 * lỗi: đó là gõ sai khoá đã biết, bỏ qua thì cờ người cấu hình muốn bật (có thể là cờ chặn) lặng lẽ mất tác dụng.
 * Màn Cấu hình chứng từ (category {@code DocTypeConfigValidator}) vẫn chặn khoá lạ khi LƯU — chỉ runtime dễ dãi.
 */
@Slf4j
final class ActionPolicyKeyGuard {
    /** Trần số cặp đã WARN — tên khoá đến từ cấu hình, giữ bộ nhớ có giới hạn. */
    private static final int MAX_WARNED = 1000;
    private static final int MAX_LOG_CHARS = 64;

    private final Set<String> known;
    private final Map<String, String> knownByLower = new HashMap<>();
    private final Set<String> warned = ConcurrentHashMap.newKeySet();

    /** Khoá đã biết = thành phần của record + khoá chỉ-FE liệt kê ở {@link JsonIgnoreProperties} của record. */
    ActionPolicyKeyGuard(Class<? extends Record> policyType) {
        Set<String> names = new java.util.LinkedHashSet<>();
        Arrays.stream(policyType.getRecordComponents()).forEach(c -> names.add(c.getName()));
        JsonIgnoreProperties ignored = policyType.getAnnotation(JsonIgnoreProperties.class);
        if (ignored != null) names.addAll(Arrays.asList(ignored.value()));
        known = Set.copyOf(names);
        known.forEach(name -> knownByLower.put(name.toLowerCase(Locale.ROOT), name));
    }

    /**
     * @param docType mã loại chứng từ (chỉ để ghi log)
     * @param policy  JSON {@code RULE_PARAM} đã đọc; không phải object ⇒ {@link IllegalArgumentException}
     */
    void check(String docType, JsonNode policy) {
        if (policy == null || !policy.isObject()) throw new IllegalArgumentException("ACTION_POLICY is not a JSON object");
        for (Iterator<String> names = policy.fieldNames(); names.hasNext(); ) {
            String name = names.next();
            if (known.contains(name)) continue;
            if (knownByLower.containsKey(name.toLowerCase(Locale.ROOT))) {
                throw new IllegalArgumentException("ACTION_POLICY key differs only by case from a known key");
            }
            warnOnce(docType, name);
        }
    }

    private void warnOnce(String docType, String key) {
        String type = clean(docType);
        String name = clean(key);
        if (warned.size() < MAX_WARNED && warned.add(type + '|' + name)) {
            log.warn("ACTION_POLICY của loại chứng từ '{}' có khoá chưa biết '{}' — bỏ qua (khoá không có tác dụng ở BE)",
                    type, name);
        }
    }

    /** Chỉ giữ ký tự tên khoá hợp lệ (chặn chèn dòng log), cắt độ dài. */
    static String clean(String raw) {
        if (raw == null) return "";
        String trimmed = raw.trim();
        String cut = trimmed.length() > MAX_LOG_CHARS ? trimmed.substring(0, MAX_LOG_CHARS) : trimmed;
        return cut.replaceAll("[^A-Za-z0-9_.\\-]", "?");
    }
}
