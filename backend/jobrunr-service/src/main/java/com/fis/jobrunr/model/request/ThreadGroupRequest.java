package com.fis.jobrunr.model.request;

import java.io.Serializable;
import java.util.UUID;

public record ThreadGroupRequest(UUID id, String code, String name, Integer status, UUID parentId)
        implements Serializable {
}
