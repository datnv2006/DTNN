package com.fis.common.constants;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Mã lỗi ổn định cho trường {@code code} của {@code ErrorResponse} — chuẩn REST dùng chung liên danh.
 *
 * <p><b>Giai đoạn 1 (hiện tại):</b> mã suy ra từ LOẠI exception, phủ được mọi lỗi mà không cần chờ
 * BA lập danh mục. Xem bảng map trong {@code GlobalExceptionHandler}.
 *
 * <p><b>Giai đoạn 2:</b> bổ sung mã theo miền nghiệp vụ ({@code INVENTORY_001}, {@code EXPORT_014}…)
 * khi BA chốt danh mục. Chỗ mở rộng đã có sẵn: ném {@code BusinessException} kèm mã riêng; không
 * truyền mã thì rơi về {@link #BUSINESS_VALIDATION_FAILED}.
 *
 * <p><b>Cấm</b> đổi giá trị chuỗi của các hằng số dưới đây sau khi đã bàn giao cho bên tích hợp —
 * "ổn định" nghĩa là frontend và hệ thống khác đang so sánh đúng chuỗi này để rẽ nhánh xử lý.
 * Câu chữ hiển thị thay đổi thì sửa ở {@code messages.properties}, không sửa mã.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ErrorCode {

    /** Sai định dạng / thiếu trường bắt buộc — bắt bởi bean validation. */
    public static final String VALIDATION_FAILED = "VALIDATION_FAILED";

    /** Vi phạm quy tắc nghiệp vụ (không phải sai định dạng). */
    public static final String BUSINESS_VALIDATION_FAILED = "BUSINESS_VALIDATION_FAILED";

    /** Không tìm thấy tài nguyên. */
    public static final String NOT_FOUND = "NOT_FOUND";

    /** Yêu cầu sai cú pháp: JSON hỏng, sai kiểu tham số, thiếu tham số. */
    public static final String BAD_REQUEST = "BAD_REQUEST";

    /** Chưa xác thực hoặc token hết hạn. */
    public static final String UNAUTHORIZED = "UNAUTHORIZED";

    /** Đã xác thực nhưng không đủ quyền. */
    public static final String FORBIDDEN = "FORBIDDEN";

    /** Trùng khoá / vi phạm ràng buộc toàn vẹn dữ liệu. */
    public static final String DUPLICATE_KEY = "DUPLICATE_KEY";

    /** Lỗi khi đọc/ghi file hoặc upload. */
    public static final String FILE_ERROR = "FILE_ERROR";

    /**
     * Lỗi từ CSDL (Oracle ném {@code SQLException}). {@code detail} có mã ORA + dòng code gọi; câu SQL và tham số chỉ
     * ghi log (tra theo {@code traceId}), không trả về client.
     */
    public static final String DATABASE_ERROR = "DATABASE_ERROR";
    /** Mọi lỗi còn lại. Ra mã này nghĩa là chưa phân loại được — nên soi log và bổ sung nhánh map. */
    public static final String INTERNAL_ERROR = "INTERNAL_ERROR";
}
