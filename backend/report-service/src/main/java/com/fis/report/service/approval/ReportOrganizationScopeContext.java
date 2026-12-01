package com.fis.report.service.approval;

import java.util.function.Supplier;

/** Marks synchronous approval-engine calls that resolve roles against reporting units. */
final class ReportOrganizationScopeContext {
    private static final ThreadLocal<Boolean> ACTIVE = new ThreadLocal<>();

    private ReportOrganizationScopeContext() {
    }

    static boolean isActive() {
        return Boolean.TRUE.equals(ACTIVE.get());
    }

    static <T> T run(Supplier<T> action) {
        Boolean previous = ACTIVE.get();
        ACTIVE.set(Boolean.TRUE);
        try {
            return action.get();
        } finally {
            if (previous == null) {
                ACTIVE.remove();
            } else {
                ACTIVE.set(previous);
            }
        }
    }
}
