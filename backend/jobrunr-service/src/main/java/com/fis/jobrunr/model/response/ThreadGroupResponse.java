package com.fis.jobrunr.model.response;

import java.io.Serializable;
import java.util.List;
import java.util.UUID;

/**
 * com.fis.jobrunr.core.model.response.ThreadGroupResponse
 *
 * @author Tùng Huynh - sondt@fpt.com
 * @date 10/31/2023 1:58 PM
 */
public record ThreadGroupResponse(UUID id, String code, String name, Integer status, UUID parentId,
                                  List<ThreadGroupResponse> children) implements Serializable {
}
