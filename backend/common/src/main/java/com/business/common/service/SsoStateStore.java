package com.business.common.service;

import com.business.common.dto.SsoAuthState;

import java.util.Optional;

/**
 * Kho tạm giữ bản ghi state giữa hai chặng của luồng authorization code.
 *
 * @author system
 */
public interface SsoStateStore {

    /** Lưu bản ghi với TTL sso.state-ttl. */
    void save(String state, SsoAuthState value);

    /**
     * Đọc rồi XOÁ ngay bản ghi — state chỉ dùng được một lần.
     */
    Optional<SsoAuthState> consume(String state);
}
