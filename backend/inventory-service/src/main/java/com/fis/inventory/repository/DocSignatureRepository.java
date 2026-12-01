package com.fis.inventory.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.inventory.entity.DocSignature;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Chữ ký số dùng chung (DOC_SIGNATURE) — inventory-service chỉ đọc/ghi dòng của bảng mình. */
@Repository
public interface DocSignatureRepository extends BaseRepository<DocSignature, Long> {

    List<DocSignature> findByOwnerTableAndOwnerIdIn(String ownerTable, Collection<Long> ownerIds);

    Optional<DocSignature> findByOwnerTableAndOwnerIdAndSignRole(String ownerTable, Long ownerId, String signRole);

    boolean existsByOwnerTableAndOwnerId(String ownerTable, Long ownerId);

    void deleteByOwnerTableAndOwnerId(String ownerTable, Long ownerId);

    /** Họ tên người ký in trên nhật ký — {@code SYNC_USER} là bảng đồng bộ, chỉ đọc bằng native query. */
    @Query(value = "SELECT MAX(FULL_NAME) FROM SYNC_USER WHERE UPPER(USERNAME) = UPPER(:username)", nativeQuery = true)
    String findFullName(@Param("username") String username);

    /** Id người dùng đồng bộ — Cán bộ kiểm tra của sổ bảo quản tự điền theo tài khoản lập sổ. */
    @Query(value = "SELECT MAX(USER_ID) FROM SYNC_USER WHERE UPPER(USERNAME) = UPPER(:username)", nativeQuery = true)
    Long findUserId(@Param("username") String username);

    /** Chức vụ của người dùng đồng bộ ({@code SYNC_USER.POSITION_ID -> SYNC_POSITION.NAME}) — chức danh người ký / thủ kho. */
    @Query(value = "SELECT MAX(p.NAME) FROM SYNC_USER u JOIN SYNC_POSITION p ON p.POSITION_ID = u.POSITION_ID "
            + "WHERE UPPER(u.USERNAME) = UPPER(:username)", nativeQuery = true)
    String findPositionName(@Param("username") String username);
}
