package com.fis.inventory.service;

import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.inventory.dto.MinistryExportDto;
import com.fis.inventory.dto.MinistryExportImportResultDto;
import com.fis.inventory.model.request.MinistryExportFilterRequest;
import com.fis.inventory.model.request.MinistryExportReq;
import org.springframework.web.multipart.MultipartFile;

/** Xuất hàng từ các Bộ/Ngành: mỗi bản ghi là một dòng STOCK_MOVEMENT (EXPORT) ghi qua sổ kho chung. */
public interface MinistryExportService {

    PageableResponse<MinistryExportDto> search(SearchRequest<MinistryExportFilterRequest> request);

    MinistryExportDto getById(Long id);

    /** Chặn cứng vượt Tồn kho thực hiện; trừ lô FIFO. */
    MinistryExportDto create(MinistryExportReq req);

    /** Sửa giữ nguyên MOVEMENT_ID, Ngày tạo, Người tạo; tồn kiểm tra sau khi hoàn tác chính bản ghi này. */
    MinistryExportDto update(Long id, MinistryExportReq req);

    /** Xóa cứng (BA 26/10): hoàn kho các lô đã trừ, xóa dòng sổ kho và File đính kèm. */
    void delete(Long id);

    /** Toàn bộ bản ghi khớp bộ lọc, dạng .xlsx. */
    byte[] export(MinistryExportFilterRequest filter);

    /** File mẫu bn-xuat-hang_mau.xlsx. */
    byte[] template();

    /** Nhập từ file: mỗi dòng một transaction, dòng lỗi (kể cả vượt tồn) không chặn cả file. */
    MinistryExportImportResultDto importFile(MultipartFile file);
}
