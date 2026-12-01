package com.fis.datapermission.context;

import java.util.function.Supplier;

/**
 * Ngữ cảnh phân quyền dữ liệu theo luồng (ThreadLocal).
 *
 * <p>Hai vai trò:
 * <ul>
 *   <li><b>Scope tường minh</b> — {@code @DataScope} aspect set trước khi method chạy;
 *       {@code StatementInspector} đọc để chèn WHERE cho ĐÚNG bảng đó (thắng chế độ always-on).
 *       Hỗ trợ lồng nhau (đếm depth) để không clear sớm khi method lồng method.</li>
 *   <li><b>Cờ bypass</b> — {@link #runUnscoped} tắt hẳn enforcement trong 1 đoạn code.
 *       BẮT BUỘC dùng cho: (a) truy vấn nội bộ của resolver (chống đệ quy vô hạn),
 *       (b) truy vấn kiểm tra toàn vẹn dữ liệu (check trùng mã, đếm bản ghi con) — nếu bị lọc
 *       thì nghiệp vụ sai: mã trùng của người khác không thấy -> INSERT -> vỡ unique constraint.</li>
 * </ul>
 *
 * @author system
 */
public final class DataScopeContext {

    /** Bảng cần chèn điều kiện + mệnh đề WHERE đã biên dịch. */
    public record Scope(String table, String whereFragment) {
    }

    private static final ThreadLocal<Scope> CURRENT = new ThreadLocal<>();
    private static final ThreadLocal<Integer> DEPTH = ThreadLocal.withInitial(() -> 0);
    private static final ThreadLocal<Integer> BYPASS = ThreadLocal.withInitial(() -> 0);
    /** Nhãn nguồn của câu SQL đang chạy (vd SQL nguồn cấu hình) — chỉ để ghi log, không ảnh hưởng chèn điều kiện. */
    private static final ThreadLocal<String> SOURCE_LABEL = new ThreadLocal<>();

    private DataScopeContext() {
    }

    /** Đang trong vùng bypass -> inspector phải trả nguyên SQL, không chèn gì. */
    public static boolean isBypassed() {
        return BYPASS.get() > 0;
    }

    /**
     * Chạy đoạn code với enforcement TẮT (lồng nhau được — đếm depth).
     * Dùng cho truy vấn nội bộ của resolver và truy vấn kiểm tra toàn vẹn.
     */
    public static <T> T runUnscoped(Supplier<T> action) {
        BYPASS.set(BYPASS.get() + 1);
        try {
            return action.get();
        } finally {
            endBypass();
        }
    }

    /** Bản void của {@link #runUnscoped(Supplier)}. */
    public static void runUnscoped(Runnable action) {
        BYPASS.set(BYPASS.get() + 1);
        try {
            action.run();
        } finally {
            endBypass();
        }
    }

    private static void endBypass() {
        int depth = BYPASS.get() - 1;
        if (depth <= 0) {
            BYPASS.remove();
        } else {
            BYPASS.set(depth);
        }
    }

    /**
     * Chạy {@code action} kèm nhãn nguồn câu SQL (vd {@code docType=PNK field=DOC_QTY source=DOC_TYPE_FIELD#16696}).
     * Inspector ghi nhãn này vào log cảnh báo khi không chèn được điều kiện vì câu SQL không phân tích được — để
     * biết câu cấu hình nào đang chạy KHÔNG lọc quyền dữ liệu. Lồng nhau: nhãn trong cùng thắng, ra khỏi thì trả
     * nhãn cũ. Nhãn KHÔNG được chứa giá trị tham số (bind).
     */
    public static <T> T withSourceLabel(String label, Supplier<T> action) {
        String previous = SOURCE_LABEL.get();
        SOURCE_LABEL.set(label);
        try {
            return action.get();
        } finally {
            if (previous == null) {
                SOURCE_LABEL.remove();
            } else {
                SOURCE_LABEL.set(previous);
            }
        }
    }

    /** Nhãn nguồn câu SQL hiện tại (null nếu không trong {@link #withSourceLabel}). */
    public static String sourceLabel() {
        return SOURCE_LABEL.get();
    }

    /** Đặt scope hiện tại (ghi đè scope cha nếu lồng — inspector luôn dùng scope trong cùng). */
    public static void set(Scope scope) {
        DEPTH.set(DEPTH.get() + 1);
        CURRENT.set(scope);
    }

    /** Scope hiện tại (null nếu không trong method annotated hoặc không có điều kiện). */
    public static Scope get() {
        return CURRENT.get();
    }

    /**
     * Mệnh đề WHERE hiện tại cho một bảng (để CHÈN TAY vào native query mà StatementInspector không tự parse được,
     * vd Oracle CONNECT BY phức tạp). Trả null nếu không có scope hoặc scope khác bảng.
     * Cách dùng: {@code String f = DataScopeContext.currentWhere("PROCUREMENT_PLAN"); if (f != null) sql += " AND (" + f + ")";}
     */
    public static String currentWhere(String table) {
        Scope scope = CURRENT.get();
        if (scope == null || table == null || !table.equalsIgnoreCase(scope.table())) {
            return null;
        }
        return scope.whereFragment();
    }

    /** Kết thúc 1 mức lồng; clear hẳn khi về 0. */
    public static void clear() {
        int depth = DEPTH.get() - 1;
        if (depth <= 0) {
            CURRENT.remove();
            DEPTH.remove();
        } else {
            DEPTH.set(depth);
        }
    }
}
