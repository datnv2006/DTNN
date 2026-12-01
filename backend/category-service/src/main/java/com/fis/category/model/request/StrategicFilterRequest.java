package com.fis.category.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class StrategicFilterRequest {

    private String code;
    private String name;
    private Integer status;
    /** Từ khóa quét cả mã + tên. */
    private String keyword;
}
