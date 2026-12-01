package com.fis.report.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ReportConnectionFilterRequest {
    private String code;
    private String name;
    private String url;
    private String username;
    private String driver;
    private Integer status;
}
