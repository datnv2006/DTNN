package com.fis.jobrunr.thread;

import com.fis.jobrunr.service.BackupFileUploader;
import com.fis.jobrunr.util.DateTimeUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Scope;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementSetter;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.stereotype.Component;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Clob;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

@Slf4j
@Component
@Scope("prototype")
public class PackageBackupThread extends AbstractDatabaseBackupThread {

    private static final DateTimeFormatter FILE_DATE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS");
    private static final String GET_DDL_SQL = "SELECT DBMS_METADATA.GET_DDL(?, ?, ?) FROM DUAL";
    private static final String BODY_EXISTS_SQL = """
            SELECT COUNT(*)
            FROM ALL_OBJECTS
            WHERE OWNER = ? AND OBJECT_NAME = ? AND OBJECT_TYPE = 'PACKAGE BODY'
            """;

    public PackageBackupThread(JdbcTemplate jdbcTemplate, BackupFileUploader uploader) {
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
        var packages = requireNameList("packages").stream().map(this::validateIdentifier).distinct().toList();
        String schema = requireSchema();
        String owner = schema == null
                ? jdbcTemplate.queryForObject("SELECT USER FROM DUAL", String.class)
                : schema;
        LocalDateTime exportedAt = LocalDateTime.now(DateTimeUtils.DEFAULT_ZONE);
        String fileName = "DB_PACKAGES_" + exportedAt.format(FILE_DATE_FORMAT) + ".sql";
        Path file = createTemporaryFile(fileName);
        boolean uploaded = false;

        try {
            try (BufferedWriter writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                writeLine(writer, "-- Oracle PL/SQL package backup");
                writeLine(writer, "-- Owner: " + owner);
                writeLine(writer, "-- Exported at: " + exportedAt);
                writeLine(writer, "");
                for (String packageName : packages) {
                    writePackageDdl(writer, "PACKAGE", packageName, owner);
                    writeLine(writer, "/");
                    int bodyCount = jdbcTemplate.queryForObject(BODY_EXISTS_SQL, Integer.class, owner, packageName);
                    if (bodyCount > 0) {
                        writePackageDdl(writer, "PACKAGE_BODY", packageName, owner);
                        writeLine(writer, "/");
                    }
                    writeLine(writer, "");
                }
            }

            String objectKey = uploadBackupFile(file, "packages", fileName);
            uploaded = true;
            logger.info("Uploaded package backup: owner={}, packages={}, file={}, objectKey={}",
                    owner, packages, fileName, objectKey);
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not write package backup " + fileName, ex);
        } finally {
            deleteTemporaryFile(file, uploaded);
        }
    }

    private void writePackageDdl(BufferedWriter writer, String objectType, String packageName, String owner)
            throws IOException {
        writeLine(writer, "-- " + objectType + " " + owner + "." + packageName);
        jdbcTemplate.query(GET_DDL_SQL, (PreparedStatementSetter) statement -> {
            statement.setString(1, objectType);
            statement.setString(2, packageName);
            statement.setString(3, owner);
        }, (ResultSetExtractor<Void>) rs -> {
            if (!rs.next()) {
                throw new IllegalStateException("Oracle returned no DDL for " + objectType + " " + packageName);
            }
            Clob ddl = rs.getClob(1);
            try {
                if (ddl == null) {
                    throw new IllegalStateException("Oracle returned null DDL for " + objectType + " " + packageName);
                }
                try (Reader reader = ddl.getCharacterStream()) {
                    char[] buffer = new char[8192];
                    int count;
                    while ((count = reader.read(buffer)) >= 0) {
                        writer.write(buffer, 0, count);
                    }
                }
                writeLine(writer, "");
            } catch (IOException ex) {
                throw new UncheckedIOException(ex);
            } catch (SQLException ex) {
                throw new IllegalStateException("Could not read DDL for " + objectType + " " + packageName, ex);
            }
            return null;
        });
    }
}
