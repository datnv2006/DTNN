-- Repair script for the JobRunr 8.0.2 Oracle statistics view.
-- JobRunr normally creates this view itself when jobrunr.database.skip-create=false.
-- Run this script only when the view was overwritten or is missing columns.
CREATE OR REPLACE VIEW jobrunr_jobs_stats AS
WITH job_stat_results AS (
    SELECT state, COUNT(*) AS cnt
    FROM jobrunr_jobs
    GROUP BY state
)
SELECT
    COALESCE((SELECT SUM(cnt) FROM job_stat_results), 0) AS total,
    COALESCE((SELECT SUM(cnt) FROM job_stat_results WHERE state = 'AWAITING'), 0) AS awaiting,
    COALESCE((SELECT SUM(cnt) FROM job_stat_results WHERE state = 'SCHEDULED'), 0) AS scheduled,
    COALESCE((SELECT SUM(cnt) FROM job_stat_results WHERE state = 'ENQUEUED'), 0) AS enqueued,
    COALESCE((SELECT SUM(cnt) FROM job_stat_results WHERE state = 'PROCESSING'), 0) AS processing,
    COALESCE((SELECT SUM(cnt) FROM job_stat_results WHERE state = 'PROCESSED'), 0) AS processed,
    COALESCE((SELECT SUM(cnt) FROM job_stat_results WHERE state = 'FAILED'), 0) AS failed,
    COALESCE((SELECT SUM(cnt) FROM job_stat_results WHERE state = 'SUCCEEDED'), 0) AS succeeded,
    COALESCE((
        SELECT CAST(CAST(value AS CHAR(10)) AS DECIMAL(10, 0))
        FROM jobrunr_metadata
        WHERE id = 'succeeded-jobs-counter-cluster'
    ), 0) AS allTimeSucceeded,
    COALESCE((SELECT SUM(cnt) FROM job_stat_results WHERE state = 'DELETED'), 0) AS deleted,
    (SELECT COUNT(*) FROM jobrunr_backgroundjobservers) AS nbrOfBackgroundJobServers,
    (SELECT COUNT(*) FROM jobrunr_recurring_jobs) AS nbrOfRecurringJobs
FROM dual;
