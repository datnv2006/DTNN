package com.fis.core.config.async;

import com.fis.core.util.CoreUtils;
import org.slf4j.MDC;
import org.springframework.context.i18n.LocaleContext;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.core.task.TaskDecorator;
import org.springframework.lang.NonNull;

import java.util.Map;

/**
 * @author Phuc Vu Minh
 * @since 17/08/2025
 */
public class CoreTaskDecorator implements TaskDecorator {
    
    @Override
    @NonNull
    public Runnable decorate(@NonNull Runnable delegate) {
        // Capture from submitting thread (source)
        final Snapshot submitting = Snapshot.capture();
        
        return () -> {
            // Backup current (executor thread may be reused by pool)
            final Snapshot previous = Snapshot.capture();
            
            try {
                // Apply captured
                Snapshot.apply(submitting);
                
                // Run user code
                delegate.run();
            } finally {
                // Always restore previous to avoid leakage
                Snapshot.apply(previous);
            }
        };
    }
    
    private record Snapshot(Map<String, String> mdc, LocaleContext locale, Object security, String tenant) {
        
        /**
         * Capture current thread contexts.
         */
        static Snapshot capture() {
            return new Snapshot(
                    MDC.getCopyOfContextMap(),
                    LocaleContextHolder.getLocaleContext(),
                    CoreUtils.getSecurityContext(),
                    CoreUtils.getTenantId()
            );
        }
        
        /**
         * Apply this snapshot to the current thread (null = clear/reset).
         */
        static void apply(Snapshot s) {
            setMdc(s.mdc);
            LocaleContextHolder.setLocaleContext(s.locale);
            setSecurity(s.security);
            setTenant(s.tenant);
        }
        
        // region Helpers
        
        private static void setMdc(Map<String, String> mdc) {
            if (mdc != null) {
                MDC.setContextMap(mdc);
            } else {
                MDC.clear();
            }
        }
        
        private static void setSecurity(Object ctx) {
            if (ctx != null) {
                CoreUtils.setSecurityContext(ctx);
            } else {
                CoreUtils.clearSecurityContext();
            }
        }
        
        private static void setTenant(String tenant) {
            if (tenant != null) {
                CoreUtils.setTenantId(tenant);
            } else {
                CoreUtils.clearTenant();
            }
        }
        
        // endregion
    }
}
