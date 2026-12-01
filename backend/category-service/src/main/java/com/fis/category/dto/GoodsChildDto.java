package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GoodsChildDto {

    private Long id;
    private String code;
    private String name;
    private String uom;
    private Long storageDuration;
    private String preservationMethod;
    private Integer manageSerial;
    private Integer status;
}
