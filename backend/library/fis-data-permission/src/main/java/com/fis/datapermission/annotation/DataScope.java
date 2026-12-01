package com.fis.datapermission.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Đánh dấu một method (service/repository bean) cần ÁP rule phân quyền dữ liệu (row-level).
 * Khi method chạy: aspect resolve rule hiệu lực của user hiện tại cho {@link #entity()},
 * biên dịch thành mệnh đề WHERE và {@code StatementInspector} tự chèn vào SQL chạm bảng tương ứng.
 *
 * <p>Ví dụ:
 * <pre>{@code
 * @DataScope(entity = "PROCUREMENT_PLAN", table = "PROCUREMENT_PLAN")
 * public PageableResponse<...> search(...) { ... }
 * }</pre>
 *
 * @author system
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface DataScope {

    /** Tên entity (khớp DATA_PERMISSION_RULE.entity_name). */
    String entity();

    /** Tên BẢNG trong SQL để chèn điều kiện (mặc định = entity()). */
    String table() default "";
}
