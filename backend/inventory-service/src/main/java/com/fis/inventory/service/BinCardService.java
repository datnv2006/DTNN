package com.fis.inventory.service;

import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.data.service.BaseService;
import com.fis.inventory.dto.BinCardDto;
import com.fis.inventory.dto.BinCardSummaryDto;
import com.fis.inventory.entity.StockCard;
import com.fis.inventory.model.request.BinCardFilterRequest;
import com.fis.inventory.model.request.DocSubmitRequestDto;

import java.util.Arrays;
import java.util.Objects;

/**
 * Nghiệp vụ Thẻ kho (STOCK_CARD, CARD_TYPE = STOCK_CARD) — menu Lưu kho › Thẻ kho, mẫu S21-H.
 *
 * <p>Luồng duyệt (Gửi duyệt / Phê duyệt / Từ chối / Hủy): 5 trạng thái (Dự thảo / Chờ duyệt / Đã duyệt / Từ chối / Đã hủy),
 * được triển khai qua {@code StockCardWorkflowSupport}; chỉ Dự thảo được sửa (chỉ Diễn giải). Không có thao tác
 * tạo mới / xóa thủ công (the-kho.md: bản ghi chỉ sinh qua Tổng hợp thẻ).</p>
 */
public interface BinCardService extends BaseService<StockCard, Long> {

    /**
     * Tổng hợp thẻ: sinh thẻ Dự thảo cho Phiếu nhập kho Đã duyệt thuộc Loại hàng {@code goodsCategoryId} chưa có thẻ
     * còn hiệu lực; phiếu không lập được thẻ thì bỏ qua kèm lý do.
     */
    BinCardSummaryDto summarize(Long goodsCategoryId);

    /**
     * Phiếu (chiều, số phiếu) bị Hủy → các thẻ còn hiệu lực của nó chuyển Đã hủy kèm {@code reason}. Hệ thống gọi
     * (sự kiện Kafka), không có người dùng.
     *
     * @return số thẻ đã chuyển Đã hủy
     */
    int cancelForVoucher(String direction, String voucherNo, String reason);

    BinCardDto updateBinCard(BinCardDto dto);

    BinCardDto getBinCardById(Long id);

    PageableResponse<BinCardDto> searchBinCards(SearchRequest<BinCardFilterRequest> request);

    /** Xuất danh sách ra Excel theo đúng điều kiện lọc, không phân trang. */
    byte[] exportBinCards(SearchRequest<BinCardFilterRequest> request);

    /**
     * Mã QHNS + Thủ kho của nút kho {@code warehouseId} (Ngăn/Lô) — nguồn bản in khi thẻ chưa lưu.
     * Thiếu tham số hoặc không tìm thấy nút → các trường null.
     */
    BinCardDto getPrintInfo(Long warehouseId);

    /** Đơn giá có trên thẻ (chưa Đã hủy) của Ngăn/Lô {@code warehouseId} — nguồn ô Đơn giá của popup In sổ. */
    java.util.List<java.math.BigDecimal> getBookPrices(Long warehouseId, Long goodsCategoryId);

    /** In sổ: sổ kho S21-H của Ngăn/Lô × đơn giá trong khoảng ngày nhập/xuất [fromDate, toDate]. */
    com.fis.inventory.dto.BinCardBookDto getBook(Long warehouseId, java.math.BigDecimal unitPrice,
                                                  java.time.LocalDate fromDate, java.time.LocalDate toDate,
                                                  Long goodsCategoryId);

    BinCardDto submitBinCard(Long id, DocSubmitRequestDto request);

    BinCardDto approveBinCard(Long id, String pin);

    BinCardDto rejectBinCard(Long id, String reason);

    BinCardDto cancelBinCard(Long id, String reason);

    /** Xem văn bản mẫu S21-H (PDF): bản đã lưu lúc Gửi duyệt nếu có, không thì sinh từ dữ liệu hiện tại. */
    RenderedFile viewDocument(Long id);

    /** Sinh văn bản S21-H rồi lưu vào quản lý văn bản, nối với thẻ qua DOCUMENT_LINK — gọi lúc Gửi duyệt. */
    void renderAndStoreDocument(Long id);

    /** Nội dung + tên tệp của văn bản. */
    record RenderedFile(byte[] content, String fileName) {
        @Override
        public boolean equals(Object o) {
            return o instanceof RenderedFile(byte[] otherContent, String otherFileName)
                    && Arrays.equals(content, otherContent)
                    && Objects.equals(fileName, otherFileName);
        }

        @Override
        public int hashCode() {
            return 31 * Arrays.hashCode(content) + Objects.hashCode(fileName);
        }

        @Override
        public String toString() {
            return "RenderedFile[content=" + Arrays.toString(content) + ", fileName=" + fileName + "]";
        }
    }
}
