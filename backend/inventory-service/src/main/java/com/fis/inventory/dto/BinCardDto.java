package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * DTO Thẻ kho (STOCK_CARD, CARD_TYPE = STOCK_CARD) — mẫu S21-H, bám ĐÚNG MỘT phiếu nhập/xuất đã duyệt.
 *
 * <p>Sửa thẻ: client gửi {@code stockCardId} + {@code description} — chỉ Diễn giải được ghi (the-kho.md §Chỉnh sửa),
 * mọi field khác BE giữ theo phiếu nguồn và bỏ qua nếu có gửi kèm.</p>
 *
 * <p>Một phiếu chỉ lập MỘT thẻ, thẻ có mọi mặt hàng của phiếu thuộc ngăn/lô đã chọn (mỗi dòng một đơn giá).</p>
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class BinCardDto {

    private Long stockCardId;
    private String cardNo;
    /** Ngày lập thẻ — BE set ngày hiện tại khi tạo, giữ nguyên khi sửa */
    private LocalDate cardDate;
    /** Nút kho của thẻ: Lô, hoặc Ngăn khi bỏ trống Lô */
    private Long warehouseId;
    /** Loại phiếu: IMPORT (Nhập) | EXPORT (Xuất) */
    private String voucherDirection;
    /** Số phiếu nhập/xuất kho (không phải số thẻ) */
    private String voucherNo;
    /** Mặt hàng của dòng đầu trên thẻ — chỉ đọc (BE suy từ phiếu), client không gửi */
    private Long goodsId;
    /** Thủ kho — BE lấy WAREHOUSE.KEEPER của Nhà kho khi lưu (chỉ đọc) */
    private String keeper;
    /** Diễn giải cấp thẻ */
    private String description;
    /** Đơn giá — của dòng hàng đầu trên phiếu */
    private BigDecimal unitPrice;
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
    private String createdBy;
    private LocalDateTime createdAt;
    private String updatedBy;
    private LocalDateTime updatedAt;

    /** Bảng chi tiết — hàng hóa của phiếu (readonly) */
    private List<BinCardLineDto> lines;

    // ===== Field CHỈ ĐỌC, BE suy ra; gửi lên sẽ bị bỏ qua =====

    /** Loại hàng của phiếu (trục tách màn Lương thực·Muối / Vật tư) */
    private Long goodsCategoryId;
    private Long voucherId;
    /** Ngày lập phiếu */
    private LocalDate voucherDate;
    /** Ngày nhập/xuất */
    private LocalDate voucherIoDate;
    /**
     * Ngày nhập/xuất của phiếu ({@link #voucherIoDate}) + giờ = thời điểm phiếu Đã duyệt (the-kho.md STT 7, BA chốt
     * vòng 8; prototype {@code formatNgayGio} ghép ngày nhập/xuất với giờ). Giờ lấy từ dòng sổ biến động
     * {@code STOCK_MOVEMENT.APPROVED_AT}; {@code null} khi phiếu chưa vào sổ (duyệt trước khi có sổ biến động) —
     * {@code DOC_HEADER.APPROVED_DATE} chỉ có ngày nên không bịa giờ, khi đó chỉ hiển thị {@link #voucherIoDate}.
     */
    private LocalDateTime voucherIoDateTime;
    /** Thời điểm phiếu vào sổ ({@code STOCK_MOVEMENT.APPROVED_AT}) — null khi phiếu chưa vào sổ biến động. */
    private LocalDateTime voucherApprovedAt;
    /** Ngày duyệt phiếu ({@code DOC_HEADER.APPROVED_DATE}) — mốc thứ tự của phiếu chưa vào sổ biến động. */
    private LocalDate voucherApprovedDate;
    private String contractNo;
    private LocalDate contractDate;
    /**
     * Tích lượng kho sử dụng (m²) — chỉ thẻ vật tư, lấy từ trường {@code WH_USED_AREA} của Phiếu nhập kho (the-kho.md,
     * BA chốt vòng 9). Thẻ xuất chưa có (Tổng hợp thẻ chưa sinh thẻ xuất) nên null.
     */
    private java.math.BigDecimal usedArea;
    /**
     * Kiểm kê cuối kỳ trên bản in S21-H — số tồn thực tế của Thẻ kiểm kê Đã duyệt gần nhất của đúng Ngăn/Lô + mặt hàng
     * + đơn giá, thời điểm kiểm kê tới hết ngày nhập/xuất của phiếu. Chỉ điền ở chi tiết 1 thẻ; null = để trống.
     */
    private java.math.BigDecimal closingCountQty;

    private String branchName;
    private String siteName;
    /** Mã Điểm kho ({@code WAREHOUSE.CODE}) — dòng "Điểm kho: mã — tên" trên mẫu in S21-H (prototype). */
    private String siteCode;
    private String buildingName;
    private String compartmentName;
    private String lotName;
    private Long siteId;
    private Long buildingId;
    private Long compartmentId;
    /** null khi thẻ gắn cả ngăn */
    private Long lotId;
    /** Mã QHNS của Chi cục — tra qua SYNC_ORG_UNIT.WAREHOUSE_ID */
    private String budgetRelCode;

    /** Tên hàng / ĐVT / Số lượng / Tồn của dòng đầu — cột danh sách */
    private String goodsName;
    /** Mã ĐVT (AP_DOMAIN TYPE=UNIT). */
    private String uom;
    /** Tên ĐVT (AP_DOMAIN UNIT) để hiển thị / in; điền khi đọc, không lưu. */
    private String uomName;
    private BigDecimal qty;
    private BigDecimal stockQty;
}
