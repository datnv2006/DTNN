package com.fis.configengine.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * Body của {@code POST /business-minutes/grid-rows}: sinh sẵn các dòng của một lưới có nguồn.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class DocGridRowRequest {

    /** Mã loại chứng từ ({@code DOC_TYPE.CODE}). */
    private String code;

    /** Mã lưới ({@code DOC_TYPE_GRID.GRID_KEY}). */
    private String gridKey;

    /** Giá trị ô cha, khoá là FIELD_KEY — bind vào {@code :FIELD_KEY} của câu SQL nguồn lưới. */
    private Map<String, String> params;
}
