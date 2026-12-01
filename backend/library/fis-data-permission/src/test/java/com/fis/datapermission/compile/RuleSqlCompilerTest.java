package com.fis.datapermission.compile;

import com.fis.datapermission.model.RuleDefinition;
import com.fis.datapermission.model.RuleNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Test {@link RuleSqlCompiler} — biên dịch JSON rule thành mệnh đề WHERE.
 * Trọng tâm: đúng SQL từng toán tử, escape giá trị, qualifier cột (khử nhập nhằng JOIN),
 * và fail-safe (điều kiện không dịch được thì BỎ, không sinh SQL sai).
 */
class RuleSqlCompilerTest {
    @Test
    void configuredUserRelationUsesTheTrustedSubjectAndQualifiedRecordKey() {
        var rule = rule("and", cond("DOC_HEADER_ID", "inUserScope", "custom_scope.record_id"));
        assertThat(RuleSqlCompiler.compile(List.of(rule), "h", "user'1"))
                .contains("h.DOC_HEADER_ID IN (SELECT DPS.RECORD_ID FROM CUSTOM_SCOPE DPS WHERE DPS.USER_ID = 'user''1')");
        assertThat(RuleSqlCompiler.compile(List.of(rule), "h", null)).contains("1 = 0");
        rule.getRules().getFirst().setValue("CUSTOM_SCOPE.RECORD_ID) OR 1=1");
        assertThat(RuleSqlCompiler.compile(List.of(rule), "h", "user")).contains("1 = 0");
    }

    private static RuleNode cond(String field, String op, Object value) {
        return RuleNode.builder().field(field).operator(op).value(value).build();
    }

    private static RuleDefinition rule(String combinator, RuleNode... nodes) {
        return RuleDefinition.builder().combinator(combinator).rules(List.of(nodes)).build();
    }

    private static String compile(RuleDefinition... rules) {
        return RuleSqlCompiler.compile(List.of(rules));
    }

    @Nested
    @DisplayName("Toán tử")
    class Operators {

        @Test
        @DisplayName("So sánh: = != <> > >= < <= ; != đổi thành <>")
        void comparison() {
            assertThat(compile(rule("and", cond("CREATED_BY", "=", "u1")))).isEqualTo("(CREATED_BY = 'u1')");
            assertThat(compile(rule("and", cond("CREATED_BY", "!=", "u1")))).isEqualTo("(CREATED_BY <> 'u1')");
            assertThat(compile(rule("and", cond("QTY", ">", 10)))).isEqualTo("(QTY > 10)");
            assertThat(compile(rule("and", cond("QTY", ">=", 10)))).isEqualTo("(QTY >= 10)");
            assertThat(compile(rule("and", cond("QTY", "<", 10)))).isEqualTo("(QTY < 10)");
            assertThat(compile(rule("and", cond("QTY", "<=", 10)))).isEqualTo("(QTY <= 10)");
            assertThat(compile(rule("and", cond("QTY", "<>", 10)))).isEqualTo("(QTY <> 10)");
        }

        @Test
        @DisplayName("LIKE: contains / beginsWith / endsWith")
        void like() {
            assertThat(compile(rule("and", cond("DOC_NO", "contains", "KH")))).isEqualTo("(DOC_NO LIKE '%KH%')");
            assertThat(compile(rule("and", cond("DOC_NO", "beginsWith", "KH")))).isEqualTo("(DOC_NO LIKE 'KH%')");
            assertThat(compile(rule("and", cond("DOC_NO", "endsWith", "KH")))).isEqualTo("(DOC_NO LIKE '%KH')");
        }

