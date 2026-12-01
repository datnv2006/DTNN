package com.fis.core.handler;

import com.fis.common.constants.ErrorCode;
import com.fis.common.util.SqlErrorTexts;
import com.fis.demo.FakeOracleRepository;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.TransactionSystemException;

import java.sql.SQLException;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class DbErrorHandlingTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    private static RuntimeException oracleFailure() {
        try {
            FakeOracleRepository.containsSqlOption();
            throw new AssertionError("phải ném lỗi");
        } catch (RuntimeException e) {
            return e;
        }
    }

    @Test
    void inspectFindsOraCodeSqlAndFirstAppFrame() {
        Optional<DbErrorInspector.DbError> db = DbErrorInspector.inspect(new IllegalStateException("bọc", oracleFailure()));

        assertThat(db).isPresent();
        assertThat(db.get().code()).isEqualTo("ORA-03113");
        assertThat(db.get().sqlState()).isEqualTo("08006");
        assertThat(db.get().sql()).contains("V_NH_GOODS_SOURCE");
        assertThat(db.get().location()).startsWith("FakeOracleRepository.containsSqlOption:");
        assertThat(db.get().dbMessage()).doesNotContain("\n");
    }

    @Test
    void inspectIsEmptyWithoutSqlException() {
        assertThat(DbErrorInspector.inspect(new IllegalStateException("không phải lỗi DB"))).isEmpty();
    }

    @Test
    void databaseErrorHidesSqlButNamesOraCodeAndLocation() {
        ResponseEntity<Object> res = handler.handleRuntimeException(oracleFailure());

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        String body = String.valueOf(res.getBody());
        assertThat(body).contains(ErrorCode.DATABASE_ERROR).contains("ORA-03113")
                .contains("FakeOracleRepository.containsSqlOption").doesNotContain("V_NH_GOODS_SOURCE");
    }

    @Test
    void rollbackFailureAnswersWithOriginalBusinessError() {
        TransactionSystemException tx = new TransactionSystemException("Unable to rollback against JDBC Connection",
                new IllegalStateException("Connection is closed"));
        tx.initApplicationException(new ValidationException("Không tải được danh sách chọn của trường GOODS_ID."));

        ResponseEntity<Object> res = handler.handleRuntimeException(tx);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(String.valueOf(res.getBody())).contains("GOODS_ID").contains(ErrorCode.BUSINESS_VALIDATION_FAILED)
                .doesNotContain("Unable to rollback");
    }

    @Test
    void rollbackFailureOverDatabaseErrorReportsOraCode() {
        TransactionSystemException tx = new TransactionSystemException("Unable to rollback against JDBC Connection");
        tx.initApplicationException(oracleFailure());

        ResponseEntity<Object> res = handler.handleRuntimeException(tx);

        assertThat(String.valueOf(res.getBody())).contains(ErrorCode.DATABASE_ERROR).contains("ORA-03113");
    }

    @Test
    void plainRuntimeErrorKeepsInternalError() {
        ResponseEntity<Object> res = handler.handleRuntimeException(new IllegalStateException("lỗi khác"));

        assertThat(String.valueOf(res.getBody())).contains(ErrorCode.INTERNAL_ERROR).contains("lỗi khác");
    }

    @Test
    void codeOfFallsBackForNonOracleDrivers() {
        assertThat(SqlErrorTexts.codeOf(new SQLException("Table not found", "42S02", 42102))).isEqualTo("ERR-42102");
        assertThat(SqlErrorTexts.codeOf(new SQLException("x", "08001", 0))).isEqualTo("SQLSTATE-08001");
        assertThat(SqlErrorTexts.abbreviate("SELECT\n  1\tFROM DUAL", 100)).isEqualTo("SELECT 1 FROM DUAL");
    }
}
