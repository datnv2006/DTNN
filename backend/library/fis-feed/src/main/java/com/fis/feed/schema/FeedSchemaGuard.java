package com.fis.feed.schema;

import com.fis.feed.config.FeedProperties;
import com.fis.feed.model.FeedConfigException;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * CỔNG BẢO MẬT duy nhất cho mọi tên bảng/cột đưa vào câu SQL dựng động của fis-feed. Một định danh chỉ được nối vào
 * SQL khi (1) khớp regex định danh Oracle không nháy (HOA, ≤128 ký tự) VÀ (2) có thật trong data dictionary
 * ({@code USER_TAB_COLUMNS}). Giá trị dữ liệu thì LUÔN bind, không bao giờ đi qua lớp này.
 *
 * <p>Ngoài chống SQLi còn chống ĐỌC NHẦM (rà bảo mật S1): nguồn {@code TABLE} chỉ qua {@link #feedTable} (allowlist
 * {@code feed.allowed-tables} ở yml) và MỌI cột khớp {@code feed.column-deny-pattern} (CREDENTIAL, PASSWORD, SECRET,
 * TOKEN, PRIVATE, SALT, {@code *_ENC}) bị chặn — không lưu được, không đọc, không liệt kê.</p>
 */
@Component
public class FeedSchemaGuard {

    private static final Pattern IDENTIFIER = Pattern.compile("[A-Z][A-Z0-9_$#]{0,127}");
    /** Cột hệ thống phục vụ envelope bản tin (chỉ lấy cột nào bảng thực sự có). */
    public static final List<String> SYSTEM_COLUMNS =
            List.of("STATUS", "APPROVAL_STATUS", "UPDATED_AT", "CREATED_AT", "UPLOADED_AT");

    private static final String MSG_IDENTIFIER_INVALID = "feedConfig.validation.identifier.invalid";

    private final ColumnCatalog catalog;
    private final Set<String> allowedTables;
    private final Pattern denyColumns;

    public FeedSchemaGuard(ColumnCatalog catalog, FeedProperties properties) {
        this.catalog = catalog;
        this.allowedTables = properties.getAllowedTables().stream()
                .map(t -> t.trim().toUpperCase(Locale.ROOT)).collect(Collectors.toUnmodifiableSet());
        this.denyColumns = Pattern.compile(properties.getColumnDenyPattern(), Pattern.CASE_INSENSITIVE);
    }

    /** Chuẩn hoá + kiểm tên bảng; trả tên HOA an toàn để nối vào SQL. KHÔNG kiểm allowlist (dùng cho DOC_HEADER...). */
    public String table(String name) {
        String ident = identifier(name, MSG_IDENTIFIER_INVALID);
        if (catalog.columns(ident).isEmpty()) {
            throw new FeedConfigException("feedConfig.validation.table.unknown", ident);
        }
        return ident;
    }

    /** Như {@link #table} nhưng bắt buộc nằm trong {@code feed.allowed-tables} — dùng cho nguồn TABLE. */
    public String feedTable(String name) {
        String ident = identifier(name, MSG_IDENTIFIER_INVALID);
        if (!allowedTables.contains(ident)) {
            throw new FeedConfigException("feedConfig.validation.table.notAllowed", ident);
        }
        return table(ident);
    }

    public boolean isAllowedTable(String name) {
        return name != null && allowedTables.contains(name.trim().toUpperCase(Locale.ROOT));
    }

    public List<String> allowedTables() {
        return allowedTables.stream().sorted().toList();
    }

    /** Chuẩn hoá + kiểm tên cột của bảng (tồn tại, không thuộc nhóm nhạy cảm); trả tên HOA an toàn. */
    public String column(String table, String name) {
        String tableIdent = table(table);
        String ident = identifier(name, MSG_IDENTIFIER_INVALID);
        if (!catalog.columns(tableIdent).containsKey(ident)) {
            throw new FeedConfigException("feedConfig.validation.column.unknown", ident, tableIdent);
        }
        if (isSensitive(ident)) {
            throw new FeedConfigException("feedConfig.validation.column.sensitive", ident);
        }
        return ident;
    }

    public boolean isSensitive(String column) {
        return denyColumns.matcher(column.toUpperCase(Locale.ROOT)).matches();
    }

    /** Có cột đó không — tên sai định dạng hoặc cột nhạy cảm cũng trả false thay vì ném (nhánh "tuỳ chọn"). */
    public boolean hasColumn(String table, String name) {
        try {
            column(table, name);
            return true;
        } catch (FeedConfigException e) {
            return false;
        }
    }

    /** Cột (và kiểu) của bảng, ĐÃ LOẠI cột nhạy cảm — nguồn duy nhất cho mọi danh sách cột trả ra ngoài. */
    public Map<String, String> columns(String table) {
        Map<String, String> visible = new LinkedHashMap<>();
        catalog.columns(table(table)).forEach((c, type) -> {
            if (!isSensitive(c)) {
                visible.put(c, type);
            }
        });
        return visible;
    }

    /** Cột hệ thống ({@link #SYSTEM_COLUMNS}) mà bảng thực sự có và không bị chặn. */
    public List<String> systemColumns(String table) {
        Map<String, String> cols = columns(table);
        return SYSTEM_COLUMNS.stream().filter(cols::containsKey).toList();
    }

    /** Khoá chính một cột của bảng; bảng không có/khoá ghép ⇒ lỗi. */
    public String primaryKey(String table) {
        String ident = table(table);
        return catalog.primaryKey(ident)
                .orElseThrow(() -> new FeedConfigException("feedConfig.validation.table.noPrimaryKey", ident));
    }

    private static String identifier(String raw, String errorKey) {
        String ident = raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
        if (!IDENTIFIER.matcher(ident).matches()) {
            throw new FeedConfigException(errorKey, raw);
        }
        return ident;
    }
}
