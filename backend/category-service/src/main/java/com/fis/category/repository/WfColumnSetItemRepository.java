package com.fis.category.repository;

import com.fis.category.entity.WfColumnSetItem;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * @author system
 * @since 2026-08-21
 */
@Repository
public interface WfColumnSetItemRepository extends BaseRepository<WfColumnSetItem, Long> {

    List<WfColumnSetItem> findByColumnSetIdOrderBySortOrderAsc(Long columnSetId);

    void deleteByColumnSetId(Long columnSetId);
}
