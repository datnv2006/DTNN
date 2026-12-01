package com.fis.jobrunr.model.request;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

import java.util.UUID;

/**
 * @author Phuc Vu Minh
 * @since 13/11/2023
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class QueryJobRequest {

    private String threadId;
    private UUID jobId;
    private String jobName;
    private String state;
}
