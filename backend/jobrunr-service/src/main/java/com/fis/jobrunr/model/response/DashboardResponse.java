package com.fis.jobrunr.model.response;

import lombok.Builder;
import org.jobrunr.storage.JobStats;

/**
 * @author Phuc Vu Minh
 * @since 03/11/2023
 */
@Builder
public record DashboardResponse(long total, long active, long inactive, JobStats jobStats) {

}
