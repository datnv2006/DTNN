package com.fis.inventory.service;

import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.data.service.BaseService;
import com.fis.inventory.dto.StockCardDto;
import com.fis.inventory.dto.StockLedgerDto;
import com.fis.inventory.entity.StockCard;
import com.fis.inventory.model.request.DocSubmitRequestDto;
import com.fis.inventory.model.request.StockCardFilterRequest;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Nghiệp vụ Thẻ kiểm kê (STOCK_CARD, CARD_TYPE = COUNT_CARD) — menu Lưu kho › Thẻ kiểm kê.
 *
 * <p>Luồng duyệt (Gửi duyệt / Phê duyệt / Từ chối / Hủy): 5 trạng thái (Dự thảo / Chờ duyệt / Đã duyệt / Từ chối / Đã hủy),
 * được triển khai qua {@code StockCardWorkflowSupport}; chỉ Dự thảo được sửa/xóa.</p>
 */
public interface StockCardService extends BaseService<StockCard, Long> {

    StockCardDto createStockCard(StockCardDto dto);

    StockCardDto updateStockCard(StockCardDto dto);

    StockCardDto getStockCardById(Long id);

    /**
     * Các đơn giá ĐANG có tồn (Tồn hiện tại &gt; 0, theo phiếu nhập/xuất kho đã duyệt) tại Ngăn/Lô ({@code warehouseId})
     * của Loại hàng — nguồn ô Đơn giá. Không phụ thuộc Thời điểm kiểm kê (the-kiem-ke.md: đổi Thời điểm
     * chỉ nạp lại Bảng chi tiết). Thiếu tham số thì trả rỗng.
     */
    List<BigDecimal> getLotPrices(Long warehouseId, Long goodsCategoryId);

    /**
     * Bảng chi tiết của thẻ: hàng tồn tại Ngăn/Lô theo Loại hàng + các Đơn giá đã chọn (mỗi mặt hàng × đơn giá một
     * dòng), kèm Số lượng tồn (hệ thống tính) = Σ phiếu nhập − Σ phiếu xuất đã duyệt có thời điểm duyệt ≤
     * {@code cutoffTime} (+ số dư khởi tạo). Thiếu tham số thì trả rỗng.
     */
    List<StockLedgerDto> getLotStock(Long warehouseId, Long goodsCategoryId, List<BigDecimal> unitPrices,
                                     LocalDateTime cutoffTime);

    void deleteStockCard(Long id);

    /** Xóa hàng loạt — mỗi id phải đang ở Dự thảo, không thì chặn toàn bộ batch (không xóa gì). */
    void deleteStockCards(List<Long> ids);

    PageableResponse<StockCardDto> searchStockCards(SearchRequest<StockCardFilterRequest> request);

    /** Xuất danh sách ra Excel theo đúng điều kiện lọc, không phân trang. */
    byte[] exportStockCards(SearchRequest<StockCardFilterRequest> request);

    StockCardDto submitStockCard(Long id, DocSubmitRequestDto request);

    StockCardDto approveStockCard(Long id, String pin);

    StockCardDto rejectStockCard(Long id, String reason);

    StockCardDto cancelStockCard(Long id, String reason);
}
