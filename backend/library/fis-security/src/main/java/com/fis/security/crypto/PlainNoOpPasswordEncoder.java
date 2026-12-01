package com.fis.security.crypto;

import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Minimal no-op {@link PasswordEncoder} implementation (non-deprecated).
 * <p>
 * Use for local/dev only. It stores and compares raw passwords as-is.
 * Do NOT use in production.
 *
 * @author Phuc Vu Minh
 * @since 17/09/2025
 */
public final class PlainNoOpPasswordEncoder implements PasswordEncoder {
    
    /**
     * Returns the input as-is (no hashing).
     */
    @Override
    public String encode(CharSequence rawPassword) {
        return rawPassword == null ? "" : rawPassword.toString();
    }
    
    /**
     * Simple equality check between raw and stored value.
     */
    @Override
    public boolean matches(CharSequence rawPassword, String encodedPassword) {
        String raw = rawPassword == null ? "" : rawPassword.toString();
        String enc = encodedPassword == null ? "" : encodedPassword;
        return enc.equals(raw);
    }
    
    /**
     * No upgrade path for no-op encoding.
     */
    @Override
    public boolean upgradeEncoding(String encodedPassword) {
        return false;
    }
}
