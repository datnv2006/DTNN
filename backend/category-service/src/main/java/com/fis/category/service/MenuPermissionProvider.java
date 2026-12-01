package com.fis.category.service;

import java.util.Optional;
import java.util.Set;

/**
 * Nguồn quyền chức năng của người đang gọi — CHỖ DUY NHẤT cắm API phân quyền bên thứ 3 vào sidebar
 * (hanx chốt 26/10). {@code SidebarMenuServiceImpl} chỉ giữ node có mã nằm trong tập trả về.
 */
public interface MenuPermissionProvider {

    /**
     * @return {@code Optional.empty()} = không giới hạn (hiện đủ menu); có giá trị = tập mã chức năng được
     *         cấp. Tập rỗng = không thấy gì (fail-closed, cùng luật với report-service).
     */
    Optional<Set<String>> grantedCodes();
}
