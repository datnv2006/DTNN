package com.fis.inventory.service.impl;

import com.business.common.entity.SyncPosition;
import com.business.common.entity.SyncUser;
import com.business.common.repository.SyncPositionRepository;
import com.business.common.repository.SyncUserRepository;
import com.fis.approval.engine.SignerDirectory;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Họ tên + chức vụ người ký cho {@code library/fis-approval} (ghi {@code DOC_SIGNATURE.SIGNER_NAME/POSITION} và in lên
 * dấu ký PDF) — đọc {@code SYNC_USER}/{@code SYNC_POSITION} như {@code SyncUserDirectory} của config-engine.
 * Không tra được thì engine tự rơi về tên đăng nhập, không có chức vụ.
 */
@Component
@RequiredArgsConstructor
public class PreservationSignerDirectory implements SignerDirectory {

    private final SyncUserRepository syncUserRepository;
    private final SyncPositionRepository syncPositionRepository;

    @Override
    public String displayName(String username) {
        return user(username).map(SyncUser::getFullName).filter(n -> !n.isBlank()).orElse(null);
    }

    @Override
    public String position(String username) {
        return user(username).map(SyncUser::getPositionId)
                .flatMap(syncPositionRepository::findById)
                .map(SyncPosition::getName)
                .orElse(null);
    }

    private Optional<SyncUser> user(String username) {
        return username == null || username.isBlank() ? Optional.empty() : syncUserRepository.findByUsername(username.trim());
    }
}
