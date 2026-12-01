package com.fis.jobrunr.base;

/**
 * Author: PhucVM
 * Date: 03/04/2023
 */
public final class JobRunrConstants {

    private JobRunrConstants() {
    }
    
    public static final String TENANT_CONTEXT_HOLDER_CLASS = "com.fis.multitenant.util.TenantContextHolder";
    
    public static final class ScheduleType {

        private ScheduleType() {
        }

        public static final String CRON = "CRON";
        public static final String DURATION = "DURATION";
        public static final String DELAY = "DELAY";
    }
    
    public static final class DatabaseVendor {

        private DatabaseVendor() {
        }

        public static final String MYSQL = "MYSQL";
        public static final String ORACLE = "ORACLE";
        public static final String POSTGRESQL = "POSTGRESQL";
        public static final String SQLSERVER = "SQLSERVER";
    }
}
