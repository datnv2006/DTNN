package com.fis.category.service;

import com.fis.category.dto.GoodsDto;
import com.fis.category.dto.StrategicDto;
import com.fis.category.entity.Strategic;
import com.fis.category.model.request.StrategicFilterRequest;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.data.service.BaseService;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * Nghiệp vụ Quản lý chiến lược (RESERVE_STRATEGY).
 */

public interface StrategicService extends BaseService<Strategic, Long> {

    PageableResponse<StrategicDto> searchStrategic(SearchRequest<StrategicFilterRequest> request);

    void deleteStrategic(Long id);

    StrategicDto updateStrategic(StrategicDto dto);

    StrategicDto createStrategic(StrategicDto dto);

    byte[] exportToExcel(List<StrategicDto> listData);

    List<GoodsDto> goodsNameAndCode(Long categoryCode);

    /** Tải mẫu template excel. */
    byte[] generateTemplateExcel();

    /** Import Excel (.xlsx), upsert theo CODE — trùng CODE ghi đè. */
    List<StrategicDto> importExcel(MultipartFile file);

}
