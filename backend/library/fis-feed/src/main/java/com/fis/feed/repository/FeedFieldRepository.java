package com.fis.feed.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.feed.entity.FeedField;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface FeedFieldRepository extends BaseRepository<FeedField, Long> {

    List<FeedField> findByFeedConfigIdOrderBySortOrderAscIdAsc(Long feedConfigId);

    List<FeedField> findByFeedConfigIdIn(Collection<Long> feedConfigIds);

    @Modifying
    @Query("delete from FeedField f where f.feedConfigId = :feedConfigId")
    int deleteByFeedConfigId(@Param("feedConfigId") Long feedConfigId);
}
