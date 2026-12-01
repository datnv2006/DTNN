package com.fis.report.service.execution;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;

import net.sf.jasperreports.engine.JRException;
import org.junit.jupiter.api.Test;

class OracleUserErrorTest {

    @Test
    void layCauThongBaoCuaRaiseApplicationError() {
        SQLException sql = new SQLException("""
                ORA-20001: Vui lòng nhập Từ ngày và Đến ngày.
                ORA-06512: at "DTNN_BUSINESS.PCK_REPORT_VUTHA", line 61
                ORA-06512: at line 1

                https://docs.oracle.com/error-help/db/ora-20001/""", "72000", 20001);
        JRException wrapped = new JRException("Chạy query plsql lỗi: " + sql.getMessage(), sql);

        assertThat(OracleUserError.messageOf(new RuntimeException(wrapped)))
                .isEqualTo("Vui lòng nhập Từ ngày và Đến ngày.");
    }

    @Test
    void loiOracleKhacKhongPhaiThongBaoNghiepVu() {
        SQLException sql = new SQLException("ORA-00904: \"X\": invalid identifier", "42000", 904);

        assertThat(OracleUserError.messageOf(new JRException("lỗi", sql))).isNull();
        assertThat(OracleUserError.messageOf(new IllegalStateException("không phải SQL"))).isNull();
    }
}
