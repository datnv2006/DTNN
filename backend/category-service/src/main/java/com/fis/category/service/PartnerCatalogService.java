package com.fis.category.service;

import com.fis.category.dto.partner.PartnerGoodsCategoryDto;
import com.fis.category.dto.partner.PartnerGoodsDto;
import com.fis.category.dto.partner.PartnerUomDto;
import com.fis.category.dto.partner.PartnerWarehouseDto;

import java.util.List;

/**
 * API danh mục cung cấp cho Liên danh (STT I.2 – I.5). Chỉ trả bản ghi còn hiệu lực ({@code STATUS = 1}).
 *
 * @since 22/10/2026
 */
public interface PartnerCatalogService {

    /** I.2 — Danh mục hàng: mã, tên, đơn vị tính, loại hàng. {@code categoryCode} null = mọi loại. */
    List<PartnerGoodsDto> goods(String categoryCode);

    /** I.3 — Danh mục loại hàng: mã, tên, Bộ/ngành quản lý. */
    List<PartnerGoodsCategoryDto> goodsCategories();

    /** I.4 — Danh mục kho: mã, tên, đơn vị cấp trên. {@code whLevel} null = mọi cấp. */
    List<PartnerWarehouseDto> warehouses(String whLevel);

    /** I.5 — Danh mục đơn vị tính (AP_DOMAIN TYPE=UNIT). */
    List<PartnerUomDto> uoms();
}
