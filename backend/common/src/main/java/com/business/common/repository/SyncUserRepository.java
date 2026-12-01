package com.business.common.repository;

import com.business.common.entity.SyncUser;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

/**
 * Repository cho bảng {@link SyncUser}.
 *
 * @author system
 */
@Repository
public interface SyncUserRepository extends BaseRepository<SyncUser, Long> {

    Optional<SyncUser> findByUsername(String username);

    Optional<SyncUser> findByKeycloakId(String keycloakId);

    Optional<SyncUser> findFirstByUsernameOrKeycloakId(String username, String keycloakId);

    @Query(value = "SELECT WH_LEVEL FROM WAREHOUSE WHERE WAREHOUSE_ID = :warehouseId", nativeQuery = true)
    Optional<String> findWarehouseLevel(@org.springframework.data.repository.query.Param("warehouseId") Long warehouseId);

    @Query(value = "SELECT NAME FROM SYNC_ORG_UNIT WHERE ORG_UNIT_ID = :orgUnitId", nativeQuery = true)
    Optional<String> findOrgUnitName(@org.springframework.data.repository.query.Param("orgUnitId") Long orgUnitId);
}
