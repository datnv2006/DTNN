package com.fis.inventory.repository;

import com.fis.inventory.entity.OpeningStock;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Repository Tồn kho ban đầu của Bộ/Ngành (OPENING_STOCK).
 *
 * <p>Khóa trùng nghiệp vụ là bộ 4 Bộ/Ngành + Danh mục hàng + Tên hàng + Kho dự trữ, nhưng Bộ/Ngành suy từ kho
 * và Danh mục suy từ hàng ⇒ trùng thật chỉ còn cặp {@code (GOODS_ID, WAREHOUSE_ID)}.</p>
 */
@Repository
public interface OpeningStockRepository extends BaseRepository<OpeningStock, Long> {

    /** Bản ghi đã có của mặt hàng tại kho — check trùng khi Thêm mới / Nhập từ file. */
    Optional<OpeningStock> findFirstByGoodsIdAndWarehouseId(Long goodsId, Long warehouseId);

    /** Check trùng khi Sửa — không tính chính bản ghi đang sửa. */
    boolean existsByGoodsIdAndWarehouseIdAndIdNot(Long goodsId, Long warehouseId, Long id);
}
