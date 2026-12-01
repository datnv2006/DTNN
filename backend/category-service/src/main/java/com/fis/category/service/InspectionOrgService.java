package com.fis.category.service;

import com.fis.category.dto.InspectionOrgDto;
import com.fis.category.dto.InspectionOrgImportResultDto;
import com.fis.category.dto.SyncAreaOptionDto;
import com.fis.category.entity.InspectionOrg;
import com.fis.category.model.request.InspectionOrgFilterRequest;
import com.fis.category.model.response.FileDownloadDto;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.data.service.BaseService;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * Nghiệp vụ Tổ chức đánh giá sự phù hợp (INSPECTION_ORG).
 */
public interface InspectionOrgService extends BaseService<InspectionOrg, Long> {

    InspectionOrgDto createInspectionOrg(InspectionOrgDto dto);

    InspectionOrgDto updateInspectionOrg(InspectionOrgDto dto);

    InspectionOrgDto getInspectionOrgById(Long id);

    /** Xóa mềm: chuyển Hết hiệu lực (STATUS = 0), giữ bản ghi. */
    void deleteInspectionOrg(Long id);

    PageableResponse<InspectionOrgDto> searchInspectionOrg(SearchRequest<InspectionOrgFilterRequest> request);

    InspectionOrgImportResultDto importExcel(MultipartFile file);

    /** Xuất TOÀN BỘ bản ghi khớp bộ lọc (bỏ qua phân trang của request). */
    byte[] exportExcel(SearchRequest<InspectionOrgFilterRequest> request);

    byte[] downloadTemplate();

    FileDownloadDto downloadAttachment(Long fileId, String path, String filename);

    /** Ô chọn Tỉnh/Thành phố ({@code TINH}) hoặc Phường/Xã ({@code XA}) từ danh mục địa bàn {@code SYNC_AREA}. */
    List<SyncAreaOptionDto> listAreas(String level);
}
