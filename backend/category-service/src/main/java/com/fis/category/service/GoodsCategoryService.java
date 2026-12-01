package com.fis.category.service;

import com.fis.category.dto.GoodsCategoryDto;
import com.fis.category.dto.GoodsCategoryImportResultDto;
import com.fis.category.entity.GoodsCategory;
import com.fis.category.model.request.GoodsCategoryFilterRequest;
import com.fis.category.model.response.FileDownloadDto;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.data.service.BaseService;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * Nghiệp vụ Danh mục loại hàng hóa (GOODS_CATEGORY).
 */
public interface GoodsCategoryService extends BaseService<GoodsCategory, Long> {

    GoodsCategoryDto createGoodsCategory(GoodsCategoryDto dto);

    GoodsCategoryDto updateGoodsCategory(GoodsCategoryDto dto);

    GoodsCategoryDto getGoodsCategoryById(Long id);

    void deleteGoodsCategory(Long id);

    PageableResponse<GoodsCategoryDto> searchGoodsCategory(SearchRequest<GoodsCategoryFilterRequest> request);

    GoodsCategoryImportResultDto importExcel(MultipartFile file);

    byte[] exportToExcel(List<GoodsCategoryDto> listData);

    byte[] downloadTemplate();
    
    List<String> getActiveGoodsClassNames();

    default List<String> getActiveCategoryNames() {
        return getActiveGoodsClassNames();
    }

    FileDownloadDto downloadAttachment(Long fileId, String path, String filename);
}