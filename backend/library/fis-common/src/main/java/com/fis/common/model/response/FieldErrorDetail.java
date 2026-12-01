package com.fis.common.model.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Một dòng trong mảng {@code errors} của response lỗi — thường là lỗi validate của một trường.
 *
 * <p>Tên lớp cố ý là {@code FieldErrorDetail} chứ không phải {@code FieldError}: Spring đã có
 * {@code org.springframework.validation.FieldError} và {@code GlobalExceptionHandler} import sẵn
 * lớp đó. Trùng tên thì phải viết tên đầy đủ ở một trong hai chỗ, rất dễ import nhầm.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class FieldErrorDetail {

    /** Tên trường bị lỗi, đúng tên trong request body (camelCase). */
    private String field;

    /** Mã lỗi ổn định của riêng trường này, vd {@code EXCEEDS_AVAILABLE_QUANTITY}. */
    private String code;

    /** Câu mô tả cho người dùng đọc. */
    private String message;
}
