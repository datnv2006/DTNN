package com.fis.jobrunr.base;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BaseThreadTest {

    @Test
    void runWithLockRejectsEmptyLockAtLeastWithIllegalArgumentException() {
        BaseThread thread = new TestThread();

        assertThatThrownBy(() -> thread.runWithLock("thread-id", "", "PT1M"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("jobrunr.thread.validation.lockAtLeast.required");
    }

    @Test
    void runWithLockRejectsEmptyLockAtMostWithIllegalArgumentException() {
        BaseThread thread = new TestThread();

        assertThatThrownBy(() -> thread.runWithLock("thread-id", "PT1S", ""))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("jobrunr.thread.validation.lockAtMost.required");
    }

    @Test
    void runWithoutLockRejectsEmptyThreadIdWithIllegalArgumentException() {
        BaseThread thread = new TestThread();

        assertThatThrownBy(() -> thread.runWithoutLock(""))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("jobrunr.thread.validation.id.required");
    }

    private static class TestThread extends BaseThread {

        @Override
        public void run() {
            // Argument-validation tests fail before the job body runs.
        }
    }
}
