package com.fis.configengine.service;

import com.fis.datapermission.context.DataScopeContext;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.context.i18n.LocaleContext;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiFunction;
import java.util.function.Supplier;

/**
 * Chạy song song các truy vấn ĐỘC LẬP của một request (nguồn ô chọn của {@code field-options/batch}, tra nhãn cột danh
 * sách) trên một pool NHỎ dùng chung — mỗi luồng giữ tối đa một connection khi chạy một câu ⇒ trần {@value #PARALLELISM}
 * connection cho phần này (pool Hikari 30). Luồng con mang đúng ngữ cảnh của request gọi: người dùng (SecurityContext —
 * phân quyền dữ liệu, {@code :CURRENT_USERNAME}), request (chuyển tiếp token nguồn API), ngôn ngữ thông báo, MDC, và cờ
 * bỏ phạm vi quyền ({@link DataScopeContext#runUnscoped}) của luồng gọi.
 *
 * <p>Chạy TUẦN TỰ (như trước) khi chỉ có 1 việc hoặc luồng gọi đang có phạm vi quyền tường minh / nhãn nguồn — các ngữ cảnh
 * đó không chuyển được sang luồng khác.</p>
 */
@Slf4j
public final class RequestScopedParallel {

    static final int PARALLELISM = 6;
    private static final AtomicInteger THREADS = new AtomicInteger();
    private static final ExecutorService POOL = Executors.newFixedThreadPool(PARALLELISM, r -> {
        Thread t = new Thread(r, "request-parallel-" + THREADS.incrementAndGet());
        t.setDaemon(true);
        return t;
    });

    private RequestScopedParallel() {
    }

    /**
     * Kết quả theo khoá, cùng thứ tự {@code tasks}. Việc ném lỗi ⇒ {@code onError.apply(khoá, lỗi)} cho riêng khoá đó.
     */
    public static <K, V> Map<K, V> run(Map<K, Supplier<V>> tasks, BiFunction<K, Throwable, V> onError) {
        Map<K, V> done = new LinkedHashMap<>();
        if (tasks.size() < 2 || DataScopeContext.get() != null || DataScopeContext.sourceLabel() != null) {
            runInline(tasks, onError, done);
            return done;
        }
        SecurityContext security = SecurityContextHolder.getContext();
        RequestAttributes request = RequestContextHolder.getRequestAttributes();
        LocaleContext locale = LocaleContextHolder.getLocaleContext();
        Map<String, String> mdc = MDC.getCopyOfContextMap();
        boolean unscoped = DataScopeContext.isBypassed();
        Map<K, Future<V>> futures = new LinkedHashMap<>();
        tasks.forEach((key, task) -> futures.put(key, POOL.submit(() -> {
            SecurityContextHolder.setContext(security);
            RequestContextHolder.setRequestAttributes(request);
            LocaleContextHolder.setLocaleContext(locale);
            if (mdc != null) {
                MDC.setContextMap(mdc);
            }
            try {
                return unscoped ? DataScopeContext.runUnscoped(task) : task.get();
            } finally {
                SecurityContextHolder.clearContext();
                RequestContextHolder.resetRequestAttributes();
                LocaleContextHolder.resetLocaleContext();
                MDC.clear();
            }
        })));
        futures.forEach((key, future) -> collect(key, future, onError, done));
        return done;
    }

    private static <K, V> void runInline(Map<K, Supplier<V>> tasks, BiFunction<K, Throwable, V> onError, Map<K, V> done) {
        tasks.forEach((key, task) -> {
            try {
                done.put(key, task.get());
            } catch (RuntimeException e) {
                done.put(key, onError.apply(key, e));
            }
        });
    }

    private static <K, V> void collect(K key, Future<V> future, BiFunction<K, Throwable, V> onError, Map<K, V> done) {
        try {
            done.put(key, future.get());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            done.put(key, onError.apply(key, e));
        } catch (ExecutionException e) {
            done.put(key, onError.apply(key, e.getCause() == null ? e : e.getCause()));
        }
    }
}
