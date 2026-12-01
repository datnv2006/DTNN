package com.fis.inventory.repository;

import com.fis.inventory.entity.Goods;
import com.fis.data.repository.BaseRepository;
import com.fis.inventory.model.repo.UomNameProjection;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Repository CHỈ ĐỌC danh mục hàng hóa (GOODS).
 *
 * <p>Dùng để tra tên mặt hàng cho {@code QUALITY_CRITERIA_SET.GOODS_ID}; CRUD nằm ở
 * {@code category-service}.</p>
 */
@Repository
public interface GoodsRepository extends BaseRepository<Goods, Long> {

    List<Goods> findByGoodsIdIn(List<Long> goodsIds);

    /**
     * Hàng con trực tiếp của nhiều mặt hàng một lượt — duyệt cây hàng theo từng tầng để lấy "hàng của mẫu" (tên hàng
     * trên cây + mọi cấp quy cách dưới nó) của màn Import báo cáo chất lượng theo tháng.
     */
    List<Goods> findByParentIdIn(java.util.Collection<Long> parentIds);

    Optional<Goods> findByGoodsIdAndScopeAndStatus(Long goodsId, String scope, Integer status);

    /** Hàng theo phạm vi (BO_NGANH) — nguồn tìm nhanh màn Nhập/Xuất hàng Bộ/Ngành. */
    List<Goods> findByScope(String scope);

    /** Mọi mặt hàng thuộc một tập loại hàng — ô Tên hàng của màn Tồn kho ban đầu khi chưa chọn Danh mục (toàn bộ hàng của Bộ). */
    List<Goods> findByGoodsCategoryIdIn(java.util.Collection<Long> goodsCategoryIds);

    /**
     * Tra ngược theo TÊN trong phạm vi một loại hàng — file Excel nhập vào chỉ có tên.
     *
     * <p>Giới hạn theo loại hàng vì GOODS_NAME không unique toàn bảng; lấy bừa bản trùng tên ở loại
     * hàng khác sẽ gắn bộ chỉ tiêu vào nhầm mặt hàng mà không có lỗi nào.</p>
     */
    Optional<Goods> findFirstByGoodsNameIgnoreCaseAndGoodsCategoryId(String goodsName, Long goodsCategoryId);

    /** Mặt hàng theo Mã hàng DTQG chính xác — file nhập bộ chỉ tiêu kho ghi mã hàng ở cột "Mã bộ chỉ tiêu". */
    Optional<Goods> findFirstByGoodsCodeIgnoreCase(String goodsCode);

    /** Mặt hàng có Mã hàng DTQG chứa chuỗi — ô tìm nhanh của màn bộ chỉ tiêu tìm được theo mã hàng. */
    List<Goods> findByGoodsCodeContainingIgnoreCase(String goodsCode);

    /** Hàng còn hàng con ở trạng thái này không — hàng cấp cuối (lá của cây) là hàng KHÔNG còn con hiệu lực. */
    boolean existsByParentIdAndStatus(Long parentId, Integer status);

    /** Mọi mặt hàng của một loại hàng — file nhập chỉ tra MỘT lần mỗi loại rồi so tên trong bộ nhớ. */
    List<Goods> findByGoodsCategoryId(Long goodsCategoryId);

    /** Tên hàng theo Loại hàng — combobox cascade của lưới Chứng từ kèm theo (BB bàn giao hồ sơ). */
    List<Goods> findByGoodsCategoryIdAndStatusOrderByGoodsNameAsc(Long goodsCategoryId, Integer status);

    /** Hàng hóa còn hiệu lực thuộc nhiều loại hàng, xếp theo tên. */
    List<Goods> findByGoodsCategoryIdInAndStatusOrderByGoodsNameAsc(List<Long> goodsCategoryIds, Integer status);

    /** Hàng hóa Bộ/ngành còn hiệu lực thuộc một loại hàng, xếp theo tên. */
    List<Goods> findByGoodsCategoryIdAndScopeAndStatusOrderByGoodsNameAsc(
            Long goodsCategoryId, String scope, Integer status);

    /**
     * Mọi cấp tên hàng Bộ/ngành còn hiệu lực của một loại hàng, xếp theo mã. Hàng cấp 3 (quy cách) mang cùng
     * GOODS_CATEGORY_ID với hàng cha nên một truy vấn theo loại hàng đã gồm cả hai cấp.
     */
    List<Goods> findByGoodsCategoryIdAndScopeAndStatusOrderByGoodsCodeAsc(
            Long goodsCategoryId, String scope, Integer status);

    /** Hàng hóa Bộ/ngành còn hiệu lực thuộc nhiều loại hàng, xếp theo tên. */
    List<Goods> findByGoodsCategoryIdInAndScopeAndStatusOrderByGoodsNameAsc(
            List<Long> goodsCategoryIds, String scope, Integer status);

    /** Mọi mặt hàng theo trạng thái, xếp theo tên — nguồn combobox Tên hàng hóa + cây Loại hàng / Tên hàng (màn Quản lý chứng thư). */
    List<Goods> findByStatusOrderByGoodsNameAsc(Integer status);

    /** Tên đơn vị tính theo mã UOM trên hàng hóa; nếu chưa khai danh mục thì giữ nguyên mã. */
    @Query(value = """
            SELECT COALESCE(MAX(ad.NAME), :uomCode)
            FROM AP_DOMAIN ad
            WHERE ad.TYPE = 'UNIT' AND ad.CODE = :uomCode AND ad.STATUS = 1
            """, nativeQuery = true)
    String findUomNameByCode(@Param("uomCode") String uomCode);


    /** Tra tên cho nhiều mã ĐVT cùng lúc để dựng option hàng hóa không phát sinh N+1 query. */
    @Query(value = """
            SELECT ad.CODE AS code, MAX(ad.NAME) AS name
            FROM AP_DOMAIN ad
            WHERE ad.TYPE = 'UNIT'
              AND ad.CODE IN (:uomCodes)
              AND ad.STATUS = 1
            GROUP BY ad.CODE
            """, nativeQuery = true)
    List<UomNameProjection> findUomNamesByCodeIn(@Param("uomCodes") List<String> uomCodes);
}

