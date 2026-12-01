package com.fis.report.jasper;

import net.sf.jasperreports.engine.JasperCompileManager;
import net.sf.jasperreports.engine.JasperReport;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Gọi procedure trả SYS_REFCURSOR từ template {@code plsql} — bind đúng thứ tự, cursor ở đúng vị trí. */
class RefCursorCallTest {

    @Test
    void isCall_nhanDienCacDangGoiProcedure() {
        assertThat(RefCursorCall.isCall("{call PCK.SP(?, ?)}")).isTrue();
        assertThat(RefCursorCall.isCall("  { call PCK.SP(?)}")).isTrue();
        assertThat(RefCursorCall.isCall("CALL PCK.SP(?)")).isTrue();
        assertThat(RefCursorCall.isCall("SELECT * FROM DUAL")).isFalse();
        assertThat(RefCursorCall.isCall(null)).isFalse();
    }

    @Test
    void open_call_bindThamSoVaLayCursorODungViTri() throws SQLException {
        Connection conn = mock(Connection.class);
        CallableStatement cs = mock(CallableStatement.class);
        ResultSet rs = mock(ResultSet.class);
        when(conn.prepareCall(anyString())).thenReturn(cs);
        when(cs.getObject(3)).thenReturn(rs);
        Date year = new Date(1_767_225_600_000L);
        Map<String, Object> params = Map.of("p_OrgUnitId", 1L, "p_TIME", year);

        try (RefCursorCall.QueryCursor cursor = RefCursorCall.open(conn, "{call PCK.SP(?, ?, ?)}",
                List.of("p_OrgUnitId", "p_TIME", RefCursorCall.CURSOR_PARAM), params::get, 500)) {
            assertThat(cursor.resultSet()).isSameAs(rs);
        }

        verify(cs).setObject(1, 1L);
        verify(cs).setObject(2, new Timestamp(year.getTime()));
        verify(cs).registerOutParameter(3, RefCursorCall.ORACLE_CURSOR);
        verify(cs).execute();
        verify(rs).setFetchSize(500);
        verify(rs).close();
        verify(cs).close();
    }

    @Test
    void open_callThieuThamSoCursor_baoLoiRo() throws SQLException {
        Connection conn = mock(Connection.class);

        assertThatThrownBy(() -> RefCursorCall.open(conn, "{call PCK.SP(?)}", List.of("p_OrgUnitId"),
                name -> 1L, 500))
                .isInstanceOf(SQLException.class)
                .hasMessageContaining(RefCursorCall.CURSOR_PARAM);
        verify(conn, never()).prepareCall(anyString());
    }

    @Test
    void open_callLoiKhiChay_dongStatement() throws SQLException {
        Connection conn = mock(Connection.class);
        CallableStatement cs = mock(CallableStatement.class);
        when(conn.prepareCall(anyString())).thenReturn(cs);
        when(cs.execute()).thenThrow(new SQLException("ORA-06550"));

        assertThatThrownBy(() -> RefCursorCall.open(conn, "{call PCK.SP(?)}",
                List.of(RefCursorCall.CURSOR_PARAM), name -> null, 500))
                .hasMessageContaining("ORA-06550");
        verify(cs).close();
    }

    @Test
    void open_callTraCursorNull_baoLoiRoVaGiaoStatementTruocKhiChay() throws SQLException {
        Connection conn = mock(Connection.class);
        CallableStatement cs = mock(CallableStatement.class);
        when(conn.prepareCall(anyString())).thenReturn(cs);
        java.util.List<java.sql.Statement> prepared = new java.util.ArrayList<>();

        assertThatThrownBy(() -> RefCursorCall.open(conn, "{call PCK.SP(?)}",
                List.of(RefCursorCall.CURSOR_PARAM), name -> null, 500, prepared::add))
                .isInstanceOf(SQLException.class)
                .hasMessageContaining("null");
        assertThat(prepared).containsExactly(cs);
        verify(cs).close();
    }

    @Test
    void open_select_giuNguyenCachChayCu() throws SQLException {
        Connection conn = mock(Connection.class);
        PreparedStatement ps = mock(PreparedStatement.class);
        ResultSet rs = mock(ResultSet.class);
        when(conn.prepareStatement(anyString())).thenReturn(ps);
        when(ps.executeQuery()).thenReturn(rs);

        try (RefCursorCall.QueryCursor cursor = RefCursorCall.open(conn, "SELECT * FROM T WHERE A = ?",
                List.of("a"), name -> "x", 1000)) {
            assertThat(cursor.resultSet()).isSameAs(rs);
        }
        verify(ps).setFetchSize(1000);
        verify(ps).setObject(1, "x");
        verify(conn, never()).prepareCall(anyString());
    }

    @Test
    void compile_templatePlsql_khongCanKhaiOracleRefCursor() throws Exception {
        String jrxml = """
                <jasperReport name="T" language="java" pageWidth="595" pageHeight="842" columnWidth="555"
                    leftMargin="20" rightMargin="20" topMargin="20" bottomMargin="20">
                  <parameter name="p_OrgUnitId" class="java.lang.Long"/>
                  <query language="plsql"><![CDATA[{call PCK.SP($P{p_OrgUnitId}, $P{ORACLE_REF_CURSOR})}]]></query>
                  <field name="NAME" class="java.lang.String"/>
                </jasperReport>
                """;

        JasperReport report = JasperCompileManager.compileReport(
                new ByteArrayInputStream(jrxml.getBytes(StandardCharsets.UTF_8)));

        assertThat(Arrays.stream(report.getParameters()).map(p -> p.getName()))
                .contains(RefCursorCall.CURSOR_PARAM);
    }
}
