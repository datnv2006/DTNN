package com.fis.inventory.service;

import com.fis.inventory.dto.MinistryOptionDto;
import com.fis.inventory.dto.QualityOptionDto;

import java.util.List;
import java.util.Map;

/** Danh mục và tham số dùng chung của các màn Bộ/Ngành. */
public interface MinistryCatalogService {

    int DEFAULT_DAYS = 7;

    List<MinistryOptionDto> getMinistries();

    /** @param direction IMPORT → mã NHAP_*, EXPORT → mã XUAT_*. */
    List<MinistryOptionDto> getMethods(String direction);

    List<MinistryOptionDto> getCategories(String ministryCode);

    List<MinistryOptionDto> getGoods(Long categoryId);

    /** Cây kho dưới nút gốc Bộ. */
    List<QualityOptionDto> getWarehouses(String ministryCode);

    /** {@code validDays} (N) và {@code lockDays} (M); thiếu hoặc sai định dạng thì 7. */
    Map<String, Integer> getParams();
}
