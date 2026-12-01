package com.fis.datapermission.sql;

import lombok.extern.slf4j.Slf4j;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.NotExpression;
import net.sf.jsqlparser.expression.operators.conditional.AndExpression;
import net.sf.jsqlparser.expression.operators.relational.ExistsExpression;
import net.sf.jsqlparser.expression.operators.relational.InExpression;
import net.sf.jsqlparser.expression.operators.relational.ParenthesedExpressionList;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.schema.Table;
import net.sf.jsqlparser.statement.select.FromItem;
import net.sf.jsqlparser.statement.select.Join;
import net.sf.jsqlparser.statement.select.ParenthesedSelect;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.Select;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Chèn mệnh đề WHERE row-level vào cây SQL đã parse, ĐỆ QUY khắp cây {@link Select}.
 *
 * <p><b>Quy tắc chèn ở đâu</b> — không theo clause mà theo chiều tác động: chỉ chèn khi phép chèn
 * làm tập kết quả HẸP lại (an toàn, không bao giờ lộ thêm dòng). Nếu chèn làm RỘNG ra thì bỏ + WARN.
 * Chỉ tính chẵn/lẻ của {@code NOT} (polarity) làm đảo chiều: {@code AND}/{@code OR} không đảo, nhưng
 * {@code NOT (A OR B)} đảo cho cả B — nên polarity phải đếm dọc đường đi từ gốc, không xét cục bộ.
 *
 * <ul>
 *   <li>FROM/JOIN (inner), derived table, UNION, CTE, {@code IN (SELECT…)}, {@code EXISTS(…)},
 *       subquery vô hướng ở SELECT-list → <b>chèn</b></li>
 *   <li>{@code NOT EXISTS}, {@code NOT IN}, dưới {@code NOT} lẻ lần → <b>bỏ + WARN</b>
 *       (chèn vào sẽ làm dòng đáng lẽ bị loại lại hiện ra)</li>
 *   <li>Bảng ở nhánh phải outer join → chèn vào <b>ON</b> (không vào WHERE) + WARN: nếu query dùng
 *       kiểu anti-join ({@code WHERE right.col IS NULL}) thì kết quả vẫn rộng ra, cần người soát</li>
 *   <li>{@code CONNECT BY} → không chèn (chèn sẽ cắt nhánh, mất cả cây con hợp lệ)</li>
 * </ul>
 *
 * <p>Kiểu biểu thức không nằm trong danh sách xử lý thì KHÔNG đi vào — subquery nằm sâu trong biểu
 * thức lạ sẽ không được chèn (fail-open, đúng triết lý fail-safe của module).
 *
 * @author system
 */
@Slf4j
public final class ScopeInjector {

    private final ScopeFragmentSupplier supplier;
    /** Tên CTE gặp trên đường đi — che tên bảng thật, không được coi là nguồn dòng. */
    private final Set<String> cteNames = new HashSet<>();
    private boolean modified;

    public ScopeInjector(ScopeFragmentSupplier supplier) {
        this.supplier = supplier;
    }

    /** @return true nếu có ít nhất 1 mệnh đề được chèn vào cây */
    public boolean inject(Select select) {
        modified = false;
        cteNames.clear();
        walkSelect(select, true);
        return modified;
    }

    // ------------------------------------------------------------------ Select

    private void walkSelect(Select select, boolean positive) {
        if (select == null) {
            return;
        }
        if (select instanceof ParenthesedSelect ps) {
            walkSelect(ps.getSelect(), positive);
            return;
        }
        if (select instanceof net.sf.jsqlparser.statement.select.SetOperationList sol) {
            walkSetOperation(sol, positive);
            return;
        }
        if (select instanceof PlainSelect plain) {
            walkPlainSelect(plain, positive);
        }
    }

    /**
     * UNION/INTERSECT giữ polarity; nhánh SAU {@code MINUS}/{@code EXCEPT} bị đảo
     * (Q1 MINUS Q2: Q2 hẹp lại ⇒ kết quả rộng ra).
     */
    private void walkSetOperation(net.sf.jsqlparser.statement.select.SetOperationList sol, boolean positive) {
        List<Select> selects = sol.getSelects();
        if (selects == null) {
            return;
        }
        for (int i = 0; i < selects.size(); i++) {
            boolean branchPositive = positive;
            if (i > 0 && isSubtractive(sol, i - 1)) {
                branchPositive = !positive;
            }
            walkSelect(selects.get(i), branchPositive);
        }
    }

    private boolean isSubtractive(net.sf.jsqlparser.statement.select.SetOperationList sol, int opIndex) {
        List<?> ops = sol.getOperations();
        if (ops == null || opIndex >= ops.size() || ops.get(opIndex) == null) {
            return false;
        }
        String op = ops.get(opIndex).toString().toUpperCase();
        return op.contains("MINUS") || op.contains("EXCEPT");
    }

