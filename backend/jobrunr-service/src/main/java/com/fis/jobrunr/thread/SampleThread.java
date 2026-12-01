package com.fis.jobrunr.thread;

import com.fis.jobrunr.base.BaseThread;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/**
 * Sample Thread - Demo thread cho JobRunr
 */
@Slf4j
@Component
@Scope("prototype")
public class SampleThread extends BaseThread {
    @Override
    public void run() {
        log.info("===============================================");
        log.info("Sample Thread is running!");
        log.info("Thread ID: {}", Thread.currentThread().getName());
        log.info("===============================================");
    }
}
