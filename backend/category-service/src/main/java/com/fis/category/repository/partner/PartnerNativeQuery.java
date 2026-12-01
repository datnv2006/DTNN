package com.fis.category.repository.partner;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * Tiện ích chung cho các truy vấn native CHỈ ĐỌC của nhóm API cung cấp cho Liên danh.
 *
 * <p>Native SQL vẫn đi qua StatementInspector phân quyền dữ liệu như mọi truy vấn khác của service.</p>
 *
 * @since 22/10/2026
 */
final class PartnerNativeQuery {

    /** Oracle giới hạn 1000 phần tử mỗi IN — tách ở 900. */
    private static final int IN_CHUNK = 900;

    private PartnerNativeQuery() {
    }

    /** IN tách theo {@link #IN_CHUNK}; tập rỗng = không khớp dòng nào. */
    static String in(String column, Collection<?> values, String prefix, Map<String, Object> params) {
        if (values == null || values.isEmpty()) {
            return "1 = 0";
        }
        List<?> list = new ArrayList<>(new LinkedHashSet<>(values));
        List<String> clauses = new ArrayList<>();
        for (int start = 0; start < list.size(); start += IN_CHUNK) {
            String key = prefix + start;
            params.put(key, list.subList(start, Math.min(start + IN_CHUNK, list.size())));
            clauses.add(column + " IN (:" + key + ")");
        }
        return "(" + String.join(" OR ", clauses) + ")";
    }

    @SuppressWarnings("unchecked")
    static List<Object[]> rows(EntityManager entityManager, String sql, Map<String, Object> params) {
        Query query = entityManager.createNativeQuery(sql);
        params.forEach(query::setParameter);
        return query.getResultList();
    }
}
