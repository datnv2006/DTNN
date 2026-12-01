package com.fis.file.constants;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * @author Phuc Vu Minh
 * @since 18/09/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class FileStorageBeanNames {
    
    public static final String FILE_STORAGE_SERVICES = "fileStorageServices";
    public static final String DEFAULT_FILE_STORAGE_SERVICE = "fileStorageService";
    
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class Prefix {
        public static final String FILE_STORAGE_SERVICE = "fileStorageService#";
    }
}
