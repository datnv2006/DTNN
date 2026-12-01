package com.fis.jobrunr.thread;

import com.fis.jobrunr.service.BackupFileUploader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementSetter;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.test.util.ReflectionTestUtils;

import javax.sql.rowset.serial.SerialClob;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.ResultSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@SuppressWarnings("unchecked")
class PackageBackupThreadTest {

    @TempDir
    Path tempDir;

    @Test
    void declaresJobRunrEntryPointMethodsOnConcreteThreadClass() throws Exception {
        assertThat(PackageBackupThread.class.getDeclaredMethod(
                "runWithLock", String.class, String.class, String.class)).isNotNull();
        assertThat(PackageBackupThread.class.getDeclaredMethod(
                "runWithoutLock", String.class)).isNotNull();
    }

    @Test
    void exportsPackageSpecificationAndBodyAndUploadsTimestampedFile() throws Exception {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        BackupFileUploader uploader = mock(BackupFileUploader.class);
        AtomicInteger ddlCall = new AtomicInteger();
        when(jdbcTemplate.queryForObject("SELECT USER FROM DUAL", String.class)).thenReturn("OWNER");
        when(jdbcTemplate.queryForObject(contains("ALL_OBJECTS"), eq(Integer.class), eq("OWNER"), eq("PKG_TEST")))
                .thenReturn(1);
        when(jdbcTemplate.query(anyString(), any(PreparedStatementSetter.class), any(ResultSetExtractor.class)))
                .thenAnswer(invocation -> {
                    ResultSetExtractor<?> extractor = invocation.getArgument(2);
                    ResultSet resultSet = mock(ResultSet.class);
                    when(resultSet.next()).thenReturn(true);
                    String ddl = ddlCall.getAndIncrement() == 0 ? "PACKAGE SPEC DDL" : "PACKAGE BODY DDL";
                    when(resultSet.getClob(1)).thenReturn(new SerialClob(ddl.toCharArray()));
                    return extractor.extractData(resultSet);
                });
        when(uploader.upload(any(Path.class), eq("packages"), anyString())).thenAnswer(invocation -> {
            Path file = invocation.getArgument(0);
            String fileName = invocation.getArgument(2);
            assertThat(fileName).matches("DB_PACKAGES_\\d{8}_\\d{6}_\\d{3}\\.sql");
            assertThat(Files.readString(file))
                    .contains("PACKAGE SPEC DDL")
                    .contains("PACKAGE BODY DDL")
                    .contains("/");
            return "backup/packages/" + fileName;
        });

        PackageBackupThread thread = new PackageBackupThread(jdbcTemplate, uploader);
        ReflectionTestUtils.setField(thread, "backupRoot", tempDir.toString());
        thread.setParams(Map.of("packages", List.of("PKG_TEST")));

        thread.run();

        try (var files = Files.list(tempDir)) {
            assertThat(files.toList()).isEmpty();
        }
    }
}
