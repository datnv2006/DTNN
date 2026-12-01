package com.fis.datapermission.sql;

import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.select.Select;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.HashSet;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Test {@link ScopeInjector} — chèn mệnh đề WHERE row-level vào cây SQL.
 *
 * <p>Trọng tâm là quy tắc "chèn ở đâu": chỉ chèn khi phép chèn làm kết quả HẸP lại.
 * Dưới phủ định ({@code NOT EXISTS} / {@code NOT IN} / nhánh phải {@code MINUS}) thì chèn sẽ làm
 * kết quả RỘNG ra — vừa sai nghiệp vụ vừa lộ dòng đáng lẽ bị loại — nên phải BỎ.
 */
class ScopeInjectorTest {

    /** Ghi lại các bảng được hỏi mệnh đề, và cấp mệnh đề cho bảng trong tập scoped. */
    private static final class RecordingSupplier implements ScopeFragmentSupplier {
        private final Set<String> scoped;
        private final Set<String> asked = new HashSet<>();

        RecordingSupplier(String... tables) {
            this.scoped = Set.of(tables);
        }

        @Override
        public String fragmentFor(String tableName, String qualifier) {
            asked.add(tableName);
            return scoped.contains(tableName) ? qualifier + ".CREATED_BY = 'u1'" : null;
        }
    }

    private static String inject(String sql, ScopeFragmentSupplier supplier) {
        try {
            Statement stmt = CCJSqlParserUtil.parse(sql);
            Select select = (Select) stmt;
            return new ScopeInjector(supplier).inject(select) ? select.toString() : sql;
        } catch (Exception e) {
            throw new IllegalStateException("SQL không parse được: " + sql, e);
        }
    }

    private static String inject(String sql, String... scopedTables) {
        return inject(sql, new RecordingSupplier(scopedTables));
    }

    @Nested
    @DisplayName("Nguồn dòng — FROM / JOIN")
    class RowSources {

        @Test
        @DisplayName("SELECT đơn: chèn vào WHERE, cột prefix bằng tên bảng khi không có alias")
        void singleTable() {
            assertThat(inject("SELECT * FROM PLAN", "PLAN"))
                    .isEqualTo("SELECT * FROM PLAN WHERE (PLAN.CREATED_BY = 'u1')");
        }

        @Test
        @DisplayName("Có alias: cột prefix bằng ALIAS (Hibernate sinh p1_0) — khử ORA-00918")
        void usesAlias() {
            assertThat(inject("SELECT * FROM PLAN p1_0 WHERE p1_0.STATUS = 1", "PLAN"))
                    .isEqualTo("SELECT * FROM PLAN p1_0 WHERE (p1_0.STATUS = 1) AND (p1_0.CREATED_BY = 'u1')");
        }

        @Test
        @DisplayName("Bảng không có rule: SQL nguyên vẹn")
        void unscopedTableUntouched() {
            String sql = "SELECT * FROM GOODS g";
            assertThat(inject(sql, "PLAN")).isEqualTo(sql);
        }

        @Test
        @DisplayName("JOIN 2 bảng CÙNG có rule: chèn CẢ HAI, mỗi mệnh đề dùng alias của bên mình")
        void bothJoinedTablesScoped() {
            String out = inject("SELECT * FROM PLAN p JOIN WAREHOUSE w ON p.WAREHOUSE_ID = w.ID",
                    "PLAN", "WAREHOUSE");
            assertThat(out).contains("(p.CREATED_BY = 'u1')").contains("(w.CREATED_BY = 'u1')");
        }

        @Test
        @DisplayName("JOIN với bảng cùng tên cột: cột chèn luôn có prefix nên SQL không nhập nhằng")
        void qualifiesToAvoidAmbiguity() {
            String out = inject("SELECT * FROM PLAN p JOIN PROJECT pr ON p.PROJECT_ID = pr.ID", "PLAN");
            assertThat(out).contains("p.CREATED_BY").doesNotContain(" CREATED_BY = 'u1'");
        }

        @Test
        @DisplayName("Bảng có schema prefix: khớp theo tên bảng cuối")
        void schemaQualifiedTable() {
            assertThat(inject("SELECT * FROM DTNN_BUSINESS.PLAN p", "PLAN"))
                    .contains("p.CREATED_BY = 'u1'");
        }

