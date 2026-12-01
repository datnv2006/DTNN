package com.fis.category.service;

import com.fis.category.dto.GoodsComponentDto;
import com.fis.category.dto.GoodsComponentImportResultDto;
import com.fis.category.dto.GoodsComponentTreeNode;
import com.fis.category.entity.GoodsComponent;
import com.fis.category.model.request.GoodsComponentFilterRequest;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.data.service.BaseService;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * Danh sách bộ phận / phụ kiện của hàng hóa vật tư (GOODS_COMPONENT).
 */
public interface GoodsComponentService extends BaseService<GoodsComponent, Long> {

    /** Cây hàng hóa vật tư (loại hàng nhóm VT → mặt hàng → quy cách) kèm số đếm của tab {@code type}. */
    List<GoodsComponentTreeNode> getTree(String type);

    PageableResponse<GoodsComponentDto> search(SearchRequest<GoodsComponentFilterRequest> request);

    GoodsComponentDto getById(Long id);

    GoodsComponentDto create(GoodsComponentDto dto);

    GoodsComponentDto update(GoodsComponentDto dto);

    /** Xóa mềm: chuyển Hết hiệu lực. */
    void delete(Long id);

    byte[] downloadImportTemplate(String type);

    /** All-or-nothing: có lỗi thì không ghi dòng nào, trả danh sách lỗi (tối đa 20). */
    GoodsComponentImportResultDto importExcel(String type, MultipartFile file);
}
