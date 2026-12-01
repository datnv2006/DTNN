package com.fis.inventory.service;

import com.fis.inventory.dto.QualityCriteriaImportResultDto;
import com.fis.inventory.dto.QualityCriteriaItemDto;
import com.fis.inventory.dto.QualityCriteriaSetDto;
import com.fis.inventory.model.request.QualityCriteriaSetFilterRequest;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * Danh mục Bộ chỉ tiêu chất lượng.
 *
 * <p>Phục vụ 2 việc: (1) dropdown + nạp dòng chỉ tiêu vào phiếu KTCL — phần chỉ đọc có từ đầu;
 * (2) CRUD cho 2 màn "Chỉ tiêu chất lượng" và "Chỉ tiêu kho" — bổ sung 2026-09-13.</p>
 */
public interface QualityCriteriaService {

    /** Bộ chỉ tiêu đang hiệu lực; lọc theo loại hàng (id GOODS_CATEGORY) nếu truyền. */
    List<QualityCriteriaSetDto> getActiveSets(Long goodsCategoryId);

    /** Các dòng chỉ tiêu của một bộ. */
    List<QualityCriteriaItemDto> getItems(Long criteriaSetId);

    /** Tìm kiếm có phân trang cho màn danh mục. */
    PageableResponse<QualityCriteriaSetDto> searchSets(SearchRequest<QualityCriteriaSetFilterRequest> request);

    /** Chi tiết một bộ, kèm danh sách hình thức bảo quản. */
    QualityCriteriaSetDto getSetById(Long criteriaSetId);

    QualityCriteriaSetDto createSet(QualityCriteriaSetDto dto);

    QualityCriteriaSetDto updateSet(QualityCriteriaSetDto dto);

    /**
     * Xóa MỀM: chuyển trạng thái về hết hiệu lực thay vì xóa cứng.
     *
     * <p>Bộ chỉ tiêu đã được phiếu KTCL tham chiếu qua {@code QUALITY_INSPECTION.CRITERIA_SET_ID}
     * và {@code QUALITY_INSPECTION_DETAIL.CRITERIA_ITEM_ID}; xóa cứng sẽ làm hồ sơ cũ mất căn cứ
     * chỉ tiêu mà không có ràng buộc nào chặn lại.</p>
     */
    void deleteSet(Long criteriaSetId);

    /** Ghi đè TOÀN BỘ danh sách dòng chỉ tiêu của một bộ trong một transaction. */
    List<QualityCriteriaItemDto> saveItems(Long criteriaSetId, List<QualityCriteriaItemDto> items);

    /** File .xlsx của danh sách ĐANG lọc (không phân trang); nhóm KHO có thêm cột Hình thức bảo quản. */
    byte[] exportSets(SearchRequest<QualityCriteriaSetFilterRequest> request);

    /** File .xlsx mẫu để người dùng điền rồi nhập lại — bộ cột theo nhóm của màn gọi. */
    byte[] importTemplate(String criteriaGroup);

    /**
     * Nhập bộ chỉ tiêu từ file .xlsx vào nhóm của màn gọi — ghi đè theo mã bộ chỉ tiêu.
     *
     * <p>Chỉ đụng phần thông tin chung: danh sách chỉ tiêu con và tài liệu đính kèm của bản ghi đã
     * có được giữ nguyên (file nhập không có 2 phần đó, xóa đi là mất dữ liệu người dùng đã khai).</p>
     */
    QualityCriteriaImportResultDto importSets(MultipartFile file, String criteriaGroup);
}
