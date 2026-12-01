package com.fis.inventory.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.inventory.entity.StockInventoryDetail;
import org.springframework.stereotype.Repository;

/** Repository lô tồn (STOCK_INVENTORY_DETAIL). */
@Repository
public interface StockInventoryDetailRepository extends BaseRepository<StockInventoryDetail, Long> {
}
