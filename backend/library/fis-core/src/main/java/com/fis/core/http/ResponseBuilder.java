package com.fis.core.http;

import com.fis.common.constants.ErrorCode;
import com.fis.common.constants.ResponseMessage;
import com.fis.common.model.response.ApiResponse;
import com.fis.common.model.response.ErrorResponse;
import com.fis.common.model.response.FieldErrorDetail;
import com.fis.core.constants.RequestLoggingConstants;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Dựng response theo chuẩn REST dùng chung của liên danh.
 *
 * <p><b>Đây là chỗ DUY NHẤT quyết định hình dạng response của cả hệ thống.</b> 471 lời gọi
 * {@code ResponseBuilder.*} nằm rải ở 84 file đều đổ về hai hàm dựng ở cuối lớp này, nên đổi chuẩn
 * response chỉ cần sửa ở đây — controller không phải đụng dòng nào.
 *
 * <p>Từ 2026-08-27 tách làm hai nhánh khác hẳn nhau:
 * <ul>
 *   <li>Thành công → {@link ApiResponse}: {@code data} · {@code message} · {@code meta}</li>
 *   <li>Lỗi → {@link ErrorResponse}: {@code title} · {@code status} · {@code detail} · {@code code}
 *       · {@code traceId} · {@code errors[]}</li>
 * </ul>
 *
 * @author Phuc Vu Minh
 * @since 15/08/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ResponseBuilder {

    // region Success

    /**
     * Create a success response with the provided message.
     *
     * @param message A message to include in the response.
     * @return A ResponseEntity of ApiResponse.
     */
    public static ResponseEntity<Object> okMessage(String message) {
        return ok(null, message);
    }

    /**
     * Create a success response.
     *
     * @return A ResponseEntity of ApiResponse.
     */
    public static ResponseEntity<Object> ok() {
        return ok(null);
    }

    /**
     * Create a success response with the provided data.
     *
     * @param data The data to include in the response.
     * @param <T>  The type of data.
     * @return A ResponseEntity of ApiResponse.
     */
    public static <T> ResponseEntity<Object> ok(T data) {
        return ok(data, ResponseMessage.SUCCESS);
    }

    /**
     * Create a success response with the provided data and message.
     *
     * @param data    The data to include in the response.
     * @param message A message to include in the response.
     * @param <T>     The type of data.
     * @return A ResponseEntity of ApiResponse.
     */
    public static <T> ResponseEntity<Object> ok(T data, String message) {
        return ok(data, HttpStatus.OK, message);
    }

    /**
     * Create a success response with the provided data, status, and message.
     *
     * @param data    The data to include in the response.
     * @param status  The HTTP status to set.
     * @param message A message to include in the response.
     * @param <T>     The type of data.
     * @return A ResponseEntity of ApiResponse.
     */
    public static <T> ResponseEntity<Object> ok(T data, HttpStatus status, String message) {
        return ResponseEntity.status(status).body(buildApiResponse(data, message));
    }

    /**
     * Create a response with the provided data, status, and message.
     *
     * @param data    The data to include in the response.
     * @param status  The HTTP status to set.
     * @param message A message to include in the response.
     * @param <T>     The type of data.
     * @return A ResponseEntity of ApiResponse.
     */
    public static <T> ResponseEntity<Object> create(T data, HttpStatus status, String message) {
        return ResponseEntity.status(status).body(buildApiResponse(data, message));
    }

    /**
     * Create a response with no content.
     *
     * @return A ResponseEntity.
     */
    public static ResponseEntity<Object> noContent() {
        return ResponseEntity.noContent().build();
    }

    // endregion

    // region Error

    /**
     * Create a bad request response with the provided message.
     */
    public static ResponseEntity<Object> badRequestMessage(String message) {
        return badRequest(null, message);
    }

    /**
     * Create a bad request response.
     */
    public static ResponseEntity<Object> badRequest() {
        return badRequest(null);
    }

    /**
     * Create a bad request response with the provided detail.
     *
     * <p>Tham số tên {@code data} là di sản của chữ ký cũ; nay nó đi vào {@code detail} của
     * {@link ErrorResponse}. Giữ nguyên chữ ký để 1 lời gọi hiện có không phải sửa.
     */
    public static <T> ResponseEntity<Object> badRequest(T data) {
        return badRequest(data, ResponseMessage.BAD_REQUEST);
    }

    /**
     * Create a bad request response with detail and title.
     */
    public static <T> ResponseEntity<Object> badRequest(T data, String message) {
        return error(HttpStatus.BAD_REQUEST, message, data);
    }

    /**
     * Create a "not found" response.
     */
    public static ResponseEntity<Object> notFound() {
        return notFound(null);
    }

    /**
     * Create a "not found" response with the provided detail.
     */
    public static <T> ResponseEntity<Object> notFound(T data) {
        return notFound(data, ResponseMessage.NOT_FOUND);
    }

    /**
     * Create a "not found" response with the provided detail and title.
     */
    public static <T> ResponseEntity<Object> notFound(T data, String message) {
        return error(HttpStatus.NOT_FOUND, message, data);
    }

    /**
     * Create a response with status 500 Internal Server Error using a throwable.
     */
    public static ResponseEntity<Object> error(Throwable throwable) {
        String message = throwable != null ? throwable.getMessage() : ResponseMessage.ERROR;
        return error(HttpStatus.INTERNAL_SERVER_ERROR, ResponseMessage.ERROR, message);
    }

    /**
     * Creates an error response entity — chữ ký CŨ, giữ để {@code fis-security} và các nơi đang gọi
     * không phải sửa. Mã lỗi suy ra từ HTTP status.
     *
     * @param status  the HTTP status to set in the response
     * @param message tiêu đề lỗi (đi vào {@code title})
     * @param error   chi tiết: {@code String} → {@code detail}; {@code Map} → mảng {@code errors[]}
     */
    public static ResponseEntity<Object> error(HttpStatus status, String message, Object error) {
        return ResponseEntity.status(status).body(buildErrorResponse(status, message, error));
    }

    /**
     * Creates an error response entity với mã lỗi chỉ định tường minh.
     *
     * <p>Ưu tiên dùng bản này: mã suy từ HTTP status không phân biệt được các lỗi cùng mã 400
     * (sai định dạng vs vi phạm nghiệp vụ), mà bên tích hợp lại cần phân biệt để rẽ nhánh.
     */
    public static ResponseEntity<Object> error(HttpStatus status, String title, String detail,
                                               String code, List<FieldErrorDetail> errors) {
        return ResponseEntity.status(status).body(buildErrorResponse(status, title, detail, code, errors));
    }

    /**
     * Creates an error response object — chữ ký CŨ, dùng bởi {@code fis-security} khi phải tự ghi
     * JSON ra {@code HttpServletResponse} (chưa vào được tầng {@code @RestControllerAdvice}).
     */
    public static ErrorResponse buildErrorResponse(HttpStatus status, String message, Object error) {
        String detail = null;
        List<FieldErrorDetail> fieldErrors = null;

        if (error instanceof Map<?, ?> map) {
            fieldErrors = toFieldErrors(map);
        } else if (error != null) {
            detail = String.valueOf(error);
        }

        return buildErrorResponse(status, message, detail, defaultCode(status), fieldErrors);
    }

    /**
     * Creates an error response object đầy đủ 6 trường theo chuẩn liên danh.
     */
    public static ErrorResponse buildErrorResponse(HttpStatus status, String title, String detail,
                                                   String code, List<FieldErrorDetail> errors) {
        return ErrorResponse.builder()
                .title(title)
                .status(status.value())
                .detail(detail)
                .code(code)
                .traceId(currentTraceId())
                .errors(errors == null || errors.isEmpty() ? null : errors)
                .build();
    }

    // endregion

    // region Private Methods

    private static <T> ApiResponse<T> buildApiResponse(T data, String message) {
        // meta CỐ Ý để trống ở đây: ApiResponseEnricherAdvice điền sau, vì chỉ nó mới truy cập được
        // HttpServletRequest để lấy path và thời điểm bắt đầu xử lý.
        return ApiResponse.<T>builder()
                .data(data)
                .message(message)
                .build();
    }

    /**
     * Lấy traceId từ MDC thay vì từ request. Nhánh lỗi phải chạy được cả ở những chỗ KHÔNG có
     * {@code HttpServletRequest} trong tay — vd {@code CustomAuthenticationEntryPoint} tự ghi JSON
     * ra response stream trước khi tới tầng advice.
     */
    private static String currentTraceId() {
        return MDC.get(RequestLoggingConstants.TRACE_ID);
    }

    private static List<FieldErrorDetail> toFieldErrors(Map<?, ?> map) {
        List<FieldErrorDetail> result = new ArrayList<>(map.size());
        for (Map.Entry<?, ?> e : map.entrySet()) {
            result.add(FieldErrorDetail.builder()
                    .field(String.valueOf(e.getKey()))
                    .code(ErrorCode.VALIDATION_FAILED)
                    .message(e.getValue() == null ? null : String.valueOf(e.getValue()))
                    .build());
        }
        return result;
    }

    /**
     * Mã lỗi suy từ HTTP status — dùng cho các lời gọi theo chữ ký cũ chưa truyền mã tường minh.
     */
    private static String defaultCode(HttpStatus status) {
        return switch (status) {
            case BAD_REQUEST -> ErrorCode.BAD_REQUEST;
            case UNAUTHORIZED -> ErrorCode.UNAUTHORIZED;
            case FORBIDDEN -> ErrorCode.FORBIDDEN;
            case NOT_FOUND -> ErrorCode.NOT_FOUND;
            case CONFLICT -> ErrorCode.DUPLICATE_KEY;
            default -> ErrorCode.INTERNAL_ERROR;
        };
    }

    // endregion
}
