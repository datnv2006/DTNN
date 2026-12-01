package com.fis.inventory.service;

import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.inventory.dto.MinistryQualityCheckDto;
import com.fis.inventory.model.request.MinistryQualityCheckFilterRequest;
import com.fis.inventory.model.response.MinistryQualityCheckImportOutcome;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/** Nghiệp vụ danh sách kiểm tra chất lượng hàng DTQG của bộ, ngành. */
public interface MinistryQualityCheckService {

    PageableResponse<MinistryQualityCheckDto> search(
            SearchRequest<MinistryQualityCheckFilterRequest> request);

    byte[] export(SearchRequest<MinistryQualityCheckFilterRequest> request);

    byte[] importTemplate();

    MinistryQualityCheckImportOutcome importFile(MultipartFile file);

    MinistryQualityCheckDto getById(Long id);

    MinistryQualityCheckDto create(MinistryQualityCheckDto dto, List<MultipartFile> files);

    MinistryQualityCheckDto update(MinistryQualityCheckDto dto, List<MultipartFile> files);

    void delete(Long id);
}
