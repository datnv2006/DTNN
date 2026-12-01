package com.fis.datapermission.jdbc;

import com.fis.datapermission.compile.RuleSqlCompiler;
import com.fis.datapermission.model.RuleDefinition;
import com.fis.datapermission.model.RuleNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.sql.Connection;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** User dạng bind ({@code CLIENT_IDENTIFIER}) thay literal: biên dịch luật + DataSource đặt user đúng lúc chuẩn bị câu. */
class SubjectBindingTest {

    @AfterEach
    void reset() {
        SubjectBinding.disable();
    }

    @Test
    void userScopeAndWarehouseOperatorsUseTheSessionExpressionInsteadOfLiteral() {
        var scope = rule(cond("DOC_HEADER_ID", "inUserScope", "V_NH_DOCUMENT_SCOPE.DOC_HEADER_ID"));
        var warehouse = rule(cond("WAREHOUSE_ID", "inPermittedWarehouse", null));
        String bound = RuleSqlCompiler.compile(List.of(scope), "h", "u-1", SubjectBinding.SUBJECT_EXPR);
        assertThat(bound).contains("DPS.USER_ID = SYS_CONTEXT('USERENV', 'CLIENT_IDENTIFIER')").doesNotContain("'u-1'");
        assertThat(RuleSqlCompiler.compile(List.of(warehouse), "w", "u-1", SubjectBinding.SUBJECT_EXPR))
                .contains("DPP.USER_ID = SYS_CONTEXT('USERENV', 'CLIENT_IDENTIFIER')");
        // Không có user: vẫn chặn như cũ (không nhờ biểu thức phiên)
        assertThat(RuleSqlCompiler.compile(List.of(scope), "h", null, SubjectBinding.SUBJECT_EXPR)).contains("1 = 0");
        // Tắt bind: literal như cũ
        assertThat(RuleSqlCompiler.compile(List.of(scope), "h", "u-1", null)).contains("DPS.USER_ID = 'u-1'");
    }

    @Test
    void userScopeSetIsReadThroughTheResultCacheOnlyWhenBoundAndEnabled() {
        var scope = rule(cond("DOC_HEADER_ID", "inUserScope", "V_NH_DOCUMENT_SCOPE.DOC_HEADER_ID"));
        String expr = SubjectBinding.SUBJECT_EXPR;
        String cached = "h.DOC_HEADER_ID IN (SELECT DPS.DOC_HEADER_ID FROM (SELECT /*+ RESULT_CACHE */ DPS.DOC_HEADER_ID"
                + " FROM V_NH_DOCUMENT_SCOPE DPS WHERE DPS.USER_ID = " + expr + ") DPS GROUP BY DPS.DOC_HEADER_ID)";
        // Chưa bọc DataSource (không bind) ⇒ câu cũ, kể cả khi cờ đệm bật
        SubjectBinding.scopeResultCache(true);
        assertThat(RuleSqlCompiler.compile(List.of(scope), "h", "u-1", expr)).doesNotContain("RESULT_CACHE");
        SubjectBinding.enable();
        assertThat(RuleSqlCompiler.compile(List.of(scope), "h", "u-1", expr)).contains(cached);
        // Literal user ⇒ không đệm
        assertThat(RuleSqlCompiler.compile(List.of(scope), "h", "u-1", null)).doesNotContain("RESULT_CACHE");
        // Không có user ⇒ vẫn chặn
        assertThat(RuleSqlCompiler.compile(List.of(scope), "h", null, expr)).contains("1 = 0");
        // Tắt cờ ⇒ câu cũ
        SubjectBinding.scopeResultCache(false);
        assertThat(RuleSqlCompiler.compile(List.of(scope), "h", "u-1", expr)).contains(
                "h.DOC_HEADER_ID IN (SELECT DPS.DOC_HEADER_ID FROM V_NH_DOCUMENT_SCOPE DPS WHERE DPS.USER_ID = " + expr + ")");
    }

    @Test
    void cachedScopeSurvivesTheInspectorRewriteWithTheHint() {
        SubjectBinding.enable();
        SubjectBinding.scopeResultCache(true);
        var scope = rule(cond("DOC_HEADER_ID", "inUserScope", "V_NH_DOCUMENT_SCOPE.DOC_HEADER_ID"));
        var resolver = new com.fis.datapermission.spi.DataPermissionResolver() {
            @Override
            public List<RuleDefinition> resolveForCurrentUser(String entityName) {
                return List.of(scope);
            }

            @Override
            public java.util.Set<String> scopedEntities() {
                return java.util.Set.of("DOC_HEADER");
            }

            @Override
            public String currentSubject() {
                return "u-1";
            }
        };
        var beans = new org.springframework.beans.factory.support.StaticListableBeanFactory();
        beans.addBean("resolver", resolver);
        var inspector = new com.fis.datapermission.hibernate.DataPermissionStatementInspector(
                beans.getBeanProvider(com.fis.datapermission.spi.DataPermissionResolver.class));
        String out = inspector.inspect("SELECT h.DOC_HEADER_ID FROM DOC_HEADER h WHERE h.DOC_NO = ?");
        assertThat(out).contains("(SELECT /*+ RESULT_CACHE */ DPS.DOC_HEADER_ID FROM V_NH_DOCUMENT_SCOPE DPS")
                .contains("DPS.USER_ID = SYS_CONTEXT('USERENV', 'CLIENT_IDENTIFIER')) DPS GROUP BY DPS.DOC_HEADER_ID")
                .doesNotContain("'u-1'");
        // Đọc theo id (Hibernate findById) cũng dùng dạng đệm: GROUP BY buộc đọc hết khối đệm (đo 02/11)
        assertThat(inspector.inspect("select dh1_0.doc_no from doc_header dh1_0 where dh1_0.doc_header_id=?"))
                .contains("dh1_0.DOC_HEADER_ID IN (SELECT DPS.DOC_HEADER_ID FROM (SELECT /*+ RESULT_CACHE */")
                .contains("GROUP BY DPS.DOC_HEADER_ID");
    }

    @Test
    void dataSourceSetsClientIdentifierOnlyForStatementsThatNeedIt() throws Exception {
        Connection raw = mock(Connection.class);
        DataSource pool = mock(DataSource.class);
        when(pool.getConnection()).thenReturn(raw);
        AtomicReference<String> user = new AtomicReference<>("u-1");
        Connection c = new SubjectBindingDataSource(pool, user::get).getConnection();

        c.prepareStatement("select 1 from dual");
        verify(raw, never()).setClientInfo(anyString(), any());

        c.prepareStatement("select x from t where DPS.USER_ID = SYS_CONTEXT('USERENV', 'CLIENT_IDENTIFIER')");
        verify(raw).setClientInfo(SubjectBinding.CLIENT_ID_PROPERTY, "u-1");

        user.set(null);
        c.prepareStatement("select x from t where u = sys_context('userenv','client_identifier')", 1003, 1007);
        verify(raw).setClientInfo(SubjectBinding.CLIENT_ID_PROPERTY, null);
        assertThat(c.unwrap(Connection.class)).isSameAs(c);
    }

    private static RuleNode cond(String field, String op, Object value) {
        return RuleNode.builder().field(field).operator(op).value(value).build();
    }

    private static RuleDefinition rule(RuleNode... nodes) {
        return RuleDefinition.builder().combinator("and").rules(List.of(nodes)).build();
    }
}
