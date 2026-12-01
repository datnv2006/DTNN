package com.fis.file.service;

import java.util.Map;

/**
 * @author Phuc Vu Minh
 * @since 07/09/2025
 */
public interface FileStorageManager {
    
    /**
     * Get the default storage service.
     *
     * @return the default {@link FileStorageService}, never {@code null}
     * @throws IllegalStateException if the configured default storage does not exist
     */
    FileStorageService getDefault();
    
    /**
     * Get a storage service by its identifier.
     * <p>
     * If {@code storageId} is {@code null} or blank, the default storage will be returned.
     * If the identifier is provided but not found in the registry, an exception is thrown.
     * </p>
     *
     * @param storageId the identifier of the storage, may be {@code null} or blank
     * @return the corresponding {@link FileStorageService}, or the default one if {@code null}/blank
     * @throws IllegalArgumentException if a non-blank {@code storageId} is not found
     */
    FileStorageService get(String storageId);
    
    /**
     * Get all available storage services.
     * <p>
     * The returned map is typically unmodifiable and preserves insertion order.
     * </p>
     *
     * @return a map of storageId to {@link FileStorageService}, never {@code null} (may be empty)
     */
    Map<String, FileStorageService> getAll();
}
