package com.fis.report.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import com.fis.report.model.response.OptionResponse;

import java.util.List;

/** Định nghĩa form nhập tham số + cờ xuất của một báo cáo (cho màn Xem/Xuất). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReportFormDto {

    private Long reportConfigId;
    private String code;
    private String name;
    private String labelWidth;
    private Integer apiCallable;
    private Integer exportOnline;
    private Integer exportOffline;
    private Integer viewExport;
    private Integer exportPdf;
    private Integer exportExcel;
    private Integer exportXls;
    private Integer exportDoc;
    private Integer exportCsv;
    private String scriptValidate;
    /** Đường dẫn nhóm (gốc → nhóm chứa báo cáo) để dựng breadcrumb tiêu đề. */
    private List<OptionResponse> groupPath;
    /** Danh sách tham số (kèm cấu hình nguồn API/refresh-by) — dựng form động. */
    private List<ReportParameterDto> params;
}
