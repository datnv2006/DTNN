package com.fis.jobrunr.service;

import com.fis.jobrunr.base.BaseThread;
import com.fis.jobrunr.entity.ThreadManagement;
import com.fis.jobrunr.model.request.JobRequest;
import org.jobrunr.jobs.lambdas.JobLambda;
import org.jobrunr.scheduling.JobBuilder;

import java.time.Instant;
import java.util.Map;

/**
 * Author: PhucVM
 * Date: 09/04/2023
 */
public interface JobService {
    
    void scheduleThread(ThreadManagement thread, BaseThread runtimeThread);
    
    void recurringJob(String threadId);
    
    void recurringJob(ThreadManagement thread, Map<String, Object> params, boolean checkAutoStart);
    
    void recurringJob(ThreadManagement thread);
    
    void recurringJob(String threadId, JobRequest jobRequest);
    
    void enqueueingJob(String threadId);
    
    void enqueueingJobByName(String threadName);
    
    void schedulingJob(String threadId, Instant scheduleTime);
    
    JobLambda getJobDetail(ThreadManagement thread, BaseThread runtimeThread);
    
    BaseThread getBaseThreadInstance(String threadId, String className);
    
    boolean isValidThread(Object threadInstance);
    
    Map<String, Object> getConfigParams(String configParams);
    
    ThreadManagement getThreadById(String id);
    
    JobBuilder getJob(ThreadManagement thread, BaseThread runtimeThread);
    
    void deleteJob(String id);

    void deleteThreadAndJob(String id);

    void deleteAllJob(String groupId);

    void recurringAllJob(String groupId);

    void enqueueingAllJob(String groupId);
}
