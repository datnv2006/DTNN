package com.fis.notify.repository.mongo;

import java.util.List;
import java.util.Optional;

import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import com.fis.notify.document.NotifyDeviceToken;

/**
 * Thiết bị nhận push kênh MOBILE. Xem {@link NotifyDeviceToken}.
 *
 * @since 2026-10-12
 */
@Repository
public interface NotifyDeviceTokenRepository extends MongoRepository<NotifyDeviceToken, String> {

    List<NotifyDeviceToken> findByUsername(String username);

    /** Mới nhất trước — hạn số máy tính theo (người × app). */
    List<NotifyDeviceToken> findByUsernameAndAppCodeOrderByLastSeenAtDesc(String username, String appCode);

    Optional<NotifyDeviceToken> findByToken(String token);

    /** Gỡ đăng ký: kèm username để không gỡ được máy của người khác. */
    long deleteByTokenAndUsername(String token, String username);

    /** FCM báo token chết (UNREGISTERED) — xoá bất kể của ai. */
    long deleteByToken(String token);
}
