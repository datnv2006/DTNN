package com.fis.configengine.repository;

import java.util.Collection;

/**
 * Phần "cùng phạm vi" dùng chung của các truy vấn {@code UNIQUE_SCOPED} / {@code SUM_SCOPED}: chứng từ cùng loại + chiều,
 * có {@code DOC_ATTR[scopeKey] = scopeValue}, trạng thái duyệt không thuộc {@code excludedStatuses}.
 *
 * @param selfId chứng từ đang sửa, bị loại khỏi kết quả ({@code null} khi tạo mới)
 */
public record DocScopeFilter(String scopeKey, String scopeValue, String docTypeCode, String direction,
                             Collection<String> excludedStatuses, Long selfId) {
}