    private void walkPlainSelect(PlainSelect ps, boolean positive) {
        if (ps.getWithItemsList() != null) {
            ps.getWithItemsList().forEach(w -> {
                // Duyệt THÂN CTE trước rồi mới ghi nhận tên: trong thân, tên bảng thật vẫn là bảng thật.
                walkSelect(w.getSelect(), positive);
                // Ngoài thân, tên CTE CHE tên bảng thật: FROM <tên CTE> không phải nguồn dòng của bảng
                // đó. Chèn vào sẽ tham chiếu cột không tồn tại trong CTE -> ORA-00904, vỡ query.
                if (w.getAlias() != null && w.getAlias().getName() != null) {
                    cteNames.add(w.getAlias().getName().toUpperCase());
                }
            });
        }

        // Nguồn dòng: FROM + JOIN. Gom mệnh đề của các bảng chèn vào WHERE của CHÍNH PlainSelect này.
        List<String> whereFragments = new ArrayList<>();
        collectFromItem(ps.getFromItem(), ps, positive, whereFragments);
        if (ps.getJoins() != null) {
            for (Join join : ps.getJoins()) {
                collectJoin(join, ps, positive, whereFragments);
            }
        }

        // Subquery nằm trong biểu thức: WHERE / HAVING / SELECT-list
        walkExpression(ps.getWhere(), positive);
        walkExpression(ps.getHaving(), positive);
        if (ps.getSelectItems() != null) {
            ps.getSelectItems().forEach(item -> walkExpression(item.getExpression(), positive));
        }

        if (whereFragments.isEmpty()) {
            return;
        }
        if (ps.getOracleHierarchical() != null) {
            log.warn("Bỏ chèn data-scope: truy vấn có CONNECT BY (chèn WHERE sẽ cắt nhánh cây). "
                    + "Dùng DataScopeContext.currentWhere(...) để chèn tay nếu cần.");
            return;
        }
        for (String fragment : whereFragments) {
            andIntoWhere(ps, fragment);
        }
    }

    // ------------------------------------------------------------------ FROM / JOIN

    private void collectFromItem(FromItem item, PlainSelect owner, boolean positive, List<String> out) {
        if (item instanceof Table table) {
            String fragment = fragmentFor(table, positive);
            if (fragment != null) {
                out.add(fragment);
            }
            return;
        }
        if (item instanceof ParenthesedSelect derived) {
            walkSelect(derived.getSelect(), positive);
            return;
        }
        if (item instanceof net.sf.jsqlparser.statement.select.ParenthesedFromItem group) {
            collectFromItem(group.getFromItem(), owner, positive, out);
            if (group.getJoins() != null) {
                group.getJoins().forEach(j -> collectJoin(j, owner, positive, out));
            }
            return;
        }
        if (item instanceof net.sf.jsqlparser.statement.select.LateralSubSelect lateral) {
            walkSelect(lateral.getSelect(), positive);
        }
    }

    /**
     * Bảng ở nhánh phải OUTER join: chèn vào ON để giữ ngữ nghĩa outer, kèm WARN vì pattern anti-join
     * ({@code WHERE right.col IS NULL}) vẫn bị nới rộng — polarity không phát hiện được ca này.
     */
    private void collectJoin(Join join, PlainSelect owner, boolean positive, List<String> out) {
        FromItem right = join.getRightItem();
        boolean outer = join.isLeft() || join.isRight() || join.isFull() || join.isOuter();

        if (!(right instanceof Table table)) {
            if (outer) {
                log.warn("Nhánh phải OUTER JOIN là truy vấn con: mệnh đề data-scope được chèn BÊN TRONG "
                        + "nó; nếu truy vấn dùng kiểu anti-join (WHERE <alias>.<cột> IS NULL) thì kết quả "
                        + "có thể RỘNG hơn mong đợi — cần soát lại.");
            }
            collectFromItem(right, owner, positive, out);
            return;
        }
        if (!outer) {
            String innerFragment = fragmentFor(table, positive);
            if (innerFragment != null) {
                out.add(innerFragment);
            }
            return;
        }
        // JOIN ... USING (...): thêm ON vào là sinh SQL vừa ON vừa USING -> ORA-00933, vỡ query.
        // Fail-open (bỏ chèn) đúng triết lý module, hơn là làm 500.
        if (join.getUsingColumns() != null && !join.getUsingColumns().isEmpty()) {
            if (fragmentFor(table, positive) != null) {
                log.warn("Bỏ chèn data-scope cho bảng {}: OUTER JOIN dùng USING(...) nên không thêm được "
                        + "mệnh đề ON. Viết lại thành ON <đk> nếu cần lọc bảng này.", table.getName());
            }
            return;
        }
        String fragment = fragmentFor(table, positive);
        if (fragment == null) {
            return;
        }
        log.warn("Chèn data-scope vào ON của OUTER JOIN bảng {}: nếu truy vấn dùng kiểu anti-join "
                + "(WHERE {}.<cột> IS NULL) thì kết quả có thể RỘNG hơn mong đợi — cần soát lại.",
                table.getName(), qualifierOf(table));
        andIntoOn(join, fragment);
    }

