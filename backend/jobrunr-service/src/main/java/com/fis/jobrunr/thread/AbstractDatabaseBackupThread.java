package com.fis.jobrunr.thread;

import com.fis.jobrunr.base.BaseThread;
import com.fis.jobrunr.service.BackupFileUploader;
import com.fis.jobrunr.util.DateTimeUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Blob;
import java.sql.Clob;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public abstract class AbstractDatabaseBackupThread extends BaseThread {

    private static final Pattern ORACLE_IDENTIFIER = Pattern.compile("[A-Z][A-Z0-9_$#]{0,127}");
    private static final DateTimeFormatter FILE_DATE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ISO_LOCAL_DATE;
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm:ss.SSSSSSSSS");

    protected final JdbcTemplate jdbcTemplate;
    private final BackupFileUploader uploader;

    @Value("${fis.jobrunr.backup-root:D:/dtnn-backups}")
    private String backupRoot = "D:/dtnn-backups";

    protected AbstractDatabaseBackupThread(JdbcTemplate jdbcTemplate, BackupFileUploader uploader) {
        this.jdbcTemplate = jdbcTemplate;
        this.uploader = uploader;
    }

    protected final void exportTables(List<String> tableNames, String schema) {
        if (tableNames == null || tableNames.isEmpty()) {
            throw new IllegalArgumentException("The tables parameter must contain at least one table name");
        }
        String owner = schema == null || schema.isBlank() ? null : validateIdentifier(schema);
        List<String> tables = tableNames.stream().map(this::validateIdentifier).distinct().toList();
        LocalDateTime exportedAt = LocalDateTime.now(DateTimeUtils.DEFAULT_ZONE);
        String fileName = "TABLE_DATA_" + exportedAt.format(FILE_DATE_FORMAT) + ".sql";
        Path file = createTemporaryFile(fileName);
        boolean uploaded = false;

        try {
            try (BufferedWriter writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                writeLine(writer, "-- Database table data backup");
                writeLine(writer, "-- Exported at: " + exportedAt);
                writeLine(writer, "");
                for (String table : tables) {
                    exportTable(writer, owner, table);
                }
                writeLine(writer, "COMMIT;");
            }

            String objectKey = uploadBackupFile(file, "database", fileName);
            uploaded = true;
            logger.info("Uploaded table backup: tables={}, file={}, objectKey={}", tables, fileName, objectKey);
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not write database table backup " + fileName, ex);
        } finally {
            deleteTemporaryFile(file, uploaded);
        }
    }

    protected final String requireSchema() {
        String schema = getStringValue("schema");
        return schema == null || schema.isBlank() ? null : validateIdentifier(schema);
    }

    protected final List<String> requireNameList(String parameterName) {
        List<String> names = getDataList(parameterName, String.class);
        if (names.isEmpty()) {
            throw new IllegalArgumentException("The " + parameterName + " parameter must contain at least one name");
        }
        return names;
    }

    protected final String uploadBackupFile(Path file, String prefix, String fileName) {
        return uploader.upload(file, prefix, fileName);
    }

    protected final String validateIdentifier(String identifier) {
        String normalized = identifier == null ? "" : identifier.trim().toUpperCase(Locale.ROOT);
        if (!ORACLE_IDENTIFIER.matcher(normalized).matches()) {
            throw new IllegalArgumentException("Invalid Oracle identifier: " + identifier);
        }
        return normalized;
    }

    protected final void writeClob(BufferedWriter writer, Clob clob) throws SQLException, IOException {
        if (clob == null) {
            writer.write("NULL");
            return;
        }
        try (Reader reader = clob.getCharacterStream()) {
            char[] chunk = new char[1000];
            int count;
            boolean first = true;
            while ((count = reader.read(chunk)) >= 0) {
                if (!first) {
                    writer.write(" || TO_CLOB(");
                } else {
                    writer.write("TO_CLOB(");
                }
                writer.write("'");
                writeEscapedCharacters(writer, chunk, count);
                writer.write("')");
                first = false;
            }
            if (first) {
                writer.write("TO_CLOB('')");
            }
        }
    }

    protected final void writeBlob(BufferedWriter writer, Blob blob) throws SQLException, IOException {
        if (blob == null) {
            writer.write("NULL");
            return;
        }
        writer.write("(");
        try (var input = blob.getBinaryStream()) {
            byte[] chunk = new byte[1000];
            int count;
            boolean first = true;
            while ((count = input.read(chunk)) >= 0) {
                if (!first) {
                    writer.write(" || ");
                }
                writer.write("TO_BLOB(HEXTORAW('");
                for (int i = 0; i < count; i++) {
                    writer.write(String.format("%02X", chunk[i] & 0xff));
                }
                writer.write("'))");
                first = false;
            }
            if (first) {
                writer.write("EMPTY_BLOB()");
            }
        }
        writer.write(")");
    }

    protected final void writeSqlValue(BufferedWriter writer, ResultSet rs, int index, int sqlType)
            throws SQLException, IOException {
        Object value = rs.getObject(index);
        if (value == null) {
            writer.write("NULL");
        } else if ((sqlType == Types.TIMESTAMP || sqlType == Types.TIMESTAMP_WITH_TIMEZONE)
                && !(value instanceof java.sql.Timestamp)) {
            writeTimestamp(writer, rs.getTimestamp(index));
        } else if (value instanceof Clob clob) {
            writeClob(writer, clob);
        } else if (value instanceof Blob blob) {
            writeBlob(writer, blob);
        } else if (value instanceof byte[] bytes) {
            writer.write("HEXTORAW('");
            for (byte b : bytes) {
                writer.write(String.format("%02X", b & 0xff));
            }
            writer.write("')");
        } else if (value instanceof String text) {
            writer.write(quote(text));
        } else if (value instanceof Number number) {
            writer.write(number.toString());
        } else if (value instanceof java.sql.Timestamp timestamp) {
            writeTimestamp(writer, timestamp);
        } else if (value instanceof java.sql.Date date) {
            writer.write("DATE '" + date.toLocalDate().format(DATE_FORMAT) + "'");
        } else if (value instanceof java.sql.Time time) {
            writer.write("TO_DATE('" + time.toLocalTime().format(TIME_FORMAT)
                    + "', 'HH24:MI:SS.FF9')");
        } else if (value instanceof LocalDateTime dateTime) {
            writer.write("TO_TIMESTAMP('" + dateTime.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSSSSSSSS"))
                    + "', 'YYYY-MM-DD HH24:MI:SS.FF9')");
        } else if (value instanceof LocalDate date) {
            writer.write("DATE '" + date.format(DATE_FORMAT) + "'");
        } else if (value instanceof LocalTime time) {
            writer.write("TO_DATE('" + time.format(TIME_FORMAT) + "', 'HH24:MI:SS.FF9')");
        } else if (value instanceof OffsetDateTime dateTime) {
            writer.write("TO_TIMESTAMP_TZ('" + dateTime.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
                    + "', 'YYYY-MM-DD\"T\"HH24:MI:SS.FF9TZH:TZM')");
        } else if (value instanceof OffsetTime time) {
            writer.write(quote(time.toString()));
        } else if (value instanceof Boolean bool) {
            writer.write(bool ? "1" : "0");
        } else if (sqlType == Types.SQLXML) {
            throw new IllegalArgumentException("SQLXML columns are not supported by the SQL backup exporter");
        } else {
            throw new IllegalArgumentException("Unsupported JDBC value type: " + value.getClass().getName());
        }
    }

    private void writeTimestamp(BufferedWriter writer, java.sql.Timestamp timestamp) throws IOException {
        if (timestamp == null) {
            writer.write("NULL");
            return;
        }
        writer.write("TO_TIMESTAMP('" + timestamp.toLocalDateTime()
                .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSSSSSSSS"))
                + "', 'YYYY-MM-DD HH24:MI:SS.FF9')");
    }

    protected final void writeLine(BufferedWriter writer, String line) throws IOException {
        writer.write(line);
        writer.newLine();
    }

    private void exportTable(BufferedWriter writer, String owner, String table) throws IOException {
        // Safe: owner/table are strictly validated and quoted; JDBC bind parameters cannot represent identifiers.
        String qualifiedName = owner == null ? quoteIdentifier(table) : quoteIdentifier(owner) + "." + quoteIdentifier(table);
        List<ColumnInfo> columns = jdbcTemplate.query(
                "SELECT * FROM " + qualifiedName + " WHERE 1 = 0",
                rs -> {
                    var metadata = rs.getMetaData();
                    List<ColumnInfo> result = new ArrayList<>(metadata.getColumnCount());
                    for (int i = 1; i <= metadata.getColumnCount(); i++) {
                        result.add(new ColumnInfo(metadata.getColumnName(i), metadata.getColumnType(i)));
                    }
                    return result;
                });
        if (columns == null || columns.isEmpty()) {
            throw new IllegalStateException("No columns found for table " + qualifiedName);
        }

        writeLine(writer, "-- Table " + qualifiedName);
        String columnList = columns.stream().map(column -> quoteIdentifier(column.name()))
                .reduce((left, right) -> left + ", " + right).orElseThrow();
        // Safe: qualifiedName is built from strictly validated and quoted identifiers; JDBC cannot bind table names.
        jdbcTemplate.query("SELECT * FROM " + qualifiedName,
                (org.springframework.jdbc.core.RowCallbackHandler) rs ->
                        writeInsert(writer, qualifiedName, columnList, columns, rs));
        writeLine(writer, "");
        logger.info("Exported table data: {}", qualifiedName);
    }

    private void writeInsert(BufferedWriter writer, String table, String columns,
                             List<ColumnInfo> columnInfos, ResultSet rs) {
        try {
            writer.write("INSERT INTO " + table + " (" + columns + ") VALUES (");
            for (int i = 0; i < columnInfos.size(); i++) {
                if (i > 0) {
                    writer.write(", ");
                }
                writeSqlValue(writer, rs, i + 1, columnInfos.get(i).sqlType());
            }
            writeLine(writer, ");");
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        } catch (SQLException ex) {
            throw new IllegalStateException("Could not export row from " + table, ex);
        }
    }

    protected final Path createTemporaryFile(String fileName) {
        try {
            Path root = Paths.get(backupRoot).toAbsolutePath();
            Files.createDirectories(root);
            return Files.createTempFile(root, fileName.substring(0, fileName.length() - 4) + "-", ".sql");
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not create temporary backup file", ex);
        }
    }

    protected final void deleteTemporaryFile(Path file, boolean uploaded) {
        if (!uploaded) {
            logger.warn("Keeping local backup file after failed upload: {}", file.toAbsolutePath());
            return;
        }
        try {
            Files.deleteIfExists(file);
        } catch (IOException ex) {
            logger.warn("Could not delete uploaded temporary backup file: {}", file.toAbsolutePath(), ex);
        }
    }

    private String quote(String value) {
        return "'" + value.replace("'", "''") + "'";
    }

    private void writeEscapedCharacters(BufferedWriter writer, char[] chars, int length) throws IOException {
        for (int i = 0; i < length; i++) {
            if (chars[i] == '\'') {
                writer.write("''");
            } else {
                writer.write(chars[i]);
            }
        }
    }

    private String quoteIdentifier(String identifier) {
        return "\"" + identifier.replace("\"", "\"\"") + "\"";
    }

    private record ColumnInfo(String name, int sqlType) {
    }
}
