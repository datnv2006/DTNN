    package com.fis.configengine.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Cấu trúc trả về cho màn hình biểu mẫu chứng từ động:
 * - Khi không có ID: trả về khung form trắng để tạo mới.
 * - Khi có ID hoặc key: trả về khung form đã map sẵn giá trị của bản ghi vào từng field.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocFormRenderDto {
    private String code;
    private String name;
    private String description;
    private Integer status;
    private Integer colCount;
    /** DOC_TYPE.REQUIRE_APPROVAL: 1 = có luồng trình ký; 0 = không (FE ẩn Gửi duyệt / Phê duyệt / Từ chối / Hủy). */
    private Integer requireApproval;
    /** DOC_TYPE.EXT_SIGN_ENDPOINT: có giá trị = Gửi duyệt gửi thẳng sang QLVB (FE bỏ popup hình thức + người ký). */
    private String extSignEndpoint;
    /** 1 = bản Từ chối sửa được; 0 = chỉ xem (FE ẩn Chỉnh sửa) — theo {@code DocTypePolicyService#allowEditOnReject}. */
    private Integer allowEditOnReject;
    /** 1 = bản Chờ duyệt được Hủy văn bản; 0 = chỉ hủy bản Đã duyệt — theo {@code DocTypePolicyService#allowCancelWhilePending}. */
    private Integer allowCancelWhilePending;
    /** Chính sách cấu hình: màn này chỉ xem, không soạn thảo bản ghi. */
    private Boolean readOnlyRecord;
    private List<String> previewFields;

    /** Thông tin bản ghi chứng từ (nếu có id/key) */
    private Long docHeaderId;
    private String docNo;
    private String direction;
    /** Mã NHÓM hàng đã lưu của bản ghi (attr GOODS_CATEGORY_CODE, quy về nhóm) — FE dùng khi mở chứng từ cũ không qua menu. */
    private String categoryCode;
    private String approvalStatus;
    /** Trạng thái thực hiện của bản ghi (null: lập mới hoặc loại chứng từ không theo dõi) — FE khoá sửa khi khác ChuaThucHien. */
    private String executionStatus;
    /** Người đang xem được giao bước đang chờ ⇒ hiện Phê duyệt / Từ chối (xem {@code DocSignPermission}). */
    private Boolean canSign;
    /** Người đang xem đã ký / từ chối một bước của chứng từ ⇒ FE khoá nút Từ chối (xem {@code DocSignPermission#signedByCurrentUser}). */
    private Boolean signedByCurrentUser;
    /** Hồ sơ cũ có trạng thái duyệt không khớp chữ ký thực tế; giữ nguyên bản ký. */
    private String approvalWarning;
    /**
     * Ô đầu form khoá vì chứng từ thuộc một nhánh (mã nhánh lưu riêng, luật {@code BRANCH_KEY_LOCK}) — FE khoá như khi mở
     * từ cây, kể cả mở từ danh sách (BA chốt vòng 8 Q3). Rỗng = không khoá ô nào.
     */
    private List<String> branchLockedFields;
    /**
     * Có văn bản để Xem: loại chứng từ khai mẫu in, hoặc bản ghi đã có văn bản lưu. {@code false} ⇒ FE ẩn nút Xem văn bản
     * (không mẫu, không bản lưu thì xem chắc chắn lỗi). {@code null} (bản BE cũ) ⇒ FE hiện như trước.
     */
    private Boolean printable;

    /** Danh sách trường kèm giá trị */
    private List<DocFormFieldRenderDto> fields;

    /** Danh sách nhóm trường / khối form */
    private List<DocFormSectionRenderDto> sections;

    /** Danh sách lưới chi tiết */
    private List<DocFormGridRenderDto> grids;

    /** Danh sách luật kiểm tra áp dụng cho biểu mẫu */
    private List<DocFieldRuleConfigDto> rules;

    /** Cấu hình "Lấy dữ liệu ngoài" (DOC_TYPE_LOOKUP): nhập trường kích hoạt ⇒ gọi API điền các ô khác. */
    private List<DocFormLookupRenderDto> lookups;
}
