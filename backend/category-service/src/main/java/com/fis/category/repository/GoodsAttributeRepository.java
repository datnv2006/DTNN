package com.fis.category.repository;

import com.fis.category.entity.GoodsAttribute;
import com.fis.data.repository.BaseRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Repository danh mục thuộc tính hàng hóa/VTTB (GOODS_ATTRIBUTE).
 * Tuân thủ convention dự án: sử dụng derived query của Spring Data JPA kết hợp chuẩn hóa input.
 *
 * @author system
 * @since 2026-09-03
 */
@Repository
public interface GoodsAttributeRepository extends BaseRepository<GoodsAttribute, Long> {

    /**
     * Kiểm tra trùng mã thuộc tính khi tạo mới.
     * Tận dụng B-Tree Unique Index trên cột ATTRIBUTE_CODE trong Oracle.
     */
    boolean existsByAttributeCode(String attributeCode);

    /**
     * Kiểm tra trùng mã thuộc tính khi cập nhật (loại trừ ID hiện tại).
     */
    boolean existsByAttributeCodeAndIdNot(String attributeCode, Long id);

    /**
     * Tìm thuộc tính theo mã (dùng cho luồng import Excel / tra cứu).
     */
    Optional<GoodsAttribute> findByAttributeCode(String attributeCode);

    @Query("SELECT g FROM GoodsAttribute g WHERE g.status = :status AND (g.goodsCategoryId = :goodsCategoryId OR g.goodsCategoryId IS NULL)")
    List<GoodsAttribute> findAllByCategoryIdAndNullCategory(
            @Param("goodsCategoryId") Long goodsCategoryId,
            @Param("status") Integer status
    );

    @Query("SELECT g FROM GoodsAttribute g " +
            "WHERE g.status = :status " +
            "AND (g.goodsCategoryId IS NULL " +
            "OR (g.goodsCategoryId = :goodsCategoryId " +
            "AND (g.goodsId IS NULL " +
            "OR (:goodsId IS NOT NULL AND g.goodsId = :goodsId) " +
            "OR (:parentGoodsId IS NOT NULL AND g.goodsId = :parentGoodsId))))")
    List<GoodsAttribute> findApplicableAttributes(
            @Param("goodsCategoryId") Long goodsCategoryId,
            @Param("goodsId") Long goodsId,
            @Param("parentGoodsId") Long parentGoodsId,
            @Param("status") Integer status
    );

    /** Có thuộc tính hàng hóa nào đang trỏ vào loại hàng hóa này không — DTNN_2026_PM-140. */
    boolean existsByGoodsCategoryId(Long goodsCategoryId);
}
