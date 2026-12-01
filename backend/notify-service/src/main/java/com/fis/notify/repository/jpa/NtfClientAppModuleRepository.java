package com.fis.notify.repository.jpa;

import java.util.Collection;
import java.util.List;

import org.springframework.stereotype.Repository;

import com.fis.data.repository.BaseRepository;
import com.fis.notify.entity.NtfClientAppModule;

/** @since 2026-10-13 */
@Repository
public interface NtfClientAppModuleRepository extends BaseRepository<NtfClientAppModule, Long> {

    List<NtfClientAppModule> findByClientAppId(Long clientAppId);

    /** Nạp một lần cho cả trang danh sách, tránh N+1. */
    List<NtfClientAppModule> findByClientAppIdIn(Collection<Long> clientAppIds);
}
