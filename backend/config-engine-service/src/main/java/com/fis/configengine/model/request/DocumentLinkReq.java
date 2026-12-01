package com.fis.configengine.model.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request DTO cho liên kết Document với một object nghiệp vụ (VD: PLAN, PROJECT_PREP...)
 *
 * @author Auto-generated
 * @since 23/07/2026
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocumentLinkReq {

    @NotBlank(message = "Loại đối tượng liên kết là bắt buộc")
    @Size(max = 50, message = "Loại đối tượng liên kết không được quá 50 ký tự")
    private String objectType;

    @NotNull(message = "ID đối tượng liên kết là bắt buộc")
    private Long objectId;

    @NotBlank(message = "Vai trò liên kết là bắt buộc")
    @Size(max = 50, message = "Vai trò liên kết không được quá 50 ký tự")
    private String linkRole;
}
