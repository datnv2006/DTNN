package com.fis.jobrunr.model.request;

import lombok.Data;

import java.util.Map;

/**
 * Author: PhucVM
 * Date: 13/04/2023
 */
@Data
public class JobRequest {

    private String name;
    private String scheduleType;
    private String scheduleValue;
    private int schedLock;
    private String lockAtLeast;
    private String lockAtMost;
    private Map<String, Object> params;
}
