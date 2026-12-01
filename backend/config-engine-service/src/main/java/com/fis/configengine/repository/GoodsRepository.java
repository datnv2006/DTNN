package com.fis.configengine.repository;

import com.fis.configengine.entity.Goods;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;

/**
 * Repository Danh mục hàng hóa (GOODS).
 */
@Repository
public interface GoodsRepository extends BaseRepository<Goods, Long> {

    boolean existsByGoodsCode(String goodsCode);
}
