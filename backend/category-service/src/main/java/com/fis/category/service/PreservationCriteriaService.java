package com.fis.category.service;

import com.fis.category.dto.PreservationCriteriaDto;
import com.fis.category.dto.RegulationPreviewDto;
import com.fis.category.entity.PreservationCriteria;
import com.fis.category.model.request.PreservationCriteriaFilterRequest;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.data.service.BaseService;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * Service quản lý danh mục chỉ tiêu sổ bảo quản.
 *
 * @author system
 * @since 2026-09-08
 */
public interface PreservationCriteriaService extends BaseService<PreservationCriteria, Long> {

    PreservationCriteriaDto getPreservationCriteriaById(Long id);

    PageableResponse<PreservationCriteriaDto> searchPreservationCriteria(SearchRequest<PreservationCriteriaFilterRequest> request);

    /**
     * Lấy toàn bộ chỉ tiêu sổ bảo quản khớp filter, không phân trang — dùng cho export Excel.
     */
    List<PreservationCriteriaDto> findAllPreservationCriteriaForExport(SearchRequest<PreservationCriteriaFilterRequest> request);

    PreservationCriteriaDto addNewPreservationCriteria(PreservationCriteriaDto dto);

    PreservationCriteriaDto updatePreservationCriteria(PreservationCriteriaDto dto);

    void deletePreservationCriteria(Long id);

    class ImportResultDto {
        private final byte[] fileData;
        private final boolean hasError;
        private final int createdCount;
        private final int updatedCount;
        private final int failedCount;

        public ImportResultDto(byte[] fileData, boolean hasError, int createdCount, int updatedCount, int failedCount) {
            this.fileData = fileData;
            this.hasError = hasError;
            this.createdCount = createdCount;
            this.updatedCount = updatedCount;
            this.failedCount = failedCount;
        }

        public byte[] getFileData() {
            return fileData;
        }

        public boolean isHasError() {
            return hasError;
        }

        /** Số bản ghi thêm mới thực sự được nhập (0 nếu file có lỗi do all-or-nothing). */
        public int getCreatedCount() {
            return createdCount;
        }

        /** Số bản ghi trùng mã được ghi đè thực sự (0 nếu file có lỗi do all-or-nothing). */
        public int getUpdatedCount() {
            return updatedCount;
        }

        public int getFailedCount() {
            return failedCount;
        }
    }

    ImportResultDto importExcel(MultipartFile file);

    byte[] exportToExcel(List<PreservationCriteriaDto> listData);

    byte[] generateTemplateExcel();

    /** QCVN/TCVN của hàng (theo id hoặc tên) — để form hiện ô QCVN/TCVN tự điền trước khi lưu. */
    RegulationPreviewDto previewRegulation(Long goodsId, String goodsName);
}
