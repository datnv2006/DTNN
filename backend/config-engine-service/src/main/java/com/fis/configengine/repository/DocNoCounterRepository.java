package com.fis.configengine.repository;

import com.fis.configengine.entity.DocNoCounter;
import com.fis.data.repository.BaseRepository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/** Bộ đếm cấp số chứng từ (DOC_NO_COUNTER). */
@Repository
public interface DocNoCounterRepository extends BaseRepository<DocNoCounter, Long> {

    /** Khoá dòng (SELECT ... FOR UPDATE): hai người lưu cùng lúc không nhận cùng một số. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<DocNoCounter> findByObjectTypeAndObjectIdAndWarehouseId(String objectType, Long objectId, Long warehouseId);
}
