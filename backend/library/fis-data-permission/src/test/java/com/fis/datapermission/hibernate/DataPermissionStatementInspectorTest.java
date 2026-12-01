package com.fis.datapermission.hibernate;

import com.fis.datapermission.context.DataScopeContext;
import com.fis.datapermission.model.RuleDefinition;
import com.fis.datapermission.model.RuleNode;
import com.fis.datapermission.spi.DataPermissionResolver;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Test {@link DataPermissionStatementInspector} — lớp điều phối always-on.
 * Trọng tâm: các đường tắt (không trả giá parse khi không cần), ưu tiên scope tường minh,
 * và CHỐNG ĐỆ QUY khi resolver tự query DB.
 */
class DataPermissionStatementInspectorTest {

    private static final String SQL = "SELECT * FROM PLAN p WHERE p.STATUS = 1";
    /** WHERE có sẵn luôn được bọc ngoặc khi AND thêm mệnh đề (giữ đúng thứ tự ưu tiên). */
    private static final String WRAPPED = "SELECT * FROM PLAN p WHERE (p.STATUS = 1)";

    @AfterEach
    void clearContext() {
        while (DataScopeContext.get() != null) {
            DataScopeContext.clear();
        }
    }

    // ---------------------------------------------------------------- helpers

    /** ObjectProvider tối giản cho test (chỉ getIfAvailable được dùng). */
    private static ObjectProvider<DataPermissionResolver> provider(DataPermissionResolver resolver) {
        return new ObjectProvider<>() {
            @Override
            public DataPermissionResolver getObject() {
                return resolver;
            }

            @Override
            public DataPermissionResolver getObject(Object... args) {
                return resolver;
            }

            @Override
            public DataPermissionResolver getIfAvailable() {
                return resolver;
            }

            @Override
            public DataPermissionResolver getIfUnique() {
                return resolver;
            }
        };
    }

    private static RuleDefinition ruleOnCreatedBy() {
        return RuleDefinition.builder().combinator("and")
                .rules(List.of(RuleNode.builder().field("CREATED_BY").operator("=").value("u1").build()))
                .build();
    }

    /** Resolver đơn giản: 1 rule CREATED_BY = 'u1' cho các bảng khai trong scoped. */
    private static class SimpleResolver implements DataPermissionResolver {
        private final Set<String> scoped;
        final AtomicInteger resolveCalls = new AtomicInteger();

        SimpleResolver(String... tables) {
            this.scoped = Set.of(tables);
        }

        @Override
        public List<RuleDefinition> resolveForCurrentUser(String entityName) {
            resolveCalls.incrementAndGet();
            return scoped.contains(entityName) ? List.of(ruleOnCreatedBy()) : List.of();
        }

        @Override
        public Set<String> scopedEntities() {
            return scoped;
        }
    }

    // ---------------------------------------------------------------- always-on

    @Test
    @DisplayName("Bảng có rule: chèn WHERE, cột prefix bằng alias")
    void injectsForScopedTable() {
        var inspector = new DataPermissionStatementInspector(provider(new SimpleResolver("PLAN")));
        assertThat(inspector.inspect(SQL)).isEqualTo(WRAPPED + " AND ((p.CREATED_BY = 'u1'))");
    }

    @Test
    @DisplayName("Nhiều rule (nối OR) phải được BỌC NGOẶC khi AND vào WHERE có sẵn — sai thứ tự ưu tiên "
            + "thì 'X AND A OR B' sẽ cho user thấy thêm dòng")
    void orFragmentIsParenthesised() {
        var resolver = new DataPermissionResolver() {
            @Override
            public List<RuleDefinition> resolveForCurrentUser(String entityName) {
                return List.of(
                        RuleDefinition.builder().combinator("and").rules(List.of(
                                RuleNode.builder().field("CREATED_BY").operator("=").value("u1").build())).build(),
                        RuleDefinition.builder().combinator("and").rules(List.of(
                                RuleNode.builder().field("ORG_UNIT").operator("=").value("A").build())).build());
            }

            @Override
            public Set<String> scopedEntities() {
                return Set.of("PLAN");
            }
        };
        var inspector = new DataPermissionStatementInspector(provider(resolver));
        assertThat(inspector.inspect(SQL))
                .isEqualTo(WRAPPED + " AND ((p.CREATED_BY = 'u1') OR (p.ORG_UNIT = 'A'))");
    }

