package com.fis.jobrunr.service.impl;

import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.common.util.PaginationUtils;
import com.fis.core.helper.MessageHelper;
import com.fis.jobrunr.base.ThreadState;
import com.fis.jobrunr.model.request.QueryJobRequest;
import com.fis.jobrunr.model.response.DashboardResponse;
import com.fis.jobrunr.service.MonitorService;
import com.fis.jobrunr.service.ThreadManagementService;
import lombok.extern.slf4j.Slf4j;
import org.jobrunr.dashboard.ui.model.RecurringJobUIModel;
import org.jobrunr.jobs.Job;
import org.jobrunr.jobs.states.StateName;
import org.jobrunr.storage.JobStats;
import org.jobrunr.storage.Page;
import org.jobrunr.storage.RecurringJobsResult;
import org.jobrunr.storage.StorageProvider;
import org.jobrunr.storage.navigation.PageRequest;
import org.jobrunr.storage.navigation.OffsetBasedPageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.SQLException;
import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * @author Phuc Vu Minh
 * @since 03/11/2023
 */
@Slf4j
@Service
@Transactional(rollbackFor = Exception.class)
public class MonitorServiceImpl implements MonitorService {

    private static final String JOB_SORT = "updatedAt:DESC";
    private static final int JOB_FETCH_BATCH_SIZE = 500;

    private final ThreadManagementService threadManagementService;
    private final StorageProvider storageProvider;
    private final MessageHelper messageHelper;

    public MonitorServiceImpl(ThreadManagementService threadManagementService,
                              StorageProvider storageProvider,
                              MessageHelper messageHelper) {
        this.threadManagementService = threadManagementService;
        this.storageProvider = storageProvider;
        this.messageHelper = messageHelper;
    }

    private RecurringJobsResult recurringJobsResult;

    @Override
    public DashboardResponse getDashboard() {
        long total = threadManagementService.countAll();
        long active = threadManagementService.countByStatus(ThreadState.ACTIVE);
        long inactive = threadManagementService.countByStatus(ThreadState.INACTIVE);

        try {
            JobStats jobStats = storageProvider.getJobStats();
            return DashboardResponse.builder()
                    .total(total)
                    .active(active)
                    .inactive(inactive)
                    .jobStats(jobStats)
                    .build();
        } catch (RuntimeException ex) {
            log.error("Failed to load JobRunr dashboard statistics", ex);
            throw ex;
        }
    }

    @Override
    public PageableResponse<Job> queryJob(SearchRequest<QueryJobRequest> request) throws SQLException {
        try {
            QueryJobRequest queryRequest = request != null ? request.getFilter() : null;

            StateName stateName = parseState(queryRequest);
            int pageNumber = request != null ? PaginationUtils.getPageNumber(request.getPagination()) : 0;
            int pageSize = request != null ? PaginationUtils.getPageSize(List.of(), request.getPagination()) : 20;
            pageNumber = Math.max(pageNumber, 0);
            pageSize = pageSize > 0 ? pageSize : 20;

            Predicate<Job> jobFilter = buildJobFilter(queryRequest);
            boolean hasJobFilter = hasJobFilter(queryRequest);
            List<Job> filteredJobs;
            long totalElements;

            if (stateName != null && !hasJobFilter) {
                Page<Job> jobPage = storageProvider.getJobs(stateName, buildPageRequest(pageNumber, pageSize));
                filteredJobs = jobPage.getItems();
                totalElements = jobPage.getTotal();
            } else {
                List<StateName> states = stateName == null ?
                        Arrays.asList(StateName.values()) :
                        List.of(stateName);
                List<Job> jobs = loadJobs(states, hasJobFilter ? null : (long) (pageNumber + 1) * pageSize);
                List<Job> matchingJobs = jobs.stream()
                        .filter(jobFilter)
                        .sorted(Comparator.comparing(
                                Job::getUpdatedAt,
                                Comparator.nullsLast(Comparator.reverseOrder())))
                        .toList();

                totalElements = hasJobFilter ? matchingJobs.size() : countJobs(states);
                int fromIndex = Math.min(pageNumber * pageSize, matchingJobs.size());
                int toIndex = Math.min(fromIndex + pageSize, matchingJobs.size());
                filteredJobs = matchingJobs.subList(fromIndex, toIndex);
            }

            return PageableResponse.<Job>builder()
                    .content(filteredJobs)
                    .pageNumber(pageNumber)
                    .pageSize(pageSize)
                    .numberOfElements(filteredJobs.size())
                    .totalElements(totalElements)
                    .totalPages(PaginationUtils.getTotalPages(totalElements, pageSize))
                    .build();

        } catch (Exception ex) {
            log.error("Error querying jobs", ex);
            throw new SQLException(messageHelper.getMessage("jobrunr.monitor.queryJob.error"), ex);
        }
    }

