package com.fis.category.model.request;

import lombok.Data;

@Data
public class RegulationTypeFilterRequest {
    /**
     * keyword = Mã tài liệu (DOC_CODE) + Tên văn bản (DOC_NAME)
     */
    private String keyword;

    private String standardType;

    private String issuerCode;

    private Integer status;
}
