package com.fis.file.constants;

/**
 * @author Phuc Vu Minh
 * @since 07/09/2025
 */
public enum FileNameStrategy {
    
    /**
     * Sanitized original
     */
    ORIGINAL,
    
    /**
     * UUID
     */
    UUID,
    
    /**
     * UUID + original ext
     */
    UUID_WITH_EXT,
    
    /**
     * Sanitized name + yyyyMMddHHmmssSSS + ext
     */
    NAME_TIMESTAMP,
    
    /**
     * Token pattern
     */
    CUSTOM_PATTERN
}
