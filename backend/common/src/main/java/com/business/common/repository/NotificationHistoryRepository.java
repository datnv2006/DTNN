package com.business.common.repository;

import com.fis.data.repository.BaseRepository;
import com.business.common.entity.NotificationHistory;
import org.springframework.stereotype.Repository;

/**
 * @author Phuc Vu Minh
 * @since 30/10/2025
 */
@Repository
public interface NotificationHistoryRepository extends BaseRepository<NotificationHistory, Long> {

}