    @Test
    @DisplayName("Không có bean resolver: SQL nguyên vẹn (dependency thêm vào là an toàn)")
    void noResolverIsNoOp() {
        var inspector = new DataPermissionStatementInspector(provider(null));
        assertThat(inspector.inspect(SQL)).isEqualTo(SQL);
    }

    @Test
    @DisplayName("scopedEntities() rỗng: SQL nguyên vẹn, KHÔNG resolve (bảng rule rỗng = 0 chi phí)")
    void emptyScopedEntitiesShortCircuits() {
        var resolver = new SimpleResolver();
        var inspector = new DataPermissionStatementInspector(provider(resolver));
        assertThat(inspector.inspect(SQL)).isEqualTo(SQL);
        assertThat(resolver.resolveCalls).hasValue(0);
    }

    @Test
    @DisplayName("SQL không chứa tên bảng nào cần enforce: nguyên vẹn, KHÔNG resolve")
    void unrelatedSqlShortCircuits() {
        var resolver = new SimpleResolver("PLAN");
        var inspector = new DataPermissionStatementInspector(provider(resolver));
        String sql = "SELECT * FROM GOODS g";
        assertThat(inspector.inspect(sql)).isEqualTo(sql);
        assertThat(resolver.resolveCalls).hasValue(0);
    }

    @Test
    @DisplayName("Resolver ném lỗi: fail-open, SQL nguyên vẹn, không vỡ query")
    void resolverFailureIsFailOpen() {
        var inspector = new DataPermissionStatementInspector(provider(new DataPermissionResolver() {
            @Override
            public List<RuleDefinition> resolveForCurrentUser(String entityName) {
                throw new IllegalStateException("DB down");
            }

            @Override
            public Set<String> scopedEntities() {
                return Set.of("PLAN");
            }
        }));
        assertThat(inspector.inspect(SQL)).isEqualTo(SQL);
    }

    @Test
    @DisplayName("scopedEntities() ném lỗi: fail-open")
    void scopedEntitiesFailureIsFailOpen() {
        var inspector = new DataPermissionStatementInspector(provider(new DataPermissionResolver() {
            @Override
            public List<RuleDefinition> resolveForCurrentUser(String entityName) {
                return List.of();
            }

            @Override
            public Set<String> scopedEntities() {
                throw new IllegalStateException("Redis down và DB down");
            }
        }));
        assertThat(inspector.inspect(SQL)).isEqualTo(SQL);
    }

    @Test
    @DisplayName("UPDATE/DELETE không bị chèn (giới hạn đã biết — R13)")
    void nonSelectUntouched() {
        var inspector = new DataPermissionStatementInspector(provider(new SimpleResolver("PLAN")));
        String update = "UPDATE PLAN SET STATUS = 0 WHERE PLAN_ID = 1";
        assertThat(inspector.inspect(update)).isEqualTo(update);
    }

    @Test
    @DisplayName("SQL rác: không ném, trả nguyên văn")
    void garbageSqlIsSafe() {
        var inspector = new DataPermissionStatementInspector(provider(new SimpleResolver("PLAN")));
        String junk = "PLAN không phải SQL {{{";
        assertThat(inspector.inspect(junk)).isEqualTo(junk);
    }

