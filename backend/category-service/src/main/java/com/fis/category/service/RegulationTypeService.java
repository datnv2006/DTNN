package com.fis.category.service;

import com.fis.category.dto.RegulationTypeDto;
import com.fis.category.entity.RegulationType;
import com.fis.category.model.request.RegulationTypeFilterRequest;
import com.fis.category.model.request.RegulationTypeReq;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.data.service.BaseService;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

public interface RegulationTypeService extends BaseService<RegulationType, Long> {

    PageableResponse<RegulationTypeDto> searchRegulationType(SearchRequest<RegulationTypeFilterRequest> request);

    void deleteRegulationType(Long id);

    RegulationTypeDto updateRegulationType(RegulationTypeReq request, List<MultipartFile> files);

    /**
     * Lấy danh sách các loại tiêu chuẩn từ StandardType enum
     * Trả về Map<String, String> với key=enum name (QCVN, TCVN, ...), value=label (QCVN, TCVN, Luật, ...)
     * Dùng cho dropdown "Loại tài liệu" ở frontend
     * 
     * @return List<Map<String, String>> - [{"code": "QCVN", "name": "QCVN"}, {"code": "TCVN", "name": "TCVN"}, ...]
     */
    List<Map<String, String>> getStandardTypes();

    RegulationTypeDto createRegulationType(RegulationTypeReq request, List<MultipartFile> files);

    /**
     * Import danh sách loại văn bản từ file Excel/CSV
     * 
     * @param file File Excel/CSV
     * @return Map {success: số bản ghi thành công, failed: số bản ghi thất bại, errors: [{row, message}]}
     */
    Map<String, Object> importFromExcel(MultipartFile file);

    /**
     * Tải file template Excel để import
     * 
     * @return byte[] - File Excel template
     */
    byte[] generateImportTemplate();

    /**
     * Xuất danh sách loại văn bản ra file Excel
     * 
     * @param request Tham số filter (giống search)
     * @return byte[] - File Excel
     */
    byte[] exportToExcel(SearchRequest<RegulationTypeFilterRequest> request);

    /**
     * Tải file đính kèm theo Document ID
     * 
     * @param documentId ID của document
     * @return Optional<FileDownloadDto>
     */
    java.util.Optional<com.fis.category.model.response.FileDownloadDto> downloadAttachment(Long documentId);

    List<RegulationTypeDto> getAllByGoodsCategoryId(Long categoryId);
}

