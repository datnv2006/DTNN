package com.fis.configengine.repository;

import java.util.List;

/** Truy vấn của {@link DocGridAttrRepository} có quá nhiều tham số để khai bằng {@code @Query}: nhận 1 record, chạy JPQL qua EntityManager. */
public interface DocGridAttrRepositoryCustom {

    /**
     * Giá trị cột {@code fieldKey} của các dòng lưới {@code gridKey} có cột khoá dòng {@code rowKey} = {@code rowKeyValue},
     * trên chứng từ KHÁC cùng loại + cùng chiều CÙNG PHẠM VI ({@code DOC_ATTR[scopeKey] = scopeValue}) — luật
     * {@code RULE_KIND=SUM_SCOPED}. Chứng từ ở {@code excludedStatuses} và chứng từ đã xoá mềm không tính.
     */
    List<String> valuesInScope(DocGridValuesScopeQuery query);
}