        @Test
        @DisplayName("COUNT query cũng bị chèn (để totalElements khớp content)")
        void countQuery() {
            assertThat(inject("SELECT COUNT(*) FROM PLAN p WHERE p.STATUS = 1", "PLAN"))
                    .isEqualTo("SELECT COUNT(*) FROM PLAN p WHERE (p.STATUS = 1) AND (p.CREATED_BY = 'u1')");
        }
    }

    @Nested
    @DisplayName("Đệ quy xuống nguồn dòng lồng nhau")
    class Recursion {

        @Test
        @DisplayName("Derived table: chèn vào TẦNG TRONG, không phải tầng ngoài")
        void derivedTable() {
            String out = inject("SELECT t.* FROM (SELECT ID FROM WAREHOUSE) t", "WAREHOUSE");
            assertThat(out).isEqualTo(
                    "SELECT t.* FROM (SELECT ID FROM WAREHOUSE WHERE (WAREHOUSE.CREATED_BY = 'u1')) t");
        }

        @Test
        @DisplayName("Derived table lồng 2 tầng (kiểu native query của searchNative)")
        void nestedDerivedTables() {
            String out = inject("""
                    SELECT * FROM (
                      SELECT t.* FROM (
                        SELECT pp.* FROM PROCUREMENT_PLAN pp JOIN PROJECT p ON pp.PROJECT_ID = p.ID
                        WHERE pp.ADJUST_STATUS = 0
                      ) t
                    ) result_table
                    """, "PROCUREMENT_PLAN");
            assertThat(out).contains("(pp.ADJUST_STATUS = 0) AND (pp.CREATED_BY = 'u1')");
            // chỉ chèn 1 lần, ở tầng trong cùng
            assertThat(out.split("CREATED_BY", -1)).hasSize(2);
        }

        @Test
        @DisplayName("UNION ALL: chèn vào CẢ HAI nhánh")
        void unionBothBranches() {
            String out = inject("SELECT ID FROM PLAN p1 UNION ALL SELECT ID FROM PLAN p2", "PLAN");
            assertThat(out).contains("p1.CREATED_BY = 'u1'").contains("p2.CREATED_BY = 'u1'");
        }

        @Test
        @DisplayName("CTE: chèn trong thân WITH")
        void cte() {
            String out = inject("WITH x AS (SELECT ID FROM PLAN p) SELECT * FROM x", "PLAN");
            assertThat(out).contains("p.CREATED_BY = 'u1'");
        }
    }

    @Nested
    @DisplayName("Polarity — chèn khi làm HẸP, bỏ khi làm RỘNG")
    class Polarity {

