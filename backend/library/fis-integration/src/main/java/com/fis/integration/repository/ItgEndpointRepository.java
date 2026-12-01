package com.fis.integration.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.integration.entity.ItgEndpoint;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * @author system
 * @since 2026-07-16
 */
@Repository
public interface ItgEndpointRepository extends BaseRepository<ItgEndpoint, Long> {

    Optional<ItgEndpoint> findByCode(String code);

    Optional<ItgEndpoint> findByCodeAndActive(String code, Integer active);

    boolean existsByCode(String code);
}
