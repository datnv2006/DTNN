package com.fis.audit.repository.jpa;

import com.fis.audit.entity.AuditClientApp;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Repository JPA (Oracle) cho {@link AuditClientApp}.
 *
 * @since 16/10/2026
 */
@Repository
public interface AuditClientAppRepository extends BaseRepository<AuditClientApp, Long> {

    Optional<AuditClientApp> findByAppCode(String appCode);

    /** Toàn bộ app (kể cả đã ngừng) — bảng nhỏ, dùng cho ô chọn và cache của consumer. */
    List<AuditClientApp> findAllByOrderByAppCodeAsc();
}
