package com.fis.bpm.client.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * Mirrors bpm-service {@code com.fis.bpm.read.model.ApprovalStepDef}.
 * Returned by the read-facade proxy {@code GET /bpm/read/definition-steps}.
 *
 * @author Phuc Vu Minh
 * @since 06/07/2026
 */
@Data
public class ApprovalStepDefDto {

    /**
     * BPMN userTask id ({@code taskDefinitionKey}).
     */
    private String stepKey;

    /**
     * userTask display name (falls back to stepKey when blank).
     */
    private String name;

    /**
     * 1-based sequence order along the flow.
     */
    private int order;

    /**
     * {@code single | any | all}.
     */
    private String assignType;

    /**
     * Id nhóm SONG SONG (id SubProcess chứa parallelGateway); {@code null} = bước tuần tự.
     */
    private String parallelGroup;

    /**
     * Điều kiện người thực hiện khai ở màn Thiết kế quy trình (đọc từ {@code flowable:properties}).
     * Kết hợp: <b>(candidateUserIds) HOẶC (positionIds VÀ departmentIds)</b>; danh sách rỗng = không
     * ràng buộc.
     */
    private List<String> candidateUserIds;

    /** Id chức danh ({@code SEC_POSITION.POSITION_ID}). */
    private List<String> positionIds;

    /** Id phòng ban ({@code SEC_DEPARTMENT.DEPT_ID}). */
    private List<String> departmentIds;

    /** Hạn xử lý riêng của bước, quy về giờ làm việc; {@code null} = không đặt hạn riêng. */
    private Integer dueHours;

    /**
     * Vai trò ký của bước ({@code flowable:property name="signRole"}, mã AP_DOMAIN {@code SIGN_ROLE}) — khai ở màn
     * Thiết kế quy trình. Cùng {@link #scopeLevel} quyết định AI ký (fis-approval {@code RoleScopeDao}: chức vụ × quyền Tác động ở kho).
     */
    private String signRole;

    /** Cấp đơn vị của vai trò ({@code WAREHOUSE.WH_LEVEL}); rỗng = đơn vị gần nhất có người giữ vai. */
    private String scopeLevel;

    /** Trường trên hồ sơ mang kho xuất phát riêng của bước (vd {@code DELIVERER_WAREHOUSE_ID}); rỗng = kho chung. */
    private String orgField;

    /**
     * Loại chứng từ của nhánh chứa bước: {@code flowable:property name="docType"} của subProcess GẦN NHẤT bao bước (BPMN
     * cây nhiều loại chứng từ, vd {@code NHAP_LTM_DTHAU}); {@code null} = quy trình không rẽ theo loại. Popup chọn người
     * ký lọc theo trường này để chỉ hiện bước chứng từ đó thật sự đi qua.
     */
    private String docType;

    /** Điều kiện {@code appliesWhen} (vd {@code INSPECTION_KIND=1}) của MỌI subProcess bao bước, ngoài vào trong. */
    private List<String> appliesWhen;

    /** Vai ký riêng theo kho; rỗng = mọi kho dùng {@link #signRole}/{@link #scopeLevel}. */
    private List<WarehouseSignRole> signRoleByWarehouse = new ArrayList<>();

    /** Mirror bpm-service {@code ApprovalStepDef.WarehouseSignRole}. */
    @Data
    public static class WarehouseSignRole {
        private Long warehouseId;
        private String signRole;
        private String scopeLevel;
    }
}
