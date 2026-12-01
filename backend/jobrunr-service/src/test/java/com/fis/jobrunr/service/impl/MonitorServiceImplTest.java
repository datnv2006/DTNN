package com.fis.jobrunr.service.impl;

import com.fis.common.model.Pagination;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.core.helper.MessageHelper;
import com.fis.jobrunr.base.ThreadState;
import com.fis.jobrunr.model.request.QueryJobRequest;
import com.fis.jobrunr.model.response.DashboardResponse;
import com.fis.jobrunr.service.ThreadManagementService;
import org.jobrunr.jobs.Job;
import org.jobrunr.jobs.states.StateName;
import org.jobrunr.storage.JobStats;
import org.jobrunr.storage.Page;
import org.jobrunr.storage.StorageProvider;
import org.jobrunr.storage.navigation.PageRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.annotation.Transactional;

import java.sql.SQLException;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MonitorServiceImplTest {

    @Mock
    private ThreadManagementService threadManagementService;

    @Mock
    private StorageProvider storageProvider;

    @Mock
    private MessageHelper messageHelper;

    private MonitorServiceImpl monitorService;

    @Test
    void transactionalConfigurationRollsBackCheckedExceptions() {
        Transactional transactional = MonitorServiceImpl.class.getAnnotation(Transactional.class);

        assertThat(transactional).isNotNull();
        assertThat(transactional.rollbackFor()).containsExactly(Exception.class);
    }

    @BeforeEach
    void setUp() {
        monitorService = new MonitorServiceImpl(threadManagementService, storageProvider, messageHelper);
    }

    @Test
    void getDashboardReturnsThreadAndJobStatistics() {
        JobStats jobStats = JobStats.empty();
        when(threadManagementService.countAll()).thenReturn(4L);
        when(threadManagementService.countByStatus(ThreadState.ACTIVE)).thenReturn(3L);
        when(threadManagementService.countByStatus(ThreadState.INACTIVE)).thenReturn(1L);
        when(storageProvider.getJobStats()).thenReturn(jobStats);

        DashboardResponse result = monitorService.getDashboard();

        assertThat(result.total()).isEqualTo(4L);
        assertThat(result.active()).isEqualTo(3L);
        assertThat(result.inactive()).isEqualTo(1L);
        assertThat(result.jobStats()).isSameAs(jobStats);
    }

    @Test
    void getDashboardDoesNotHideJobStatsFailureAsNullResponse() {
        when(storageProvider.getJobStats()).thenThrow(new IllegalStateException("missing awaiting column"));

        assertThatThrownBy(monitorService::getDashboard)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("awaiting");
    }

    @Test
    void queryJobWithoutStateReturnsJobsAcrossStatesNewestFirst() throws SQLException {
        Job enqueued = job("enqueued", Instant.parse("2026-09-23T09:00:00Z"));
        Job succeeded = job("succeeded", Instant.parse("2026-09-23T10:00:00Z"));

        when(storageProvider.countJobs(any(StateName.class))).thenReturn(0L);
        when(storageProvider.countJobs(StateName.ENQUEUED)).thenReturn(1L);
        when(storageProvider.countJobs(StateName.SUCCEEDED)).thenReturn(1L);
        when(storageProvider.getJobs(any(StateName.class), any(PageRequest.class)))
                .thenAnswer(invocation -> {
                    StateName state = invocation.getArgument(0);
                    if (state == StateName.ENQUEUED) return page(List.of(enqueued));
                    if (state == StateName.SUCCEEDED) return page(List.of(succeeded));
                    return page(List.of());
                });

        PageableResponse<Job> result = monitorService.queryJob(request(null, 0, 10));

        assertThat(result.getTotalElements()).isEqualTo(2L);
        assertThat(result.getContent()).containsExactly(succeeded, enqueued);
    }

    @Test
    void queryJobWithStateOnlyRequestsThatState() throws SQLException {
        Job succeeded = job("succeeded", Instant.parse("2026-09-23T10:00:00Z"));
        // Dựng mock Page trước: gọi page() (có when bên trong) ngay trong thenReturn gây UnfinishedStubbing.
        Page<Job> succeededPage = page(List.of(succeeded));
        when(storageProvider.getJobs(any(StateName.class), any(PageRequest.class)))
                .thenReturn(succeededPage);

        PageableResponse<Job> result = monitorService.queryJob(request("SUCCEEDED", 0, 10));

        assertThat(result.getTotalElements()).isEqualTo(1L);
        assertThat(result.getContent()).containsExactly(succeeded);
    }

    private SearchRequest<QueryJobRequest> request(String state, int page, int size) {
        QueryJobRequest filter = new QueryJobRequest();
        filter.setState(state);
        Pagination pagination = new Pagination();
        pagination.setPage(page);
        pagination.setSize(size);
        SearchRequest<QueryJobRequest> request = new SearchRequest<>();
        request.setFilter(filter);
        request.setPagination(pagination);
        return request;
    }

    /** Mock Job dùng chung cho nhiều test; lenient vì không phải luồng nào cũng đọc đủ các trường. */
    private Job job(String name, Instant updatedAt) {
        Job job = mock(Job.class);
        lenient().when(job.getJobName()).thenReturn(name);
        lenient().when(job.getUpdatedAt()).thenReturn(updatedAt);
        return job;
    }

    /** Mock Page dùng chung; lenient vì luồng gộp nhiều trạng thái không đọc getTotal(). */
    @SuppressWarnings("unchecked")
    private Page<Job> page(List<Job> jobs) {
        Page<Job> page = mock(Page.class);
        lenient().when(page.getItems()).thenReturn(jobs);
        lenient().when(page.getTotal()).thenReturn((long) jobs.size());
        return page;
    }
}
