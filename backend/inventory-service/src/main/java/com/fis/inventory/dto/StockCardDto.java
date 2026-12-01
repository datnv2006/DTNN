package com.fis.inventory.dto;

import com.fis.inventory.model.request.DocSubmitRequestDto;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * DTO Thẻ kiểm kê (STOCK_CARD, CARD_TYPE = COUNT_CARD) kèm lưới chi tiết.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class StockCardDto {

    private Long stockCardId;
    private String cardNo;
    /**
     * Loại hàng → GOODS_CATEGORY — trục tách màn Lương thực·Muối / Vật tư. Gửi lên: loại đang chọn ở
     * màn danh sách, BE dùng để lấy tồn của Lô. Trả về: suy từ GOODS của dòng chi tiết. Không có cột riêng.
     */
    private Long goodsCategoryId;
    /** Thời điểm kiểm kê (ngày + giờ) */
    private LocalDateTime cutoffTime;
    /** Ngày lập thẻ — BE set ngày hiện tại khi tạo, giữ nguyên khi sửa */
    private LocalDate cardDate;
    /** Nút kho kiểm kê: Lô, hoặc Ngăn khi bỏ trống Lô (kiểm kê cả ngăn) */
    private Long warehouseId;
    /**
     * Đơn giá hiển thị ở danh sách = đơn giá ĐẦU của thẻ (prototype: {@code donGia = donGias[0]}); BE tự set từ
     * {@link #unitPrices}, gửi lên bị bỏ qua khi đã có {@code unitPrices}.
     */
    private BigDecimal unitPrice;
    /**
     * Các đơn giá thẻ kiểm soát — bắt buộc, chọn 1 hoặc nhiều (the-kiem-ke.md: 1 thẻ = 1 hàng × 1 hoặc nhiều đơn giá).
     * Không có cột riêng: lưu theo dòng ({@code STOCK_LEDGER.UNIT_PRICE}), trả về = các đơn giá của dòng.
     */
    private List<BigDecimal> unitPrices;
    /** Diễn giải */
    private String description;
    private String approvalStatus;
    private String signSubmitMode;
    private String extApprovalNo;
    private LocalDate extApprovalDate;
    private LocalDate approvedDate;
    /** Người bấm Phê duyệt gần nhất (chỉ đọc) */
    private String approvedBy;
    /**
     * Chỉ đọc, BE tính: người đang đăng nhập được Hủy thẻ này không — Đã duyệt và (chưa ghi người duyệt hoặc chính
     * người đã Phê duyệt gần nhất). FE không có username nên dùng cờ này để ẩn/hiện nút Hủy.
     */
    private Boolean cancellable;
    private String rejectReason;
    private LocalDate rejectedDate;
    private String cancelReason;
    private LocalDate cancelledDate;
    /**
     * Chỉ GỬI LÊN, khi bấm "Lưu và gửi duyệt": hình thức trình ký đi kèm create/update để lưu và gửi duyệt
     * trong CÙNG một transaction (lỗi gửi duyệt thì thẻ không được lưu). Không trả về.
     */
    private DocSubmitRequestDto submit;
    private String createdBy;
    private LocalDateTime createdAt;
    private String updatedBy;
    private LocalDateTime updatedAt;

    /**
     * Bảng chi tiết — danh sách hàng do BE tự lấy từ tồn kho khi create/update; client chỉ gửi
     * {@code goodsId} + {@code actualQty} (Số lượng tồn thực tế kiểm kê), các field khác bị bỏ qua.
     */
    private List<StockLedgerDto> lines;

    // ===== Field CHỈ ĐỌC, BE suy ra sau MapStruct; gửi lên sẽ bị bỏ qua =====

    private String branchName;
    private String siteName;
    /** Mã Điểm kho ({@code WAREHOUSE.CODE}) — dòng "Điểm kho: mã — tên" trên bản xem văn bản (prototype). */
    private String siteCode;
    private String buildingName;
    private String compartmentName;
    private String lotName;
    /** Id các cấp trên của Lô — để FE dựng lại cascade khi mở sửa */
    private Long siteId;
    private Long buildingId;
    private Long compartmentId;
    /** Id Lô — null khi thẻ kiểm kê cả ngăn */
    private Long lotId;
    /** Mã QHNS của Chi cục — tra qua SYNC_ORG_UNIT.WAREHOUSE_ID */
    private String budgetRelCode;
    /** Tên hàng / ĐVT của dòng đầu (cột danh sách, theo prototype) */
    private String goodsName;
    /** Mã ĐVT (AP_DOMAIN TYPE=UNIT). */
    private String uom;
    /** Tên ĐVT (AP_DOMAIN UNIT) để hiển thị / in; điền khi đọc, không lưu. */
    private String uomName;
    /** Tổng Số lượng tồn (hệ thống tính) các dòng */
    private BigDecimal totalBookQty;
    /** Tổng Số lượng tồn (thực tế kiểm kê) các dòng */
    private BigDecimal totalQty;
    /** Tích lượng kho sử dụng (m²) tại vị trí của thẻ và mọi ngăn/lô con — chỉ thẻ vật tư có giá trị */
    private BigDecimal usedArea;
}
