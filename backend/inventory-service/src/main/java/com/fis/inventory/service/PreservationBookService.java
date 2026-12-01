package com.fis.inventory.service;

import com.fis.inventory.dto.PreservationBookDto;
import com.fis.inventory.dto.PreservationStockInfoDto;
import com.fis.inventory.model.request.PreservationBookFilterRequest;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;

/** Nghiệp vụ Sổ theo dõi bảo quản (Mẫu M05-HD) — phần BÌA SỔ; ghi chép nằm ở {@link PreservationLogService}. */
public interface PreservationBookService {

    PageableResponse<PreservationBookDto> search(SearchRequest<PreservationBookFilterRequest> request);

    PreservationBookDto getById(Long id);

    PreservationBookDto create(PreservationBookDto dto);

    PreservationBookDto update(PreservationBookDto dto);

    /** Xóa sổ Dự thảo CHƯA có ghi chép — sổ đã có chi tiết nhật ký thì chặn (đặc tả 30/09). */
    void delete(Long id);

    /**
     * Gửi duyệt sổ: Dự thảo hoặc Từ chối -> Chờ duyệt.
     *
     * <p>Trong hệ thống: đóng băng PDF mẫu M05-HD rồi chạy luồng ký 4 bước (fis-approval). "Gửi duyệt bên ngoài"
     * (bắt buộc số văn bản + ngày phê duyệt + file scan) thì sổ sang thẳng Đã duyệt — So-bao-quan.md:166-170.</p>
     */
    PreservationBookDto submit(Long id, PreservationBookDto dto);

    /**
     * Phê duyệt = ký số bước đang giao cho người đang đăng nhập (mã PIN bắt buộc). Đủ 4 chân ký (BPMN
     * {@code preservation-book.process-key}) mới Chờ duyệt -> Đã duyệt.
     */
    PreservationBookDto approve(Long id, String pin);

    /** Văn bản để xem / tải: bản ký hiện hành, file scan ký ngoài, hoặc sinh từ mẫu M05-HD. */
    com.fis.inventory.service.impl.PreservationBookDocumentService.RenderedFile render(Long id);

    /** Xem văn bản theo dữ liệu đang nhập trên form (Thêm mới / Chỉnh sửa) — không validate, không lưu. */
    com.fis.inventory.service.impl.PreservationBookDocumentService.RenderedFile preview(PreservationBookDto form);

    /** Popup chọn người ký trước khi Gửi duyệt (sổ Dự thảo). */
    com.fis.approval.resolve.SignerPlanService.SignerPlan signerPlan(Long id);

    /** Lưu người ký thay theo bước ({@code stepKey -> username}). */
    com.fis.approval.resolve.SignerPlanService.SignerPlan saveSigners(Long id, java.util.Map<String, String> choices);

    /** Đóng sổ: Đã mở -> Đã đóng (chỉ xem, không thêm/sửa/xóa ghi chép). */
    PreservationBookDto close(Long id);

    /** Mở lại sổ: Đã đóng -> Đã mở; chặn nếu đã có sổ khác đang mở cho cùng vị trí kho + mặt hàng. */
    PreservationBookDto reopen(Long id);

    /** Từ chối sổ: Chờ duyệt -> Từ chối, lý do lưu ở DOC_STATUS_LOG. */
    PreservationBookDto reject(Long id, String reason);

    /** "Xuất danh sách" — file .xlsx theo đúng điều kiện lọc, KHÔNG phân trang. */
    byte[] exportList(SearchRequest<PreservationBookFilterRequest> request);

    /** Xuất Excel Nhật ký bảo quản 2 cấp ghép phẳng theo đặc tả tra-cuu-nhat-ky-bao-quan.md:145. */
    byte[] exportDiary(SearchRequest<PreservationBookFilterRequest> request);

    /** Xuất PDF Nhật ký bảo quản 2 cấp ghép phẳng theo đặc tả tra-cuu-nhat-ky-bao-quan.md:144. */
    byte[] exportDiaryPdf(SearchRequest<PreservationBookFilterRequest> request);

    /**
     * Dữ liệu tự điền cho trang bìa khi chọn Kho + Lô/Ngăn.
     *
     * @param warehouseId nút Lô/Ngăn người lập vừa chọn
     */
    PreservationStockInfoDto getStockInfo(Long warehouseId);

    /** Lịch sử biên bản/phiếu của một lô hàng lưu kho (Bảng cấp 2 màn Tra cứu nhật ký bảo quản). */
    java.util.List<com.fis.inventory.dto.PreservationDocHistoryDto> getDocHistory(Long bookId);

    /**
     * Ô "Số quyết định nhập" trang bìa — QĐ nhập + từng dòng hàng (So-bao-quan.md 06/10, 12/10). Từ 14/10 ô chính của
     * trang bìa là Số hợp đồng ({@link #getContractGoods()}); API này giữ lại cho nơi còn dùng.
     */
    java.util.List<com.fis.inventory.dto.PreservationDecisionGoodsDto> getDecisionGoods();

    /** Ô "Số hợp đồng" trang bìa — hợp đồng + từng dòng hàng (BA 14/10, câu 16). */
    java.util.List<com.fis.inventory.dto.PreservationContractGoodsDto> getContractGoods();
}
