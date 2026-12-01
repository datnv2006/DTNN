package com.fis.datapermission.hibernate;

import com.fis.datapermission.compile.RuleSqlCompiler;
import com.fis.datapermission.context.DataScopeContext;
import com.fis.datapermission.jdbc.SubjectBinding;
import com.fis.datapermission.model.RuleDefinition;
import com.fis.datapermission.spi.DataPermissionResolver;
import com.fis.datapermission.sql.ScopeFragmentSupplier;
import com.fis.datapermission.sql.ScopeInjector;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.select.Select;
import org.hibernate.resource.jdbc.spi.StatementInspector;
import org.springframework.beans.factory.ObjectProvider;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * StatementInspector của Hibernate — chặn MỌI câu SQL sắp chạy và chèn mệnh đề WHERE row-level.
 *
 * <p><b>Chế độ ALWAYS-ON (mặc định):</b> bảng nào có rule active (theo
 * {@link DataPermissionResolver#scopedEntities()}) thì mọi câu SELECT chạm bảng đó đều bị chèn — kể
 * cả JPA, native query, query của API viết sau này. Không cần gắn {@code @DataScope} ở đâu; bật/tắt
 * bằng dữ liệu (đổi {@code STATUS} của rule), không cần deploy.
 *
 * <p><b>Chế độ tường minh:</b> nếu {@code @DataScope} đã set {@link DataScopeContext} thì scope đó
 * THẮNG (giữ tương thích cho service đang dùng annotation).
 *
 * <p>3 lớp đường tắt để không trả giá parse trên mọi statement:
 * bypass → {@code scopedEntities()} rỗng → sàng {@code contains} trước khi parse.
 *
 * <p>Fail-safe tuyệt đối: mọi lỗi parse / không khớp bảng → trả NGUYÊN SQL gốc (không chèn, không vỡ
 * truy vấn). Giới hạn đã biết: chỉ xử lý {@link Select} (UPDATE/DELETE không lọc); {@code CONNECT BY}
 * không chèn tự động; hàm PL/SQL truy vấn bên trong thì inspector không thấy.
 *
 * @author system
 */
@Slf4j
@RequiredArgsConstructor
public class DataPermissionStatementInspector implements StatementInspector {

    private final transient ObjectProvider<DataPermissionResolver> resolverProvider;

    @Override
    public String inspect(String sql) {
        if (sql == null || sql.isBlank() || DataScopeContext.isBypassed()) {
            return sql;
        }
        DataScopeContext.Scope explicit = DataScopeContext.get();
        if (explicit != null) {
            return rewrite(sql, (table, qualifier) ->
                    table.equalsIgnoreCase(explicit.table()) ? explicit.whereFragment() : null);
        }
        return rewriteAlwaysOn(sql);
    }

    private String rewriteAlwaysOn(String sql) {
        DataPermissionResolver resolver = resolverProvider.getIfAvailable();
        if (resolver == null) {
            return sql;
        }
        Set<String> scoped;
        try {
            scoped = resolver.scopedEntities();
        } catch (Exception e) {
            log.warn("Không lấy được danh sách bảng cần phân quyền (bỏ enforce): {}", e.getMessage());
            return sql;
        }
        if (scoped == null || scoped.isEmpty()) {
            return sql;                     // chưa cấu hình rule nào -> 0 chi phí
        }
        String upper = sql.toUpperCase();
        if (scoped.stream().noneMatch(table -> mentionsTable(upper, table))) {
            return sql;                     // sàng nhanh trước khi parse (parse JSqlParser đắt)
        }

        Map<String, List<RuleDefinition>> perTable = new HashMap<>();
        String subject = subjectQuietly(resolver);
        // Bind user qua CLIENT_IDENTIFIER của phiên (một văn bản SQL cho mọi user) khi DataSource đã bọc SubjectBinding
        String subjectExpr = SubjectBinding.enabled() ? SubjectBinding.SUBJECT_EXPR : null;
        return rewrite(sql, (table, qualifier) -> {
            if (!scoped.contains(table)) {
                return null;
            }
            List<RuleDefinition> rules = perTable.computeIfAbsent(table, t -> resolveQuietly(resolver, t));
            return rules.isEmpty() ? null : RuleSqlCompiler.compile(rules, qualifier, subject, subjectExpr);
        });
    }

    /**
     * {@code upper} (SQL đã in hoa) nhắc tới bảng {@code table} như MỘT định danh trọn vẹn — không tính chuỗi con của
     * định danh khác: {@code DOC_HEADER} không khớp {@code DOC_HEADER_ID}, {@code WAREHOUSE} không khớp {@code WAREHOUSE_ID}.
     * Chèn điều kiện chỉ áp cho bảng xuất hiện như tên bảng nên sàng này không bỏ sót câu nào trước đây được chèn, mà bớt
     * được phần lớn lượt parse JSqlParser vô ích (vd mọi câu đọc DOC_ATTR theo {@code doc_header_id}).
     */
    static boolean mentionsTable(String upper, String table) {
        if (table == null || table.isEmpty()) {
            return false;
        }
        String name = table.toUpperCase();
        int from = 0;
        while (true) {
            int at = upper.indexOf(name, from);
            if (at < 0) {
                return false;
            }
            int end = at + name.length();
            if ((at == 0 || !identifierPart(upper.charAt(at - 1)))
                    && (end >= upper.length() || !identifierPart(upper.charAt(end)))) {
                return true;
            }
            from = at + 1;
        }
    }

    /** Ký tự có thể nằm trong định danh Oracle không nháy. */
    private static boolean identifierPart(char c) {
        return Character.isLetterOrDigit(c) || c == '_' || c == '$' || c == '#';
    }

    /** User hiện tại cho toán tử theo user; lỗi -> null (các điều kiện đó bị bỏ, fail-open). */
    private String subjectQuietly(DataPermissionResolver resolver) {
        try {
            return resolver.currentSubject();
        } catch (Exception e) {
            log.warn("Không lấy được user hiện tại cho data scope: {}", e.getMessage());
            return null;
        }
    }

    /** Resolve rule của user hiện tại; lỗi -> rỗng (fail-open). Bọc bypass để KHÔNG đệ quy qua inspector. */
    private List<RuleDefinition> resolveQuietly(DataPermissionResolver resolver, String table) {
        try {
            List<RuleDefinition> rules = DataScopeContext.runUnscoped(
                    () -> resolver.resolveForCurrentUser(table));
            return rules == null ? List.of() : rules;
        } catch (Exception e) {
            log.warn("Resolve rule phân quyền cho bảng {} lỗi (bỏ enforce): {}", table, e.getMessage());
            return List.of();
        }
    }

    private String rewrite(String sql, ScopeFragmentSupplier supplier) {
        try {
            Statement stmt = CCJSqlParserUtil.parse(sql);
            if (!(stmt instanceof Select select)) {
                return sql;                 // UPDATE/DELETE/INSERT: chưa lọc (xem R13 trong plan)
            }
            if (!new ScopeInjector(supplier).inject(select)) {
                return sql;
            }
            String rewritten = select.toString();
            log.debug("Data scope injected: {}", rewritten);
            return rewritten;
        } catch (Exception e) {
            String reason = firstLine(e);
            String source = DataScopeContext.sourceLabel();
            if (source != null) {
                // Câu SQL nguồn cấu hình chạy KHÔNG lọc quyền dữ liệu (fail-open) — log đủ để tìm và sửa cú pháp câu đó
                log.warn("Bỏ qua chèn phân quyền dữ liệu — câu SQL nguồn [{}] không phân tích được, chạy KHÔNG lọc: {}",
                        source, reason);
            } else {
                log.warn("Bỏ qua chèn data scope (parse SQL lỗi): {}", reason);
            }
            return sql;
        }
    }

    /** Dòng đầu thông báo lỗi, cắt 300 ký tự — không đưa cả câu SQL / danh sách token mong đợi vào log. */
    static String firstLine(Exception e) {
        String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        int nl = msg.indexOf('\n');
        String line = (nl < 0 ? msg : msg.substring(0, nl)).trim();
        return line.length() > 300 ? line.substring(0, 300) + "…" : line;
    }
}
