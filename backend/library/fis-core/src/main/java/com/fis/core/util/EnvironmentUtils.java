package com.fis.core.util;

import io.github.cdimascio.dotenv.Dotenv;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * @author Phuc Vu Minh
 * @since 28/07/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class EnvironmentUtils {
    
    private static final Dotenv DOTENV;
    
    static {
        DOTENV = Dotenv.configure()
                .directory("./") // Set the directory where .env is located
                .ignoreIfMalformed()
                .ignoreIfMissing()
                .load();
    }
    
    /**
     * Retrieve the value of a given environment variable.
     *
     * @param key The environment variable key.
     * @return The value of the environment variable, or null if not found.
     */
    public static String getEnv(String key) {
        return DOTENV.get(key);
    }
    
    /**
     * Retrieve the value of a given environment variable with a default value.
     *
     * @param key          The environment variable key.
     * @param defaultValue The default value to return if the key is not found.
     * @return The value of the environment variable, or the default value if not found.
     */
    public static String getEnv(String key, String defaultValue) {
        return DOTENV.get(key, defaultValue);
    }
}
