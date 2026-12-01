package com.business.common.repository;

import com.business.common.entity.ApDomain;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;
import java.util.List;

/**
 * @author system
 * @since 2025-01-30
 */
@Repository
public interface ApDomainRepository extends BaseRepository<ApDomain, Long> {

    List<ApDomain> findByTypeAndStatusOrderByCodeAsc(String type, Integer status);

    List<ApDomain> findByTypeOrderByCodeAsc(String type);

    boolean existsByTypeAndCode(String type, String code);

    default List<ApDomain> findByTypeActive(String type) {
        return findByTypeAndStatusOrderByCodeAsc(type, 1);
    }
}
