package com.fis.category.service.impl;

import com.fis.category.service.MenuPermissionProvider;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.Set;

/**
 * Chưa tích hợp phân quyền bên thứ 3 ⇒ ai đăng nhập cũng thấy đủ menu. Khi có API phân quyền: thay
 * lớp này bằng bản gọi API đó (nhớ cache theo người dùng — sidebar nạp mỗi lần mở app).
 */
@Component
public class UnrestrictedMenuPermissionProvider implements MenuPermissionProvider {

    @Override
    public Optional<Set<String>> grantedCodes() {
        return Optional.empty();
    }
}
