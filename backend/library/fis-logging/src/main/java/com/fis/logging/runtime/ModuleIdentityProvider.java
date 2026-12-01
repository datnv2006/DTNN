package com.fis.logging.runtime;

import com.fis.core.util.NetworkUtils;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * @author Phuc Vu Minh
 * @since 04/09/2025
 */
@Slf4j
@Getter
@Component
public class ModuleIdentityProvider {
    
    private final String appName;
    private final String hostName;
    private final String hostIp;
    
    public ModuleIdentityProvider(Environment env) {
        this.appName = resolveAppName(env);
        this.hostName = NetworkUtils.resolveHostName();
        this.hostIp = NetworkUtils.resolveHostIp();
        if (log.isDebugEnabled()) {
            log.debug("Module identity resolved: app='{}', host='{}', ip='{}'", appName, hostName, hostIp);
        }
    }
    
    /**
     * Convenience tag for logs/metrics, e.g. "api-gateway@pod-1/10.0.0.12".
     */
    public String moduleTag() {
        return this.appName + "@" + this.hostName + "/" + this.hostIp;
    }
    
    private static String resolveAppName(Environment env) {
        String val = env.getProperty("spring.application.name");
        if (val == null || val.isEmpty()) {
            return "application";
        }
        return val.trim();
    }
}
