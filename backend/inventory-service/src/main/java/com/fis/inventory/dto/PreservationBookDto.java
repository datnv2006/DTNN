package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** DTO Sổ theo dõi bảo quản — Mẫu M05-HD (PRESERVATION_BOOK). */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class PreservationBookDto {

    private Long id;
    /** Số quyết định nhập — ô dẫn của bản 06/10–13/10, nay chỉ còn ở sổ lập trước 14/10: không bắt buộc, giữ để đọc. */
    private String decisionNo;
    /** Số hợp đồng — ô dẫn trang bìa, bắt buộc khi lưu (BA 14/10, câu 16: nguồn của sổ là Số hợp đồng). */
    private String contractNo;
    private String bookNo;

    private Long warehouseId;
    /** Tên kho — CHỈ ĐỌC, service tra từ cây kho; gửi lên bị bỏ qua. */
    private String warehouseName;
    private String branchName;
    private String siteName;
    /** Tên nút cấp Kho (BUILDING) — suy từ WAREHOUSE_ID qua PARENT_ID. */
    private String buildingName;
    /** Ngăn và Lô GỘP một chuỗi ("Ngăn 113 / Lô 02-1") — dùng cho tiêu đề panel nhật ký và bản in M05-HD. */
    private String binName;
    /** Tên nút cấp Ngăn (COMPARTMENT) — cột "Ngăn" tách riêng theo đặc tả 30/09. CHỈ ĐỌC. */
    private String compartmentName;
    /** Tên nút cấp Lô (LOT) — cột "Lô" tách riêng theo đặc tả 30/09. CHỈ ĐỌC. */
    private String lotName;
    /** Id các cấp của vị trí kho — để form Sửa đổ lại cascade Điểm kho → Kho → Ngăn → Lô. CHỈ ĐỌC. */
    private Long siteId;
    private Long buildingId;
    private Long compartmentId;
    private Long lotId;

    private Long inventoryLotId;
    private Long goodsId;
    private String goodsName;
    private Long goodsCategoryId;
    private String goodsCategoryName;
    /**
     * Năm sản xuất / Xuất xứ / Mùa vụ của dòng hàng trong hợp đồng ({@code SYNC_CONTRACT_GOODS}) — CHỈ ĐỌC,
     * service tra theo Số hợp đồng + Tên hàng. Bảng sổ không có cột nào cho 3 ô này. Tỷ lệ tấm: nguồn
     * hợp đồng không có cột (anh Hà 05/10: "có thì lấy") nên không trả.
     */
    private Integer manufactureYear;
    private String origin;
    private String cropSeason;

    private Long keeperUserId;
    private String keeper;
    /** Cán bộ kiểm tra — hệ thống tự điền theo tài khoản lập sổ, CHỈ ĐỌC (So-bao-quan.md 12/10). */
    private Long inspectorUserId;
    private String inspector;

    private BigDecimal qty;
    /** Mã ĐVT ({@code AP_DOMAIN TYPE='UNIT'}) — giá trị lưu ở {@code PRESERVATION_BOOK.UOM}. */
    private String uom;
    /** Tên ĐVT để hiển thị/in; hệ thống điền khi đọc, không lưu. */
    private String uomName;
    private LocalDate importFromDate;
    private LocalDate importToDate;
    private String qualitySpec;
    private String preservationMethod;

    private String approvalStatus;
    private String signSubmitMode;
    private String extApprovalNo;
    private LocalDate extApprovalDate;
    private String note;

    /** Trạng thái sổ: 2 Chưa mở / 1 Đang mở / 0 Đã đóng (AP_DOMAIN TYPE=LOG_STATUS; mã cũ chua-mo / da-mo / da-dong vẫn đọc được, API luôn trả mã mới). CHỈ ĐỌC — đổi qua Đóng sổ/Mở lại sổ. */
    private String logStatus;
    /**
     * Ngày mở sổ = ngày bìa sổ được duyệt (md "Ngày mở sổ"). CHỈ ĐỌC, không có cột riêng: duyệt trong hệ thống lấy ngày
     * chữ ký cuối ({@code DOC_SIGNATURE} SIGNED), gửi duyệt bên ngoài lấy Ngày phê duyệt. Sổ duyệt trước luồng ký 4 bước
     * (17/10) không có chữ ký ⇒ trống.
     */
    private LocalDate openedDate;
    private LocalDateTime closedAt;
    private LocalDateTime reopenedAt;
    /** Số lần ghi chép của sổ — sổ đã có ghi chép thì không được xóa. CHỈ ĐỌC. */
    private Long logCount;
    /**
     * Tổng số BB/phiếu (bao gồm các biên bản/phiếu từ DOC_HEADER + các lần ghi nhật ký trong PRESERVATION_LOG)
     * theo đặc tả tra-cuu-nhat-ky-bao-quan.md:142. CHỈ ĐỌC.
     */
    private Long totalDocCount;

    /** Lý do từ chối — CHỈ ĐỌC, đọc từ {@code DOC_SIGNATURE.REJECT_REASON} (dòng REJECTED) khi sổ Từ chối. */
    private String rejectReason;
    /**
     * "Bảng chữ ký" 4 ô của bìa sổ — CHỈ ĐỌC, luôn đủ 4 ô theo thứ tự THỦ KHO · TRƯỞNG ĐIỂM KHO · TRƯỞNG PHÒNG KTBQ ·
     * CHI CỤC TRƯỞNG (So-bao-quan.md 28/10); sổ Đã duyệt từ trước hiển thị đủ 4 ô đã ký.
     */
    private List<PreservationBookSignSlotDto> signSlots;

    /**
     * Người đang đăng nhập là người được giao bước ký đang chờ ⇒ được Phê duyệt / Từ chối. CHỈ ĐỌC, tính lúc đọc
     * từ task Flowable; chặn thật vẫn ở {@code ApprovalEngine}.
     */
    private boolean canSign;

    /**
     * Sổ Đã đóng mà đã có sổ hiệu lực khác (chưa đóng, chưa hủy) cho cùng lô/ngăn/kho + mặt hàng ⇒ FE ẨN nút "Mở lại sổ"
     * (So-bao-quan.md dòng 49 và 147). CHỈ ĐỌC, tính lúc đọc (danh sách + chi tiết) cùng định nghĩa "hiệu lực" với bước Mở lại
     * sổ ({@code existsActiveOther}); chặn thật vẫn ở {@code reopen}.
     */
    private boolean reopenBlocked;

    /** Thao tác đã ghi nhận nhưng còn việc dở (vd chưa giao được bước ký kế). CHỈ ĐỌC — trả sau Phê duyệt. */
    private String warning;

    /** Chân ký vừa được ghi nhận ở lần Phê duyệt (vd "Thủ kho"). CHỈ ĐỌC — trả sau Phê duyệt; null = không xác định. */
    private String signedStepName;

    /**
     * Chỉ có nghĩa ở phản hồi Gửi duyệt: ký SIM đang bật và người gửi đang có bước ký mở trên sổ ⇒ FE mở màn Ký số SIM
     * ngay. Các phản hồi khác luôn {@code false}.
     */
    private boolean simSignRequired;

    /**
     * CHỈ GHI, dùng ở Gửi duyệt bên ngoài: id các {@code DOCUMENT} file scan đã ký, tải sẵn qua
     * {@code POST /documents/upload} — bắt buộc (So-bao-quan.md:170 "Tải lên").
     */
    private java.util.List<Long> documentIds;

    private String createdBy;
    private LocalDateTime createdAt;
    private String updatedBy;
    private LocalDateTime updatedAt;
}
