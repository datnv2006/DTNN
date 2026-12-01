package com.business.common.model.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.io.Serializable;
import java.util.List;

/**
 * Thông tin người dùng hiện tại, trích từ access token ĐÃ VERIFY của request đang xử lý.
 *
 * @author system
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class SsoUserInfoResponse implements Serializable {
    /**
     * Serial version UID.
     */
    private static final long serialVersionUID = 1L;

    /**
     * ID của người dùng.
     */
    private String id;
    /**
     * Tên người dùng.
     */
    private String username;
    /**
     * Email của người dùng.
     */
    private String email;
    /**
     * Tên của người dùng.
     */
    private String firstName;
    /**
     * Họ của người dùng.
     */
    private String lastName;
    /**
     * Tên đầy đủ của người dùng.
     */
    private String fullName;

    /**
     * ID số của người dùng (USER_ID từ SYNC_USER).
     */
    private Long userId;

    /**
     * ID đơn vị công tác (ORG_UNIT_ID từ SYNC_USER).
     */
    private Long orgId;

    /**
     * Cấp đơn vị công tác (ORG_LEVEL từ SYNC_ORG_UNIT).
     */
    private String orgLevel;

    /**
     * ID kho chính phụ trách (WAREHOUSE_ID từ SYNC_USER).
     */
    private Long warehouseId;

    /** Cấp của kho chính phụ trách (WAREHOUSE.WH_LEVEL). */
    @JsonProperty("wh_level")
    private String warehouseLevel;


    /**
     * Mã vai trò / chức danh phục vụ quyết định workflow.
     */
    private String roleCode;

    /**
     * Mã cán bộ (EMPLOYEE_CODE từ SYNC_USER).
     */
    private String employeeCode;

    /**
     * ID chức vụ (POSITION_ID từ SYNC_USER).
     */
    private Long positionId;

    /**
     * Tên chức vụ (CHUC_VU từ SYNC_POSITION).
     */
    private String positionName;

    /**
     * Số điện thoại.
     */
    private String phone;

    /**
     * Trạng thái (1: Hoạt động, 0: Khóa).
     */
    private Integer status;

    /**
     * Quyền của người dùng, lấy qua KeycloakRoleExtractor — CÙNG bộ trích với tầng
     */
    private List<String> roles;

    private Long orgUnitId;

    private String orgUnitName;
}
