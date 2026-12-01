package com.fis.category.repository;

import com.fis.category.entity.GoodsAttributeValue;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Repository giá trị thuộc tính kiểu danh sách (GOODS_ATTRIBUTE_VALUE).
 *
 * @author system
 * @since 2026-09-03
 */
@Repository
public interface GoodsAttributeValueRepository extends BaseRepository<GoodsAttributeValue, Long> {

    List<GoodsAttributeValue> findByAttributeIdOrderBySortOrderAsc(Long attributeId);

    List<GoodsAttributeValue> findByAttributeIdAndStatusOrderBySortOrderAsc(Long attributeId, Integer status);

    List<GoodsAttributeValue> findByAttributeIdIn(List<Long> attributeIds);

    List<GoodsAttributeValue> findByAttributeIdInAndStatusOrderBySortOrderAsc(List<Long> attributeIds, Integer status);

    void deleteByAttributeId(Long attributeId);
}
