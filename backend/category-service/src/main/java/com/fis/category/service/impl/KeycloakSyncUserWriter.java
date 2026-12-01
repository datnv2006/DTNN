package com.fis.category.service.impl;

import com.business.common.entity.SyncUser;
import com.business.common.repository.SyncUserRepository;
import com.fis.category.dto.KeycloakUserDto;
import com.fis.core.util.CoreUtils;
import com.fis.datapermission.context.DataScopeContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

/**
 * Ghi user của Keycloak về bảng {@code SYNC_USER} sau mỗi lần tạo/sửa/xoá ở màn Quản lý người dùng.
 *
 * <p>Keycloak là nơi lưu thật; {@code SYNC_USER} là bản chép để phần còn lại của hệ thống join được
 * (họ tên in chứng từ theo {@code CREATED_BY}, chức vụ người báo cáo, danh sách cán bộ theo đơn vị).
 * Tìm dòng theo {@code KEYCLOAK_ID} trước (định danh bền của user), không thấy mới tới {@code USERNAME}:
 * dữ liệu seed cũ chưa có {@code KEYCLOAK_ID}, và user bị xoá rồi tạo lại cùng tên thì dùng lại đúng dòng cũ
 * ({@code USERNAME} là UNIQUE).</p>
 *
 * <p>Cả đọc lẫn ghi đều bỏ phân quyền dữ liệu (CLAUDE.md §16b): {@code save()} của bản ghi đã có chạy
 * {@code merge} = một câu SELECT nữa, bị lọc theo phạm vi của admin là Hibernate coi như dòng không tồn tại.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class KeycloakSyncUserWriter {

    static final int ACTIVE = 1;
    static final int INACTIVE = 0;

    private final SyncUserRepository syncUserRepository;

    /** Thêm mới hoặc cập nhật dòng {@code SYNC_USER} của user vừa ghi lên Keycloak. */
    public void upsert(KeycloakUserDto user) {
        DataScopeContext.runUnscoped(() -> {
            String actor = CoreUtils.getUsername();
            LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());
            SyncUser row = find(user.getUsername(), user.getId()).orElse(null);
            if (row == null) {
                row = SyncUser.builder().createdBy(actor).createdAt(now).build();
            } else {
                row.setUpdatedBy(actor);
                row.setUpdatedAt(now);
            }
            row.setUsername(user.getUsername());
            row.setKeycloakId(user.getId());
            row.setFullName(user.getFullName());
            row.setEmail(user.getEmail());
            row.setPositionId(user.getPositionId());
            row.setOrgUnitId(user.getOrgUnitId());
            row.setStatus(Boolean.FALSE.equals(user.getEnabled()) ? INACTIVE : ACTIVE);
            syncUserRepository.save(row);
            log.info("Đã đồng bộ SYNC_USER: username={}, userId={}", row.getUsername(), row.getUserId());
        });
    }

    /**
     * User đã xoá cứng trên Keycloak: chỉ hạ {@code STATUS} về 0, GIỮ dòng — chứng từ cũ vẫn tra họ tên
     * theo {@code CREATED_BY}. Tạo lại cùng tên đăng nhập thì {@link #upsert} bật lại đúng dòng này.
     */
    public void deactivate(String username, String keycloakId) {
        DataScopeContext.runUnscoped(() -> find(username, keycloakId).ifPresent(row -> {
            row.setStatus(INACTIVE);
            row.setUpdatedBy(CoreUtils.getUsername());
            row.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
            syncUserRepository.save(row);
            log.info("Đã khoá SYNC_USER của user bị xoá trên Keycloak: username={}", row.getUsername());
        }));
    }

    private Optional<SyncUser> find(String username, String keycloakId) {
        Optional<SyncUser> byKeycloakId = StringUtils.hasText(keycloakId)
                ? syncUserRepository.findByKeycloakId(keycloakId) : Optional.empty();
        if (byKeycloakId.isPresent() || !StringUtils.hasText(username)) {
            return byKeycloakId;
        }
        return syncUserRepository.findByUsername(username);
    }
}