        @Test
        @DisplayName("Danh sách: in / notIn / intree (intree xử lý như IN ở v1)")
        void lists() {
            assertThat(compile(rule("and", cond("WAREHOUSE_ID", "in", "1,2,3"))))
                    .isEqualTo("(WAREHOUSE_ID IN ('1', '2', '3'))");
            assertThat(compile(rule("and", cond("WAREHOUSE_ID", "notIn", "1,2"))))
                    .isEqualTo("(WAREHOUSE_ID NOT IN ('1', '2'))");
            assertThat(compile(rule("and", cond("WAREHOUSE_ID", "intree", "5,6"))))
                    .isEqualTo("(WAREHOUSE_ID IN ('5', '6'))");
        }

        @Test
        @DisplayName("in nhận cả JSON array, không chỉ CSV")
        void listFromJsonArray() {
            assertThat(compile(rule("and", cond("WAREHOUSE_ID", "in", List.of(1, 2, 3)))))
                    .isEqualTo("(WAREHOUSE_ID IN (1, 2, 3))");
            assertThat(compile(rule("and", cond("CODE", "in", List.of("A", "B")))))
                    .isEqualTo("(CODE IN ('A', 'B'))");
        }

        @Test
        @DisplayName("isNull / isNotNull không dùng value")
        void nullChecks() {
            assertThat(compile(rule("and", cond("ORG_UNIT", "isNull", null)))).isEqualTo("(ORG_UNIT IS NULL)");
            assertThat(compile(rule("and", cond("ORG_UNIT", "isNotNull", null)))).isEqualTo("(ORG_UNIT IS NOT NULL)");
        }
    }

    @Nested
    @DisplayName("Cấu trúc cây")
    class Structure {

        @Test
        @DisplayName("combinator and/or nối các điều kiện trong 1 rule")
        void combinator() {
            assertThat(compile(rule("and", cond("A", "=", "1"), cond("B", "=", "2"))))
                    .isEqualTo("(A = '1' AND B = '2')");
            assertThat(compile(rule("or", cond("A", "=", "1"), cond("B", "=", "2"))))
                    .isEqualTo("(A = '1' OR B = '2')");
        }

        @Test
        @DisplayName("Nhóm lồng 3 cấp giữ đúng ngoặc")
        void nestedGroups() {
            RuleNode inner = RuleNode.builder().combinator("or")
                    .rules(List.of(cond("C", "=", "3"), cond("D", "=", "4"))).build();
            RuleNode middle = RuleNode.builder().combinator("and")
                    .rules(List.of(cond("B", "=", "2"), inner)).build();
            assertThat(compile(rule("and", cond("A", "=", "1"), middle)))
                    .isEqualTo("(A = '1' AND (B = '2' AND (C = '3' OR D = '4')))");
        }

        @Test
        @DisplayName("Nhiều rule hiệu lực của 1 user nối bằng OR (thấy dòng khớp bất kỳ rule nào)")
        void multipleRulesJoinedByOr() {
            assertThat(compile(rule("and", cond("A", "=", "1")), rule("and", cond("B", "=", "2"))))
                    .isEqualTo("(A = '1') OR (B = '2')");
        }
    }

    @Nested
    @DisplayName("Qualifier cột (khử nhập nhằng khi JOIN)")
    class Qualifier {

        @Test
        @DisplayName("Cột trần được prefix bằng alias")
        void prefixesBareColumn() {
            String sql = RuleSqlCompiler.compile(List.of(rule("and", cond("CREATED_BY", "=", "u1"))), "p1_0");
            assertThat(sql).isEqualTo("(p1_0.CREATED_BY = 'u1')");
        }

        @Test
        @DisplayName("Field đã tự ghi dạng BANG.COT thì giữ nguyên, không prefix thêm")
        void keepsExplicitlyQualifiedField() {
            String sql = RuleSqlCompiler.compile(List.of(rule("and", cond("PLAN.CREATED_BY", "=", "u1"))), "p1_0");
            assertThat(sql).isEqualTo("(PLAN.CREATED_BY = 'u1')");
        }

