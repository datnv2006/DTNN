package com.fis.feed.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.feed.entity.FeedConfig;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface FeedConfigRepository extends BaseRepository<FeedConfig, Long> {

    List<FeedConfig> findByStatus(Integer status);

    /** Trùng khoá duy nhất {@code UK_FEED_CONFIG_1}. */
    Optional<FeedConfig> findBySourceKindAndSourceRefAndTargetTable(String sourceKind, String sourceRef,
                                                                    String targetTable);
}
