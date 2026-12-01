package com.fis.notify.repository.jpa;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.fis.data.repository.BaseRepository;
import com.fis.notify.entity.NtfClientApp;

/**
 * Đặt ở {@code repository.jpa} như {@link NtfTemplateRepository} để tách khỏi {@code repository.mongo}.
 *
 * @since 2026-10-13
 */
@Repository
public interface NtfClientAppRepository extends BaseRepository<NtfClientApp, Long> {

    Optional<NtfClientApp> findByAppCode(String appCode);

    /** Gồm cả dòng đã ngừng — unique index {@code APP_CODE} phủ mọi dòng. */
    boolean existsByAppCode(String appCode);

    /** App đang dùng của một kênh phục vụ một phân hệ — đầu vào định tuyến gửi. */
    @Query("""
            SELECT a FROM NtfClientApp a, NtfClientAppModule m
            WHERE m.clientAppId = a.id AND m.moduleCode = :moduleCode
              AND a.channelCode = :channelCode AND a.status = 1
            ORDER BY a.id
            """)
    List<NtfClientApp> findActiveByChannelAndModule(@Param("channelCode") String channelCode,
                                                    @Param("moduleCode") String moduleCode);
}