        @Test
        @DisplayName("qualifier null/rỗng thì không prefix")
        void noQualifier() {
            assertThat(RuleSqlCompiler.compile(List.of(rule("and", cond("A", "=", "1"))), null))
                    .isEqualTo("(A = '1')");
            assertThat(RuleSqlCompiler.compile(List.of(rule("and", cond("A", "=", "1"))), "  "))
                    .isEqualTo("(A = '1')");
        }

        @Test
        @DisplayName("Tên cột luôn UPPERCASE (field khai lowercase vẫn ra cột đúng)")
        void upperCasesColumn() {
            assertThat(compile(rule("and", cond("created_by", "=", "u1")))).isEqualTo("(CREATED_BY = 'u1')");
        }
    }

    @Nested
    @DisplayName("An toàn giá trị")
    class ValueSafety {

        @Test
        @DisplayName("Chỉ SỐ THẬT trong JSON để nguyên; mọi chuỗi đều bọc nháy")
        void numericVsString() {
            assertThat(compile(rule("and", cond("QTY", "=", 10)))).isEqualTo("(QTY = 10)");
            assertThat(compile(rule("and", cond("QTY", "=", 10.5)))).isEqualTo("(QTY = 10.5)");
            assertThat(compile(rule("and", cond("QTY", "=", -3)))).isEqualTo("(QTY = -3)");
            assertThat(compile(rule("and", cond("NAME", "=", "abc")))).isEqualTo("(NAME = 'abc')");
        }

        @Test
        @DisplayName("Chuỗi TRÔNG GIỐNG số vẫn bọc nháy — chống ORA-01722 trên cột VARCHAR2")
        void numericLookingStringStaysQuoted() {
            // DOC_NO = 2026 (không nháy) khiến Oracle to_number() từng dòng -> ORA-01722
            // ngay khi gặp mã không thuần số như "2026/KH-CDT". Bọc nháy thì cột NUMBER
            // vẫn so đúng (Oracle đổi literal sang số), cột VARCHAR2 cũng đúng.
            assertThat(compile(rule("and", cond("DOC_NO", "=", "2026")))).isEqualTo("(DOC_NO = '2026')");
            assertThat(compile(rule("and", cond("QTY", ">", "10.5")))).isEqualTo("(QTY > '10.5')");
            assertThat(compile(rule("and", cond("QTY", "=", "-3")))).isEqualTo("(QTY = '-3')");
        }

        @Test
        @DisplayName("Nháy đơn trong giá trị bị escape thành '' (chống SQL injection qua value)")
        void escapesQuote() {
            assertThat(compile(rule("and", cond("NAME", "=", "O'Brien"))))
                    .isEqualTo("(NAME = 'O''Brien')");
            assertThat(compile(rule("and", cond("NAME", "=", "x' OR '1'='1"))))
                    .isEqualTo("(NAME = 'x'' OR ''1''=''1')");
        }

        @Test
        @DisplayName("Giá trị null -> chuỗi rỗng, không sinh 'null'")
        void nullValue() {
            assertThat(compile(rule("and", cond("NAME", "=", null)))).isEqualTo("(NAME = '')");
        }
    }

    @Nested
    @DisplayName("Fail-safe: điều kiện không dịch được thì BỎ")
    class FailSafe {

        @Test
        @DisplayName("field chứa ký tự lạ (thử SQL injection qua tên cột) -> bỏ điều kiện")
        void rejectsUnsafeField() {
            assertThat(compile(rule("and", cond("CREATED_BY; DROP TABLE PLAN", "=", "u1")))).isNull();
            assertThat(compile(rule("and", cond("A'", "=", "1")))).isNull();
            assertThat(compile(rule("and", cond("A B", "=", "1")))).isNull();
            assertThat(compile(rule("and", cond("MÃ_HÀNG", "=", "1")))).isNull();
            assertThat(compile(rule("and", cond("A)--", "=", "1")))).isNull();
        }

