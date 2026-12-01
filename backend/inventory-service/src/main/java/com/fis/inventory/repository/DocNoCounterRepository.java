package com.fis.inventory.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.inventory.entity.DocNoCounter;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/** Repository Bộ đếm cấp số chứng từ (DOC_NO_COUNTER). */
@Repository
public interface DocNoCounterRepository extends BaseRepository<DocNoCounter, Long> {

    /**
     * Lấy bộ đếm để cấp số tiếp theo — KHÓA DÒNG (SELECT ... FOR UPDATE).
     *
     * <p>Thiếu khóa thì hai người lập biên bản cùng lúc đọc cùng một {@code LAST_SEQ} và cấp ra
     * hai số trùng, vỡ UNIQUE (DIRECTION, DOC_NO) ở bảng chứng từ.</p>
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<DocNoCounter> findByObjectTypeAndObjectIdAndWarehouseId(
            String objectType, Long objectId, Long warehouseId);
}
