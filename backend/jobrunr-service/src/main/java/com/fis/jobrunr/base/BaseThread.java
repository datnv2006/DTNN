package com.fis.jobrunr.base;

import com.fis.core.helper.MessageHelper;
import com.fis.core.util.ApplicationContextUtils;
import com.fis.jobrunr.entity.ThreadManagement;
import com.fis.jobrunr.service.JobService;
import lombok.Getter;
import lombok.Setter;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockingTaskExecutor;
import org.jobrunr.jobs.context.JobContext;
import org.jobrunr.jobs.context.JobRunrDashboardLogger;
import org.jobrunr.server.runner.ThreadLocalJobContext;
import org.mvel2.MVEL;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.lang.NonNull;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Author: PhucVM
 * Date: 04/04/2023
 */
@Getter
@Setter
public abstract class BaseThread implements JobRunrThread {
    
    protected Logger logger = new JobRunrDashboardLogger(LoggerFactory.getLogger(getClass()));
    protected final Map<String, Object> params = new ConcurrentHashMap<>();
    protected final AtomicBoolean isPrepareParams = new AtomicBoolean(false);
    protected String tenantId;
    private MessageHelper messageHelper;
    
    /** Spring inject khi thread là bean; thread tạo ngoài context (vd unit test) để null. */
    @Autowired
    public void setMessageHelper(MessageHelper messageHelper) {
        this.messageHelper = messageHelper;
    }
    
    /** Lấy message i18n theo key; thread tạo ngoài Spring context (chưa có MessageHelper) thì trả về chính key. */
    protected String getMessage(String key, Object... args) {
        return messageHelper == null ? key : messageHelper.getMessage(key, args);
    }
    
    public void setParams(Map<String, Object> params) {
        if (params != null) {
            this.params.clear();
            this.params.putAll(params);
            isPrepareParams.set(false);
        }
    }
    
    protected JobContext getJobContext() {
        return ThreadLocalJobContext.getJobContext();
    }
    
    /**
     * Prepare parameters before process
     */
    protected void prepareParams() {
    }
    
    protected void beforeRun() {
        if (!isPrepareParams.get()) {
            prepareParams();
            isPrepareParams.set(true);
        }
    }
    
    protected void afterRun() {
        // clear tenant context
    }

    /**
     * Nạp lại params từ DB theo threadId trước mỗi lần chạy job.
     * Tránh lỗi params rỗng do bean singleton bị ghi đè hoặc job chạy trước khi ThreadLoader setParams.
     */
    protected void reloadParamsFromDb(@NonNull String threadId) {
        try {
            JobService jobService = ApplicationContextUtils.getBean(JobService.class);
            ThreadManagement management = jobService.getThreadById(threadId);
            setParams(jobService.getConfigParams(management.getParams()));
        } catch (Exception ex) {
            logger.warn("Cannot reload params from DB for thread '{}': {}", threadId, ex.getMessage());
        }
    }
    
    public void runWithLock(@NonNull String threadId,
                            @NonNull String lockAtLeast,
                            @NonNull String lockAtMost) {
        checkEmptyThreadId(threadId);
        
        if (lockAtLeast.isEmpty()) {
            throw new IllegalArgumentException(getMessage("jobrunr.thread.validation.lockAtLeast.required"));
        }
        if (lockAtMost.isEmpty()) {
            throw new IllegalArgumentException(getMessage("jobrunr.thread.validation.lockAtMost.required"));
        }
        
        logger.info("Scheduling job '{}' with shed-lock (cluster-safe)", threadId);

        reloadParamsFromDb(threadId);
        this.beforeRun();
        
        LockConfiguration lockConfiguration = new LockConfiguration(Instant.now(), threadId, Duration.parse(lockAtMost), Duration.parse(lockAtLeast));
        Runnable runnable = () -> {
            try {
                this.run();
            } catch (RuntimeException ex) {
                throw jobFailure(threadId, ex);
            } finally {
                this.afterRun();
                logger.info("Finished job '{}'", threadId);
            }
        };
        
        LockingTaskExecutor lockingTaskExecutor = ApplicationContextUtils.getBean(LockingTaskExecutor.class);
        Objects.requireNonNull(lockingTaskExecutor,
                        "LockingTaskExecutor has not been initiated!")
                .executeWithLock(runnable, lockConfiguration);
    }
    
    public void runWithoutLock(@NonNull String threadId) {
        checkEmptyThreadId(threadId);
        logger.info("Scheduling job '{}' without shed-lock", threadId);

        reloadParamsFromDb(threadId);
        this.beforeRun();
        try {
            this.run();
        } catch (RuntimeException ex) {
            throw jobFailure(threadId, ex);
        } finally {
            this.afterRun();
            logger.info("Finished job '{}'", threadId);
        }
    }

    /**
     * Bọc lỗi của job kèm mã tiến trình rồi để tầng trên (JobRunr) ghi log một lần,
     * thay vì vừa log vừa ném lại cùng một exception.
     */
    private IllegalStateException jobFailure(String threadId, RuntimeException ex) {
        return new IllegalStateException(getMessage("jobrunr.thread.run.failed", threadId, ex.getMessage()), ex);
    }
    
    private void checkEmptyThreadId(String threadId) {
        if (threadId.isEmpty()) {
            throw new IllegalArgumentException(getMessage("jobrunr.thread.validation.id.required"));
        }
    }
    
    /* Begin: Param utils */
    
    public <T> T getParamValue(String paramName, T defaultValue, Class<T> aClass) {
        try {
            T value = MVEL.eval(paramName, params, aClass);
            return value != null ? value : defaultValue;
        } catch (Exception ex) {
            return defaultValue;
        }
    }
    
    public <T> T getParamValue(String paramName, Class<T> aClass) {
        return getParamValue(paramName, null, aClass);
    }
    
    public Integer getIntValue(String paramName) {
        return getParamValue(paramName, Integer.class);
    }
    
    public Long getLongValue(String paramName) {
        return getParamValue(paramName, Long.class);
    }
    
    public Double getDoubleValue(String paramName) {
        return getParamValue(paramName, Double.class);
    }
    
    public String getStringValue(String paramName) {
        return getParamValue(paramName, String.class);
    }
    
    public Boolean getBooleanValue(String paramName) {
        return getParamValue(paramName, Boolean.class);
    }
    
    public List<Object> getDataList(String paramName) {
        return getDataList(paramName, Object.class);
    }
    
    public <T> List<T> getDataList(String paramName, Class<T> type) {
        List<T> result = new ArrayList<>();
        List<?> dataList = getParamValue(paramName, List.class);
        if (dataList != null) {
            dataList.forEach(e -> {
                if (type.isInstance(e)) {
                    result.add(type.cast(e));
                }
            });
        }
        
        return result;
    }
    
    public <K, V> Map<K, V> getDataMap(String paramName, Class<K> keyType, Class<V> valueType) {
        Map<K, V> result = new HashMap<>();
        Map<?, ?> dataMap = getParamValue(paramName, Map.class);
        if (dataMap != null) {
            dataMap.forEach((k, v) -> {
                if (keyType.isInstance(k) && valueType.isInstance(v)) {
                    result.put(keyType.cast(k), valueType.cast(v));
                }
            });
        }
        
        return result;
    }
    
    /* End: Param utils */
}
