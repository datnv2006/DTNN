package com.fis.configengine.repository;

/** Truy vấn của {@link DocAttrRepository} có quá nhiều tham số để khai bằng {@code @Query}: nhận 1 record, chạy JPQL qua EntityManager. */
public interface DocAttrRepositoryCustom {

    /**
     * Có chứng từ KHÁC cùng loại + cùng chiều, CÙNG PHẠM VI ({@code DOC_ATTR[scopeKey] = scopeValue}), đã lưu giá trị này
     * cho trường đầu form {@code fieldKey} không (luật {@code RULE_KIND=UNIQUE_SCOPED} trên trường đầu form — vd một Ngăn/Lô
     * một BB kiểm kê trong một QĐ). Chứng từ ở một trong {@code excludedStatuses} (Đã hủy, Từ chối) và chứng từ đã xoá mềm
     * không tính; {@code selfId = null} khi tạo mới.
     */
    boolean existsValueInScope(DocAttrValueScopeQuery query);
}
