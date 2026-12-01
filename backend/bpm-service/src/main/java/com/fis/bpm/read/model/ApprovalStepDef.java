package com.fis.bpm.read.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * One BPMN {@code userTask} step of a deployed process definition, extracted from the STATIC
 * flow (no runtime/historic data). Returned by {@code GET /bpm/read/definition-steps} to power
 * the FE "approver count" badge + approver-assignment dialog.
 *
 * @author Phuc Vu Minh
 * @since 06/07/2026
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ApprovalStepDef {

    /**
     * BPMN userTask id ({@code taskDefinitionKey}).
     */
    private String stepKey;

    /**
     * userTask display name — falls back to {@link #stepKey} when the model name is null/blank.
     */
    private String name;

    /**
     * 1-based sequence order along the flow (BFS from the StartEvent).
     */
    private int order;

    /**
     * {@code single | any | all} — derived from the userTask assignee/candidate/multi-instance config.
     */
    private String assignType;

    /**
     * Id nhóm SONG SONG (= id SubProcess chứa parallelGateway). Các bước cùng {@code parallelGroup}
     * chạy song song; {@code null} = bước tuần tự. Dùng để FE gom hiển thị "Thực hiện song song".
     */
    private String parallelGroup;

    /**
     * ĐIỀU KIỆN NGƯỜI THỰC HIỆN khai ở màn Thiết kế quy trình, đọc từ
     * {@code <extensionElements><flowable:properties>} của userTask.
     *
     * <p>Kết hợp: <b>(candidateUserIds) HOẶC (positionIds VÀ departmentIds)</b> — người khai thẳng ở
     * "Người thực hiện" không cần khớp chức danh/phòng ban. Danh sách RỖNG = không ràng buộc (KHÔNG
     * phải "không ai thoả") — nhờ vậy quy trình chưa khai gì vẫn hiện đủ người như trước.
     * Cài đặt việc lọc nằm ở FE (`filterUsersForStep`); BE chỉ đọc ra và trả nguyên.</p>
     */
    private List<String> candidateUserIds;

    /** Id chức danh ({@code SEC_POSITION.POSITION_ID}) được phép thực hiện bước. */
    private List<String> positionIds;

    /** Id phòng ban ({@code SEC_DEPARTMENT.DEPT_ID}) được phép thực hiện bước. */
    private List<String> departmentIds;

    /**
     * Hạn xử lý riêng của bước, quy về GIỜ LÀM VIỆC; {@code null} = bước không đặt hạn riêng.
     * ⚠️ Hiện chỉ ĐỌC RA cho FE hiển thị — chưa nối vào {@code WorkingHoursDueDateListener}
     * (listener đang đọc biến process {@code dueHours} toàn cục).
     */
    private Integer dueHours;

    /**
     * Vai trò ký của bước ({@code flowable:property name="signRole"}, mã AP_DOMAIN {@code SIGN_ROLE}) — khai ở màn
     * Thiết kế quy trình. Cùng {@link #scopeLevel} quyết định AI ký (fis-approval {@code RoleScopeDao}: chức vụ × quyền Tác động ở kho).
     */
    private String signRole;

    /** Cấp đơn vị của vai trò ({@code WAREHOUSE.WH_LEVEL}); rỗng = đơn vị gần nhất có người giữ vai. */
    private String scopeLevel;

    /**
     * Trường trên hồ sơ mang kho xuất phát RIÊNG của bước ({@code flowable:property name="orgField"}, vd
     * {@code DELIVERER_WAREHOUSE_ID} của BB giao nhận — bên giao và bên nhận ở 2 điểm kho); rỗng = kho chung của hồ sơ.
     */
    private String orgField;

    /**
     * Loại chứng từ của nhánh chứa bước: {@code flowable:property name="docType"} của subProcess GẦN NHẤT bao bước (BPMN
     * cây nhiều loại chứng từ, vd {@code NHAP_LTM_DTHAU}); {@code null} = quy trình không rẽ theo loại. Popup chọn người
     * ký lọc theo trường này để chỉ hiện bước chứng từ đó thật sự đi qua.
     */
    private String docType;

    /** Điều kiện {@code appliesWhen} (vd {@code INSPECTION_KIND=1}) của MỌI subProcess bao bước, ngoài vào trong. */
    private List<String> appliesWhen;

    /**
     * Vai ký RIÊNG THEO KHO ({@code flowable:property name="signRoleByWarehouse"}, mảng JSON): hồ sơ có kho xuất phát
     * KHỚP ĐÚNG {@code warehouseId} thì dùng {@code signRole}/{@code scopeLevel} của dòng đó thay vai mặc định của bước.
     * Rỗng (không bao giờ null) = mọi kho dùng vai mặc định. JSON hỏng ⇒ rỗng + WARN.
     */
    @Builder.Default
    private List<WarehouseSignRole> signRoleByWarehouse = List.of();

    /** Một dòng vai ký theo kho. {@code scopeLevel} null = như ô Cấp mặc định để trống. */
    public record WarehouseSignRole(Long warehouseId, String signRole, String scopeLevel) {
    }
}
