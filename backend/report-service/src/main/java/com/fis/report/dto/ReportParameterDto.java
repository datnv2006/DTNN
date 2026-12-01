package com.fis.report.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReportParameterDto {

    private Long reportParameterId;
    private Long reportConfigId;
    private String name;
    private String hiddenName;
    private String type;
    private Integer status;
    private String defaultValue;
    private String description;
    private String createdBy;
    private LocalDateTime createdAt;
    private String updatedBy;
    private LocalDateTime updatedAt;
    private String elementType;
    private Long reportApiId;
    private Integer required;
    private String format;
    private Integer disable;
    private Integer positionX;
    private Integer positionY;
    private String bindingValue;
    private String bindingLabel;
    private String bindingParent;
    private String columnsShow;
    private String headersShow;
    private String sizeColumnsShow;
    private Integer hidden;
    private Integer showLabel;
    private String scriptOnChange;

    /** Cấu hình nguồn API (refresh-by) của tham số. */
    private List<ReportParameterConfigDto> paramConfigs;

    /** Thứ tự cột ở lưới danh sách bản báo cáo; null = không hiện. */
    private Integer listColOrder;

    /** Nhãn cột ở lưới; để trống thì lấy {@code name}. */
    private String listColLabel;

    /** {@code BOTH} / {@code SEARCH} / {@code CREATE}; {@code null} = {@code BOTH}. */
    private String paramUsage;

    /** 1 = tham số Đơn vị của bản báo cáo. */
    private Integer isOrgUnit;
}
