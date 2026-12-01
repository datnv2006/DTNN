package com.fis.datapermission.sql;

/**
 * Cấp mệnh đề WHERE row-level cho một lần xuất hiện cụ thể của một bảng trong SQL.
 * Tách khỏi {@link ScopeInjector} để injector chỉ lo việc duyệt/chèn cây SQL, không phụ thuộc
 * cách lấy rule (resolver + cache) hay cách biên dịch.
 *
 * @author system
 */
public interface ScopeFragmentSupplier {

    /**
     * @param tableName tên bảng (không schema, UPPERCASE) vừa gặp ở FROM/JOIN
     * @param qualifier alias của bảng trong SQL đó (hoặc chính tên bảng nếu không có alias) —
     *                  cột trong mệnh đề trả về PHẢI được prefix bằng giá trị này
     * @return mệnh đề WHERE đã prefix cột; null nếu bảng không bị enforce hoặc không dịch được
     *         điều kiện nào (fail-open)
     */
    String fragmentFor(String tableName, String qualifier);
}
