package com.fis.jobrunr.thread;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.dao.DataRetrievalFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class ApDomainBackupThreadTest {

    @Mock
    private JdbcTemplate jdbcTemplate;

    @TempDir
    Path tempDir;

    private ApDomainBackupThread backupThread;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        backupThread = new ApDomainBackupThread(jdbcTemplate);
    }

    @Test
    @DisplayName("UT-01: Có dữ liệu hợp lệ -> Tạo được file .sql")
    void testUt01_validData_createsSqlFile() throws Exception {
        backupThread.setParams(Map.of("outputDir", tempDir.toString()));

        doAnswer(invocation -> {
            RowCallbackHandler handler = invocation.getArgument(1);
            ResultSet rs = mock(ResultSet.class);
            when(rs.getObject("ID")).thenReturn(1L);
            when(rs.getString("TYPE")).thenReturn("COMMON_STATUS");
            when(rs.getString("CODE")).thenReturn("ACTIVE");
            when(rs.getString("NAME")).thenReturn("Hiệu lực");
            when(rs.getObject("STATUS")).thenReturn(1);
            when(rs.getString("VALUE")).thenReturn("1");
            when(rs.getString("CREATED_BY")).thenReturn("system");
            when(rs.getTimestamp("CREATED_AT")).thenReturn(Timestamp.valueOf("2026-09-23 10:00:00.0"));
            when(rs.getString("UPDATED_BY")).thenReturn(null);
            when(rs.getTimestamp("UPDATED_AT")).thenReturn(null);
            handler.processRow(rs);
            return null;
        }).when(jdbcTemplate).query(anyString(), any(RowCallbackHandler.class));

        backupThread.run();

        File[] files = tempDir.toFile().listFiles((dir, name) -> name.startsWith("AP_DOMAIN_") && name.endsWith(".sql"));
        assertThat(files).isNotNull().hasSize(1);

        String content = Files.readString(files[0].toPath());
        assertThat(content).contains("-- Backup table AP_DOMAIN")
                .contains("INSERT INTO AP_DOMAIN")
                .contains("COMMIT;");
    }

    @Test
    @DisplayName("UT-02: Có nhiều bản ghi -> Số câu INSERT bằng số bản ghi")
    void testUt02_multipleRecords_insertCountMatchesRecordCount() throws Exception {
        backupThread.setParams(Map.of("outputDir", tempDir.toString()));

        doAnswer(invocation -> {
            RowCallbackHandler handler = invocation.getArgument(1);
            for (int i = 1; i <= 3; i++) {
                ResultSet rs = mock(ResultSet.class);
                when(rs.getObject("ID")).thenReturn((long) i);
                when(rs.getString("TYPE")).thenReturn("TYPE_" + i);
                when(rs.getString("CODE")).thenReturn("CODE_" + i);
                when(rs.getString("NAME")).thenReturn("Name " + i);
                when(rs.getObject("STATUS")).thenReturn(1);
                when(rs.getString("VALUE")).thenReturn(String.valueOf(i));
                when(rs.getString("CREATED_BY")).thenReturn("admin");
                when(rs.getTimestamp("CREATED_AT")).thenReturn(Timestamp.valueOf("2026-09-23 10:00:00.0"));
                handler.processRow(rs);
            }
            return null;
        }).when(jdbcTemplate).query(anyString(), any(RowCallbackHandler.class));

        backupThread.run();

        File[] files = tempDir.toFile().listFiles((dir, name) -> name.startsWith("AP_DOMAIN_") && name.endsWith(".sql"));
        assertThat(files).isNotNull().hasSize(1);

        List<String> lines = Files.readAllLines(files[0].toPath());
        long insertCount = lines.stream().filter(l -> l.startsWith("INSERT INTO AP_DOMAIN")).count();
        assertThat(insertCount).isEqualTo(3);
        assertThat(lines).anyMatch(l -> l.contains("-- Total rows: 3"));
    }

    @Test
    @DisplayName("UT-03: Chuỗi chứa dấu ' -> Chuỗi được escape thành ''")
    void testUt03_singleQuoteEscaped() throws Exception {
        backupThread.setParams(Map.of("outputDir", tempDir.toString()));

        doAnswer(invocation -> {
            RowCallbackHandler handler = invocation.getArgument(1);
            ResultSet rs = mock(ResultSet.class);
            when(rs.getObject("ID")).thenReturn(1L);
            when(rs.getString("TYPE")).thenReturn("TEST");
            when(rs.getString("CODE")).thenReturn("TEST_CODE");
            when(rs.getString("NAME")).thenReturn("Dự trữ O'Brien");
            when(rs.getObject("STATUS")).thenReturn(1);
            when(rs.getString("VALUE")).thenReturn("value'with'quotes");
            when(rs.getString("CREATED_BY")).thenReturn("user'test");
            handler.processRow(rs);
            return null;
        }).when(jdbcTemplate).query(anyString(), any(RowCallbackHandler.class));

        backupThread.run();

        File[] files = tempDir.toFile().listFiles((dir, name) -> name.startsWith("AP_DOMAIN_") && name.endsWith(".sql"));
        assertThat(files).isNotNull().hasSize(1);

        String content = Files.readString(files[0].toPath());
        assertThat(content).contains("'Dự trữ O''Brien'")
                .contains("'value''with''quotes'")
                .contains("'user''test'");
    }

    @Test
    @DisplayName("UT-04: Giá trị null -> File ghi NULL")
    void testUt04_nullValuesRecordedAsNull() throws Exception {
        backupThread.setParams(Map.of("outputDir", tempDir.toString()));

        doAnswer(invocation -> {
            RowCallbackHandler handler = invocation.getArgument(1);
            ResultSet rs = mock(ResultSet.class);
            when(rs.getObject("ID")).thenReturn(1L);
            when(rs.getString("TYPE")).thenReturn("TYPE");
            when(rs.getString("CODE")).thenReturn("CODE");
            when(rs.getString("NAME")).thenReturn(null);
            when(rs.getObject("STATUS")).thenReturn(null);
            when(rs.getString("VALUE")).thenReturn(null);
            when(rs.getString("CREATED_BY")).thenReturn("system");
            when(rs.getTimestamp("CREATED_AT")).thenReturn(null);
            when(rs.getString("UPDATED_BY")).thenReturn(null);
            when(rs.getTimestamp("UPDATED_AT")).thenReturn(null);
            handler.processRow(rs);
            return null;
        }).when(jdbcTemplate).query(anyString(), any(RowCallbackHandler.class));

        backupThread.run();

        File[] files = tempDir.toFile().listFiles((dir, name) -> name.startsWith("AP_DOMAIN_") && name.endsWith(".sql"));
        assertThat(files).isNotNull().hasSize(1);

        String content = Files.readString(files[0].toPath());
        assertThat(content).contains("VALUES (1, 'TYPE', 'CODE', NULL, NULL, NULL, 'system', NULL, NULL, NULL);");
    }

    @Test
    @DisplayName("UT-05: Có timestamp -> Sinh đúng TO_TIMESTAMP")
    void testUt05_timestampFormattedCorrectly() throws Exception {
        backupThread.setParams(Map.of("outputDir", tempDir.toString()));

        doAnswer(invocation -> {
            RowCallbackHandler handler = invocation.getArgument(1);
            ResultSet rs = mock(ResultSet.class);
            when(rs.getObject("ID")).thenReturn(1L);
            when(rs.getString("TYPE")).thenReturn("TYPE");
            when(rs.getString("CODE")).thenReturn("CODE");
            when(rs.getObject("CREATED_AT", LocalDateTime.class))
                    .thenReturn(LocalDateTime.parse("2026-09-23T14:30:15.123"));
            when(rs.getTimestamp("UPDATED_AT")).thenReturn(Timestamp.valueOf("2026-09-23 15:45:00.000"));
            handler.processRow(rs);
            return null;
        }).when(jdbcTemplate).query(anyString(), any(RowCallbackHandler.class));

        backupThread.run();

        File[] files = tempDir.toFile().listFiles((dir, name) -> name.startsWith("AP_DOMAIN_") && name.endsWith(".sql"));
        assertThat(files).isNotNull().hasSize(1);

        String content = Files.readString(files[0].toPath());
        assertThat(content).contains("TO_TIMESTAMP('2026-09-23 14:30:15.123', 'YYYY-MM-DD HH24:MI:SS.FF3')")
                .contains("TO_TIMESTAMP('2026-09-23 15:45:00.000', 'YYYY-MM-DD HH24:MI:SS.FF3')");
    }

    @Test
    @DisplayName("UT-06: Bảng không có dữ liệu -> Vẫn tạo file, tổng bản ghi bằng 0")
    void testUt06_emptyTable_createsFileWithZeroRows() throws Exception {
        backupThread.setParams(Map.of("outputDir", tempDir.toString()));

        doAnswer(invocation -> null).when(jdbcTemplate).query(anyString(), any(RowCallbackHandler.class));

        backupThread.run();

        File[] files = tempDir.toFile().listFiles((dir, name) -> name.startsWith("AP_DOMAIN_") && name.endsWith(".sql"));
        assertThat(files).isNotNull().hasSize(1);

        String content = Files.readString(files[0].toPath());
        assertThat(content).contains("-- Total rows: 0")
                .contains("COMMIT;")
                .doesNotContain("INSERT INTO AP_DOMAIN");
    }

    @Test
    @DisplayName("UT-07: Không ghi được file -> Thread ném exception")
    void testUt07_fileWriteError_throwsException() throws IOException {
        // Tạo một file trùng tên với outputDir để Files.createDirectories hoặc Files.newBufferedWriter thất bại
        Path fakeFileAsDir = tempDir.resolve("not_a_directory.txt");
        Files.writeString(fakeFileAsDir, "block");

        // Trỏ outputDir vào bên trong một file bình thường
        Path invalidDir = fakeFileAsDir.resolve("sub_dir");
        backupThread.setParams(Map.of("outputDir", invalidDir.toString()));

        assertThatThrownBy(() -> backupThread.run())
                .isInstanceOf(Exception.class);
    }

    @Test
    @DisplayName("UT-09: outputDir tương đối -> Ghi vào backup-root, không phụ thuộc thư mục chạy service")
    void testUt09_relativeOutputDir_resolvedAgainstBackupRoot() throws Exception {
        ReflectionTestUtils.setField(backupThread, "backupRoot", tempDir.toString());
        backupThread.setParams(Map.of("outputDir", "./backups"));

        doAnswer(invocation -> null).when(jdbcTemplate).query(anyString(), any(RowCallbackHandler.class));

        backupThread.run();

        File[] files = tempDir.resolve("backups").toFile()
                .listFiles((dir, name) -> name.startsWith("AP_DOMAIN_") && name.endsWith(".sql"));
        assertThat(files).isNotNull().hasSize(1);
    }

    @Test
    @DisplayName("UT-08: Truy vấn DB thất bại -> Thread ném exception")
    void testUt08_dbQueryFails_throwsException() {
        backupThread.setParams(Map.of("outputDir", tempDir.toString()));

        doThrow(new DataRetrievalFailureException("Table or view does not exist"))
                .when(jdbcTemplate).query(anyString(), any(RowCallbackHandler.class));

        assertThatThrownBy(() -> backupThread.run())
                .isInstanceOf(DataRetrievalFailureException.class);
    }
}
