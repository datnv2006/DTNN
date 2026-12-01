package com.fis.jobrunr.model.request;

import java.io.Serializable;
import java.util.UUID;

public record ThreadAppRequest(UUID id, String code, String name, Integer status, String serviceHost)
        implements Serializable {
}
