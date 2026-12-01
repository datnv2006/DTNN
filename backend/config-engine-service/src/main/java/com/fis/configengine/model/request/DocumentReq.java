package com.fis.configengine.model.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalDate;

/**
 * Request DTO cho tạo/cập nhật Document
 * 
 * @author Auto-generated
 * @since 06/02/2026
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocumentReq {

    @Size(max = 100, message = "Số văn bản không được quá 100 ký tự")
    private String documentNo;

    @NotBlank(message = "Tên văn bản là bắt buộc")
    @Size(max = 500, message = "Tên văn bản không được quá 500 ký tự")
    private String documentName;

    @Size(max = 50, message = "Loại văn bản không được quá 50 ký tự")
    private String documentType;

    @Size(max = 100, message = "Đơn vị ban hành không được quá 100 ký tự")
    private String issueBy;

    private LocalDate issueDate;

    private LocalDate effectiveFrom;

    private LocalDate effectiveTo;

    private Integer status;

    @Size(max = 500, message = "Mô tả không được quá 500 ký tự")
    private String description;
}
