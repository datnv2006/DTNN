package com.fis.report.service.execution;

import org.junit.jupiter.api.Test;

import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class ReportQueryExecutorTest {

    @Test
    void bindParameterUsesJdbcAndJavaTimeTypes() throws Exception {
        PreparedStatement statement = mock(PreparedStatement.class);
        LocalDate date = LocalDate.of(2026, 10, 14);
        LocalDateTime dateTime = date.atTime(15, 30);
        Instant instant = dateTime.toInstant(ZoneOffset.UTC);
        OffsetDateTime offsetDateTime = dateTime.atOffset(ZoneOffset.UTC);

        ReportQueryExecutor.bindParameter(statement, 1, date);
        ReportQueryExecutor.bindParameter(statement, 2, dateTime);
        ReportQueryExecutor.bindParameter(statement, 3, instant);
        ReportQueryExecutor.bindParameter(statement, 4, offsetDateTime);
        ReportQueryExecutor.bindParameter(statement, 5, null);

        verify(statement).setDate(1, Date.valueOf(date));
        verify(statement).setTimestamp(2, Timestamp.valueOf(dateTime));
        verify(statement).setTimestamp(3, Timestamp.from(instant));
        verify(statement).setObject(4, offsetDateTime);
        verify(statement).setObject(5, null);
    }
}
