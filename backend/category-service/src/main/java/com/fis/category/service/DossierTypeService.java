package com.fis.category.service;

import com.fis.category.dto.DossierTypeDto;
import com.fis.category.entity.DossierType;
import com.fis.category.model.request.DossierTypeFilterRequest;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.data.service.BaseService;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * @author system
 * @since 2026-07-28
 */
public interface DossierTypeService extends BaseService<DossierType, Long> {

    DossierTypeDto getDossierTypeById(Long id);

    PageableResponse<DossierTypeDto> searchDossierTypes(SearchRequest<DossierTypeFilterRequest> request);

    DossierTypeDto addNewDossierType(DossierTypeDto dto);

    DossierTypeDto updateDossierType(DossierTypeDto dto);

    void deleteDossierType(Long id);

    /** Danh sách đang hoạt động, sắp theo mã — nguồn dropdown "Loại hồ sơ" cho DocType. */
    List<DossierTypeDto> getActiveDossierTypes();

    /** Import Excel (.xlsx), upsert theo CODE — trùng CODE ghi đè. */
    List<DossierTypeDto> importExcel(MultipartFile file);

    byte[] exportToExcel(List<DossierTypeDto> listData);
}
