package com.fis.file.service.impl;

import com.fis.file.service.FileStorageManager;
import com.fis.file.service.FileStorageService;
import org.springframework.util.StringUtils;

import java.util.Collections;
import java.util.Map;
import java.util.Objects;

/**
 * @author Phuc Vu Minh
 * @since 07/09/2025
 */
public record DefaultFileStorageManager(
        String defaultId,
        Map<String, FileStorageService> services) implements FileStorageManager {
    
    public DefaultFileStorageManager(String defaultId, Map<String, FileStorageService> services) {
        this.defaultId = Objects.requireNonNull(defaultId, "defaultId");
        this.services = Objects.requireNonNull(services, "services");
    }
    
    @Override
    public FileStorageService getDefault() {
        if (services.isEmpty()) {
            throw new IllegalStateException("No file storage configured. Please define at least one storage under file.storages[*].");
        }
        if (StringUtils.hasText(defaultId)) {
            FileStorageService svc = services.get(defaultId);
            if (svc != null) {
                return svc;
            }
        }
        return services.values().iterator().next();
    }
    
    @Override
    public FileStorageService get(String storageId) {
        if (storageId == null || storageId.trim().isEmpty()) {
            return getDefault();
        }
        FileStorageService svc = services.get(storageId);
        if (svc == null) {
            throw new IllegalArgumentException("Storage not found: " + storageId);
        }
        return svc;
    }
    
    @Override
    public Map<String, FileStorageService> getAll() {
        return Collections.unmodifiableMap(services);
    }
}