    @Test
    @DisplayName("sql null/rỗng: trả nguyên văn")
    void nullAndBlank() {
        var inspector = new DataPermissionStatementInspector(provider(new SimpleResolver("PLAN")));
        assertThat(inspector.inspect(null)).isNull();
        assertThat(inspector.inspect("   ")).isEqualTo("   ");
    }

    // ---------------------------------------------------------------- bypass & đệ quy

    @Test
    @DisplayName("Trong runUnscoped: SQL nguyên vẹn — dùng cho query check trùng mã (R10)")
    void bypassSkipsEnforcement() {
        var inspector = new DataPermissionStatementInspector(provider(new SimpleResolver("PLAN")));
        String result = DataScopeContext.runUnscoped(() -> inspector.inspect(SQL));
        assertThat(result).isEqualTo(SQL);
    }

    @Test
    @DisplayName("Sau runUnscoped, enforcement bật lại (bypass không rò ra ngoài)")
    void bypassIsRestored() {
        var inspector = new DataPermissionStatementInspector(provider(new SimpleResolver("PLAN")));
        DataScopeContext.runUnscoped(() -> inspector.inspect(SQL));
        assertThat(inspector.inspect(SQL)).contains("p.CREATED_BY = 'u1'");
    }

    @Test
    @DisplayName("KHÔNG đệ quy vô hạn khi resolver tự query DB (R9)")
    void resolverQueryingDbDoesNotRecurse() {
        AtomicInteger inspectCalls = new AtomicInteger();
        // Resolver mô phỏng việc đọc DATA_PERMISSION_ASSIGNMENT qua Hibernate:
        // câu SQL nội bộ đó lại đi qua inspector -> nếu không có bypass sẽ resolve -> đệ quy.
        var holder = new DataPermissionStatementInspector[1];
        var resolver = new DataPermissionResolver() {
            @Override
            public List<RuleDefinition> resolveForCurrentUser(String entityName) {
                inspectCalls.incrementAndGet();
                holder[0].inspect("SELECT * FROM PLAN p2");   // query nội bộ của resolver
                return List.of(ruleOnCreatedBy());
            }

            @Override
            public Set<String> scopedEntities() {
                return Set.of("PLAN");
            }
        };
        holder[0] = new DataPermissionStatementInspector(provider(resolver));

        String out = holder[0].inspect(SQL);

        assertThat(inspectCalls).as("resolve chỉ được gọi 1 lần, không đệ quy").hasValue(1);
        assertThat(out).contains("p.CREATED_BY = 'u1'");
    }

    @Test
    @DisplayName("1 câu SQL chạm 2 lần cùng bảng: chỉ resolve 1 lần (cache trong phạm vi statement)")
    void resolvesOncePerTablePerStatement() {
        var resolver = new SimpleResolver("PLAN");
        var inspector = new DataPermissionStatementInspector(provider(resolver));
        inspector.inspect("SELECT ID FROM PLAN p1 UNION ALL SELECT ID FROM PLAN p2");
        assertThat(resolver.resolveCalls).hasValue(1);
    }

    // ---------------------------------------------------------------- @DataScope tường minh

    @Test
    @DisplayName("@DataScope đã set context thì scope tường minh THẮNG always-on")
    void explicitScopeWins() {
        var resolver = new SimpleResolver("PLAN");
        var inspector = new DataPermissionStatementInspector(provider(resolver));
        DataScopeContext.set(new DataScopeContext.Scope("PLAN", "p.ORG_UNIT = 'A'"));
        try {
            assertThat(inspector.inspect(SQL)).isEqualTo(WRAPPED + " AND (p.ORG_UNIT = 'A')");
            assertThat(resolver.resolveCalls).as("không dùng always-on").hasValue(0);
        } finally {
            DataScopeContext.clear();
        }
    }

