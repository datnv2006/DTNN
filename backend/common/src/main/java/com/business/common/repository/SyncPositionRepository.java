package com.business.common.repository;

import com.business.common.entity.SyncPosition;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/**
 * Repository cho bảng {@link SyncPosition}.
 *
 * @author system
 */
@Repository
public interface SyncPositionRepository extends BaseRepository<SyncPosition, Long> {

    /**
     * Batch lookup theo danh sách {@code POSITION_ID} — dùng để enrich
     * {@code SYNC_USER.POSITION_ID} khi build response, tránh N+1.
     */
    List<SyncPosition> findByPositionIdIn(Collection<Long> positionIds);

    /** Danh sách chức vụ theo trạng thái — nguồn ô chọn chức vụ (chỉ lấy {@code STATUS = 1}). */
    List<SyncPosition> findByStatus(Integer status);
}
