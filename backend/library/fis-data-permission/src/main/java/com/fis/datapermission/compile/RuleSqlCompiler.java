package com.fis.datapermission.compile;

import com.fis.datapermission.jdbc.SubjectBinding;
import com.fis.datapermission.model.RuleDefinition;
import com.fis.datapermission.model.RuleNode;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Biên dịch danh sách {@link RuleDefinition} thành MỘT mệnh đề WHERE (chuỗi SQL) để chèn vào query.
 * Nhiều rule (hiệu lực của user) hợp bằng OR (thấy dòng khớp BẤT KỲ rule nào).
 * Trong 1 rule, các điều kiện gộp theo combinator (and/or).
 *
 * <p><b>Qualifier cột:</b> {@link #compile(List, String)} nhận alias/tên bảng và prefix cho mọi
 * {@code field} chưa có dấu chấm — bắt buộc khi chèn vào SQL có JOIN, nếu không sẽ ORA-00918
 * (column ambiguously defined) với các cột trùng tên như CREATED_BY / STATUS / GOODS_ID.
 * {@code field} đã tự ghi dạng {@code PLAN.CREATED_BY} thì giữ nguyên.
 *
 * <p>An toàn giá trị: số để nguyên; chuỗi bọc nháy đơn + escape; danh sách (in/notIn/intree) tách CSV.
 * Chỉ hỗ trợ tập toán tử "scope/so sánh/LIKE" — điều kiện ngoài khả năng dịch bị BỎ (fail-safe,
 * không chèn) kèm log WARN để phát hiện rule khai sai.
 * intree ở MVP xử lý như IN (chưa mở rộng cây con — người khai phải liệt kê đủ id).
 *
 * <p><b>{@value #OP_PERMITTED_WAREHOUSE}</b> (không cần value): cột kho thuộc các kho USER HIỆN TẠI được
 * gán ở {@code WAREHOUSE_PERMISSION} (Xem hoặc Tác động) <b>và mọi kho con</b> của chúng — gán ở Cục là
 * thấy toàn Cục. User lấy từ token (tham số {@code subject}), KHÔNG lấy từ JSON rule. Chưa gán kho nào
 * thì subquery rỗng ⇒ không thấy dòng nào.
 *
 * @author system
 */
@Slf4j
public final class RuleSqlCompiler {

    /**
     * Tên cột, tùy chọn có tiền tố bảng/alias: {@code CREATED_BY} hoặc {@code PLAN.CREATED_BY}.
     * Siết chặt hơn "chỉ gồm chữ/số/_/." — dạng lỏng đó cho qua cả {@code "."}, {@code "1"},
     * {@code "A."} và sinh ra chuỗi như {@code ". = 'x'"}; khi đó cả mệnh đề của bảng bị bỏ vì
     * không parse được (mất lọc TOÀN BỘ bảng, nặng hơn nhiều so với bỏ 1 điều kiện).
     */
    private static final Pattern SAFE_IDENTIFIER =
            Pattern.compile("^[A-Za-z]\\w*(\\.[A-Za-z]\\w*)?$");

    private static final String SQL_LIKE = " LIKE ";

    /** {@link RuleNode#getValueType()} của cột DATE/TIMESTAMP. */
    public static final String VALUE_TYPE_DATE = "date";

    /** Chỉ nhận đúng yyyy-MM-dd — giá trị nằm trong literal SQL nên không cho ký tự nào khác. */
    private static final Pattern ISO_DATE = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}$");

    /** {@code dataPermissionScope = "optional"}: rule cho phép thấy tất cả. */
    private static final String SCOPE_OPTIONAL = "optional";

    /** Toán tử "thuộc kho được phân quyền (kể cả kho con)" — xem javadoc lớp. */
    public static final String OP_PERMITTED_WAREHOUSE = "inPermittedWarehouse";
    /** Kho được xem, kho con và các nút tổ tiên để dựng cây; không mở sang nhánh anh em. */
    public static final String OP_PERMITTED_WAREHOUSE_TREE = "inPermittedWarehouseTree";
    /** Membership in a configured relation exposing USER_ID and a record-key column. */
    public static final String OP_USER_SCOPE = "inUserScope";
    /** Giá trị inUserScope: BẢNG.CỘT — chỉ định danh, không nhận SQL. */
    private static final Pattern USER_SCOPE_REFERENCE = Pattern.compile("^[A-Za-z]\\w*\\.[A-Za-z]\\w*$");

    /**
     * Cây kho xuất phát từ các nút user được gán; {@code %s} = USER_ID đã escape.
     * Alias DPW/DPP riêng để không trùng alias Hibernate của câu đích. Cùng điều kiện "Xem" với
     * {@code WarehousePermissionService} (category-service): CAN_EDIT=1 cũng tính là được xem.
     */
    private static final String PERMITTED_WAREHOUSE_SUBQUERY =
            "SELECT DPW.WAREHOUSE_ID FROM WAREHOUSE DPW"
            + " START WITH DPW.WAREHOUSE_ID IN (SELECT DPP.WAREHOUSE_ID FROM WAREHOUSE_PERMISSION DPP"
            + " WHERE DPP.USER_ID = %s AND DPP.STATUS = 1 AND (DPP.CAN_VIEW = 1 OR DPP.CAN_EDIT = 1))"
            + " CONNECT BY PRIOR DPW.WAREHOUSE_ID = DPW.PARENT_ID";

    private RuleSqlCompiler() {
    }

    /** Ghép nhiều rule bằng OR, cột KHÔNG prefix. Trả null nếu không có điều kiện dịch được. */
    public static String compile(List<RuleDefinition> rules) {
        return compile(rules, null);
    }

    /** Như {@link #compile(List, String, String)} nhưng không biết user hiện tại. */
    public static String compile(List<RuleDefinition> rules, String qualifier) {
        return compile(rules, qualifier, null);
    }

    /**
     * Ghép nhiều rule bằng OR, prefix mọi cột trần bằng {@code qualifier} (alias hoặc tên bảng).
     *
     * @param qualifier alias/tên bảng trong SQL đích; null/rỗng = không prefix
     * @param subject   user hiện tại (Keycloak sub) cho toán tử theo user; null = bỏ các điều kiện đó
     * @return mệnh đề WHERE, hoặc null nếu không có điều kiện nào dịch được
     */
    public static String compile(List<RuleDefinition> rules, String qualifier, String subject) {
        return compile(rules, qualifier, subject, null);
    }

    /**
     * Như {@link #compile(List, String, String)}; {@code subjectExpr} khác rỗng thì toán tử theo user so cột với biểu thức
     * này (vd {@code SYS_CONTEXT('USERENV', 'CLIENT_IDENTIFIER')} — xem {@code SubjectBinding}) thay vì literal
     * {@code subject} ⇒ một văn bản SQL cho mọi user. {@code subject} vẫn bắt buộc: không có user thì điều kiện bị bỏ /
     * {@code 1 = 0} như cũ.
     */
    public static String compile(List<RuleDefinition> rules, String qualifier, String subject, String subjectExpr) {
        if (rules == null || rules.isEmpty()) {
            return null;
        }
        String prefix = (qualifier == null || qualifier.isBlank()) ? "" : qualifier.trim() + ".";
        List<String> parts = new ArrayList<>();
        for (RuleDefinition rule : rules) {
            // Rule "optional" = được thấy tất cả. Vì nhiều rule hợp bằng OR, nó phải sinh 1 = 1 để
            // trùm các rule thắt khác; bỏ qua (trả null) sẽ khiến user thấy ÍT hơn quyền được cấp.
            if (SCOPE_OPTIONAL.equalsIgnoreCase(rule.getDataPermissionScope())) {
                return "1 = 1";
            }
            String sql = compileGroup(rule.getCombinator(), rule.getRules(), prefix, subject, subjectExpr);
            if (sql != null && !sql.isBlank()) {
                parts.add("(" + sql + ")");
            }
        }
        if (parts.isEmpty()) {
            return null;
        }
        return String.join(" OR ", parts);
    }

    private static String compileGroup(String combinator, List<RuleNode> nodes, String prefix, String subject,
                                       String subjectExpr) {
        if (nodes == null || nodes.isEmpty()) {
            return null;
        }
        String joiner = "or".equalsIgnoreCase(combinator) ? " OR " : " AND ";
        List<String> parts = new ArrayList<>();
        for (RuleNode node : nodes) {
            String sql = node.isGroup()
                    ? compileGroup(node.getCombinator(), node.getRules(), prefix, subject, subjectExpr)
                    : compileCondition(node, prefix, subject, subjectExpr);
            if (sql != null && !sql.isBlank()) {
                parts.add(node.isGroup() ? "(" + sql + ")" : sql);
            }
        }
        return parts.isEmpty() ? null : String.join(joiner, parts);
    }

    /** Điều kiện chỉ biên dịch được khi field là tên cột an toàn và có operator; ngược lại ghi log bỏ qua. */
    private static boolean isCompilable(String field, String op) {
        if (field == null || field.isBlank()) {
            drop(field, op, "field rỗng");
            return false;
        }
        if (!SAFE_IDENTIFIER.matcher(field).matches()) {
            drop(field, op, "field không phải tên cột hợp lệ (chỉ cho phép chữ, số, _ và .)");
            return false;
        }
        if (op == null || op.isBlank()) {
            drop(field, op, "thiếu operator");
            return false;
        }
        return true;
    }

    private static String compileCondition(RuleNode node, String prefix, String subject, String subjectExpr) {
        String field = node.getField();
        String op = node.getOperator();
        Object value = node.getValue();
        if (!isCompilable(field, op)) {
            return null;
        }
        String col = qualify(field, prefix);
        String raw = value == null ? "" : String.valueOf(value);
        if (VALUE_TYPE_DATE.equals(node.getValueType()) && !"isNull".equals(op) && !"isNotNull".equals(op)) {
            return compileDate(col, field, op, raw.trim());
        }

        switch (op) {
            case OP_USER_SCOPE -> {
                // Only an identifier pair is accepted, never SQL or a caller-supplied subject.
                if (!USER_SCOPE_REFERENCE.matcher(raw).matches() || subject == null || subject.isBlank()) {
                    return "1 = 0";
                }
                String reference = raw.toUpperCase(Locale.ROOT);
                int dot = reference.indexOf('.');
                String scopeSet = "SELECT DPS." + reference.substring(dot + 1) + " FROM " + reference.substring(0, dot)
                        + " DPS WHERE DPS.USER_ID = " + subjectValue(subject, subjectExpr);
                return inList(col, false, cachedScopeSet(scopeSet, reference.substring(dot + 1), subjectExpr));
            }
            case "=", "!=", "<>", ">", ">=", "<", "<=" -> {
                String sqlOp = "!=".equals(op) ? "<>" : op;
                return col + " " + sqlOp + " " + formatScalar(value);
            }
            case "contains" -> {
                return col + SQL_LIKE + quote("%" + raw + "%");
            }
            case "beginsWith" -> {
                return col + SQL_LIKE + quote(raw + "%");
            }
            case "endsWith" -> {
                return col + SQL_LIKE + quote("%" + raw);
            }
            case "in", "intree" -> {
                return compileList(col, field, op, value, false);
            }
            case "notIn" -> {
                return compileList(col, field, op, value, true);
            }
            case "isNull" -> {
                return col + " IS NULL";
            }
            case "isNotNull" -> {
                return col + " IS NOT NULL";
            }
            case OP_PERMITTED_WAREHOUSE, OP_PERMITTED_WAREHOUSE_TREE -> {
                // Không có user (job nền, tiến trình hệ thống) thì bỏ điều kiện như mọi điều kiện không
                // dịch được — DEBUG chứ không WARN vì job nền chạm bảng này thường xuyên.
                if (subject == null || subject.isBlank()) {
                    log.debug("Bỏ điều kiện {} trên {}: không xác định được user hiện tại", op, field);
                    return null;
                }
                String descendants = PERMITTED_WAREHOUSE_SUBQUERY.formatted(subjectValue(subject, subjectExpr));
                if (OP_PERMITTED_WAREHOUSE_TREE.equals(op)) {
                    return col + " IN (SELECT DPA.WAREHOUSE_ID FROM WAREHOUSE DPA START WITH DPA.WAREHOUSE_ID IN ("
                            + descendants + ") CONNECT BY NOCYCLE PRIOR DPA.PARENT_ID = DPA.WAREHOUSE_ID)";
                }
                return col + " IN (" + descendants + ")";
            }
            default -> {
                drop(field, op, "toán tử không được hỗ trợ");
                return null;
            }
        }
    }

    /**
     * Tập phạm vi của {@code inUserScope}: khi bind user và bật {@link SubjectBinding#scopeResultCache()} thì đọc qua view
     * nội tuyến {@code RESULT_CACHE}, còn lại giữ câu cũ. Đo 02/11 (DEV): gợi ý đặt thẳng trong IN bị Oracle bỏ qua khi
     * unnest; khối đệm chỉ được LƯU khi bị đọc hết — câu dừng sớm (đọc theo id, {@code ROWNUM = 1}, NL SEMI) không bao giờ
     * trúng đệm và đắt hơn câu thường ⇒ thêm {@code GROUP BY} ngoài khối đệm để buộc đọc hết (trúng đệm ở mọi dạng đã đo:
     * 0,07–0,27 s → 0,001–0,005 s). Phiên có thay đổi chưa commit trên bảng phụ thuộc thì Oracle tự bỏ qua đệm.
     */
    private static String cachedScopeSet(String scopeSet, String column, String subjectExpr) {
        if (subjectExpr == null || subjectExpr.isBlank() || !SubjectBinding.scopeResultCache()) {
            return scopeSet;
        }
        return "SELECT DPS." + column + " FROM (SELECT /*+ RESULT_CACHE */ " + scopeSet.substring("SELECT ".length())
                + ") DPS GROUP BY DPS." + column;
    }

    /** Vế user của toán tử theo user: biểu thức bind (nếu bật) hoặc literal đã escape. */
    private static String subjectValue(String subject, String subjectExpr) {
        return subjectExpr == null || subjectExpr.isBlank() ? quote(subject.trim()) : subjectExpr;
    }

    /** {@code col IN (...)} / {@code col NOT IN (...)}; danh sách rỗng thì bỏ điều kiện (tránh sinh {@code IN ()} lỗi cú pháp). */
    private static String compileList(String col, String field, String op, Object value, boolean negate) {
        String list = formatList(value);
        if (list == null) {
            drop(field, op, "danh sách giá trị rỗng");
            return null;
        }
        return inList(col, negate, list);
    }

    /** {@code col [NOT] IN (list)} — điểm duy nhất dựng cú pháp IN. */
    private static String inList(String col, boolean negate, String list) {
        return col + (negate ? " NOT" : "") + " IN (" + list + ")";
    }

    /**
     * So cột ngày theo CẢ NGÀY: literal {@code DATE 'yyyy-MM-dd'} không phụ thuộc NLS_DATE_FORMAT, và so khoảng
     * [d, d + 1) để cột có giờ vẫn khớp mà không bọc TRUNC(cột) (giữ được index).
     */
    private static String compileDate(String col, String field, String op, String raw) {
        if (!ISO_DATE.matcher(raw).matches()) {
            drop(field, op, "giá trị ngày không đúng định dạng yyyy-MM-dd");
            return null;
        }
        String day = "DATE '" + raw + "'";
        String nextDay = day + " + 1";
        return switch (op) {
            case "=" -> "(" + col + " >= " + day + " AND " + col + " < " + nextDay + ")";
            case "!=", "<>" -> "(" + col + " < " + day + " OR " + col + " >= " + nextDay + ")";
            case ">" -> col + " >= " + nextDay;
            case ">=" -> col + " >= " + day;
            case "<" -> col + " < " + day;
            case "<=" -> col + " < " + nextDay;
            default -> {
                drop(field, op, "toán tử không dùng được cho cột ngày");
                yield null;
            }
        };
    }

    /** Prefix cột trần bằng alias/tên bảng; field đã có dấu chấm thì giữ nguyên. */
    private static String qualify(String field, String prefix) {
        String upper = field.toUpperCase();
        return field.indexOf('.') >= 0 ? upper : prefix + upper;
    }

    /**
     * Log điều kiện bị bỏ. Rule khai sai KHÔNG làm vỡ query nhưng cũng KHÔNG giới hạn dữ liệu
     * (fail-open) — log là cách duy nhất để người quản trị biết rule của mình không có tác dụng.
     */
    private static void drop(String field, String operator, String reason) {
        log.warn("Bỏ điều kiện data-scope: field={} operator={} — {}. Rule sẽ KHÔNG giới hạn theo điều kiện này.",
                field, operator, reason);
    }

    /**
     * Chỉ để nguyên (không nháy) khi giá trị là SỐ THẬT trong JSON ({@link Number}).
     *
     * <p>Chuỗi "trông giống số" vẫn được bọc nháy — CỐ Ý. Nếu để nguyên thì rule
     * {@code DOC_NO = "2026"} trên cột VARCHAR2 sinh ra {@code DOC_NO = 2026}, Oracle phải
     * to_number() từng dòng và ném <b>ORA-01722</b> ngay khi gặp dòng có mã không thuần số —
     * làm vỡ mọi query chạm bảng đó. Chiều ngược lại an toàn: so cột NUMBER với {@code '10'}
     * thì Oracle tự đổi literal sang số, vẫn dùng được index.
     */
    private static String formatScalar(Object value) {
        if (value instanceof Number number) {
            return number.toString();
        }
        return quote(value == null ? "" : String.valueOf(value));
    }

    /**
     * Danh sách giá trị -> chuỗi cho IN (...); null nếu rỗng.
     * Nhận cả JSON array ({@link Iterable}) và CSV dạng chuỗi.
     */
    private static String formatList(Object value) {
        if (value == null) {
            return null;
        }
        List<String> items = new ArrayList<>();
        if (value instanceof Iterable<?> iterable) {
            for (Object item : iterable) {
                if (item != null && !String.valueOf(item).isBlank()) {
                    items.add(formatScalar(item));
                }
            }
        } else {
            for (String part : String.valueOf(value).split(",")) {
                String v = part.trim();
                if (!v.isEmpty()) {
                    items.add(formatScalar(v));
                }
            }
        }
        return items.isEmpty() ? null : String.join(", ", items);
    }

    /** Bọc nháy đơn + escape để tránh SQL injection với chuỗi. */
    private static String quote(String s) {
        return "'" + s.replace("'", "''") + "'";
    }
}
