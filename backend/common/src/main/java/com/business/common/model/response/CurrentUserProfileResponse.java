package com.business.common.model.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Hồ sơ tối thiểu của người dùng hiện tại, lấy từ Bearer token và dữ liệu đồng bộ. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class CurrentUserProfileResponse {

    private String fullName;
    private Integer status;
    private Long warehouseId;
    private String positionName;
    private String orgUnitName;
    private String orgLevel;

    @JsonProperty("wh_level")
    private String warehouseLevel;
}