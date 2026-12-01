package com.fis.inventory.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.inventory.entity.StockMovement;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.Optional;

/** Repository ghi/đọc biến động kho (STOCK_MOVEMENT) — dùng cho các màn Tồn đầu / Nhập / Xuất của Bộ/Ngành. */
@Repository
public interface StockMovementRepository extends BaseRepository<StockMovement, Long> {

    /**
     * Khóa dòng biến động (SELECT ... FOR UPDATE) trước khi sửa/xóa: hai người sửa/xóa cùng bản ghi chạy tuần tự, người
     * sau thấy dòng đã đổi hoặc đã mất (không tìm thấy) thay vì ghi đè hay gặp lỗi 500.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT m FROM StockMovement m WHERE m.movementId = :id")
    Optional<StockMovement> lockById(@Param("id") Long id);

    /** Dòng tồn đầu (OPENING) đang hiệu lực của một (kho, hàng) — tối đa 1 theo UX_STOCK_MOVEMENT_OPENING. */
    Optional<StockMovement> findFirstByStockInventoryIdAndMovementTypeAndMovementStatus(
            Long stockInventoryId, String movementType, String movementStatus);

    /** Tồn của (kho, hàng) đã có nhập/xuất đang hiệu lực chưa — chặn đổi Kho/Hàng hoặc xóa tồn đầu. */
    boolean existsByStockInventoryIdAndMovementTypeInAndMovementStatus(
            Long stockInventoryId, Collection<String> movementTypes, String movementStatus);
}
