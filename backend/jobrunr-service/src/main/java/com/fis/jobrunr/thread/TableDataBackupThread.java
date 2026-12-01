package com.fis.jobrunr.thread;

import com.fis.jobrunr.service.BackupFileUploader;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Scope;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@Scope("prototype")
public class TableDataBackupThread extends AbstractDatabaseBackupThread {

    public TableDataBackupThread(JdbcTemplate jdbcTemplate, BackupFileUploader uploader) {
        super(jdbcTemplate, uploader);
    }

    @Override
    public void runWithLock(String threadId, String lockAtLeast, String lockAtMost) {
        super.runWithLock(threadId, lockAtLeast, lockAtMost);
    }

    @Override
    public void runWithoutLock(String threadId) {
        super.runWithoutLock(threadId);
    }

    @Override
    public void run() {
        exportTables(requireNameList("tables"), requireSchema());
    }
}
