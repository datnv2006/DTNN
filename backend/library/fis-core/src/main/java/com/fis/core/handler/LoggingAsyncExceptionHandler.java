package com.fis.core.handler;

import lombok.extern.slf4j.Slf4j;
import org.springframework.aop.interceptor.AsyncUncaughtExceptionHandler;
import org.springframework.lang.NonNull;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * @author Phuc Vu Minh
 * @since 17/08/2025
 */
@Slf4j
public class LoggingAsyncExceptionHandler implements AsyncUncaughtExceptionHandler {
    
    private static final int PARAM_MAX_LEN = 128;
    private static final String ELLIPSIS = "…";
    private static final String PARAM_DELIM = ", ";
    
    @Override
    public void handleUncaughtException(@NonNull Throwable ex, Method method, @NonNull Object... params) {
        final String paramStr = buildParamString(params);
        
        log.error("Uncaught @Async exception in {}#{}({})",
                method.getDeclaringClass().getName(), method.getName(), paramStr, ex);
    }
    
    /**
     * Build a concise representation of the method parameters for logging.
     *
     * @param params varargs parameters (defensively tolerates {@code null})
     * @return comma-separated, truncated parameter string (never {@code null})
     */
    private static String buildParamString(Object[] params) {
        if (params == null || params.length == 0) {
            return "";
        }
        return Arrays.stream(params)
                .map(String::valueOf)
                .map(LoggingAsyncExceptionHandler::abbreviate)
                .collect(Collectors.joining(PARAM_DELIM));
    }
    
    /**
     * Abbreviate a string to {@link #PARAM_MAX_LEN} characters,
     * appending an ellipsis when truncation occurs.
     *
     * @param s input string (never {@code null})
     * @return original string if within limit; otherwise truncated with ellipsis
     */
    private static String abbreviate(String s) {
        if (s.length() <= PARAM_MAX_LEN) {
            return s;
        }
        return s.substring(0, PARAM_MAX_LEN) + ELLIPSIS;
    }
}