        @Test
        @DisplayName("field/operator rỗng -> bỏ điều kiện")
        void rejectsBlank() {
            assertThat(compile(rule("and", cond("", "=", "1")))).isNull();
            assertThat(compile(rule("and", cond(null, "=", "1")))).isNull();
            assertThat(compile(rule("and", cond("A", null, "1")))).isNull();
            assertThat(compile(rule("and", cond("A", "  ", "1")))).isNull();
        }

        @Test
        @DisplayName("Toán tử không hỗ trợ -> bỏ điều kiện")
        void rejectsUnknownOperator() {
            assertThat(compile(rule("and", cond("A", "between", "1,2")))).isNull();
            assertThat(compile(rule("and", cond("A", "regex", ".*")))).isNull();
        }

        @Test
        @DisplayName("Danh sách CSV rỗng -> bỏ điều kiện (không sinh 'IN ()' vỡ SQL)")
        void rejectsEmptyList() {
            assertThat(compile(rule("and", cond("A", "in", "")))).isNull();
            assertThat(compile(rule("and", cond("A", "in", " , , ")))).isNull();
            assertThat(compile(rule("and", cond("A", "notIn", null)))).isNull();
        }

        @Test
        @DisplayName("Điều kiện xấu bị bỏ RIÊNG, điều kiện tốt cùng rule vẫn giữ")
        void dropsOnlyBadCondition() {
            assertThat(compile(rule("and", cond("A B", "=", "1"), cond("OK", "=", "2"))))
                    .isEqualTo("(OK = '2')");
        }

        @Test
        @DisplayName("Rule rỗng / list rỗng / null -> null (fail-open: không giới hạn)")
        void emptyInput() {
            assertThat(RuleSqlCompiler.compile(null)).isNull();
            assertThat(RuleSqlCompiler.compile(List.of())).isNull();
            assertThat(compile(RuleDefinition.builder().combinator("and").rules(List.of()).build())).isNull();
            assertThat(compile(RuleDefinition.builder().combinator("and").build())).isNull();
        }

        @Test
        @DisplayName("field dạng lỏng sinh SQL không parse được -> bỏ (mất lọc CẢ bảng, nặng hơn bỏ 1 đk)")
        void rejectsMalformedIdentifier() {
            assertThat(compile(rule("and", cond(".", "=", "1")))).isNull();
            assertThat(compile(rule("and", cond("A.", "=", "1")))).isNull();
            assertThat(compile(rule("and", cond(".A", "=", "1")))).isNull();
            assertThat(compile(rule("and", cond("...", "=", "1")))).isNull();
            assertThat(compile(rule("and", cond("1", "=", "1")))).isNull();
            assertThat(compile(rule("and", cond("1COL", "=", "1")))).isNull();
            assertThat(compile(rule("and", cond("A.B.C", "=", "1")))).isNull();
            assertThat(compile(rule("and", cond("_X", "=", "1")))).isNull();
        }

        @Test
        @DisplayName("dataPermissionScope=optional sinh 1 = 1 (thấy tất cả), KHÔNG bị bỏ")
        void optionalScopeSeesEverything() {
            RuleDefinition optional = RuleDefinition.builder().dataPermissionScope("optional").build();
            assertThat(compile(optional)).isEqualTo("1 = 1");
            // Quan trọng: optional phải TRÙM rule thắt khác, không được để rule thắt lọc mất quyền
            assertThat(compile(rule("and", cond("CREATED_BY", "=", "u1")), optional)).isEqualTo("1 = 1");
        }
    }

    @Nested
    @DisplayName("inPermittedWarehouse — kho theo WAREHOUSE_PERMISSION của user hiện tại")
    class PermittedWarehouse {

        private static final String OP = RuleSqlCompiler.OP_PERMITTED_WAREHOUSE;

