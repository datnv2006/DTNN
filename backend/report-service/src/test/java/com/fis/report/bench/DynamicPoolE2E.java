package com.fis.report.bench;

import com.fis.core.helper.MessageHelper;
import com.fis.report.utils.PasswordEncrypter;
import com.fis.report.entity.ReportConnection;
import com.fis.report.repository.ReportConnectionRepository;
import com.fis.report.service.execution.DynamicDataSourceManager;
import com.zaxxer.hikari.HikariDataSource;
import org.awaitility.core.ConditionTimeoutException;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;

import static org.awaitility.Awaitility.await;

/**
 * E2E thủ công cho {@link DynamicDataSourceManager} chạy vào Oracle THẬT (không cần Spring context).
 * Chạy: ./gradlew dynamicPoolE2E -Pargs="&lt;url&gt; &lt;user&gt; &lt;pass&gt;"
 * Kiểm: (1) build+query, (2) evict đóng pool cũ + rebuild, (3) refresh TTL gỡ pool rảnh,
 * (4) HOÃN pool đang có active, (5) retry khi pool bị đóng giữa chừng (fix race #1).
 */
public final class DynamicPoolE2E {

    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) throws Exception {
        String url = args.length > 0 ? args[0] : "jdbc:oracle:thin:@10.15.24.105:1521/orcl";
        String user = args.length > 1 ? args[1] : "report_owner";
        String pass = args.length > 2 ? args[2] : "report123";
        System.out.println("== DynamicPoolE2E vào Oracle thật: " + url + " user=" + user + " ==");

        PasswordEncrypter enc = new PasswordEncrypter("dynamic-pool-e2e-desede-key-01234567");
        ReportConnection conn = ReportConnection.builder()
                .reportConnectionId(1L)
                .code("E2E")
                .name("E2E dynamic pool")
                .url(url)
                .driver("oracle.jdbc.OracleDriver")
                .username(user)
                .password(enc.encrypt(pass))          // build() sẽ decrypt lại
                .status(1)
                // đi qua applyProperties (quy ước "key==value")
                .properties("maxConnectionsPerPartition==3\nconnectionTestStatement==SELECT 1 FROM DUAL")
                .build();

        ReportConnectionRepository repo = fakeRepo(conn);
        // refreshIntervalMs = 400ms để test TTL nhanh; các tham số pool khác mặc định.
        // MessageHelper thật cần MessageSource của Spring; bench chạy ngoài context nên trả nguyên key.
        MessageHelper messages = new MessageHelper(null) {
            @Override
            public String getMessage(String key, Object... args) {
                return key;
            }
        };
        DynamicDataSourceManager mgr = new DynamicDataSourceManager(
                repo, enc, messages, 10, 0, 30000L, 600000L, 1800000L, 400L,
                /* scheduleEnabled */ true);

        try {
            test1BuildAndQuery(mgr);
            test2EvictClosesAndRebuilds(mgr);
            test3RefreshEvictsIdleStale(mgr);
            test4RefreshSkipsActive(mgr);
            test5RetryOnClosedPool(mgr);
        } finally {
            mgr.closeAll();
        }

        System.out.println("== KẾT QUẢ: PASS=" + passed + " FAIL=" + failed + " ==");
        if (failed > 0) {
            System.exit(1);
        }
    }

    /** (1) Dựng pool + chạy query thật. */
    private static void test1BuildAndQuery(DynamicDataSourceManager mgr) throws Exception {
        try (Connection c = mgr.getConnection(1L)) {
            check("T1 build+query SELECT 1 FROM DUAL", selectOne(c) == 1 && poolCount(mgr) == 1);
        }
    }

    /** (2) evict() đóng pool cũ (connection đang mở bị vô hiệu) rồi getConnection dựng lại được. */
    private static void test2EvictClosesAndRebuilds(DynamicDataSourceManager mgr) throws Exception {
        Connection c1 = mgr.getConnection(1L);
        HikariDataSource dsBefore = poolDs(mgr, 1L);
        mgr.evict(1L);
        boolean oldClosed = dsBefore.isClosed();
        boolean removed = poolCount(mgr) == 0;
        try {
            c1.close();
        } catch (Exception ignored) {
            // connection thuộc pool đã đóng — có thể ném, không sao
        }
        try (Connection c2 = mgr.getConnection(1L)) {
            boolean rebuilt = selectOne(c2) == 1 && poolCount(mgr) == 1 && poolDs(mgr, 1L) != dsBefore;
            check("T2 evict đóng pool cũ + rebuild", oldClosed && removed && rebuilt);
        }
    }

    /** (3) refreshStalePools gỡ pool RẢNH đã quá tuổi TTL. */
    private static void test3RefreshEvictsIdleStale(DynamicDataSourceManager mgr) throws Exception {
        try (Connection c = mgr.getConnection(1L)) {
            selectOne(c);
        } // trả connection về pool → active = 0
        HikariDataSource dsBefore = poolDs(mgr, 1L);
        // Chờ quá refreshIntervalMs (400ms): gọi refresh lặp lại tới khi pool rảnh bị gỡ.
        await().atMost(Duration.ofSeconds(10)).pollInterval(Duration.ofMillis(100)).until(() -> {
            mgr.refreshStalePools();
            return poolCount(mgr) == 0;
        });
        boolean evicted = poolCount(mgr) == 0 && dsBefore.isClosed();
        try (Connection c2 = mgr.getConnection(1L)) {
            check("T3 refresh gỡ pool rảnh quá tuổi + rebuild",
                    evicted && selectOne(c2) == 1 && poolDs(mgr, 1L) != dsBefore);
        }
    }

    /** (4) refreshStalePools HOÃN pool đang có kết nối active (không giết query đang chạy). */
    private static void test4RefreshSkipsActive(DynamicDataSourceManager mgr) throws Exception {
        Connection active = mgr.getConnection(1L);   // GIỮ mở → active = 1
        HikariDataSource dsBefore = poolDs(mgr, 1L);
        // Trong suốt 600ms (> TTL 400ms) mỗi lượt refresh đều phải hoãn pool đang active.
        boolean keptWhileActive;
        try {
            await().during(Duration.ofMillis(600)).atMost(Duration.ofSeconds(10))
                    .pollInterval(Duration.ofMillis(100)).until(() -> {
                        mgr.refreshStalePools();
                        return poolCount(mgr) == 1 && !dsBefore.isClosed() && poolDs(mgr, 1L) == dsBefore;
                    });
            keptWhileActive = active.isValid(2);
        } catch (ConditionTimeoutException e) {
            keptWhileActive = false;
        }
        active.close();                              // trả về → active = 0
        await().atMost(Duration.ofSeconds(10)).pollInterval(Duration.ofMillis(100)).until(() -> {
            mgr.refreshStalePools();                 // giờ mới được gỡ
            return poolCount(mgr) == 0;
        });
        check("T4 hoãn pool đang active, gỡ sau khi rảnh", keptWhileActive && poolCount(mgr) == 0);
    }

    /** (5) Pool bị đóng giữa chừng (mô phỏng race refresh) → getConnection tự retry + rebuild. */
    private static void test5RetryOnClosedPool(DynamicDataSourceManager mgr) throws Exception {
        try (Connection warm = mgr.getConnection(1L)) {
            selectOne(warm);
        }
        HikariDataSource stale = poolDs(mgr, 1L);
        stale.close();                               // pool bị đóng NHƯNG vẫn nằm trong cache (stale entry)
        try (Connection c = mgr.getConnection(1L)) { // phải phát hiện closed → dọn → rebuild → OK
            check("T5 retry khi pool đóng giữa chừng (fix race #1)",
                    selectOne(c) == 1 && poolDs(mgr, 1L) != stale && !poolDs(mgr, 1L).isClosed());
        }
    }

    // ---- helpers ----------------------------------------------------------

    private static int selectOne(Connection c) throws Exception {
        try (Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT 1 FROM DUAL")) {
            return rs.next() ? rs.getInt(1) : -1;
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<Long, ?> poolsMap(DynamicDataSourceManager mgr) throws Exception {
        Field f = DynamicDataSourceManager.class.getDeclaredField("pools");
        f.setAccessible(true);
        return (Map<Long, ?>) f.get(mgr);
    }

    private static int poolCount(DynamicDataSourceManager mgr) throws Exception {
        return poolsMap(mgr).size();
    }

    /** Đọc HikariDataSource bên trong record PooledSource qua reflection (chỉ dùng để assert). */
    private static HikariDataSource poolDs(DynamicDataSourceManager mgr, Long id) throws Exception {
        Object pooled = poolsMap(mgr).get(id);
        if (pooled == null) {
            return null;
        }
        Method ds = pooled.getClass().getDeclaredMethod("ds");
        ds.setAccessible(true);
        return (HikariDataSource) ds.invoke(pooled);
    }

    private static ReportConnectionRepository fakeRepo(ReportConnection conn) {
        InvocationHandler h = (proxy, method, methodArgs) -> {
            if ("findById".equals(method.getName())) {
                return Optional.of(conn);
            }
            Class<?> rt = method.getReturnType();
            if (rt == Optional.class) {
                return Optional.empty();
            }
            if (rt == boolean.class) {
                return false;
            }
            if (rt == long.class || rt == int.class) {
                return 0;
            }
            return null;
        };
        return (ReportConnectionRepository) Proxy.newProxyInstance(
                DynamicPoolE2E.class.getClassLoader(),
                new Class<?>[]{ReportConnectionRepository.class},
                h);
    }

    private static void check(String name, boolean ok) {
        System.out.println((ok ? "  PASS " : "  FAIL ") + name);
        if (ok) {
            passed++;
        } else {
            failed++;
        }
    }

    private DynamicPoolE2E() {
    }
}