    @Test
    @DisplayName("Scope tường minh khác bảng: không chèn")
    void explicitScopeOtherTable() {
        var inspector = new DataPermissionStatementInspector(provider(new SimpleResolver("PLAN")));
        DataScopeContext.set(new DataScopeContext.Scope("WAREHOUSE", "w.ORG_UNIT = 'A'"));
        try {
            assertThat(inspector.inspect(SQL)).isEqualTo(SQL);
        } finally {
            DataScopeContext.clear();
        }
    }

    // ---------------------------------------------------------------- inPermittedWarehouse

    /** Rule GLOBAL "WAREHOUSE_ID inPermittedWarehouse" trên STOCK_CARD; subject = user đăng nhập. */
    private static DataPermissionResolver warehouseResolver(String subject) {
        return new DataPermissionResolver() {
            @Override
            public List<RuleDefinition> resolveForCurrentUser(String entityName) {
                return List.of(RuleDefinition.builder().combinator("and").rules(List.of(
                        RuleNode.builder().field("WAREHOUSE_ID").operator("inPermittedWarehouse").build())).build());
            }

            @Override
            public Set<String> scopedEntities() {
                return Set.of("STOCK_CARD");
            }

            @Override
            public String currentSubject() {
                return subject;
            }
        };
    }

    /** Dạng câu Hibernate sinh cho màn danh sách thẻ (phân trang Oracle 12c+). */
    private static final String STOCK_CARD_PAGE_SQL = "select sc1_0.STOCK_CARD_ID,sc1_0.CARD_NO from STOCK_CARD sc1_0"
            + " where sc1_0.CARD_TYPE=? and exists(select 1 from STOCK_CARD_LINE l1_0 where l1_0.STOCK_CARD_ID"
            + "=sc1_0.STOCK_CARD_ID) order by sc1_0.CREATED_AT desc,sc1_0.STOCK_CARD_ID desc"
            + " offset ? rows fetch first ? rows only";

    @Test
    @DisplayName("inPermittedWarehouse: chèn subquery CONNECT BY theo user hiện tại; SQL ra parse lại được")
    void injectsPermittedWarehouseSubquery() throws Exception {
        var inspector = new DataPermissionStatementInspector(provider(warehouseResolver("uuid-1")));
        String out = inspector.inspect(STOCK_CARD_PAGE_SQL);

        assertThat(out)
                .contains("sc1_0.WAREHOUSE_ID IN (SELECT DPW.WAREHOUSE_ID FROM WAREHOUSE DPW START WITH")
                .contains("DPP.USER_ID = 'uuid-1'")
                .contains("CONNECT BY PRIOR DPW.WAREHOUSE_ID = DPW.PARENT_ID")
                .contains("OFFSET ? ROWS FETCH FIRST ? ROWS ONLY");
        // Câu sau khi chèn phải còn hợp lệ — JSqlParser in sai là Oracle ném lỗi cú pháp ở runtime
        assertThat(net.sf.jsqlparser.parser.CCJSqlParserUtil.parse(out)).isNotNull();
    }

    @Test
    @DisplayName("inPermittedWarehouse: count(*) của phân trang cũng bị lọc (tổng khớp danh sách)")
    void injectsIntoCountQuery() {
        var inspector = new DataPermissionStatementInspector(provider(warehouseResolver("uuid-1")));
        String out = inspector.inspect("select count(sc1_0.STOCK_CARD_ID) from STOCK_CARD sc1_0 where sc1_0.CARD_TYPE=?");
        assertThat(out).contains("sc1_0.WAREHOUSE_ID IN (SELECT DPW.WAREHOUSE_ID");
    }

    @Test
    @DisplayName("inPermittedWarehouse: resolver không cài currentSubject (mặc định null) -> SQL nguyên vẹn")
    void noSubjectLeavesSqlUntouched() {
        var inspector = new DataPermissionStatementInspector(provider(warehouseResolver(null)));
        assertThat(inspector.inspect(STOCK_CARD_PAGE_SQL)).isEqualTo(STOCK_CARD_PAGE_SQL);
    }
}
