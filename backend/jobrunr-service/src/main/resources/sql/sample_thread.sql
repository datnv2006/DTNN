-- Optional demo thread; run only in a development schema.
-- Insert sample thread data
INSERT INTO thread_management (
    id, name, schedule_type, schedule_value, class_name, auto_start, params,
    status, shed_lock, lock_at_least, lock_at_most, description, created_time,
    created_user, updated_time, updated_user
)
VALUES (
           'sample-thread',
           'Sample thread',
           'DURATION',
           'PT30S',
           'com.fis.jobrunr.thread.SampleThread',
           0,
           '{"name": "Sample thread"}',
           1,
           0,
           'PT5S',
           'PT15M',
           'Sample Thread Demo',
           TO_TIMESTAMP('2025-10-11 10:00:00', 'YYYY-MM-DD HH24:MI:SS'),
           'admin',
           NULL,
           NULL
       );

COMMIT;
