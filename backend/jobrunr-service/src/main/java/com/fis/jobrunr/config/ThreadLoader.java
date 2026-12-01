package com.fis.jobrunr.config;

import com.fis.common.util.ValidationUtils;
import com.fis.core.util.ApplicationContextUtils;
import com.fis.jobrunr.entity.ThreadManagement;
import com.fis.jobrunr.service.JobService;
import com.fis.jobrunr.service.ThreadManagementService;
import lombok.extern.slf4j.Slf4j;
import org.jobrunr.server.BackgroundJobServer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/**
 * ThreadLoader - Tự động load và schedule các thread khi service khởi động
 * 
 * @author PhucVM
 * @since 05/04/2023
 */
@Slf4j
@Component
@ConditionalOnBean(ApplicationContextUtils.class)
@ConditionalOnProperty(name = "jobrunr.background-job-server.enabled", havingValue = "true")
public class ThreadLoader {
    
    private final ThreadManagementService threadManagementService;
    private final Optional<BackgroundJobServer> backgroundJobServer;
    private final JobService jobService;
    
    /**
     * Time to waiting for background job server is announce.
     */
    @Value("${fis.jobrunr.wait-background-job-server:10000}")
    private long waitBackgroundJobServer;
    private static final long WAIT_TIME = 100; // milliseconds
    
    @Autowired
    public ThreadLoader(ThreadManagementService threadManagementService,
                        Optional<BackgroundJobServer> backgroundJobServer,
                        JobService jobService) {
        this.threadManagementService = threadManagementService;
        this.backgroundJobServer = backgroundJobServer;
        this.jobService = jobService;
    }
    
    /**
     * Load threads sau khi application đã ready hoàn toàn
     * Sử dụng ApplicationReadyEvent để đảm bảo tất cả beans đã được khởi tạo
     */
    @Async
    @EventListener(ApplicationReadyEvent.class)
    public void loadThread() throws Exception {
        log.info("Application is ready. Starting ThreadLoader...");
        
        // Kiểm tra BackgroundJobServer có tồn tại không
        if (backgroundJobServer.isEmpty()) {
            log.warn("BackgroundJobServer bean not found. ThreadLoader will not load threads automatically.");
            log.warn("Make sure jobrunr.background-job-server.enabled=true in configuration.");
            return;
        }
        
        BackgroundJobServer jobServer = backgroundJobServer.get();
        
        // Chờ một chút để BackgroundJobServer hoàn tất khởi động
        log.info("Waiting for BackgroundJobServer to be fully initialized...");
        TimeUnit.SECONDS.sleep(2);
        
        long startTime = System.currentTimeMillis();
        
        // Chờ background job server announce
        while (!jobServer.isAnnounced() && (System.currentTimeMillis() - startTime) < waitBackgroundJobServer) {
            log.debug("Waiting for background job server to be announced...");
            TimeUnit.MILLISECONDS.sleep(WAIT_TIME);
        }
        
        if (!jobServer.isAnnounced()) {
            log.warn("Background job server is not announced after {}ms.", waitBackgroundJobServer);
            log.warn("Threads will still be loaded, but may not execute immediately.");
        } else {
            log.info("Background job server is announced!");
        }
        
        // Load và schedule threads
        List<ThreadManagement> threadManagements = threadManagementService.getAllActiveThread();
        log.info("Starting to load {} thread(s) with auto_start=1", threadManagements.size());
        
        if (ValidationUtils.isNullOrEmpty(threadManagements)) {
            log.info("No active threads found to load.");
            return;
        }
        
        int successCount = 0;
        int failCount = 0;
        
        for (ThreadManagement thread : threadManagements) {
            try {
                recurringJob(thread);
                successCount++;
            } catch (Exception ex) {
                failCount++;
                log.error("Failed to load thread '{}': {}", thread.getId(), ex.getMessage());
            }
        }
        
        log.info("Finished loading threads. Success: {}, Failed: {}", successCount, failCount);
    }
    
    private void recurringJob(ThreadManagement thread) {
        try {
            jobService.recurringJob(thread, null, true);
        } catch (Exception ex) {
            log.error(ex.getMessage(), ex);
        }
    }
}
