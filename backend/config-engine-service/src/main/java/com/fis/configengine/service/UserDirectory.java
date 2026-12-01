package com.fis.configengine.service;

import java.util.Optional;
import java.util.Set;

/** Nguồn thông tin người dùng cho nghiệp vụ chứng từ — chỗ DUY NHẤT phải thay khi chuyển sang SSO. */
public interface UserDirectory {

    /** Tên đăng nhập của người đang gọi API; null khi không có token. */
    String currentUsername();

    /** Hồ sơ người dùng theo tên đăng nhập (khoá nối với CREATED_BY / assignee của task). */
    Optional<UserProfile> findByUsername(String username);

    /**
     * Nhóm ứng viên của người dùng, cùng quy ước với {@code candidateGroups} của task BPMN
     * ({@code {SIGN_ROLE}@{WH_LEVEL}:{unitId}}). {@code Optional.empty()} = nguồn hiện tại chưa có dữ
     * liệu nhóm, KHÔNG phải "không thuộc nhóm nào".
     */
    Optional<Set<String>> candidateGroupsOf(String username);

    /** Họ tên để in / hiển thị; không có hồ sơ thì trả lại tên đăng nhập. */
    default String displayName(String username) {
        return findByUsername(username)
                .map(UserProfile::fullName)
                .filter(name -> !name.isBlank())
                .orElse(username);
    }

    record UserProfile(String username, String fullName, String positionName,
                       Long orgUnitId, String orgUnitName, Long warehouseId) {
    }
}
