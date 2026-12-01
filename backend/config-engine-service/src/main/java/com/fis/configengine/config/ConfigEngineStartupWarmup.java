package com.fis.configengine.config;

import com.business.common.service.support.DocExecutionConfig;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.service.impl.DocExecutionStatusService;
import com.fis.configengine.service.impl.DocReadCache;
import com.fis.datapermission.context.DataScopeContext;
import com.fis.datapermission.hibernate.DataPermissionStatementInspector;
import com.fis.datapermission.model.RuleDefinition;
import com.fis.datapermission.model.RuleNode;
import com.fis.datapermission.spi.DataPermissionResolver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.sql.Connection;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Làm nóng lúc khởi động (P6 mục 4) — chạy TRƯỚC khi service nhận traffic ({@link ApplicationRunner} chạy trước
 * {@code ApplicationReadyEvent} ⇒ trước readiness). Đo 02/11: lượt đầu sau deploy 10–40 % ca &gt; 1 s vì: mở kết nối
 * Oracle mới khi lô field-options chạy song song (pool chỉ giữ sẵn 3), nạp lớp + JIT của JSqlParser / chèn luật, nạp đệm
 * cấu hình, và Trạng thái thực hiện tính từ đầu.
 *
 * <p>Không chạy nguồn SQL cấu hình và không đọc dữ liệu theo user: chèn luật làm nóng bằng luật giả trong bộ nhớ; Trạng thái
 * thực hiện tính KHÔNG theo phạm vi (như mọi lần tính) và chỉ nạp vào đệm dùng chung giữa request (bị bỏ ngay khi DB có
 * commit). Mọi bước bắt lỗi riêng — lỗi chỉ log, không chặn khởi động; tổng thời gian có trần. Tắt:
 * {@code config-engine.warmup.enabled=false}.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ConfigEngineStartupWarmup implements ApplicationRunner {

    private static final String SAMPLE_SQL = "select dh1_0.doc_header_id, dh1_0.doc_no from doc_header dh1_0"
            + " join doc_attr a on a.doc_header_id = dh1_0.doc_header_id where dh1_0.doc_no = ? and a.field_key = ?"
            + " and exists (select 1 from doc_cross_ref r where r.doc_header_id = dh1_0.doc_header_id)"
            + " order by dh1_0.doc_header_id desc fetch first ? rows only";
    /** QĐ đang theo dõi Trạng thái thực hiện — danh sách mã đi qua tham số có tên (câu SQL là hằng). */
    private static final String TRACKED_DECISIONS_SQL = "SELECT DOC_HEADER_ID FROM DOC_HEADER"
            + " WHERE DOC_TYPE_CODE IN (:codes) AND (STATUS IS NULL OR STATUS <> 0)";

    private final DataSource dataSource;
    private final JdbcTemplate jdbc;
    private final PlatformTransactionManager transactionManager;
    private final DocHeaderRepository headers;
    private final DocExecutionConfig execConfig;
    private final DocExecutionStatusService executionStatus;
    private final DocReadCache readCache;
    private final ObjectProvider<DataPermissionResolver> resolvers;

    @Value("${config-engine.warmup.enabled:true}")
    private boolean enabled;
    @Value("${config-engine.warmup.connections:8}")
    private int connections;
    @Value("${config-engine.warmup.max-seconds:20}")
    private long maxSeconds;

    @Override
    public void run(ApplicationArguments args) {
        if (!enabled) {
            return;
        }
        long start = System.nanoTime();
        step("pool", this::openConnections);
        step("config", this::loadConfig);
        step("rule-injection", this::injectSampleRules);
        step("execution-status", this::seedExecutionStatus);
        log.info("Làm nóng khởi động xong trong {} ms", TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start));
    }

    private void step(String name, Runnable action) {
        long t = System.nanoTime();
        try {
            action.run();
            log.info("Làm nóng [{}] {} ms", name, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - t));
        } catch (RuntimeException e) {
            log.warn("Làm nóng [{}] lỗi (bỏ qua): {}", name, e.getMessage());
        }
    }

    /** Mở sẵn kết nối Oracle song song (lô field-options chạy 6 luồng; pool chỉ giữ sẵn minimum-idle). */
    private void openConnections() {
        int n = Math.clamp(connections, 1, 16);
        try (ExecutorService pool = Executors.newFixedThreadPool(n)) {
            borrowTogether(pool, n);
        }
    }

    /** Mượn cùng lúc {@code n} kết nối; lỗi/quá hạn ⇒ ngắt luồng đang chờ trước khi close() đợi chúng thoát. */
    private void borrowTogether(ExecutorService pool, int n) {
        try {
            List<CompletableFuture<Void>> all = new ArrayList<>();
            java.util.concurrent.CountDownLatch together = new java.util.concurrent.CountDownLatch(n);
            for (int i = 0; i < n; i++) {
                all.add(CompletableFuture.runAsync(() -> {
                    try (Connection c = dataSource.getConnection()) {
                        c.isValid(5);
                        together.countDown();
                        // Giữ tới khi đủ n kết nối cùng mượn ⇒ pool phải mở n kết nối thật
                        if (!together.await(10, TimeUnit.SECONDS)) {
                            log.debug("Làm nóng kết nối: chưa đủ {} kết nối cùng mượn sau 10s", n);
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        together.countDown();
                        throw new IllegalStateException(e.getMessage(), e);
                    } catch (Exception e) {
                        together.countDown();
                        throw new IllegalStateException(e.getMessage(), e);
                    }
                }, pool));
            }
            CompletableFuture.allOf(all.toArray(CompletableFuture[]::new)).get(maxSeconds, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            pool.shutdownNow();
            throw new IllegalStateException(e.getMessage(), e);
        } catch (Exception e) {
            pool.shutdownNow();
            throw new IllegalStateException(e.getMessage(), e);
        }
    }

    /** Đệm cấu hình dùng trên mọi request: DOC_EXECUTION_CONFIG, tập bảng có luật phân quyền. */
    private void loadConfig() {
        execConfig.text("doc-type-codes");
        DataPermissionResolver resolver = resolvers.getIfAvailable();
        if (resolver != null) {
            DataScopeContext.runUnscoped(resolver::scopedEntities);
        }
        jdbc.queryForObject("SELECT 1 FROM DUAL", Integer.class);
    }

    /** Chạy bộ chèn luật (JSqlParser + biên dịch luật) trên câu mẫu với luật giả — nạp lớp + JIT, không chạm DB. */
    private void injectSampleRules() {
        RuleDefinition rule = RuleDefinition.builder().combinator("and").rules(List.of(
                RuleNode.builder().field("DOC_HEADER_ID").operator("inUserScope").value("V_NH_DOCUMENT_SCOPE.DOC_HEADER_ID").build(),
                RuleNode.builder().field("STATUS").operator("=").value("1").build())).build();
        DataPermissionResolver sample = new DataPermissionResolver() {
            @Override
            public List<RuleDefinition> resolveForCurrentUser(String entityName) {
                return List.of(rule);
            }

            @Override
            public Set<String> scopedEntities() {
                return Set.of("DOC_HEADER");
            }

            @Override
            public String currentSubject() {
                return "warmup";
            }
        };
        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        beans.addBean("warmupResolver", sample);
        DataPermissionStatementInspector inspector =
                new DataPermissionStatementInspector(beans.getBeanProvider(DataPermissionResolver.class));
        for (int i = 0; i < 30; i++) {
            inspector.inspect(SAMPLE_SQL);
        }
    }

    /** Tính sẵn Trạng thái thực hiện mọi QĐ đang theo dõi vào đệm dùng chung giữa request (cũng làm nóng JIT cây). */
    private void seedExecutionStatus() {
        List<String> codes = execConfig.list("doc-type-codes");
        if (codes.isEmpty()) {
            return;
        }
        TransactionTemplate readOnly = new TransactionTemplate(transactionManager);
        readOnly.setReadOnly(true);
        readOnly.setTimeout((int) Math.max(1, maxSeconds));
        Integer n = readOnly.execute(status -> DataScopeContext.runUnscoped(() -> {
            List<Long> ids = new NamedParameterJdbcTemplate(jdbc)
                    .queryForList(TRACKED_DECISIONS_SQL, Map.of("codes", codes), Long.class);
            List<DocHeader> tracked = headers.findAllById(ids);
            return readCache.within(() -> executionStatus.statusesOf(tracked).size());
        }));
        log.info("Làm nóng: tính sẵn Trạng thái thực hiện {} QĐ", n);
    }
}
