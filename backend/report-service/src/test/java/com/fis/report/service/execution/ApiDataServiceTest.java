package com.fis.report.service.execution;

import com.fis.core.helper.MessageHelper;
import com.fis.report.entity.ReportApi;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.Test;

import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ApiDataServiceTest {

    @Test
    void fetchProcedure_bindsValuesAndBuildsCallFromWhitelistedIdentifier() throws Exception {
        DynamicDataSourceManager dataSourceManager = mock(DynamicDataSourceManager.class);
        MessageHelper messageHelper = mock(MessageHelper.class);
        Connection connection = mock(Connection.class);
        CallableStatement statement = mock(CallableStatement.class);
        ResultSet resultSet = mock(ResultSet.class);
        ResultSetMetaData metadata = mock(ResultSetMetaData.class);
        when(dataSourceManager.getConnection(7L)).thenReturn(connection);
        when(connection.prepareCall("{call APP.PCK.GET_ROWS(?, ?)}")).thenReturn(statement);
        when(statement.getObject(2, ResultSet.class)).thenReturn(resultSet);
        when(resultSet.getMetaData()).thenReturn(metadata);
        when(metadata.getColumnCount()).thenReturn(0);

        ApiDataService service = new ApiDataService(dataSourceManager, messageHelper);
        ReportApi api = ReportApi.builder()
                .type(ApiDataService.TYPE_PROCEDURE)
                .reportConnectionId(7L)
                .contents("APP.PCK.GET_ROWS(:p_value)")
                .build();
        String sqlInjectionAttempt = "x'); DELETE FROM USERS; --";

        service.fetchRows(api, Map.of("p_value", sqlInjectionAttempt));

        verify(connection).prepareCall("{call APP.PCK.GET_ROWS(?, ?)}");
        verify(statement).setObject(1, sqlInjectionAttempt);
        verify(statement).registerOutParameter(2, ReportQueryExecutor.ORACLE_REF_CURSOR_SQL_TYPE);
        verify(statement).execute();
    }

    @Test
    void fetchSql_doesNotTreatTimeFormatLiteralAsBindParameter() throws Exception {
        DynamicDataSourceManager dataSourceManager = mock(DynamicDataSourceManager.class);
        MessageHelper messageHelper = mock(MessageHelper.class);
        Connection connection = mock(Connection.class);
        PreparedStatement statement = mock(PreparedStatement.class);
        ResultSet resultSet = mock(ResultSet.class);
        ResultSetMetaData metadata = mock(ResultSetMetaData.class);
        String sql = "SELECT TO_CHAR(SYSDATE, 'HH24:MI') AS current_time FROM dual WHERE loai = ?";
        when(dataSourceManager.getConnection(7L)).thenReturn(connection);
        when(connection.prepareStatement(sql)).thenReturn(statement);
        when(statement.executeQuery()).thenReturn(resultSet);
        when(resultSet.getMetaData()).thenReturn(metadata);
        when(metadata.getColumnCount()).thenReturn(0);

        ApiDataService service = new ApiDataService(dataSourceManager, messageHelper);
        ReportApi api = ReportApi.builder()
                .type(ApiDataService.TYPE_SQL)
                .reportConnectionId(7L)
                .contents("SELECT TO_CHAR(SYSDATE, 'HH24:MI') AS current_time FROM dual WHERE loai = :loai")
                .build();

        service.fetchRows(api, Map.of("loai", "FOOD", "MI", "not-a-bind"));

        verify(connection).prepareStatement(sql);
        verify(statement).setObject(1, "FOOD");
        verify(statement, never()).setObject(2, "not-a-bind");
    }

    @Test
    void fetchProcedure_rejectsUntrustedProcedureSyntaxBeforeOpeningConnection() {
        DynamicDataSourceManager dataSourceManager = mock(DynamicDataSourceManager.class);
        MessageHelper messageHelper = mock(MessageHelper.class);
        ApiDataService service = new ApiDataService(dataSourceManager, messageHelper);
        ReportApi api = ReportApi.builder()
                .type(ApiDataService.TYPE_PROCEDURE)
                .reportConnectionId(7L)
                .contents("APP.PCK.GET_ROWS(:p_value); DELETE FROM USERS")
                .build();
        Map<String, Object> params = Map.of("p_value", "safe");

        assertThatThrownBy(() -> service.fetchRows(api, params))
                .isInstanceOf(ValidationException.class);

        verify(dataSourceManager, never()).getConnection(7L);
    }

    @Test
    void fetchProcedure_rejectsProcedureNamesWithTooManyQualifiedParts() {
        DynamicDataSourceManager dataSourceManager = mock(DynamicDataSourceManager.class);
        MessageHelper messageHelper = mock(MessageHelper.class);
        ApiDataService service = new ApiDataService(dataSourceManager, messageHelper);
        ReportApi api = ReportApi.builder()
                .type(ApiDataService.TYPE_PROCEDURE)
                .reportConnectionId(7L)
                .contents("APP.PCK.GET_ROWS.EXTRA(:p_value)")
                .build();
        Map<String, Object> params = Map.of("p_value", "safe");

        assertThatThrownBy(() -> service.fetchRows(api, params))
                .isInstanceOf(ValidationException.class);

        verify(dataSourceManager, never()).getConnection(7L);
    }

    @Test
    void fetchProcedure_rejectsVeryLongInvalidContentsWithoutRegexBacktracking() {
        DynamicDataSourceManager dataSourceManager = mock(DynamicDataSourceManager.class);
        MessageHelper messageHelper = mock(MessageHelper.class);
        ApiDataService service = new ApiDataService(dataSourceManager, messageHelper);
        ReportApi api = ReportApi.builder()
                .type(ApiDataService.TYPE_PROCEDURE)
                .reportConnectionId(7L)
                .contents("A".repeat(100_000) + "(:p_value")
                .build();
        Map<String, Object> params = Map.of("p_value", "safe");

        assertThatThrownBy(() -> service.fetchRows(api, params))
                .isInstanceOf(ValidationException.class);

        verify(dataSourceManager, never()).getConnection(7L);
    }
}
