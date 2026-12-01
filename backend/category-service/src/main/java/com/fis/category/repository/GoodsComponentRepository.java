package com.fis.category.repository;

import com.fis.category.entity.GoodsComponent;
import com.fis.data.repository.BaseRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Repository bộ phận / phụ kiện hàng hóa (GOODS_COMPONENT).
 */
@Repository
public interface GoodsComponentRepository extends BaseRepository<GoodsComponent, Long> {

    boolean existsByComponentTypeAndCodeIgnoreCase(String componentType, String code);

    boolean existsByComponentTypeAndCodeIgnoreCaseAndComponentIdNot(String componentType, String code, Long id);

    /** Mã (đã UPPER) đang có trong 1 tab, kể cả bản Hết hiệu lực — dùng cho check trùng khi nhập file. */
    @Query("SELECT UPPER(c.code) FROM GoodsComponent c WHERE c.componentType = :type")
    List<String> findUpperCodesByType(@Param("type") String type);

    /** Số bản ghi (mọi trạng thái) của 1 tab theo từng GOODS_ID — dựng số đếm trên cây. */
    @Query("SELECT c.goodsId AS goodsId, COUNT(c) AS total FROM GoodsComponent c "
            + "WHERE c.componentType = :type GROUP BY c.goodsId")
    List<GoodsCountRow> countByGoods(@Param("type") String type);

    interface GoodsCountRow {
        Long getGoodsId();

        Long getTotal();
    }
}
