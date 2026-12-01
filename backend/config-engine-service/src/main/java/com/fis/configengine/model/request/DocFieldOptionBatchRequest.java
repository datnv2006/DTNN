package com.fis.configengine.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * Body của {@code POST /business-minutes/field-options/batch}: nhiều ô chọn của cùng một chứng từ.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class DocFieldOptionBatchRequest {

    /** Mã loại chứng từ ({@code DOC_TYPE.CODE}). */
    private String code;

    private List<Item> items;

    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    public static class Item {
        private String fieldKey;
        /** Trống = trường vùng đầu form; có giá trị = cột của lưới đó. */
        private String gridKey;
        /** Giá trị ô cha (DEPENDS_ON), khoá là FIELD_KEY — bind vào {@code :FIELD_KEY} của câu SQL. */
        private Map<String, String> params;
    }
}
