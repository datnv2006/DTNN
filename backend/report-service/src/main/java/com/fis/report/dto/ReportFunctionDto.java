package com.fis.report.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Một "chức năng" của phân hệ báo cáo để hệ Quản trị người dùng tập trung khai & phân quyền.
 * type = MENU (màn tĩnh) hoặc REPORT (động theo mã báo cáo).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReportFunctionDto {
    private String code;
    private String name;
    private String type;
    /** Nhóm (với REPORT = mã/tên nhóm báo cáo; với MENU = null). */
    private String groupCode;
    private String groupName;
}
