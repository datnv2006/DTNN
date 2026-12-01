package com.fis.file.aop;

import com.fis.core.util.ApplicationContextUtils;
import com.fis.file.model.StoredObject;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * @author Phuc Vu Minh
 * @since 11/09/2025
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "file.events", name = "publish-on-upload", havingValue = "true")
public class FileUploadPublishAspect {
    
    @Pointcut("execution(public com.fis.file.model.StoredObject com.fis.file.service.FileStorageService+.*(..))"
            + " && !execution(* com.fis.file.service.FileStorageService+.doUploadBytes(..))"
            + " && !execution(* com.fis.file.service.FileStorageService+.doUploadStream(..))")
    void publicStoredObjectUpload() { /* Pointcut holder */ }
    
    @AfterReturning(
            pointcut = "publicStoredObjectUpload()",
            returning = "stored",
            argNames = "stored"
    )
    public void publish(final StoredObject stored) {
        if (stored == null) {
            return;
        }
        
        try {
            ApplicationContextUtils.publishEvent(stored);
            log.trace("Published StoredObject event: key={}, versionId={}", stored.getFullKey(), stored.getVersionId());
        } catch (Exception ex) {
            log.warn("Failed to publish StoredObject event for key={}", stored.getFullKey(), ex);
        }
    }
}
