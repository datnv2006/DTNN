package com.fis.inventory.service;

import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.inventory.dto.MinistryImportDto;
import com.fis.inventory.dto.MinistryImportResultDto;
import com.fis.inventory.model.request.MinistryImportFilterRequest;
import com.fis.inventory.model.request.MinistryImportRequest;
import org.springframework.web.multipart.MultipartFile;

/** Nghiệp vụ Nhập hàng từ các Bộ/Ngành — mỗi bản ghi là một phiếu IMPORT trong sổ kho. */
public interface MinistryImportService {

    PageableResponse<MinistryImportDto> search(SearchRequest<MinistryImportFilterRequest> request);

    MinistryImportDto getById(Long id);

    MinistryImportDto create(MinistryImportRequest request);

    /** Sửa giữ nguyên MOVEMENT_ID, Ngày tạo, Người tạo: hoàn tác tác động cũ rồi ghi lại lên cùng dòng sổ kho. */
    MinistryImportDto update(Long id, MinistryImportRequest request);

    /** Xóa cứng (BA 26/10): hoàn tác tồn/lô, xóa dòng sổ kho và File đính kèm. */
    void delete(Long id);

    byte[] export(MinistryImportFilterRequest filter);

    byte[] template();

    /** Nhập từ file Excel; dòng lỗi không chặn cả file. */
    MinistryImportResultDto importFile(MultipartFile file);
}
