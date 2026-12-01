package com.fis.configengine.service.impl;

import com.business.common.entity.SyncOrgUnit;
import com.business.common.entity.SyncPosition;
import com.business.common.repository.SyncOrgUnitRepository;
import com.business.common.repository.SyncPositionRepository;
import com.business.common.repository.SyncUserRepository;
import com.fis.common.util.ValidationUtils;
import com.fis.core.util.CoreUtils;
import com.fis.configengine.service.UserDirectory;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.Set;

/**
 * TẠM (hanx chốt): đọc người dùng từ các bảng SYNC_USER / SYNC_POSITION / SYNC_ORG_UNIT để tester chạy
 * trước khi có SSO. Có SSO / cấu trúc tích hợp thì thay class này, các chỗ gọi {@link UserDirectory} giữ nguyên.
 */
@Service
@RequiredArgsConstructor
public class SyncUserDirectory implements UserDirectory {

    private final SyncUserRepository syncUserRepository;
    private final SyncPositionRepository syncPositionRepository;
    private final SyncOrgUnitRepository syncOrgUnitRepository;

    @Override
    public String currentUsername() {
        return CoreUtils.getUsername();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UserProfile> findByUsername(String username) {
        if (ValidationUtils.isBlank(username)) {
            return Optional.empty();
        }
        return syncUserRepository.findByUsername(username.trim()).map(user -> new UserProfile(
                user.getUsername(),
                user.getFullName(),
                user.getPositionId() == null ? null
                        : syncPositionRepository.findById(user.getPositionId()).map(SyncPosition::getName).orElse(null),
                user.getOrgUnitId(),
                user.getOrgUnitId() == null ? null
                        : syncOrgUnitRepository.findById(user.getOrgUnitId()).map(SyncOrgUnit::getName).orElse(null),
                user.getWarehouseId()));
    }

    @Override
    public Optional<Set<String>> candidateGroupsOf(String username) {
        // SYNC_* chưa có dữ liệu nhóm ký; SSO sẽ lấy từ claim groups của token.
        return Optional.empty();
    }
}
