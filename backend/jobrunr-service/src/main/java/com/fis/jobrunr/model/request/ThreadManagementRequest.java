package com.fis.jobrunr.model.request;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * com.fis.jobrunr.core.model.request.ThreadManagementRequest
 *
 * @author Tùng Huynh - sondt@fpt.com
 * @date 10/31/2023 2:05 PM
 */

public record ThreadManagementRequest(String id, String name, String tenantId, String scheduleType, String scheduleValue,
                                      String className, Integer autoStart, String params, Integer status,
                                      Integer shedLock, String lockAtLeast, String lockAtMost, String description,
                                      UUID groupId, UUID appId, LocalDateTime createdTime, String createdUser) implements Serializable {

}
