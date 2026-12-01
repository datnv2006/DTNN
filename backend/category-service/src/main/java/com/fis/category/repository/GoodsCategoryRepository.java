package com.fis.category.repository;

import org.springframework.data.repository.query.Param;
import com.fis.category.entity.GoodsCategory;
import com.fis.data.repository.BaseRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Repository Danh mục loại hàng hóa (GOODS_CATEGORY).
 */
@Repository
public interface GoodsCategoryRepository extends BaseRepository<GoodsCategory, Long> {

    boolean existsByCategoryCode(String categoryCode);

    boolean existsByCategoryCodeAndIdNot(String categoryCode, Long id);

    Optional<GoodsCategory> findByCategoryCode(String categoryCode);

    List<GoodsCategory> findByStatus(Integer status);

    List<GoodsCategory> findByStatusOrderByCategoryCodeAsc(Integer status);

    /**
     * Tra GOODS_CATEGORY_ID theo TEN loai hang. Dung khi FE con gui chuoi (hop dong REST cu)
     * nhung DB da bo cot chuoi - phai quy ve khoa truoc khi luu.
     * So khong phan biet hoa thuong va khoang trang thua: du lieu cu tung co ca
     * 'Luong thuc' lan 'Luong Thuc' (do 2026-09-08).
     */
    @Query("SELECT g.id FROM GoodsCategory g WHERE g.status = 1 "
         + "AND UPPER(TRIM(g.categoryName)) = UPPER(TRIM(:ten))")
    List<Long> findIdsByTen(@Param("ten") String ten);

    /**
     * Loại hàng đang hiệu lực có mã (so không phân biệt hoa/thường) nằm trong {@code upperCodes} — nguồn của cây hàng hóa vật tư.
     * Mã lấy từ AP_DOMAIN EQUIPMENT_GOODS_CATEGORY, đã HOA. KHÔNG truyền danh sách rỗng (IN rỗng không hợp lệ ở Oracle) —
     * dùng {@link #findActiveByUpperCodesOrEmpty}.
     */
    @Query("SELECT g FROM GoodsCategory g WHERE g.status = 1 AND UPPER(g.categoryCode) IN :upperCodes "
         + "ORDER BY g.categoryCode ASC")
    List<GoodsCategory> findActiveByUpperCodes(@Param("upperCodes") Collection<String> upperCodes);

    /** {@link #findActiveByUpperCodes} nhưng danh sách mã rỗng ⇒ rỗng, không chạy truy vấn. */
    default List<GoodsCategory> findActiveByUpperCodesOrEmpty(Collection<String> upperCodes) {
        return upperCodes == null || upperCodes.isEmpty() ? List.of() : findActiveByUpperCodes(upperCodes);
    }

    @Query("SELECT DISTINCT g.categoryName FROM GoodsCategory g WHERE g.status = 1 AND g.categoryName IS NOT NULL ORDER BY g.categoryName ASC")
    List<String> findDistinctActiveCategoryNames();

    @Query("SELECT DISTINCT g.categoryName FROM GoodsCategory g WHERE g.status = 1 AND g.categoryName IS NOT NULL ORDER BY g.categoryName ASC")
    List<String> findDistinctActiveGoodsClassNames();
}