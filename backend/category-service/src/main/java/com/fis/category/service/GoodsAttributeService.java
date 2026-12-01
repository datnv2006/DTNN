package com.fis.category.service;

import com.fis.category.dto.GoodsAttributeDto;
import com.fis.category.dto.GoodsAttributeImportResultDto;
import com.fis.category.dto.GoodsCategoryDto;
import com.fis.category.entity.GoodsAttribute;
import com.fis.category.model.request.GoodsAttributeFilterRequest;
import com.fis.category.model.response.FileDownloadDto;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.data.service.BaseService;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * Service quản lý danh mục thuộc tính hàng hóa/VTTB.
 *
 * @author system
 * @since 2026-09-03
 */
public interface GoodsAttributeService extends BaseService<GoodsAttribute, Long> {

    GoodsAttributeDto getGoodsAttributeById(Long id);

    PageableResponse<GoodsAttributeDto> searchGoodsAttributes(SearchRequest<GoodsAttributeFilterRequest> request);

    GoodsAttributeDto addNewGoodsAttribute(GoodsAttributeDto dto);

    GoodsAttributeDto updateGoodsAttribute(GoodsAttributeDto dto);

    void deleteGoodsAttribute(Long id);

    GoodsAttributeImportResultDto importExcel(MultipartFile file);

    byte[] exportToExcel(List<GoodsAttributeDto> listData);

    byte[] generateTemplateExcel();

    List<GoodsCategoryDto> getGoodsCategories();

    FileDownloadDto downloadAttachment(String key, Long fileId, String filename);

    List<GoodsAttributeDto> getAttributesByGoodsCategoryId(Long goodsCategoryId);

    List<GoodsAttributeDto> getAttributesByGoodsId(Long goodsId);
}
