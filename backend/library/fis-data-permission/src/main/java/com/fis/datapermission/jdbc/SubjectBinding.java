package com.fis.datapermission.jdbc;

import java.util.Locale;

/**
 * User hiện tại trong mệnh đề phân quyền dạng BIND thay vì literal.
 *
 * <p>Toán tử theo user ({@code inUserScope}, {@code inPermittedWarehouse…}) trước đây nhúng KEYCLOAK_ID dạng chuỗi
 * ({@code DPS.USER_ID = '24456187-…'}) ⇒ mỗi user một văn bản SQL khác ⇒ Oracle hard parse riêng từng user cho từng câu
 * (đo 01/11: +0,3–0,9 s lần đầu mỗi (nguồn SQL × user)) và không chia sẻ cursor. Khi bật, mệnh đề dùng
 * {@value #SUBJECT_EXPR} — giá trị lấy theo PHIÊN Oracle, một văn bản SQL cho mọi user.</p>
 *
 * <p>Đúng user: {@link SubjectBindingDataSource} đặt {@code CLIENT_IDENTIFIER} của chính connection chạy câu, ngay lúc
 * chuẩn bị câu có {@value #MARKER}, bằng user của luồng đang chạy — cùng nguồn ({@code DataPermissionResolver.currentSubject})
 * mà inspector vừa dùng để quyết định chèn mệnh đề. Chỉ bật khi DataSource đã được bọc ({@link #enable()} do
 * {@link SubjectBindingDataSourcePostProcessor} gọi) — chưa bọc thì vẫn literal như cũ.</p>
 */
public final class SubjectBinding {

    /** Biểu thức thay literal user trong mệnh đề phân quyền. */
    public static final String SUBJECT_EXPR = "SYS_CONTEXT('USERENV', 'CLIENT_IDENTIFIER')";
    /** Dấu nhận biết câu cần đặt CLIENT_IDENTIFIER (không phân biệt hoa thường, chịu được JSqlParser in lại khoảng trắng). */
    public static final String MARKER = "CLIENT_IDENTIFIER";
    /** Thuộc tính JDBC Oracle đặt {@code SYS_CONTEXT('USERENV','CLIENT_IDENTIFIER')} (gửi kèm lượt gọi kế tiếp). */
    public static final String CLIENT_ID_PROPERTY = "OCSID.CLIENTID";

    private static volatile boolean enabled;
    private static volatile boolean scopeResultCache;

    private SubjectBinding() {
    }

    public static boolean enabled() {
        return enabled;
    }

    /** Bật khi (và chỉ khi) DataSource đã bọc bởi {@link SubjectBindingDataSource}. */
    public static void enable() {
        enabled = true;
    }

    /** Cho test. */
    public static void disable() {
        enabled = false;
        scopeResultCache = false;
    }

    /**
     * Tập bản ghi user được thấy của {@code inUserScope} đọc qua Oracle RESULT_CACHE (khoá đệm gồm cả giá trị
     * {@code CLIENT_IDENTIFIER} ⇒ mỗi user một kết quả). Đo 02/11: kiểm phạm vi {@code V_NH_DOCUMENT_SCOPE} 0,06–0,13 s mỗi câu
     * → 0,001–0,005 s khi trúng đệm. Oracle tự bỏ kết quả khi bảng phụ thuộc có commit; phiên đang có thay đổi chưa commit
     * trên bảng đó thì không dùng đệm (đã kiểm DEV 02/11). Chỉ có hiệu lực khi đang bind user ({@link #enabled()}).
     */
    public static boolean scopeResultCache() {
        return enabled && scopeResultCache;
    }

    /** Bật/tắt đọc tập phạm vi qua RESULT_CACHE ({@code data-permission.user-scope-result-cache}). */
    public static void scopeResultCache(boolean on) {
        scopeResultCache = on;
    }

    /** Câu SQL có dùng {@link #SUBJECT_EXPR} (cần đặt CLIENT_IDENTIFIER trước khi chạy). */
    public static boolean needsSubject(String sql) {
        return sql != null && sql.toUpperCase(Locale.ROOT).contains(MARKER);
    }
}
