package com.fis.approval.model;

import java.util.Map;
import lombok.Builder;
import lombok.Value;

/**
 * Hồ sơ đem đi ký duyệt — service tự dựng từ entity của mình ({@code REPORT_INSTANCE}, {@code DOC_HEADER}…).
 * {@code ApprovalEngine} không đọc/ghi bảng chủ: trạng thái và khoá file service tự lưu theo {@link ApprovalOutcome}.
 */
@Value
@Builder(toBuilder = true)
public class ApprovalTarget {

    /** {@code DOC_SIGNATURE.OWNER_TABLE} và tiền tố business key Flowable. */
    String ownerTable;

    Long ownerId;

    /** Khoá quy trình Flowable đã giải (không còn token). */
    String processKey;

    /** Kho/đơn vị của hồ sơ — điểm xuất phát leo cây kho khi tra người giữ vai ({@code scopeLevel}). */
    Long orgId;

    /**
     * Kho xuất phát RIÊNG theo bước: {@code taskDefKey → orgId} (vd BB giao nhận: bên giao và bên nhận ở 2 điểm kho).
     * Bước không có trong map dùng {@link #orgId}. null/rỗng = mọi bước dùng {@link #orgId}.
     */
    Map<String, Long> stepOrgIds;

    /** Người lập = người Gửi duyệt; bước {@code signRole=CREATOR} giao cho người này. */
    String initiator;

    /**
     * Người nhận thông báo KẾT QUẢ ký (ký xong bước / từ chối / duyệt xong) — người lập hồ sơ. null ⇒ {@link #initiator}.
     * Tách khỏi {@code initiator} vì lúc Phê duyệt/Từ chối service có thể điền {@code initiator} = người đang thao tác.
     */
    String owner;

    /** Khoá object ĐẦY ĐỦ của file hiện hành đem ký; null = loại hồ sơ không ký lên file. */
    String fileKey;

    /** {@code PDF} / {@code HASH}; null = mặc định cấu hình. */
    String signMode;

    /** Số hiệu / mã hồ sơ — in log, thông báo. */
    String displayCode;

    /** Tên loại hồ sơ (vd tên báo cáo) — biến {@code reportName}/{@code docName} của mẫu thông báo. */
    String displayName;

    String orgName;

    /**
     * true = Gửi duyệt kiểm MỌI bước của quy trình giải được người ký trước khi start (báo cáo: chuỗi tuần tự, 1 hồ sơ
     * đi hết quy trình). false = chỉ kiểm bước đang mở (nhập/xuất: 1 quy trình chứa nhiều loại chứng từ, mỗi chứng từ
     * chỉ đi qua nhánh của nó).
     */
    boolean validateAllSteps;

    /** {@code NTF_TEMPLATE.EVENT_CODE} báo người ký, vd {@code REPORT_SIGN_REQUEST}. null = không báo. */
    String notifyEvent;

    /** {@code NTF_TEMPLATE} phân hệ, vd {@code REPORT}. */
    String notifyModule;

    /** Thêm vào {@code extra} của thông báo (FE dùng để mở đúng màn). */
    Map<String, Object> notifyExtra;

    /**
     * Người ký chọn trên hồ sơ theo vai: {@code signRole → username} (vd chứng từ chọn ở bảng Thành phần). Bước có
     * {@code signRole} trùng giao thẳng cho người này thay vì tra người giữ vai; ưu tiên dưới dòng
     * {@code WF_APPROVER_ASSIGNMENT} riêng của hồ sơ, trên dòng mẫu chung {@code '*'}. null/rỗng = ký theo vai.
     */
    Map<String, String> chosenSigners;

    /**
     * Người ký GIAO ĐÍCH DANH theo vai trên hồ sơ: {@code signRole → username} — khác {@link #chosenSigners}, người này
     * KHÔNG cần giữ vai ở đơn vị/cấp của bước (vd Tổ trưởng / Thư ký của Tổ kiểm kê lập trên chính biên bản —
     * chi-cuc-bb-kk.md). Bên gọi chịu trách nhiệm kiểm người được giao thuộc đơn vị hồ sơ. Ưu tiên dưới dòng
     * {@code WF_APPROVER_ASSIGNMENT} riêng của hồ sơ, trên {@link #chosenSigners}. null/rỗng = không có.
     */
    Map<String, String> assignedSigners;

    /**
     * Người lập ký TRƯỚC chân của mình khi chân đó chưa tới lượt (md QLCL Tổng quan §4 "Người lập ký chân nào", BA chốt
     * L01): lúc Gửi duyệt, người gửi không được giao bước đang mở nào thì ký chân ĐẦU TIÊN theo thứ tự luồng ký mà chính
     * họ được giao; tới lượt chân đó engine tự hoàn tất bước. false = như cũ, chỉ ký bước đang mở.
     */
    boolean initiatorPresign;

    /** Biến start của quy trình (vd {@code docTypeCode}) — lọc bước thuộc nhánh hồ sơ đi qua khi tìm chân ký trước. */
    Map<String, Object> processVariables;

    /** Kho xuất phát của bước {@code stepKey}: kho riêng của bước nếu có, không thì kho của hồ sơ. */
    public Long orgIdFor(String stepKey) {
        Long stepOrg = stepKey == null || stepOrgIds == null ? null : stepOrgIds.get(stepKey);
        return stepOrg != null ? stepOrg : orgId;
    }

    /** Người được chọn trên hồ sơ cho vai {@code signRole}; null nếu không chọn. */
    public String chosenSigner(String signRole) {
        if (signRole == null || chosenSigners == null) {
            return null;
        }
        String u = chosenSigners.get(signRole);
        return u == null || u.isBlank() ? null : u;
    }

    /** Người giao đích danh trên hồ sơ cho vai {@code signRole}; null nếu không có. */
    public String assignedSigner(String signRole) {
        if (signRole == null || assignedSigners == null) {
            return null;
        }
        String u = assignedSigners.get(signRole);
        return u == null || u.isBlank() ? null : u;
    }

    public String businessKey() {
        return businessKey(ownerTable, ownerId);
    }

    /** Quy ước dùng chung: {@code <BẢNG>:<id>}. */
    public static String businessKey(String ownerTable, Long ownerId) {
        return ownerTable + ":" + ownerId;
    }
}
