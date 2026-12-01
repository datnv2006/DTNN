package com.fis.jobrunr.service.impl;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fis.common.util.ClassUtils;
import com.fis.common.util.JsonUtils;
import com.fis.common.util.ValidationUtils;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.ApplicationContextUtils;
import com.fis.jobrunr.base.BaseThread;
import com.fis.jobrunr.base.JobRunrConstants;
import com.fis.jobrunr.entity.ThreadManagement;
import com.fis.jobrunr.model.request.JobRequest;
import com.fis.jobrunr.repository.ThreadManagementRepository;
import com.fis.jobrunr.service.JobService;
import com.fis.jobrunr.service.ThreadGroupService;
import com.fis.jobrunr.service.ThreadManagementService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jobrunr.jobs.lambdas.JobLambda;
import org.jobrunr.scheduling.BackgroundJob;
import org.jobrunr.scheduling.JobBuilder;
import org.jobrunr.scheduling.JobScheduler;
import org.jobrunr.scheduling.RecurringJobBuilder;
import org.jobrunr.storage.JobNotFoundException;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Author: PhucVM
 * Date: 09/04/2023
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class JobServiceImpl implements JobService {

    private static final String CANNOT_GET_THREAD_INSTANCE_LOG_MESSAGE = "Cannot get instance of thread '{}'";

    private final JobScheduler jobScheduler;
    private final ThreadManagementService threadManagementService;
    private final ThreadGroupService threadGroupService;
    private final ThreadManagementRepository threadManagementRepository;
    private final MessageHelper messageHelper;

    @Override
    public void scheduleThread(@NonNull ThreadManagement thread, @NonNull BaseThread runtimeThread) {
        String threadId = thread.getId();
        String scheduleType = thread.getScheduleType();
        String scheduleValue = thread.getScheduleValue();

        // Kiểm tra và log cảnh báo nếu thiếu thông tin schedule
        if (ValidationUtils.isNullOrEmpty(scheduleType)) {
            log.warn("Cannot schedule thread '{}': scheduleType is null or empty", threadId);
            return;
        }

        if (ValidationUtils.isNullOrEmpty(scheduleValue)) {
            log.warn("Cannot schedule thread '{}': scheduleValue is null or empty", threadId);
            return;
        }

        try {
            boolean isSuccess = false;
            RecurringJobBuilder jobBuilder = RecurringJobBuilder.aRecurringJob()
                    .withId(threadId)
                    .withName(thread.getName())
                    .withDetails(getJobDetail(thread, runtimeThread));
            if (scheduleType.equalsIgnoreCase(JobRunrConstants.ScheduleType.CRON)) {
                jobScheduler.createRecurrently(jobBuilder.withCron(scheduleValue));
                isSuccess = true;
            } else if (scheduleType.equalsIgnoreCase(JobRunrConstants.ScheduleType.DURATION)) {
                jobScheduler.createRecurrently(jobBuilder.withInterval(Duration.parse(scheduleValue)));
                isSuccess = true;
            } else if (scheduleType.equalsIgnoreCase(JobRunrConstants.ScheduleType.DELAY)) {
                jobScheduler.createRecurrently(jobBuilder.withInterval(Duration.ofMillis(Long.parseLong(scheduleValue))));
                isSuccess = true;
            } else {
                log.warn("Cannot schedule thread '{}': unknown scheduleType '{}'", threadId, scheduleType);
                return;
            }

            if (isSuccess) {
                log.info("Started thread '{}' [{}] with {}={}", threadId, thread.getClassName(), scheduleType, scheduleValue);
            }
        } catch (Exception ex) {
            log.error("Error when scheduling thread '{}'", threadId);
            log.error(ex.getMessage(), ex);
            throw ex;
        }
    }

    @Override
    public void recurringJob(String threadId) {
        checkNullThreadId(threadId);
        ThreadManagement thread = getThreadById(threadId);

        recurringJob(thread);
    }

    @Override
    public void recurringJob(ThreadManagement thread, Map<String, Object> params, boolean checkAutoStart) {
        checkNullThread(thread);

        String className = thread.getClassName();
        Integer autoStart = thread.getAutoStart();
        if (!ValidationUtils.isNullOrEmpty(className)) {
            BaseThread runtimeThread = getBaseThreadInstance(thread.getId(), className);
            if (runtimeThread == null) {
                log.warn("Cannot get instance of class '{}'", className);
                return;
            }
            // set params
            Map<String, Object> threadParams;
            if (!ValidationUtils.isNullOrEmpty(params)) {
                threadParams = params;
            } else {
                threadParams = getConfigParams(thread.getParams());
            }
            runtimeThread.setParams(threadParams);

            if (!checkAutoStart || (autoStart != null && autoStart.equals(1))) {
                // schedule thread
                scheduleThread(thread, runtimeThread);
            }
        }
    }

    @Override
    public void recurringJob(ThreadManagement thread) {
        recurringJob(thread, null, false);
    }

    @Override
    public void recurringAllJob(String groupId) {
        List<ThreadManagement> threadManagementList = getThreadsInGroupTree(groupId)
                .stream().filter(it -> it.getStatus() == 1).toList();
        for (ThreadManagement threadManagement : threadManagementList) {
            recurringJob(threadManagement);
        }
    }

    @Override
    public void recurringJob(String threadId, JobRequest jobRequest) {
        checkNullThreadId(threadId);

        if (jobRequest == null) {
            throw new IllegalArgumentException(messageHelper.getMessage("jobrunr.job.validation.request.required", threadId));
        }

        ThreadManagement thread = getThreadById(threadId);
        if (!ValidationUtils.isNullOrEmpty(jobRequest.getName())) {
            thread.setName(jobRequest.getName());
        }
        if (!ValidationUtils.isNullOrEmpty(jobRequest.getScheduleType())
            && !ValidationUtils.isNullOrEmpty(jobRequest.getScheduleValue())) {
            thread.setScheduleType(jobRequest.getScheduleType());
            thread.setScheduleValue(jobRequest.getScheduleValue());
        }
        if (!ValidationUtils.isNullOrEmpty(jobRequest.getLockAtLeast())) {
            thread.setLockAtLeast(jobRequest.getLockAtLeast());
        }
        if (!ValidationUtils.isNullOrEmpty(jobRequest.getLockAtMost())) {
            thread.setLockAtMost(jobRequest.getLockAtMost());
        }
        thread.setShedLock(jobRequest.getSchedLock());

        recurringJob(thread, jobRequest.getParams(), false);
    }

    @Override
    public void enqueueingJob(String threadId) {
        checkNullThreadId(threadId);

        ThreadManagement thread = getThreadById(threadId);

        log.info("Enqueueing job '{}' [{}]", threadId, thread.getClassName());
        BaseThread runtimeThread = getBaseThreadInstance(threadId, thread.getClassName());
        if (runtimeThread == null) {
            log.warn(CANNOT_GET_THREAD_INSTANCE_LOG_MESSAGE, threadId);
            return;
        }

        runtimeThread.setParams(getConfigParams(thread.getParams()));

        BackgroundJob.create(getJob(thread, runtimeThread));
    }

    @Override
    public void enqueueingJobByName(String threadName) {
        if (ValidationUtils.isNullOrEmpty(threadName)) {
            throw new IllegalArgumentException(messageHelper.getMessage("jobrunr.thread.validation.name.required"));
        }

        ThreadManagement thread = threadManagementRepository.findByName(threadName)
                .orElseThrow(() -> new IllegalArgumentException(
                        messageHelper.getMessage("jobrunr.thread.notFoundByName", threadName)));

        log.info("Enqueueing job by name '{}' [{}]", threadName, thread.getClassName());
        BaseThread runtimeThread = getBaseThreadInstance(thread.getId(), thread.getClassName());
        if (runtimeThread == null) {
            log.warn(CANNOT_GET_THREAD_INSTANCE_LOG_MESSAGE, threadName);
            return;
        }

        runtimeThread.setParams(getConfigParams(thread.getParams()));

        BackgroundJob.create(getJob(thread, runtimeThread));
    }

    @Override
    public void enqueueingAllJob(String groupId) {
        List<ThreadManagement> threadManagementList = getThreadsInGroupTree(groupId);
        for (ThreadManagement thread : threadManagementList) {
            log.info("Enqueueing job '{}' [{}]", thread.getName(), thread.getClassName());
            BaseThread runtimeThread = getBaseThreadInstance(thread.getId(), thread.getClassName());
            if (runtimeThread == null) {
                log.warn(CANNOT_GET_THREAD_INSTANCE_LOG_MESSAGE, thread.getName());
                return;
            }

            runtimeThread.setParams(getConfigParams(thread.getParams()));

            BackgroundJob.create(getJob(thread, runtimeThread));
        }
    }

    @Override
    public void schedulingJob(String threadId, Instant scheduleTime) {
        checkNullThreadId(threadId);

        ThreadManagement thread = getThreadById(threadId);

        log.info("Scheduling job '{}' [{}] with duration={} ", threadId, thread.getClassName(), scheduleTime);
        BaseThread runtimeThread = getBaseThreadInstance(threadId, thread.getClassName());
        if (runtimeThread == null) {
            log.warn(CANNOT_GET_THREAD_INSTANCE_LOG_MESSAGE, threadId);
            return;
        }

        runtimeThread.setParams(getConfigParams(thread.getParams()));

        BackgroundJob.create(getJob(thread, runtimeThread).scheduleAt(scheduleTime));
    }

    @Override
    public JobLambda getJobDetail(@NonNull ThreadManagement thread, @NonNull BaseThread runtimeThread) {
        String threadId = thread.getId();
        if (thread.getShedLock().equals(0)) {
            return () -> runtimeThread.runWithoutLock(threadId);
        } else {
            String lockAtLeast = thread.getLockAtLeast();
            String lockAtMost = thread.getLockAtMost();

            log.info("Thread '{}' use scheduler lock: lock-at-least='{}', lock-at-most='{}'", threadId, lockAtLeast, lockAtMost);
            return () -> runtimeThread.runWithLock(threadId, lockAtLeast, lockAtMost);
        }
    }

    @Override
    public BaseThread getBaseThreadInstance(String threadId, String className) {
        if (!ValidationUtils.isNullOrEmpty(className)) {
            Class<?> threadClass = ClassUtils.load(className);
            if (!BaseThread.class.isAssignableFrom(threadClass)) {
                throw new IllegalArgumentException(
                        messageHelper.getMessage("jobrunr.thread.validation.className.notJobThread", className));
            }

            BaseThread threadInstance = getBaseThreadInstance(threadId, threadClass);
            if (threadInstance != null) {
                return threadInstance;
            }

            threadInstance = getBaseThreadByType(threadClass);
            if (threadInstance != null) {
                log.debug("Found existing bean of type '{}' in context", threadClass.getName());
                return threadInstance;
            }

            try {
                log.info("Register new bean '{}' for class {}", threadId, threadClass.getName());
                // Use raw type to avoid unchecked cast warning - Spring will handle type safety
                @SuppressWarnings("unchecked")
                Class<Object> beanClass = (Class<Object>) threadClass;
                ApplicationContextUtils.registerBeanDefinition(threadId, beanClass, null);
                return getBaseThreadInstance(threadId, threadClass);
            } catch (Exception e) {
                log.error("Failed to register bean for thread '{}': {}", threadId, e.getMessage());
                return null;
            }
        }

        return null;
    }

    private BaseThread getBaseThreadInstance(String threadId, Class<?> threadClass) {
        try {
            Object threadInstance = ApplicationContextUtils.getBean(threadId, threadClass);
            if (isValidThread(threadInstance)) {
                return (BaseThread) threadInstance;
            }
        } catch (Exception e) {
            log.debug("Cannot get bean by name '{}': {}", threadId, e.getMessage());
        }
        return null;
    }

    private BaseThread getBaseThreadByType(Class<?> threadClass) {
        try {
            Object threadInstance = ApplicationContextUtils.getBean(threadClass);
            if (isValidThread(threadInstance)) {
                return (BaseThread) threadInstance;
            }
        } catch (Exception e) {
            log.debug("Cannot get bean by type '{}': {}", threadClass.getName(), e.getMessage());
        }
        return null;
    }

    @Override
    public boolean isValidThread(Object threadInstance) {
        return threadInstance instanceof BaseThread;
    }

    @Override
    public Map<String, Object> getConfigParams(String configParams) {
        Map<String, Object> params = new HashMap<>();
        if (!ValidationUtils.isNullOrEmpty(configParams) && JsonUtils.isValidJson(configParams)) {
            Map<String, Object> jsonMap = JsonUtils.fromJson(configParams, new TypeReference<>() {
            });
            if (jsonMap != null) {
                params.putAll(jsonMap);
            }
        }

        return params;
    }

    @Override
    public ThreadManagement getThreadById(String id) {
        return threadManagementService.findById(id).orElseThrow(() -> new RuntimeException(
                messageHelper.getMessage("jobrunr.thread.notFound", id)));
    }

    @Override
    public JobBuilder getJob(@NonNull ThreadManagement thread, @NonNull BaseThread runtimeThread) {
        return JobBuilder.aJob()
                .withName(thread.getName())
                .withDetails(getJobDetail(thread, runtimeThread));
    }

    @Override
    public void deleteJob(String id) {
        try {
            BackgroundJob.deleteRecurringJob(id);
        } catch (JobNotFoundException ignored) {
            // A thread may have been created without starting its recurring job.
        }
        if (ValidationUtils.isUUIDString(id)) {
            try {
                BackgroundJob.delete(UUID.fromString(id));
            } catch (JobNotFoundException ex) {
                log.debug("No one-time job found for id '{}'; it may already be completed or deleted: {}",
                        id, ex.getMessage());
            }
        }
    }

    @Override
    public void deleteThreadAndJob(String id) {
        this.deleteJob(id);
        threadManagementRepository.deleteById(id);
    }

    @Override
    public void deleteAllJob(String groupId) {
        List<ThreadManagement> threadManagementList = getThreadsInGroupTree(groupId);
        for (ThreadManagement threadManagement : threadManagementList) {
            this.deleteJob(threadManagement.getId());
        }
    }

    private List<ThreadManagement> getThreadsInGroupTree(String groupId) {
        return threadManagementRepository.findAllByGroupIdIn(
                threadGroupService.getFlatGroupIDsRecursive(UUID.fromString(groupId)));
    }

    private void checkNullThreadId(String threadId) {
        if (ValidationUtils.isNullOrEmpty(threadId)) {
            throw new IllegalArgumentException(messageHelper.getMessage("jobrunr.thread.validation.id.required"));
        }
    }

    private void checkNullThread(ThreadManagement thread) {
        if (thread == null) {
            throw new IllegalArgumentException(messageHelper.getMessage("jobrunr.thread.validation.required"));
        }
    }
}
