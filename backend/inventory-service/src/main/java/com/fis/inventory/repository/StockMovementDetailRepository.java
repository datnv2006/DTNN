package com.fis.inventory.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.inventory.entity.StockMovementDetail;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/** Repository chi tiết biến động kho (STOCK_MOVEMENT_DETAIL). */
@Repository
public interface StockMovementDetailRepository extends BaseRepository<StockMovementDetail, Long> {

    List<StockMovementDetail> findByMovementId(Long movementId);

    List<StockMovementDetail> findByMovementIdIn(Collection<Long> movementIds);

    /** Lô còn được dòng chi tiết nào trỏ tới không — điều kiện để xóa hẳn lô khi xóa phiếu nhập. */
    boolean existsByStockInventoryDetailId(Long stockInventoryDetailId);
}
