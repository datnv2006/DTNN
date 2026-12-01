package com.fis.file.constants;

/**
 * @author Phuc Vu Minh
 * @since 09/09/2025
 */
public enum ChecksumAlgorithm {
    
    /**
     * Do not calculate checksum.
     */
    NONE,
    
    /**
     * SHA-256 digest. Secure, stronger integrity guarantee.
     */
    SHA256
}
