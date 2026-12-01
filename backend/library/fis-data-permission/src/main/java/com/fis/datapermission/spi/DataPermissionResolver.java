package com.fis.datapermission.spi;

import com.fis.datapermission.model.RuleDefinition;

import java.util.List;
import java.util.Set;

/**
 * Cổng (SPI) để library lấy rule hiệu lực của USER HIỆN TẠI cho một entity.
 * Mỗi service tự cung cấp 1 bean cài đặt (đọc assignment + cache của chính service đó).
 * Library (aspect + StatementInspector) chỉ phụ thuộc interface này -> độc lập, dùng chung toàn backend.
 *
 * @author system
 */
public interface DataPermissionResolver {

    /**
     * Trả danh sách rule active áp cho user hiện tại + entity (đã gộp GLOBAL/GROUP/USER).
     * Rỗng = không có rule -> không giới hạn (fail-open theo thiết kế: chỉ giới hạn khi có rule).
     */
    List<RuleDefinition> resolveForCurrentUser(String entityName);

    /**
     * Định danh user hiện tại (Keycloak sub) — cho toán tử tra theo user như
     * {@link com.fis.datapermission.compile.RuleSqlCompiler#OP_PERMITTED_WAREHOUSE}.
     * Null = không xác định được (các điều kiện theo user bị bỏ). Mặc định null cho service chưa cài.
     */
    default String currentSubject() {
        return null;
    }

    /**
     * Tập tên BẢNG (UPPERCASE) hiện CÓ rule active — dùng cho enforcement ALWAYS-ON:
     * {@code StatementInspector} chỉ parse/chèn khi SQL chạm một trong các bảng này.
     *
     * <p><b>Bắt buộc cache</b> (in-process + Redis): method này được gọi trên MỌI câu SQL của service.
     * Trả rỗng = không enforce gì (đường tắt, 0 chi phí parse).
     *
     * <p>Cài đặt phải bọc truy vấn DB trong
     * {@link com.fis.datapermission.context.DataScopeContext#runUnscoped(java.util.function.Supplier)}
     * để tránh đệ quy vô hạn (query của resolver lại bị inspector chặn -> resolve -> ...).
     */
    Set<String> scopedEntities();
}
