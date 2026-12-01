package com.business.common.repository;

import com.fis.data.repository.BaseRepository;
import com.business.common.entity.SystemEventNotify;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * @author Phuc Vu Minh
 * @since 05/11/2025
 */
@Repository
public interface SystemEventNotifyRepository extends BaseRepository<SystemEventNotify, Long> {

    @Query(value = "select count(1) from SystemEventNotify s where s.readAt is null " +
                   " and s.channelId=:channelId and s.recipientType=:recipientType and s.recipientId=:recipientId ")
    long countUnread(@Param("channelId") Long channelId,
                     @Param("recipientType") String recipientType,
                     @Param("recipientId") String recipientId);
}