        static Stream<Arguments> injectedCases() {
            return Stream.of(
                    Arguments.of("IN (SELECT …): CHÈN — tập IN hẹp lại nên kết quả hẹp lại",
                            "SELECT * FROM PLAN p WHERE p.WAREHOUSE_ID IN (SELECT w.ID FROM WAREHOUSE w)"),
                    Arguments.of("EXISTS (SELECT …): CHÈN",
                            "SELECT * FROM PLAN p WHERE EXISTS (SELECT 1 FROM WAREHOUSE w WHERE w.ID = p.WAREHOUSE_ID)"),
                    Arguments.of("Subquery vô hướng ở SELECT-list: CHÈN — để số đếm khớp dữ liệu user thấy",
                            "SELECT p.ID, (SELECT COUNT(1) FROM WAREHOUSE w WHERE w.ID = p.WAREHOUSE_ID) n FROM PLAN p"),
                    Arguments.of("NOT NOT EXISTS: CHÈN — polarity chẵn thì về dương",
                            "SELECT * FROM GOODS g WHERE NOT (NOT EXISTS "
                                    + "(SELECT 1 FROM WAREHOUSE w WHERE w.ID = g.ID))"),
                    Arguments.of("= ANY (SELECT …): CHÈN — tương đương IN",
                            "SELECT * FROM GOODS g WHERE g.ID = ANY (SELECT w.ID FROM WAREHOUSE w)"));
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("injectedCases")
        void polarityPositiveIsInjected(String description, String sql) {
            assertThat(inject(sql, "WAREHOUSE")).contains("w.CREATED_BY = 'u1'");
        }

        static Stream<Arguments> skippedCases() {
            return Stream.of(
                    Arguments.of("NOT IN (SELECT …): BỎ",
                            "SELECT * FROM GOODS g WHERE g.ID NOT IN (SELECT w.ID FROM WAREHOUSE w)"),
                    Arguments.of("NOT (a = 1 OR EXISTS …): BỎ — polarity đảo qua De Morgan, phải đếm dọc đường",
                            "SELECT * FROM GOODS g WHERE NOT (g.STATUS = 1 OR EXISTS "
                                    + "(SELECT 1 FROM WAREHOUSE w WHERE w.ID = g.ID))"),
                    Arguments.of("<> ALL (SELECT …): BỎ — tương đương NOT IN",
                            "SELECT * FROM GOODS g WHERE g.ID <> ALL (SELECT w.ID FROM WAREHOUSE w)"));
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("skippedCases")
        void polarityNegativeIsSkipped(String description, String sql) {
            assertThat(inject(sql, "WAREHOUSE")).doesNotContain("CREATED_BY");
        }

        @Test
        @DisplayName("NOT EXISTS: BỎ — chèn vào sẽ làm dòng đáng lẽ bị loại lại hiện ra")
        void notExistsSkipped() {
            String sql = "SELECT * FROM PROCUREMENT_PLAN pp WHERE NOT EXISTS "
                    + "(SELECT 1 FROM PROCUREMENT_PLAN child WHERE child.ORIGINAL_ID = pp.ID)";
            String out = inject(sql, "PROCUREMENT_PLAN");
            assertThat(out)
                    .contains("pp.CREATED_BY = 'u1'")     // bảng ngoài vẫn bị chèn
                    .doesNotContain("child.CREATED_BY");  // subquery phủ định thì không
        }

        @Test
        @DisplayName("MINUS: nhánh phải BỎ, nhánh trái CHÈN")
        void minusRightBranchSkipped() {
            String out = inject("SELECT ID FROM PLAN p1 MINUS SELECT ID FROM PLAN p2", "PLAN");
            assertThat(out)
                    .contains("p1.CREATED_BY = 'u1'")
                    .doesNotContain("p2.CREATED_BY");
        }

    }

    @Nested
    @DisplayName("Giới hạn đã biết")
    class KnownLimits {

        @Test
        @DisplayName("CONNECT BY: KHÔNG chèn tự động (chèn sẽ cắt nhánh, mất cây con hợp lệ)")
        void connectByNotInjected() {
            String sql = "SELECT * FROM PROCUREMENT_PLAN pp START WITH pp.ID = 1 "
                    + "CONNECT BY PRIOR ORIGINAL_ID = ID";
            assertThat(inject(sql, "PROCUREMENT_PLAN")).isEqualTo(sql);
        }

        @Test
        @DisplayName("OUTER JOIN: chèn vào ON, không vào WHERE (giữ ngữ nghĩa outer)")
        void outerJoinInjectsIntoOn() {
            String out = inject(
                    "SELECT * FROM PLAN p LEFT JOIN BUSINESS_MINUTES m ON m.PLAN_ID = p.ID", "BUSINESS_MINUTES");
            assertThat(out)
                    .contains("ON (m.PLAN_ID = p.ID) AND (m.CREATED_BY = 'u1')")
                    .doesNotContain("WHERE");
        }

        @Test
        @DisplayName("Không có bảng nào khớp: không đánh dấu modified, trả SQL gốc")
        void nothingToInject() {
            String sql = "SELECT * FROM GOODS g JOIN WAREHOUSE w ON g.WAREHOUSE_ID = w.ID";
            assertThat(inject(sql, "PLAN")).isEqualTo(sql);
        }

        @Test
        @DisplayName("Mệnh đề sinh ra không parse được -> bỏ chèn, không ném")
        void unparsableFragmentIsSkipped() {
            String sql = "SELECT * FROM PLAN p";
            assertThat(inject(sql, (table, qualifier) -> "((( broken sql")).isEqualTo(sql);
        }
    }

    @Nested
    @DisplayName("Thứ tự ưu tiên toán tử — điều kiện có sẵn phải được bọc ngoặc")
    class OperatorPrecedence {

        @Test
        @DisplayName("WHERE có OR ở gốc: phải bọc ngoặc, nếu không dòng thỏa nhánh OR đầu THOÁT phân quyền")
        void whereWithTopLevelOrMustBeParenthesised() {
            String out = inject("SELECT * FROM PLAN p WHERE p.A = 1 OR p.B = 2", "PLAN");
            // Sai: "p.A = 1 OR p.B = 2 AND (scope)" -> AND bind chặt hơn -> p.A = 1 lọt hết
            assertThat(out).isEqualTo(
                    "SELECT * FROM PLAN p WHERE (p.A = 1 OR p.B = 2) AND (p.CREATED_BY = 'u1')");
        }

        @Test
        @DisplayName("ON có OR ở gốc: cũng phải bọc ngoặc")
        void onWithTopLevelOrMustBeParenthesised() {
            String out = inject("SELECT * FROM GOODS g LEFT JOIN PLAN p ON g.ID = p.ID OR g.K = p.K", "PLAN");
            assertThat(out).contains("ON (g.ID = p.ID OR g.K = p.K) AND (p.CREATED_BY = 'u1')");
        }

        @Test
        @DisplayName("Nhiều bảng scoped chèn liên tiếp vẫn giữ đúng thứ tự ưu tiên")
        void multipleFragmentsKeepPrecedence() {
            String out = inject(
                    "SELECT * FROM PLAN p JOIN WAREHOUSE w ON p.W_ID = w.ID WHERE p.A = 1 OR p.B = 2",
                    "PLAN", "WAREHOUSE");
            // 2 mệnh đề -> lồng ngoặc: ((A OR B) AND f1) AND f2 — vẫn đúng thứ tự ưu tiên
            assertThat(out).contains("WHERE ((p.A = 1 OR p.B = 2) AND (");
        }

        @Test
        @DisplayName("SQL sau khi chèn luôn parse lại được (khẳng định không sinh SQL vỡ)")
        void rewrittenSqlIsReparsable() {
            for (String sql : new String[] {
                    "SELECT * FROM PLAN p WHERE p.A = 1 OR p.B = 2",
                    "SELECT * FROM GOODS g LEFT JOIN PLAN p ON g.ID = p.ID OR g.K = p.K",
                    "SELECT * FROM GOODS g LEFT JOIN PLAN p USING (ID)",
                    "WITH PLAN AS (SELECT ID FROM OTHER) SELECT * FROM PLAN",
                    "SELECT t.* FROM (SELECT ID FROM PLAN) t" }) {
                String rewritten = inject(sql, "PLAN");
                assertThatCode(() -> CCJSqlParserUtil.parse(rewritten)).doesNotThrowAnyException();
            }
        }
    }

    @Nested
    @DisplayName("Ca sinh SQL vỡ — phải bỏ chèn thay vì làm 500")
    class MalformedSqlGuards {

        @Test
        @DisplayName("OUTER JOIN dùng USING(...): BỎ chèn (thêm ON sẽ vừa ON vừa USING -> ORA-00933)")
        void outerJoinWithUsingIsSkipped() {
            String sql = "SELECT * FROM GOODS g LEFT JOIN PLAN p USING (ID)";
            assertThat(inject(sql, "PLAN")).isEqualTo(sql);
        }

        @Test
        @DisplayName("CTE trùng tên bảng scoped: BỎ chèn (CTE không có cột đó -> ORA-00904)")
        void cteShadowingScopedTableIsSkipped() {
            String sql = "WITH PLAN AS (SELECT ID FROM OTHER) SELECT * FROM PLAN";
            assertThat(inject(sql, "PLAN")).isEqualTo(sql);
        }

        @Test
        @DisplayName("CTE trùng tên nhưng thân CTE chạm bảng thật: vẫn chèn trong thân")
        void cteBodyStillInjected() {
            String out = inject("WITH PLAN AS (SELECT ID FROM PLAN p) SELECT * FROM PLAN", "PLAN");
            assertThat(out).contains("FROM PLAN p WHERE (p.CREATED_BY = 'u1')");
        }
    }
}
