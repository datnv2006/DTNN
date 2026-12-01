package com.fis.bpm.read.service.impl;

import com.fis.bpm.read.service.BpmnXmlCache;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.flowable.engine.RepositoryService;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * {@link BpmnXmlCache} backed by Flowable {@link RepositoryService#getProcessModel(String)}.
 * Caching is provided by {@code fis-cache} ({@code CacheAutoConfig}, auto-configured on the
 * classpath — no extra {@code @EnableCaching} needed here).
 *
 * @author Phuc Vu Minh
 * @since 06/07/2026
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BpmnXmlCacheImpl implements BpmnXmlCache {

    private static final String CACHE_NAME = "bpmnXmlByDefId";

    private final RepositoryService repositoryService;

    @Cacheable(cacheNames = CACHE_NAME, key = "#processDefinitionId", unless = "#result == null")
    @Override
    public String getXml(@NonNull String processDefinitionId) {
        try (InputStream is = repositoryService.getProcessModel(processDefinitionId)) {
            if (is == null) {
                log.warn("No BPMN model found for processDefinitionId='{}'", processDefinitionId);
                return null;
            }
            return new String(is.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException ex) {
            log.warn("Failed to read BPMN XML for processDefinitionId='{}': {}", processDefinitionId, ex.getMessage());
            return null;
        }
    }
}
