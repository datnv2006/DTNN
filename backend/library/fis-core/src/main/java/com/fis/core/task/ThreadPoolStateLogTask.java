package com.fis.core.task;

import com.fis.core.config.properties.BackendProperties;
import com.fis.core.util.ApplicationContextUtils;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.event.Level;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * @author Phuc Vu Minh
 * @since 17/08/2025
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(
        prefix = "backend.monitor.threadpools",
        name = "enabled",
        havingValue = "true",
        matchIfMissing = true
)
public class ThreadPoolStateLogTask {
    
    private final BackendProperties backendProperties;
    private Level level;
    
    @PostConstruct
    public void init() {
        level = backendProperties.getMonitor().getThreadpools().getLogLevel();
    }
    
    @Scheduled(
            initialDelayString = "${backend.monitor.threadpools.initial-delay:10s}",
            fixedDelayString = "${backend.monitor.threadpools.delay:30s}"
    )
    public void logPools() {
        Map<String, ThreadPoolTaskExecutor> executors = ApplicationContextUtils.getBeansOfType(ThreadPoolTaskExecutor.class);
        Map<String, ThreadPoolTaskScheduler> schedulers = ApplicationContextUtils.getBeansOfType(ThreadPoolTaskScheduler.class);
        
        if (executors.isEmpty() && schedulers.isEmpty()) {
            log.debug("No ThreadPoolTaskExecutor/ThreadPoolTaskScheduler beans found.");
            return;
        }
        
        executors.forEach(this::logExecutor);
        schedulers.forEach(this::logScheduler);
    }
    
    /**
     * Log a ThreadPoolTaskExecutor with live metrics from its underlying ThreadPoolExecutor.
     */
    private void logExecutor(String name, ThreadPoolTaskExecutor ex) {
        ThreadPoolExecutor tp = ex.getThreadPoolExecutor();
        PoolMetrics m = snapshot(tp);
        
        log.atLevel(level).log(
                "TP-EXEC name={}, prefix={}, core={}/max={}, pool={}, active={}, " +
                        "queued={}/remCap={}, completed={}, task={}, largest={}",
                name,
                ex.getThreadNamePrefix(),
                ex.getCorePoolSize(), ex.getMaxPoolSize(),
                m.poolSize, m.active,
                m.queueSize, m.queueRemaining,
                m.completed, m.taskCount, m.largest
        );
    }
    
    /**
     * Log a ThreadPoolTaskScheduler with live metrics from its ScheduledThreadPoolExecutor.
     */
    private void logScheduler(String name, ThreadPoolTaskScheduler sch) {
        ScheduledThreadPoolExecutor stpe = sch.getScheduledThreadPoolExecutor();
        PoolMetrics m = snapshot(stpe);
        
        log.atLevel(level).log(
                "TP-SCHED name={}, prefix={}, configuredPool={}, currentPool={}, active={}, " +
                        "queued={}/remCap={}, completed={}, task={}",
                name,
                sch.getThreadNamePrefix(),
                stpe.getCorePoolSize(),
                m.poolSize,
                m.active,
                m.queueSize,
                m.queueRemaining,
                m.completed,
                m.taskCount
        );
    }
    
    private static PoolMetrics snapshot(ThreadPoolExecutor tp) {
        if (tp == null) {
            return PoolMetrics.unavailable();
        }
        
        final int queueSize = (tp.getQueue() != null) ? tp.getQueue().size() : -1;
        final int queueRemaining = (tp.getQueue() != null) ? tp.getQueue().remainingCapacity() : -1;
        
        return new PoolMetrics(
                tp.getPoolSize(),
                tp.getActiveCount(),
                queueSize,
                queueRemaining,
                tp.getTaskCount(),
                tp.getCompletedTaskCount(),
                tp.getLargestPoolSize()
        );
    }
    
    private record PoolMetrics(int poolSize, int active, int queueSize, int queueRemaining, long taskCount,
                               long completed, int largest) {
        static PoolMetrics unavailable() {
            return new PoolMetrics(-1, -1, -1, -1, -1L, -1L, -1);
        }
    }
}
