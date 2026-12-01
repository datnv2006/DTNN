package com.fis.jobrunr.model.response;

import java.io.Serializable;
import java.util.UUID;

public record ThreadAppResponse(UUID id, String code, String name, Integer status, String serviceHost)
        implements Serializable {
}
