package com.fis.report.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * DTO kết nối CSDL. Password chỉ nhận ở request; response luôn null (không lộ mật khẩu).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ReportConnectionDto {

    private Long reportConnectionId;
    private String code;
    private String name;
    private String url;
    private String driver;
    private String username;
    private String password;
    private Integer status;
    private String properties;
    private String description;
    private String createdBy;
    private LocalDateTime createdAt;
    private String updatedBy;
    private LocalDateTime updatedAt;
}
