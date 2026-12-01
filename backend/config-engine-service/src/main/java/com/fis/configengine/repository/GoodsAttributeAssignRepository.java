package com.fis.configengine.repository;

import com.fis.configengine.entity.GoodsAttributeAssign;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/**
 * Repository thuộc tính + giá trị gán cho hàng hóa (GOODS_ATTRIBUTE_ASSIGN).
 * Thay GoodsPreservationRepository (bảng GOODS_PRESERVATION bỏ 2026-08-03).
 */
@Repository
public interface GoodsAttributeAssignRepository extends BaseRepository<GoodsAttributeAssign, Long> {

    List<GoodsAttributeAssign> findByAttributeIdAndGoodsIdIn(Long attributeId, Collection<Long> goodsIds);
}
