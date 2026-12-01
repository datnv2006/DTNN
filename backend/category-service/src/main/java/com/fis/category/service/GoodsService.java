package com.fis.category.service;

import com.fis.category.dto.GoodsCategoryTreeDto;
import com.fis.category.dto.GoodsChildDto;
import com.fis.category.dto.GoodsDto;
import com.fis.category.dto.GoodsImportResultDto;
import com.fis.category.entity.Goods;
import com.fis.category.model.request.GoodsFilterRequest;
import com.fis.category.model.request.GoodsWithAttrRequest;
import com.fis.category.model.response.GoodsWithAttrResponse;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.data.service.BaseService;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * Nghiệp vụ Danh mục hàng hóa (GOODS).
 */
public interface GoodsService extends BaseService<Goods, Long> {

    GoodsDto createGoods(GoodsDto dto);

    GoodsDto updateGoods(GoodsDto dto);

    GoodsDto getGoodsById(Long id);

    List<GoodsChildDto> getGoodsChildren(Long parentId);

    void deleteGoods(Long id);

    PageableResponse<GoodsDto> searchGoods(SearchRequest<GoodsFilterRequest> request);

    GoodsWithAttrResponse createGoodsWithAttributes(GoodsWithAttrRequest request, List<MultipartFile> files);
    GoodsWithAttrResponse updateGoodsWithAttributes(GoodsWithAttrRequest request, List<MultipartFile> files);
    List<GoodsCategoryTreeDto> getTree();
    GoodsWithAttrResponse getGoodsWithAttributeById(Long goodsId);
    void inActiveGoods(Long id);

    byte[] exportToExcel();
    GoodsImportResultDto importExcel(MultipartFile file);
    java.util.List<String> getActiveGoodsNames(Long goodsCategoryId);
    java.util.List<String> getActiveGoodsNames(Long goodsCategoryId, String goodsClassName);

    byte[] downloadTemplate();
}
