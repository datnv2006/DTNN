package com.fis.common.model.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Response LỖI theo chuẩn REST dùng chung của liên danh.
 *
 * <p><b>Đây là cấu trúc TÁCH RIÊNG, không dùng chung với {@link ApiResponse}.</b> Bản cũ nhét cả
 * thành công lẫn lỗi vào một lớp nên response thành công phải mang theo trường {@code error} rỗng
 * và ngược lại; bên tích hợp không biết nhìn trường nào để phân biệt.
 *
 * <p>Phân biệt {@code title} và {@code detail}: {@code title} là loại lỗi, cố định theo mã lỗi và
 * dùng để nhóm/thống kê; {@code detail} là câu cụ thể cho lần lỗi này, lấy từ {@code MessageHelper}
 * nên đã theo ngôn ngữ của người dùng.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ErrorResponse {

    /** Mô tả ngắn gọn loại lỗi, vd {@code Dữ liệu không hợp lệ}. */
    private String title;

    /** Mã HTTP, lặp lại trong body để bên tích hợp log lại được mà không cần giữ response header. */
    private int status;

    /** Chi tiết lỗi của chính lần này — nội dung mà bản cũ để ở trường {@code message}. */
    private String detail;

    /**
     * Mã lỗi ổn định để frontend và hệ thống tích hợp nhận dạng, vd {@code VALIDATION_FAILED}.
     * Ổn định nghĩa là KHÔNG đổi khi câu chữ {@code detail} đổi hay khi dịch sang ngôn ngữ khác.
     */
    private String code;

    /** Dùng để đối chiếu log. Cùng giá trị với {@code traceId} trong log JSON. */
    private String traceId;

    /** Danh sách lỗi chi tiết, thường là lỗi validate từng trường. Null khi không có. */
    private List<FieldErrorDetail> errors;
}