    /**
     * Build JobRunr PageRequest from custom SearchRequest
     */
    private PageRequest buildPageRequest(int page, int size) {
        return new OffsetBasedPageRequest(JOB_SORT, (long) page * size, size);
    }

    private StateName parseState(QueryJobRequest queryRequest) {
        if (queryRequest == null || queryRequest.getState() == null ||
                queryRequest.getState().isBlank() || "ALL".equalsIgnoreCase(queryRequest.getState())) {
            return null;
        }
        try {
            return StateName.valueOf(queryRequest.getState().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException(
                    messageHelper.getMessage("jobrunr.monitor.validation.state.invalid", queryRequest.getState()), ex);
        }
    }

    private boolean hasJobFilter(QueryJobRequest queryRequest) {
        return queryRequest != null &&
                ((queryRequest.getJobName() != null && !queryRequest.getJobName().isBlank()) ||
                 queryRequest.getJobId() != null);
    }

    private Predicate<Job> buildJobFilter(QueryJobRequest queryRequest) {
        if (!hasJobFilter(queryRequest)) {
            return job -> true;
        }
        String jobName = queryRequest.getJobName();
        UUID jobId = queryRequest.getJobId();
        return job -> (jobName == null || jobName.isBlank() || Objects.equals(job.getJobName(), jobName)) &&
                (jobId == null || Objects.equals(job.getId(), jobId));
    }

    private long countJobs(List<StateName> states) {
        return states.stream().mapToLong(storageProvider::countJobs).sum();
    }

    private List<Job> loadJobs(List<StateName> states, Long maximumPerState) {
        List<Job> jobs = new ArrayList<>();
        for (StateName state : states) {
            long total = storageProvider.countJobs(state);
            long fetchTotal = maximumPerState == null ? total : Math.min(total, maximumPerState);
            for (long offset = 0; offset < fetchTotal; offset += JOB_FETCH_BATCH_SIZE) {
                int limit = (int) Math.min(JOB_FETCH_BATCH_SIZE, fetchTotal - offset);
                Page<Job> page = storageProvider.getJobs(
                        state,
                        new OffsetBasedPageRequest(JOB_SORT, offset, limit));
                jobs.addAll(page.getItems());
                if (page.getItems().size() < limit) {
                    break;
                }
            }
        }
        return jobs;
    }

    @Override
    public List<RecurringJobUIModel> getRecurringJobs(List<String> threadIds) {
        RecurringJobsResult recurringJobs = recurringJobsResults();
        if (recurringJobs != null) {
            Map<String, String> threadIdMap = threadIds != null ?
                    threadIds.stream().collect(Collectors.toMap(Function.identity(), Function.identity())) :
                    new HashMap<>();
            return recurringJobs.stream()
                    .filter(e -> threadIdMap.containsKey(e.getId()))
                    .map(RecurringJobUIModel::new)
                    .toList();
        }
        return new ArrayList<>();
    }

    private RecurringJobsResult recurringJobsResults() {
        if (this.recurringJobsResult == null ||
            storageProvider.recurringJobsUpdated(this.recurringJobsResult.getLastModifiedHash())) {
            this.recurringJobsResult = storageProvider.getRecurringJobs();
        }
        return this.recurringJobsResult;
    }
}
