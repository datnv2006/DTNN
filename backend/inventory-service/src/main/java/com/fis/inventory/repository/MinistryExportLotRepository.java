package com.fis.inventory.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.inventory.entity.StockInventoryDetail;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;

/** Lô còn hàng theo thứ tự nhập trước - xuất trước (FIFO) cho màn Xuất hàng Bộ/Ngành. */
@Repository
public interface MinistryExportLotRepository extends BaseRepository<StockInventoryDetail, Long> {

    List<StockInventoryDetail> findByStockInventoryIdAndQtyGreaterThanOrderByCreatedAtAscStockInventoryDetailIdAsc(
            Long stockInventoryId, BigDecimal qty);
}