        @Test
        void treeOperatorAddsAncestorsWithoutExpandingTheirOtherChildren() {
            String sql = RuleSqlCompiler.compile(List.of(rule("and", cond("WAREHOUSE_ID",
                    RuleSqlCompiler.OP_PERMITTED_WAREHOUSE_TREE, null))), "tree", "uuid-1");
            assertThat(sql).contains("tree.WAREHOUSE_ID IN (SELECT DPA.WAREHOUSE_ID")
                    .contains("DPP.USER_ID = 'uuid-1'")
                    .endsWith("CONNECT BY NOCYCLE PRIOR DPA.PARENT_ID = DPA.WAREHOUSE_ID))");
        }

        private static String subquery(String quotedUser) {
            return "SELECT DPW.WAREHOUSE_ID FROM WAREHOUSE DPW"
                    + " START WITH DPW.WAREHOUSE_ID IN (SELECT DPP.WAREHOUSE_ID FROM WAREHOUSE_PERMISSION DPP"
                    + " WHERE DPP.USER_ID = " + quotedUser
                    + " AND DPP.STATUS = 1 AND (DPP.CAN_VIEW = 1 OR DPP.CAN_EDIT = 1))"
                    + " CONNECT BY PRIOR DPW.WAREHOUSE_ID = DPW.PARENT_ID";
        }

        @Test
        @DisplayName("Sinh IN (cây kho từ nút được gán), cột prefix theo alias, user lấy từ subject")
        void compilesSubqueryForSubject() {
            String sql = RuleSqlCompiler.compile(
                    List.of(rule("and", cond("WAREHOUSE_ID", OP, null))), "sc1_0", "uuid-1");
            assertThat(sql).isEqualTo("(sc1_0.WAREHOUSE_ID IN (" + subquery("'uuid-1'") + "))");
        }

        @Test
        @DisplayName("value trong JSON bị bỏ qua — không cho rule tự chọn user khác")
        void ignoresValueFromJson() {
            String sql = RuleSqlCompiler.compile(
                    List.of(rule("and", cond("WAREHOUSE_ID", OP, "attacker"))), null, "uuid-1");
            assertThat(sql).contains("DPP.USER_ID = 'uuid-1'").doesNotContain("attacker");
        }

        @Test
        @DisplayName("subject có nháy đơn được escape (không chèn SQL)")
        void escapesSubject() {
            String sql = RuleSqlCompiler.compile(
                    List.of(rule("and", cond("WAREHOUSE_ID", OP, null))), null, "a' OR '1'='1");
            assertThat(sql).contains("DPP.USER_ID = 'a'' OR ''1''=''1'");
        }

        @Test
        @DisplayName("Không có user -> bỏ điều kiện; điều kiện khác cùng rule vẫn giữ")
        void dropsWithoutSubject() {
            assertThat(compile(rule("and", cond("WAREHOUSE_ID", OP, null)))).isNull();
            assertThat(RuleSqlCompiler.compile(
                    List.of(rule("and", cond("WAREHOUSE_ID", OP, null))), null, "  ")).isNull();
            assertThat(compile(rule("and", cond("WAREHOUSE_ID", OP, null), cond("CARD_TYPE", "=", "TK"))))
                    .isEqualTo("(CARD_TYPE = 'TK')");
        }

        @Test
        @DisplayName("Ghép được với điều kiện khác trong nhóm OR (vd. chỉ áp cho 1 loại thẻ)")
        void combinesInsideOrGroup() {
            RuleNode notCard = cond("CARD_TYPE", "notIn", "TK,TKK");
            RuleNode warehouse = cond("WAREHOUSE_ID", OP, null);
            RuleDefinition def = rule("or", notCard, warehouse);
            assertThat(RuleSqlCompiler.compile(List.of(def), null, "u"))
                    .isEqualTo("(CARD_TYPE NOT IN ('TK', 'TKK') OR WAREHOUSE_ID IN (" + subquery("'u'") + "))");
        }
    }
}
