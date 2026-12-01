package com.fis.inventory.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.inventory.entity.StockInventory;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/** Repository tồn kho theo (kho, hàng) — STOCK_INVENTORY. */
@Repository
public interface StockInventoryRepository extends BaseRepository<StockInventory, Long> {

    Optional<StockInventory> findFirstByWarehouseIdAndGoodsId(Long warehouseId, Long goodsId);

    /** Khoá dòng tồn (SELECT ... FOR UPDATE) trước khi cộng/trừ để BALANCE_AFTER không lệch khi ghi song song. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM StockInventory s WHERE s.warehouseId = :warehouseId AND s.goodsId = :goodsId")
    Optional<StockInventory> lockByWarehouseIdAndGoodsId(@Param("warehouseId") Long warehouseId,
                                                         @Param("goodsId") Long goodsId);

    /** Chỉ lấy id (không nạp entity vào persistence context) để khóa theo thứ tự id trước khi đọc dòng tồn. */
    @Query("SELECT s.stockInventoryId FROM StockInventory s WHERE s.warehouseId = :warehouseId AND s.goodsId = :goodsId")
    Optional<Long> findIdByWarehouseIdAndGoodsId(@Param("warehouseId") Long warehouseId, @Param("goodsId") Long goodsId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM StockInventory s WHERE s.stockInventoryId = :id")
    Optional<StockInventory> lockById(@Param("id") Long id);
}
