package com.fis.configengine.model.request;

import lombok.Data;

import java.util.Map;

/** Body {@code POST /business-minutes/lookup}. Client chỉ gửi giá trị, KHÔNG gửi URL hay mã điểm kết nối. */
@Data
public class DocLookupRequest {
    /** Mã loại chứng từ (DOC_TYPE.CODE). */
    private String code;
    /** FIELD_KEY của trường kích hoạt, phải trùng một DOC_TYPE_LOOKUP đang hiệu lực. */
    private String triggerField;
    /** Giá trị vừa nhập ở trường kích hoạt. */
    private String value;
    /** Giá trị các ô khác trên form (FIELD_KEY → giá trị) — dùng được trong {@code ${input.X}} của đường dẫn. */
    private Map<String, String> values;
}
