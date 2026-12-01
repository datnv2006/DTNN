package com.fis.inventory.repository;

import com.fis.inventory.entity.GoodsCategory;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Repository CHỈ ĐỌC danh mục loại hàng hóa (GOODS_CATEGORY).
 *
 * <p>Chỉ phục vụ việc tra tên loại hàng cho các DTO của phân hệ chất lượng; không có API ghi ở
 * service này (CRUD nằm ở {@code category-service}).</p>
 */
@Repository
public interface GoodsCategoryRepository extends BaseRepository<GoodsCategory, Long> {

    /** Tra tên theo LÔ để danh sách phân trang chỉ tốn 1 query, không phải N+1. */
    List<GoodsCategory> findByIdIn(List<Long> ids);

    /** Tra ngược theo TÊN — file Excel nhập vào chỉ có tên loại hàng, không có khóa. */
    Optional<GoodsCategory> findFirstByCategoryNameIgnoreCase(String categoryName);

    /** Loại hàng theo trạng thái, xếp theo tên — nguồn combobox Loại hàng + cây Loại hàng / Tên hàng (màn Quản lý chứng thư). */
    List<GoodsCategory> findByStatusOrderByCategoryNameAsc(Integer status);

    /** Các loại hàng còn hiệu lực theo danh sách ID, xếp theo tên. */
    List<GoodsCategory> findByIdInAndStatusOrderByCategoryNameAsc(List<Long> ids, Integer status);
}
