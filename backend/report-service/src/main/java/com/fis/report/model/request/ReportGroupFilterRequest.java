package com.fis.report.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ReportGroupFilterRequest {
    private String code;
    private String name;
    private Integer status;
}
