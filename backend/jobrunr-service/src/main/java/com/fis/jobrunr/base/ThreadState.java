package com.fis.jobrunr.base;

/**
 * @author Phuc Vu Minh
 * @since 06/11/2023
 */
public enum ThreadState {
    ACTIVE(1),
    INACTIVE(0);
    
    public final Integer value;
    
    ThreadState(Integer value) {
        this.value = value;
    }
}
