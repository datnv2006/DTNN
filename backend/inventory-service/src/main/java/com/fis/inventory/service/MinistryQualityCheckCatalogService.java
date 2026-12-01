package com.fis.inventory.service;

import com.fis.inventory.dto.QualityOptionDto;

import java.util.List;

/** Tra cứu danh mục loại hàng và hàng hóa cho màn kiểm tra chất lượng. */
public interface MinistryQualityCheckCatalogService {

    /** Loại hàng đang hiệu lực; mã rỗng chỉ lấy loại liên kết bộ/ngành DTQG đang hiệu lực. */
    List<QualityOptionDto> getGoodsCategories(String ministryCode);

    /** Hàng đang hiệu lực; nếu không truyền bộ/ngành thì giới hạn vào các liên kết bộ/ngành DTQG. */
    List<QualityOptionDto> getGoods(Long goodsCategoryId, String ministryCode);

    /** Các kho con và hậu duệ; mã rỗng lấy cây kho của các bộ/ngành DTQG đang hiệu lực. */
    List<QualityOptionDto> getWarehousesByMinistry(String ministryCode);
}
