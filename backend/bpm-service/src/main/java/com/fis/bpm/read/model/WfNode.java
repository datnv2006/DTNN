package com.fis.bpm.read.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/**
 * Một node của CÂY BƯỚC nghiệp vụ, dựng từ BPMN đã deploy.
 *
 * <p>Thay cho cấu hình khai cứng ở FE (bản React:
 * {@code services/workflow-config/flows/*.ts}). Hình dạng field giữ đúng như bản đó để runner
 * đổi NGUỒN mà không phải đổi cách tiêu thụ.
 *
 * <p><b>Đây là cấu trúc TĨNH của định nghĩa quy trình, KHÔNG phải trạng thái chạy.</b> Không có
 * instance nào được khởi tạo cho tầng này — khoá/mở từng bước vẫn suy từ {@code APPROVAL_STATUS}
 * của bản ghi nghiệp vụ. Chạy token song song với trạng thái chứng từ là tạo hai nguồn sự thật:
 * người dùng xoá bản ghi hay nhập thêm lần thứ N là token lệch ngay mà không có gì báo.
 *
 * @author system
 * @since 2026-08-21
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WfNode {

    /**
     * Id sinh khi duyệt cây, đánh số từ 1 theo thứ tự luồng. KHÔNG khai trong BPMN.
     *
     * <p>⚠️ Bắt buộc {@code < 100}: runner nhân bản node theo lần nhập bằng
     * {@code wfStepId * 100 + lanThu}; id từ 100 trở lên sẽ đụng khoá giữa các lần nhập.
     * {@code FlowDefinitionAssembler} ném lỗi rõ nếu quy trình vượt ngưỡng, thay vì để đụng âm thầm.
     */
    private int wfStepId;

    /** {@code wfStepId} của node cha; {@code null} = node gốc. */
    private Integer parentId;

    /** Id phần tử BPMN ({@code userTask.id} / {@code subProcess.id}). Khoá nghiệp vụ của bước. */
    private String stepKey;

    /**
     * Nhãn hiển thị = {@code name} của phần tử BPMN.
     *
     * <p>⚠️ <b>Một ngôn ngữ.</b> Bản React lưu key i18n ({@code labelKey}) rồi dịch ở
     * {@code useFlowConfig}. Nhãn ở đây do người dùng gõ trên màn Thiết kế quy trình nên không
     * có key nào để tra — đây là hệ quả trực tiếp của việc cho người dùng tự đặt tên bước.
     * Cần đa ngữ thì phải thêm bảng ánh xạ {@code stepKey → key i18n}, đừng dịch chuỗi tự do.
     */
    private String label;

    /** Nhãn rút gọn hiển thị trên cây (property {@code treeLabel}); null = dùng {@link #label}. */
    private String treeLabel;

    /** {@code STEP} · {@code GROUP} · {@code REPEAT} · {@code SUB} · {@code PLACEHOLDER}. */
    private String nodeType;

    /** {@code COMPONENT} (có màn) hoặc {@code NONE} (node gom nhóm). */
    private String screenType;

    /** Khoá tra màn ở registry phía FE (property {@code screenRef}). */
    private String screenRef;

    /** Bảng chứng từ của bước (property {@code docTable}), vd {@code PLAN}. */
    private String docTable;

    /** Loại chứng từ trong bảng đó (property {@code docType}), vd {@code WAREHOUSE_ACCEPTANCE}. */
    private String docType;

    /** Tên trường số hiệu hiển thị trên cây (property {@code codeField}), vd {@code soKeHoach}. */
    private String codeField;

    /** Id tab con trong shell (property {@code subTabId}). */
    private String subTabId;

    /**
     * Nguồn số lần lặp của node {@code REPEAT} (property {@code repeatSource}), vd
     * {@code soLanNhap} — runner đọc {@code IMPORT_EXPORT_BATCH} của kế hoạch để biết lặp mấy lần.
     */
    private String repeatSource;

    /**
     * Nhóm nhánh không bắt buộc QĐ đầu nhánh (property {@code branchHeadOptional=true}), vd nhánh kiểm kê: Chi cục
     * chưa ra QĐ riêng thì chứng từ dùng QĐ cấp trên.
     */
    private boolean branchHeadOptional;

    /**
     * Nhóm không có chuỗi ký: {@code subProcess} không chứa {@code userTask} nào (vd node "Nhập hàng vào kho" docType=NHVK
     * của Vật tư). Node không có vòng đời văn bản — trạng thái do BE suy ra (cây Quyết định: {@code Doc.progressStatus}),
     * FE không hiện Dự thảo / Chờ duyệt. Chỉ có ở {@code GROUP}.
     */
    private boolean noSignChain;

    /** Điều kiện áp dụng bước (property {@code appliesWhen}); null = luôn áp dụng. */
    private String appliesWhen;

    /** Visibility on the business tree; does not change the approval steps. */
    private String treeWhen;
    /** Condition for showing the branch finish action. */
    private String finishWhen;

    /** Tên icon hiển thị (property {@code icon}). */
    private String icon;

    /**
     * Mã bộ cột danh sách (property {@code columnSet}).
     *
     * <p>Cố ý CHỈ giữ mã, không nhồi cả bảng cột vào BPMN: có bước tới 10 cột, mỗi cột 5 thuộc
     * tính — thành chuỗi không ai sửa nổi trên designer và mất kiểm tra kiểu. Tập cột thật tra ở
     * danh mục phía {@code category-service}.
     */
    private String columnSet;

    /** Thứ tự trong cùng cấp, đánh từ 1. */
    private int sortOrder;

    @Builder.Default
    private List<WfNode> children = new ArrayList<>();
}
