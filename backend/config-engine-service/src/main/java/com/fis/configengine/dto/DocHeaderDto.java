package com.fis.configengine.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * DTO Biên bản nhập/xuất hàng (BUSINESS_MINUTES).
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class DocHeaderDto {

    private Long docHeaderId;
    private String direction;
    private String docNo;
    private LocalDate approvedDate;
    private Integer planYear;
    private Long orgUnitId;
    private String signSubmitMode;
    private String extApprovalNo;
    private LocalDate extApprovalDate;
    /** Mã hồ sơ bên QLVB (SIGN_SUBMIT_MODE = EXT_SYSTEM). */
    private String extSendRef;
    private LocalDateTime extSentAt;
    private String dispatchNo;

    /** FK lần nhập/xuất -> IMPORT_EXPORT_BATCH.BATCH_ID */
    private String method;
    private String contractNo;
    private LocalDate contractSignDate;
    private LocalDate startDate;
    private LocalDate endDate;
    private LocalDate deadlineDate;
    private Integer storageDuration;
    private String abstractText;
    private String note;
    private String conclusion;
    private String approvalStatus;
    /** Trạng thái thực hiện (ChuaThucHien/DangThucHien/HoanThanh) — chỉ đọc, suy ra; null nếu loại chứng từ không theo dõi. */
    private String executionStatus;
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Boolean readOnlyRecord;
    /**
     * Người đang xem là người được giao bước đang chờ ⇒ được Phê duyệt / Từ chối. Chỉ đọc, tính lúc trả về
     * từ task Flowable (giống {@code ReportInstanceDto.canSign}) — không lưu cột.
     */
    private Boolean canSign;
    /**
     * Người đang xem ĐÃ ký / từ chối một bước của chứng từ (có dòng DOC_SIGNATURE do mình tạo) ⇒ FE hiện nút Từ chối nhưng
     * khoá (md BBKTSL: "người đã ký thì nút bị khóa"). Chỉ đọc, tính lúc trả chi tiết.
     */
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Boolean signedByCurrentUser;
    /** Bản Chờ duyệt được Hủy văn bản theo loại chứng từ ({@code DocTypePolicyService#allowCancelWhilePending}) — chỉ đọc. */
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Boolean allowCancelWhilePending;
    /**
     * Chứng từ nhập thuộc nhánh Chi cục đã Kết thúc nhập hàng ⇒ không Hủy được (quy-uoc-ql-nk.md §4) — FE ẩn nút Hủy.
     * Chỉ tính cho bản Đã duyệt / Chờ duyệt chiều nhập; còn lại false. Chỉ đọc.
     */
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private boolean cancelLocked;
    /**
     * Tài khoản DUY NHẤT được Hủy bản Đã duyệt chiều nhập: người phê duyệt cấp cuối trong hệ thống, hoặc người đã cập nhật
     * kết quả duyệt ngoài (quy-uoc-ql-nk.md:86-87). null = không giới hạn theo người. FE ẩn Hủy với người khác — BE vẫn chặn.
     * Chỉ đọc; danh sách chỉ tính cho dòng có nút Hủy văn bản.
     */
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private String cancelUser;
    /**
     * Loại một bản / nhánh (AP_DOMAIN {@code IMPORT_ONE_PER_BRANCH_DOC_TYPE}, vd Báo cáo kết quả nhập): bản chưa Từ chối /
     * Đã hủy thì không Nhân bản (BA chốt vòng 9 Q12) — FE ẩn Nhân bản, BE vẫn chặn. Chỉ đọc.
     */
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private boolean cloneLocked;
    /** Thao tác đã ghi nhận nhưng còn việc dở cần báo người dùng (vd Phê duyệt xong chưa giao được bước kế) — chỉ đọc. */
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private String warning;
    /**
     * Chỉ có nghĩa ở phản hồi Gửi duyệt: ký SIM đang bật và người gửi đang có bước ký mở trên chứng từ ⇒ FE mở màn Ký
     * số SIM ngay. Các phản hồi khác luôn {@code false}.
     */
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private boolean simSignRequired;
    private String docTypeCode;
    /**
     * Quy trình duyệt của chứng từ đã lưu — CHỈ ĐỌC với client (JSON {@code processKey} không ghi vào đây, xem
     * {@link #requestProcessKey}); để APPLY_WHEN của luật cấu hình thấy biến {@code PROCESS_KEY}.
     */
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private String processKey;
    /**
     * {@code processKey} client gửi kèm khi tạo — KHÔNG bao giờ dùng làm quy trình (server tự tra); chỉ để chặn khi khác
     * quy trình server tra (T-107 D-3). Không xuất ra JSON.
     */
    @com.fasterxml.jackson.annotation.JsonIgnore
    private String requestedProcessKey;

    @com.fasterxml.jackson.annotation.JsonSetter("processKey")
    public void requestProcessKey(String value) {
        this.requestedProcessKey = value;
    }
    /** Signed number reservation issued when opening a lab form; never stored as document data. */
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String numberingTicket;
    /**
     * Loại kiểm tra (cột DOC_HEADER.INSPECTION_KIND) — CHỈ ĐỌC. Ghi qua {@code attrs["INSPECTION_KIND"]}
     * để đi qua READONLY_WHEN + kiểm rule của cấu hình trường; nhận thẳng ở đây là lách được cả hai.
     */
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private String inspectionKind;

    /** Chỉ nhận lúc tạo: mục menu đang mở — cùng categoryCode + method tra MENU_ITEM_PROCESS ra quy trình duyệt. Không lưu. */
    private String menuCode;

    /** Chỉ nhận lúc tạo: GOODS_CATEGORY.CATEGORY_CODE chọn ở ô Loại hàng của màn quy trình — chỉ để tra quy trình, KHÁC goodsCategoryId của chứng từ. Không lưu. */
    private String categoryCode;

    /** Chỉ dùng tính VISIBLE_WHEN/READONLY_WHEN ({@code ENTRY_SOURCE}): đường vào form. Trống = suy từ menuCode. Không lưu. */
    private String entrySource;
    private String createdBy;
    private LocalDateTime createdAt;
    private String updatedBy;
    private LocalDateTime updatedAt;

    // ==== Cột thật còn thiếu (map 2026-09-09) ====

    // ==== lưới con, gửi/nhận kèm header để form chỉ gọi 1 request ====

    // ==== Field read-only enrich (set tay ở service sau MapStruct) ====
    /** Số lệnh nhập kho (STOCK_ORDER.docNo theo orderId). */
    private String planNo;
    private String decisionNo;
    private String orderNo;
    private String voucherNo;
    private Integer status;

    /** Ngày sản xuất của lô mẫu — DOC_BM_SAMPLING.MFG_DATE (trước là EAV). */



    private List<DocSignatureDto> signatures;

    private List<DocCrossRefDto> crossRefs;

    // ==== Trường động theo config-field (2026-09-23) — DOC_ATTR/DOC_GRID_ATTR ====
    /**
     * Giá trị trường đầu form, key = FIELD_KEY. {@code null} = client không gửi phần này, giữ
     * nguyên dữ liệu cũ (khác {@code Map.of()} = không có field nào — cũng không xoá gì, xem
     * {@code DocAttrService#upsertAttrs}: chỉ field CÓ MẶT trong map mới bị đụng tới).
     */
    private Map<String, String> attrs;
    /**
     * Tên hiển thị của các cột ô chọn trên màn danh sách ({@code FIELD_KEY → tên}), chỉ có khi tìm kiếm gửi
     * {@code withLabels = true} — CHỈ ĐỌC. Thiếu khoá ⇒ hiện nguyên {@link #attrs}.
     */
    private Map<String, String> attrLabels;

    /**
     * Giá trị lưới động, key = GRID_KEY, mỗi phần tử list là 1 dòng (map con key = FIELD_KEY,
     * thứ tự trong list = ROW_NO). {@code null} = giữ nguyên mọi lưới; 1 gridKey có mặt với list
     * rỗng = xoá sạch dòng của đúng lưới đó (xem {@code DocGridAttrService#replaceGridAttrs}).
     */
    private Map<String, List<Map<String, String>>> gridAttrs;

    // ==== Xem văn bản — chỉ có khi GET chi tiết với includeDocument=true, bỏ qua khi lưu ====
    /** Văn bản PDF đã gán dữ liệu vào mẫu in; {@code null} khi không yêu cầu hoặc sinh không được. */
    private DocViewDocumentDto document;

    /** Lý do không sinh được văn bản (chưa cấu hình mẫu, lỗi chuyển PDF...) để FE báo trong popup. */
    private String documentError;


    // ==== 3 ô của màn chứng từ trước 2026-09-17 đi EAV DOC_FIELD, nay là cột thật ====




    // ==== Kỳ kiểm tra — DOC_HEADER, thêm 2026-09-17 ====
    /** Năm của kỳ kiểm tra — KHÁC planYear. */

}
