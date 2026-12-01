package com.fis.jobrunr.service;


import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.jobrunr.model.request.QueryJobRequest;
import com.fis.jobrunr.model.response.DashboardResponse;
import org.jobrunr.dashboard.ui.model.RecurringJobUIModel;
import org.jobrunr.jobs.Job;

import java.sql.SQLException;
import java.util.List;

/**
 * @author Phuc Vu Minh
 * @since 03/11/2023
 */
public interface MonitorService {

    DashboardResponse getDashboard();

    PageableResponse<Job> queryJob(SearchRequest<QueryJobRequest> request) throws SQLException;
    
    List<RecurringJobUIModel> getRecurringJobs(List<String> threadIds);
}
