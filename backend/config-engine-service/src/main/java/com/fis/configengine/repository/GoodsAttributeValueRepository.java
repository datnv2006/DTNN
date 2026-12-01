package com.fis.configengine.repository;

import com.fis.configengine.entity.GoodsAttributeValue;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Repository giá trị thuộc tính kiểu danh sách (GOODS_ATTRIBUTE_VALUE).
 */
@Repository
public interface GoodsAttributeValueRepository extends BaseRepository<GoodsAttributeValue, Long> {

    List<GoodsAttributeValue> findByAttributeId(Long attributeId);
}
