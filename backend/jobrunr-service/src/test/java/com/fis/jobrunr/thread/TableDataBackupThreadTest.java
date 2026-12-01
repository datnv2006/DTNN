package com.fis.jobrunr.thread;

import com.fis.jobrunr.service.BackupFileUploader;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Files;
import java.nio.file.Path;
import java.io.BufferedWriter;
import java.io.StringWriter;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TableDataBackupThreadTest {

    @TempDir
    Path tempDir;

    @Test
    void declaresJobRunrEntryPointMethodsOnConcreteThreadClass() throws Exception {
        assertThat(TableDataBackupThread.class.getDeclaredMethod(
                "runWithLock", String.class, String.class, String.class)).isNotNull();
        assertThat(TableDataBackupThread.class.getDeclaredMethod(
                "runWithoutLock", String.class)).isNotNull();
    }

    private JdbcTemplate jdbcTemplate;
    private BackupFileUploader uploader;

    @BeforeEach
    void setUp() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource();
        dataSource.setDriverClassName("org.h2.Driver");
        dataSource.setUrl("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=Oracle;DB_CLOSE_DELAY=-1");
        jdbcTemplate = new JdbcTemplate(dataSource);
        jdbcTemplate.execute("CREATE TABLE BACKUP_SAMPLE (ID NUMBER(10), NAME VARCHAR2(100))");
        jdbcTemplate.update("INSERT INTO BACKUP_SAMPLE (ID, NAME) VALUES (?, ?)", 1, "O'Brien");
        uploader = mock(BackupFileUploader.class);
    }

    @Test
    void exportsTableRowsToTimestampedSqlAndUploadsTheFile() throws Exception {
        when(uploader.upload(any(Path.class), eq("database"), anyString())).thenAnswer(invocation -> {
            Path file = invocation.getArgument(0);
            String fileName = invocation.getArgument(2);
            assertThat(fileName).matches("TABLE_DATA_\\d{8}_\\d{6}_\\d{3}\\.sql");
            String sql = Files.readString(file);
            assertThat(sql)
                    .contains("-- Table \"BACKUP_SAMPLE\"")
                    .contains("INSERT INTO \"BACKUP_SAMPLE\" (\"ID\", \"NAME\") VALUES (1, 'O''Brien');")
                    .contains("COMMIT;");
            return "backup/database/" + fileName;
        });

        TableDataBackupThread thread = new TableDataBackupThread(jdbcTemplate, uploader);
        ReflectionTestUtils.setField(thread, "backupRoot", tempDir.toString());
        thread.setParams(Map.of("tables", List.of("BACKUP_SAMPLE")));

        thread.run();

        verify(uploader).upload(any(Path.class), eq("database"), anyString());
        try (var paths = Files.list(tempDir)) {
            assertThat(paths.toList()).isEmpty();
        }
    }

    @Test
    void rejectsUnsafeTableNamesBeforeQueryingOrUploading() {
        TableDataBackupThread thread = new TableDataBackupThread(jdbcTemplate, uploader);
        ReflectionTestUtils.setField(thread, "backupRoot", tempDir.toString());
        thread.setParams(Map.of("tables", List.of("BACKUP_SAMPLE; DROP TABLE BACKUP_SAMPLE")));

        assertThatThrownBy(thread::run)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid Oracle identifier");
        verify(uploader, never()).upload(any(Path.class), anyString(), anyString());
    }

    @Test
    void preservesLocalBackupWhenCephUploadFails() throws Exception {
        when(uploader.upload(any(Path.class), eq("database"), anyString()))
                .thenThrow(new IllegalStateException("Ceph unavailable"));
        TableDataBackupThread thread = new TableDataBackupThread(jdbcTemplate, uploader);
        ReflectionTestUtils.setField(thread, "backupRoot", tempDir.toString());
        thread.setParams(Map.of("tables", List.of("BACKUP_SAMPLE")));

        assertThatThrownBy(thread::run)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Ceph unavailable");
        try (var paths = Files.list(tempDir)) {
            List<Path> files = paths.toList();
            assertThat(files).hasSize(1);
            assertThat(Files.readString(files.get(0))).contains("O''Brien");
        }
    }

    @Test
    void convertsOracleSpecificTimestampUsingJdbcTimestampGetter() throws Exception {
        ResultSet resultSet = mock(ResultSet.class);
        when(resultSet.getObject(1)).thenReturn(new Object());
        when(resultSet.getTimestamp(1)).thenReturn(Timestamp.valueOf("2026-10-19 15:53:48.476"));
        StringWriter sql = new StringWriter();
        BufferedWriter writer = new BufferedWriter(sql);
        TableDataBackupThread thread = new TableDataBackupThread(jdbcTemplate, uploader);

        ReflectionTestUtils.invokeMethod(thread, "writeSqlValue",
                writer, resultSet, 1, Types.TIMESTAMP);
        writer.flush();

        assertThat(sql)
                .hasToString("TO_TIMESTAMP('2026-10-19 15:53:48.476000000', 'YYYY-MM-DD HH24:MI:SS.FF9')");
    }
}
