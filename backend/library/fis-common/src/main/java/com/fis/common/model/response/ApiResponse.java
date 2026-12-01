package com.fis.common.model.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Response THÀNH CÔNG theo chuẩn REST dùng chung của liên danh.
 *
 * <pre>
 * {
 *   "data":    { ... },
 *   "message": "Thêm mới thành công",
 *   "meta":    { "traceId": "...", "timestamp": "2026-08-27T09:50:48+07:00", "duration": 97, "path": "..." }
 * }
 * </pre>
 *
 * <p><b>Đổi 2026-08-27 — phá vỡ tương thích.</b> Bản cũ có 10 trường phẳng
 * ({@code status}, {@code requestId}, {@code timestamp}, {@code startTime}, {@code endTime},
 * {@code duration}, {@code message}, {@code path}, {@code data}, {@code error}) và dùng chung cho
 * cả nhánh lỗi. Nay:
 * <ul>
 *   <li>{@code status} — bỏ, đã có ở HTTP status; để trong body chỉ tạo cơ hội lệch nhau.</li>
 *   <li>{@code requestId} → {@code meta.traceId} (đổi tên cho khớp log JSON và sheet chuẩn).</li>
 *   <li>{@code timestamp}/{@code duration}/{@code path} → dồn vào {@code meta}.</li>
 *   <li>{@code startTime}/{@code endTime} — bỏ, {@code duration} đã đủ.</li>
 *   <li>{@code error} — bỏ, nhánh lỗi nay dùng {@link ErrorResponse} riêng.</li>
 * </ul>
 *
 * <p>{@code message} giữ ở cấp ngoài cùng (không dồn vào {@code meta}) vì bên tích hợp đọc thẳng
 * trường này; đổi vị trí là họ phải sửa code.
 *
 * <p>Ba trường của {@code meta} do {@code ApiResponseEnricherAdvice} tự điền — service KHÔNG cần
 * set tay, chỉ gọi {@code ResponseBuilder.ok(...)}.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ApiResponse<T> {

    /** Dữ liệu nghiệp vụ. Null với các thao tác không trả về gì (vd xoá). */
    private T data;

    /** Câu thông báo cho người dùng, lấy từ {@code MessageHelper} nên đã theo ngôn ngữ request. */
    private String message;

    /** Thông tin kỹ thuật kèm theo: traceId, thời điểm, thời gian xử lý, đường dẫn. */
    private ResponseMeta meta;
}
