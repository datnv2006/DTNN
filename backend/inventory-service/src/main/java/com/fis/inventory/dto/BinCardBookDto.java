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
 * Dữ liệu <b>In sổ</b> — sổ kho mẫu S21-H của một Ngăn/Lô × một đơn giá trong khoảng ngày (the-kho.md §Xem văn bản,
 * BA chốt vòng 8-9). Mỗi dòng phát sinh là một thẻ chưa Đã hủy có ngày nhập/xuất trong khoảng; Tồn của dòng là Tồn
 * lũy kế đã tính lúc đọc như cột Tồn của danh sách.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class BinCardBookDto {

    private Long warehouseId;
    private BigDecimal unitPrice;
    private LocalDate fromDate;
    private LocalDate toDate;

    private String branchName;
    /** Mã QHNS của Chi cục */
    private String budgetRelCode;
    private String siteCode;
    private String siteName;
    private String buildingName;
    private String compartmentName;
    private String lotName;
    /** Thủ kho — WAREHOUSE.KEEPER của Nhà kho chứa Ngăn/Lô */
    private String keeper;

    private String goodsName;
    private String goodsCode;
    /** Mã ĐVT (AP_DOMAIN TYPE=UNIT) */
    private String uom;
    /** Tên ĐVT (AP_DOMAIN UNIT) để hiển thị / in; điền khi đọc, không lưu. */
    private String uomName;
    /** Các hợp đồng của phiếu trong sổ: "số ngày dd/MM/yyyy", nối bằng "; " */
    private String contractText;

    /** Tồn đầu kỳ — Tồn trước ngày bắt đầu; null khi không xác định được mặt hàng của Ngăn/Lô */
    private BigDecimal openingQty;
    private BigDecimal totalInQty;
    private BigDecimal totalOutQty;
    /** Tồn cuối kỳ (dòng Cộng phát sinh) */
    private BigDecimal closingQty;
    /** Kiểm kê cuối kỳ — Thẻ kiểm kê Đã duyệt gần nhất trong kỳ; null = để trống */
    private BigDecimal closingCountQty;

    private List<Row> rows;

    /** Một dòng phát sinh = một thẻ. */
    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    @Builder
    public static class Row {
        private Long stockCardId;
        /** IMPORT | EXPORT */
        private String voucherDirection;
        private String voucherNo;
        private LocalDate voucherDate;
        private LocalDate voucherIoDate;
        private LocalDateTime voucherIoDateTime;
        private BigDecimal inQty;
        private BigDecimal outQty;
        private BigDecimal stockQty;
    }
}
