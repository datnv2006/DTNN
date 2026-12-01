package com.fis.file.util;

import com.fis.file.constants.ChecksumAlgorithm;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.codec.binary.Hex;
import org.apache.commons.codec.digest.DigestUtils;

import java.io.IOException;
import java.io.InputStream;
import java.security.DigestInputStream;
import java.security.MessageDigest;

/**
 * @author Phuc Vu Minh
 * @since 09/09/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ChecksumUtils {
    
    /**
     * Calculate checksum for given data according to configured algorithm.
     *
     * @param data      file content (must not be null)
     * @param algorithm checksum algorithm
     * @return hex-encoded checksum, or {@code null} if algorithm = NONE
     */
    public static String calculateChecksum(byte[] data, ChecksumAlgorithm algorithm) {
        return switch (algorithm) {
            case NONE -> null;
            case SHA256 -> DigestUtils.sha256Hex(data);
        };
    }
    
    /**
     * Calculate checksum for an InputStream.
     * <p>Consumes the stream, does NOT close it.</p>
     *
     * @param in        input stream (consumed; not closed)
     * @param algorithm checksum algorithm
     * @return hex-encoded checksum, or {@code null} if algorithm = NONE
     * @throws IOException on I/O errors
     */
    public static String calculateChecksum(InputStream in, ChecksumAlgorithm algorithm) throws IOException {
        return switch (algorithm) {
            case NONE -> null;
            case SHA256 -> DigestUtils.sha256Hex(in);
        };
    }
    
    /**
     * Wrap stream to compute checksum on-the-fly (use when uploading).
     *
     * @param in        original stream
     * @param algorithm checksum algorithm
     * @return null if NONE, otherwise a DigestInputStream
     */
    public static DigestInputStream digesting(InputStream in, ChecksumAlgorithm algorithm) {
        if (algorithm == null || algorithm == ChecksumAlgorithm.NONE) {
            return null;
        }
        return new DigestInputStream(in, DigestUtils.getSha256Digest());
    }
    
    /**
     * Convert a fully-updated MessageDigest to lowercase hex.
     */
    public static String digestHex(MessageDigest md) {
        byte[] bytes = md.digest();
        return Hex.encodeHexString(bytes);
    }
}
