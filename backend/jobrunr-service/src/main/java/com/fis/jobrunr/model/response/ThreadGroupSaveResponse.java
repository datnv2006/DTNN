package com.fis.jobrunr.model.response;

import java.io.Serializable;
import java.util.UUID;

public record ThreadGroupSaveResponse(UUID id, String code, String name, Integer status, UUID parentId)
        implements Serializable {
}
