package com.fis.inventory.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.inventory.entity.PreservationLogItem;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/** Repository kết quả từng chỉ tiêu của một lần ghi sổ (PRESERVATION_LOG_ITEM). */
@Repository
public interface PreservationLogItemRepository extends BaseRepository<PreservationLogItem, Long> {

    /** Chỉ tiêu của NHIỀU lần ghi trong 1 query — tránh N+1 khi nạp nhật ký của một sổ. */
    List<PreservationLogItem> findByLogIdInOrderBySeqNoAscLogItemIdAsc(Collection<Long> logIds);

    void deleteByLogId(Long logId);
}
