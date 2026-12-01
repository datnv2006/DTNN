package com.fis.jobrunr.thread;

import com.fis.jobrunr.base.BaseThread;
import com.fis.jobrunr.util.DateTimeUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Scope;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Tiến trình backup dữ liệu bảng AP_DOMAIN ra file SQL
 */
@Slf4j
@Component
@Scope("prototype")
@RequiredArgsConstructor
public class ApDomainBackupThread extends BaseThread {

    private final JdbcTemplate jdbcTemplate;

    @Value("${fis.jobrunr.backup-root:D:/dtnn-backups}")
    private String backupRoot = "D:/dtnn-backups";

    private static final String SELECT_SQL =
            "SELECT ID, TYPE, CODE, NAME, STATUS, VALUE, CREATED_BY, CREATED_AT, UPDATED_BY, UPDATED_AT " +
            "FROM AP_DOMAIN ORDER BY ID";

    private static final DateTimeFormatter FILE_DATE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");
    private static final DateTimeFormatter HEADER_DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter TIMESTAMP_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS");

    @Override
    public void run() {
        try {
            runBackup();
        } catch (IOException ex) {
            throw new UncheckedIOException(getMessage("jobrunr.backup.apDomain.writeError"), ex);
        }
    }

    private void runBackup() throws IOException {
        String outputDir = getStringValue("outputDir");
        if (outputDir == null || outputDir.trim().isEmpty()) {
            outputDir = "./backups";
        }

        Path dirPath = resolveOutputDir(outputDir);
        if (!Files.exists(dirPath)) {
            Files.createDirectories(dirPath);
        }

        LocalDateTime now = LocalDateTime.now(DateTimeUtils.DEFAULT_ZONE);
        String fileName = "AP_DOMAIN_" + now.format(FILE_DATE_FORMAT) + ".sql";
        Path targetFile = dirPath.resolve(fileName);

        List<String> insertStatements = new ArrayList<>();

        jdbcTemplate.query(SELECT_SQL, rs -> {
            Object id = rs.getObject("ID");
            String type = rs.getString("TYPE");
            String code = rs.getString("CODE");
            String name = rs.getString("NAME");
            Object status = rs.getObject("STATUS");
            String value = rs.getString("VALUE");
            String createdBy = rs.getString("CREATED_BY");
            LocalDateTime createdAt = extractTimestamp(rs, "CREATED_AT");
            String updatedBy = rs.getString("UPDATED_BY");
            LocalDateTime updatedAt = extractTimestamp(rs, "UPDATED_AT");

            String stmt = String.format(
                    "INSERT INTO AP_DOMAIN (ID, TYPE, CODE, NAME, STATUS, VALUE, CREATED_BY, CREATED_AT, UPDATED_BY, UPDATED_AT) " +
                    "VALUES (%s, %s, %s, %s, %s, %s, %s, %s, %s, %s);",
                    formatNumber(id),
                    formatString(type),
                    formatString(code),
                    formatString(name),
                    formatNumber(status),
                    formatString(value),
                    formatString(createdBy),
                    formatTimestamp(createdAt),
                    formatString(updatedBy),
                    formatTimestamp(updatedAt)
            );
            insertStatements.add(stmt);
        });

        try (BufferedWriter writer = Files.newBufferedWriter(targetFile, StandardCharsets.UTF_8)) {
            writer.write("-- Backup table AP_DOMAIN");
            writer.newLine();
            writer.write("-- Exported at: " + now.format(HEADER_DATE_FORMAT));
            writer.newLine();
            writer.write("-- Total rows: " + insertStatements.size());
            writer.newLine();
            writer.newLine();

            for (String insertSql : insertStatements) {
                writer.write(insertSql);
                writer.newLine();
            }

            writer.newLine();
            writer.write("COMMIT;");
            writer.newLine();
        }

        logger.info("Backup AP_DOMAIN successfully: {} records, file={}", insertStatements.size(), targetFile.toAbsolutePath());
    }

    /**
     * Đường dẫn tuyệt đối giữ nguyên; đường dẫn tương đối tính từ backup-root
     * thay vì thư mục khởi động service.
     */
    private Path resolveOutputDir(String outputDir) {
        Path path = Paths.get(outputDir.trim());
        if (path.isAbsolute()) {
            return path.normalize();
        }
        return Paths.get(backupRoot).toAbsolutePath().resolve(path).normalize();
    }

    private LocalDateTime extractTimestamp(java.sql.ResultSet rs, String columnLabel) {
        try {
            LocalDateTime value = rs.getObject(columnLabel, LocalDateTime.class);
            if (value != null) {
                return value;
            }
        } catch (SQLException ex) {
            logger.warn("Could not read timestamp column '{}' as LocalDateTime; falling back to getTimestamp: {}",
                    columnLabel, ex.getMessage());
        }
        try {
            Timestamp timestamp = rs.getTimestamp(columnLabel);
            return timestamp != null ? timestamp.toLocalDateTime() : null;
        } catch (SQLException ex) {
            logger.warn("Could not read timestamp column '{}'; treating it as null: {}",
                    columnLabel, ex.getMessage());
            return null;
        }
    }

    private String formatNumber(Object val) {
        return val != null ? val.toString() : "NULL";
    }

    private String formatString(String val) {
        if (val == null) {
            return "NULL";
        }
        return "'" + val.replace("'", "''") + "'";
    }

    private String formatTimestamp(LocalDateTime val) {
        if (val == null) {
            return "NULL";
        }
        return formatTimestampValue(val);
    }

    private String formatTimestampValue(LocalDateTime ldt) {
        return "TO_TIMESTAMP('" + ldt.format(TIMESTAMP_FORMAT) + "', 'YYYY-MM-DD HH24:MI:SS.FF3')";
    }
}
