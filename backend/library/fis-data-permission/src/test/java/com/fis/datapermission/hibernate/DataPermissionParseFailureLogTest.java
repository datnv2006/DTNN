package com.fis.datapermission.hibernate;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.fis.datapermission.context.DataScopeContext;
import com.fis.datapermission.model.RuleDefinition;
import com.fis.datapermission.model.RuleNode;
import com.fis.datapermission.spi.DataPermissionResolver;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Câu SQL KHÔNG phân tích được ⇒ inspector giữ nguyên câu (fail-open, không chặn) nhưng phải ghi WARN kèm nhãn nguồn
 * ({@link DataScopeContext#withSourceLabel}) để biết câu cấu hình nào đang chạy không lọc quyền dữ liệu.
 */
class DataPermissionParseFailureLogTest {

    /** Cú pháp Oracle 12.2 JSqlParser 5.1 không hỗ trợ (đã gặp thật ở SQL nguồn cấu hình). */
    private static final String UNPARSEABLE = "SELECT TO_NUMBER(h.NOTE DEFAULT NULL ON CONVERSION ERROR) VALUE "
            + "FROM DOC_HEADER h WHERE h.DOC_NO = ? fetch first ? rows only";
    private static final String LABEL = "docType=PNK field=DOC_QTY grid=GOODS source=DOC_TYPE_FIELD#16696";

    private final Logger logger = (Logger) LoggerFactory.getLogger(DataPermissionStatementInspector.class);
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

    @BeforeEach
    void attach() {
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    void detach() {
        logger.detachAppender(appender);
    }

    private static DataPermissionStatementInspector inspector() {
        DataPermissionResolver resolver = new DataPermissionResolver() {
            @Override
            public List<RuleDefinition> resolveForCurrentUser(String entityName) {
                return List.of(RuleDefinition.builder().combinator("and")
                        .rules(List.of(RuleNode.builder().field("CREATED_BY").operator("=").value("u1").build())).build());
            }

            @Override
            public Set<String> scopedEntities() {
                return Set.of("DOC_HEADER");
            }
        };
        return new DataPermissionStatementInspector(new ObjectProvider<>() {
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
        });
    }

    private List<ILoggingEvent> warns() {
        return appender.list.stream().filter(e -> e.getLevel() == Level.WARN).toList();
    }

    @Test
    @DisplayName("Parse lỗi trong nhãn nguồn: trả nguyên câu (không chặn) + 1 WARN có nhãn DOC_TYPE/FIELD/khoá nguồn")
    void warnsWithSourceLabel() {
        String out = DataScopeContext.withSourceLabel(LABEL, () -> inspector().inspect(UNPARSEABLE));

        assertThat(out).isEqualTo(UNPARSEABLE);
        assertThat(warns()).hasSize(1);
        String msg = warns().get(0).getFormattedMessage();
        assertThat(msg).contains(LABEL).contains("KHÔNG lọc").contains("ParseException")
                .doesNotContain("\n").doesNotContain("Was expecting");
        assertThat(msg.length()).isLessThan(600);
    }

    @Test
    @DisplayName("Ngoài nhãn nguồn: vẫn WARN như cũ (không có nhãn); nhãn được trả lại sau khi ra khỏi khối, lồng nhau đúng")
    void labelIsScoped() {
        assertThat(DataScopeContext.sourceLabel()).isNull();
        DataScopeContext.withSourceLabel("ngoài", () -> {
            DataScopeContext.withSourceLabel(LABEL, () -> assertThat(DataScopeContext.sourceLabel()).isEqualTo(LABEL));
            assertThat(DataScopeContext.sourceLabel()).isEqualTo("ngoài");
            return null;
        });
        assertThat(DataScopeContext.sourceLabel()).isNull();

        assertThat(inspector().inspect(UNPARSEABLE)).isEqualTo(UNPARSEABLE);
        assertThat(warns()).hasSize(1);
        assertThat(warns().get(0).getFormattedMessage()).startsWith("Bỏ qua chèn data scope (parse SQL lỗi)")
                .doesNotContain(LABEL);
    }

    @Test
    @DisplayName("Câu parse được trong nhãn nguồn: chèn luật bình thường, KHÔNG có WARN")
    void parseableSqlNoWarn() {
        String sql = "SELECT h.DOC_NO VALUE FROM DOC_HEADER h WHERE h.DOC_NO = ?";
        String out = DataScopeContext.withSourceLabel(LABEL, () -> inspector().inspect(sql));
        assertThat(out).contains("h.CREATED_BY = 'u1'");
        assertThat(warns()).isEmpty();
    }
}
