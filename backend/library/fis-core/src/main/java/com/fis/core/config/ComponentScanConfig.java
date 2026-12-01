package com.fis.core.config;

import org.springframework.context.annotation.ComponentScan;

/**
 * @author Phuc Vu Minh
 * @since 28/07/2025
 */
@ComponentScan(basePackages = {
        "com.fis.cache",
        "com.fis.core",
        "com.fis.common",
        "com.fis.data",
        "com.fis.file",
        "com.fis.logging",
        "com.fis.messaging",
        "com.fis.notification",
        "com.fis.security",
        "com.fis.datapermission",
        "com.fis.integration",
        "com.fis.audit",
        "com.fis.feed"
})
public class ComponentScanConfig {

}
