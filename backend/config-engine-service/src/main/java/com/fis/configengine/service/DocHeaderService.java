package com.fis.configengine.service;

import com.fis.configengine.dto.DocCrossRefDto;
import com.fis.configengine.dto.DocDecisionTreeDto;
import com.fis.configengine.dto.DocFinishCheckDto;
import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.model.request.DocHeaderFilterRequest;
import com.fis.configengine.model.request.DocSaveAndSubmitRequest;
import com.fis.configengine.model.request.DocSubmitRequestDto;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.data.service.BaseService;

import java.util.List;

/**
 * Nghiệp vụ Biên bản nhập/xuất hàng (BUSINESS_MINUTES).
 */
public interface DocHeaderService extends BaseService<DocHeader, Long> {

    DocHeaderDto createMinutes(DocHeaderDto dto);

    /**
     * Tạo chứng từ KHÔNG gắn quy trình Flowable — dành cho loại chứng từ ký qua hệ thống thứ 3 (QLVB,
     * {@code DOC_TYPE.EXT_SIGN_ENDPOINT} có giá trị), vd Quản lý văn bản. {@link #createMinutes} bắt buộc tra
     * {@code MENU_ITEM_PROCESS} ra {@code PROCESS_KEY}; loại này duyệt ngoài hệ thống nên không có quy trình để tra.
     * Cùng toàn bộ kiểm tra / ghi trường động của {@link #createMinutes}.
     *
     * @throws jakarta.validation.ValidationException khi loại chứng từ không khai ký qua hệ thống thứ 3
     */
    DocHeaderDto createStandalone(DocHeaderDto dto);

    DocHeaderDto updateMinutes(DocHeaderDto dto);

    DocHeaderDto getMinutesById(Long id);

    /**
     * Chi tiết biên bản; {@code includeDocument=true} thì kèm văn bản đã gán dữ liệu vào mẫu in
     * (luôn PDF để xem). Sinh lỗi vẫn trả chi tiết, lý do nằm ở
     * {@code documentError}.
     */
    DocHeaderDto getMinutesById(Long id, boolean includeDocument);

    void deleteMinutes(Long id);

    PageableResponse<DocHeaderDto> searchMinutes(SearchRequest<DocHeaderFilterRequest> request);

    /**
     * Số bản ghi theo từng trạng thái duyệt cho dải tab "Tất cả · Dự thảo · Chờ duyệt · Đã duyệt · Từ chối": cùng điều kiện
     * lọc với {@link #searchMinutes} nhưng BỎ ô trạng thái. Khoá {@code ALL} (gồm cả Đã hủy) + từng mã trạng thái; bản
     * Đã hủy chỉ nằm trong {@code ALL}.
     */
    java.util.Map<String, Long> countByApprovalStatus(DocHeaderFilterRequest filter);

    /**
     * Xuất danh sách ra Excel: cùng điều kiện lọc với {@link #searchMinutes} nhưng KHÔNG phân trang —
     * toàn bộ danh sách đang lọc, mới nhất trước. Chỉ chặn khi vượt giới hạn một trang tính Excel
     * (1.048.575 dòng dữ liệu), lúc đó báo người dùng lọc thêm.
     *
     * @return nội dung file .xlsx
     */
    byte[] exportMinutes(SearchRequest<DocHeaderFilterRequest> request);

    DocHeaderDto submit(Long id, DocSubmitRequestDto request);

    /** "Lưu và gửi duyệt": tạo/sửa rồi gửi duyệt trong cùng một transaction. */
    DocHeaderDto saveAndSubmit(DocSaveAndSubmitRequest request);

    /**
     * Phê duyệt bước đang mở bằng PIN (ký phía máy chủ = hình thức {@code REMOTE}); {@code pin} bắt buộc không rỗng,
     * không lưu. {@code signMethod} null hoặc {@code REMOTE}; REMOTE phải thuộc danh sách hình thức của chứng từ.
     */
    DocHeaderDto approve(Long id, String pin, String signMethod);

    default DocHeaderDto approve(Long id, String pin) {
        return approve(id, pin, null);
    }

    DocHeaderDto reject(Long id, String reason);

    DocHeaderDto cancel(Long id, String reason);

    /** Nhân bản: áp dụng cho MỌI trạng thái, bản sao luôn là Dự thảo với số hiệu mới. */
    DocHeaderDto clone(Long id);

    /**
     * Kết thúc nhập hàng — Quyết định (nhánh) chuyển Hoàn thành; chỉ khi Đang thực hiện. Nhánh nhập thiếu chỉ tiêu thì
     * bắt buộc {@code reason} (Lý do không nhập đủ). {@code branchUnitId} khác null: {@code id} là QĐ sinh nhánh, Kết thúc
     * riêng Chi cục đó (nhánh chưa có QĐ Chi cục).
     */
    DocHeaderDto finishExecution(Long id, String reason, Long branchUnitId);

    /** Mở lại hồ sơ đã Kết thúc (xuất hàng, BR8): gỡ mốc Kết thúc, quyết định về Đang thực hiện. */
    DocHeaderDto reopenExecution(Long id);

    /** Đối chiếu chỉ tiêu của nhánh trước khi Kết thúc nhập hàng — chỉ đọc; {@code branchUnitId} như {@link #finishExecution}. */
    DocFinishCheckDto checkFinishExecution(Long id, Long branchUnitId);

    /**
     * Bắt đầu thực hiện nhập hàng cho Chi cục {@code branchUnitId} trên Quyết định sinh nhánh {@code id} — cây mới hiện bộ
     * chứng từ của nhánh. Trả cây Quyết định sau khi ghi.
     */
    DocDecisionTreeDto startBranchExecution(Long id, Long branchUnitId);

    /** Cây Quyết định của chế độ Tiến trình — chuỗi cấp trên + nhánh Chi cục, tính từ Quyết định bất kỳ trong chuỗi. */
    DocDecisionTreeDto getDecisionTree(Long id);

    List<DocCrossRefDto> getLinks(Long id);

    /** Thay liên kết chứng từ — chỉ khi chứng từ còn sửa được (Dự thảo / Từ chối cho sửa). */
    void replaceLinks(Long id, List<DocCrossRefDto> links);
}
