package com.fis.configengine.repository;

import com.fis.configengine.entity.GoodsAttribute;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Repository danh mục thuộc tính hàng hóa/VTTB (GOODS_ATTRIBUTE).
 */
@Repository
public interface GoodsAttributeRepository extends BaseRepository<GoodsAttribute, Long> {

    Optional<GoodsAttribute> findByAttributeCode(String attributeCode);
}