    private String fragmentFor(Table table, boolean positive) {
        String name = plainName(table);
        if (name == null || cteNames.contains(name)) {
            return null;
        }
        if (!positive) {
            String probe = supplier.fragmentFor(name, qualifierOf(table));
            if (probe != null) {
                log.warn("Bỏ chèn data-scope cho bảng {} vì nằm dưới phủ định (NOT EXISTS / NOT IN / "
                        + "MINUS): chèn vào sẽ làm kết quả RỘNG ra và sai nghiệp vụ.", name);
            }
            return null;
        }
        return supplier.fragmentFor(name, qualifierOf(table));
    }

    /** Tên bảng không schema, UPPERCASE, bỏ dấu nháy kép. */
    private String plainName(Table table) {
        String name = table.getName();
        if (name == null) {
            return null;
        }
        String last = name.substring(name.lastIndexOf('.') + 1).replace("\"", "").trim();
        return last.isEmpty() ? null : last.toUpperCase();
    }

    /** Cách SQL tham chiếu cột của bảng này: alias nếu có, không thì tên bảng. */
    private String qualifierOf(Table table) {
        if (table.getAlias() != null && table.getAlias().getName() != null) {
            return table.getAlias().getName();
        }
        return table.getName();
    }

    // ------------------------------------------------------------------ Expression

    private void walkExpression(Expression expr, boolean positive) {
        if (expr == null) {
            return;
        }
        if (expr instanceof Select sub) {                       // subquery ở vị trí biểu thức
            walkSelect(sub, positive);
            return;
        }
        if (expr instanceof NotExpression not) {
            walkExpression(not.getExpression(), !positive);
            return;
        }
        if (expr instanceof net.sf.jsqlparser.expression.operators.relational.ParenthesedExpressionList<?> list) {
            list.forEach(inner -> walkExpression(inner, positive));
            return;
        }
        if (expr instanceof ExistsExpression exists) {
            walkExpression(exists.getRightExpression(), exists.isNot() != positive);
            return;
        }
        if (expr instanceof InExpression in) {
            boolean inner = in.isNot() ? !positive : positive;
            walkExpression(in.getLeftExpression(), inner);
            walkExpression(in.getRightExpression(), inner);
            return;
        }
        if (expr instanceof net.sf.jsqlparser.expression.AnyComparisonExpression cmp) {
            // ANY/SOME ≡ IN -> giữ chiều. ALL (vd "<> ALL") ≡ NOT IN -> đảo chiều.
            boolean isAll = cmp.getAnyType() == net.sf.jsqlparser.expression.AnyType.ALL;
            walkSelect(cmp.getSelect(), isAll != positive);
            return;
        }
        if (expr instanceof net.sf.jsqlparser.expression.BinaryExpression bin) {
            walkExpression(bin.getLeftExpression(), positive);
            walkExpression(bin.getRightExpression(), positive);
        }
        // Các kiểu biểu thức khác: không đi vào (fail-open có chủ ý)
    }

    // ------------------------------------------------------------------ Inject

    private void andIntoWhere(PlainSelect ps, String fragment) {
        Expression extra = parseFragment(fragment);
        if (extra == null) {
            return;
        }
        Expression current = ps.getWhere();
        ps.setWhere(current == null ? extra : and(current, extra));
        modified = true;
    }

    private void andIntoOn(Join join, String fragment) {
        Expression extra = parseFragment(fragment);
        if (extra == null) {
            return;
        }
        List<Expression> on = new ArrayList<>();
        if (join.getOnExpressions() != null) {
            on.addAll(join.getOnExpressions());
        }
        if (on.isEmpty()) {
            on.add(extra);
        } else {
            int last = on.size() - 1;
            on.set(last, and(on.get(last), extra));
        }
        join.setOnExpressions(on);
        modified = true;
    }

    /**
     * AND hai điều kiện, BỌC NGOẶC điều kiện có sẵn.
     *
     * <p>BẮT BUỘC bọc: {@code BinaryExpression.toString()} của JSqlParser in nguyên {@code left op right}
     * mà không thêm ngoặc theo độ ưu tiên. Nếu điều kiện có sẵn là {@code A OR B} thì kết quả in ra
     * {@code A OR B AND (scope)}; SQL bind AND chặt hơn OR nên thành {@code A OR (B AND scope)} —
     * <b>mọi dòng thỏa A thoát hoàn toàn khỏi phân quyền</b> (rò rỉ dữ liệu).
     */
    private Expression and(Expression current, Expression extra) {
        return new AndExpression(new ParenthesedExpressionList<>(current), extra);
    }

    /** Bọc ngoặc rồi parse để nhận cả biểu thức OR ở gốc. */
    private Expression parseFragment(String fragment) {
        try {
            return CCJSqlParserUtil.parseCondExpression("(" + fragment + ")");
        } catch (Exception e) {
            log.warn("Bỏ chèn data-scope: mệnh đề sinh ra không parse được ({}): {}", e.getMessage(), fragment);
            return null;
        }
    }
}
