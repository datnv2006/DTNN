package com.fis.report.jasper;

import net.sf.jasperreports.engine.JasperCompileManager;
import net.sf.jasperreports.engine.JasperFillManager;
import net.sf.jasperreports.engine.JasperReport;
import net.sf.jasperreports.engine.data.JRMapCollectionDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Lập báo cáo chép REPORT_INSTANCE_ATTR TRONG lần fill (08/10): query của template chỉ được thực thi MỘT lần,
 * bộ nghe nhận đúng các dòng Jasper đọc. Chạy thật với H2 + executer {@code sql} đăng ký trong
 * {@code jasperreports.properties} (kiểm luôn việc đăng ký đè).
 */
class RowTapFillTest {

    private static final String JRXML = """
            <jasperReport name="T" language="java" pageWidth="595" pageHeight="842" columnWidth="555"
                leftMargin="20" rightMargin="20" topMargin="20" bottomMargin="20">
              <parameter name="minQty" class="java.lang.Integer"/>
              <query language="sql"><![CDATA[SELECT NAME, QTY FROM ROW_TAP_T WHERE QTY >= $P{minQty} ORDER BY NAME]]></query>
              <field name="NAME" class="java.lang.String"/>
              <field name="QTY" class="java.math.BigDecimal"/>
              <detail>
                <band height="20">
                  <element kind="textField" x="0" y="0" width="200" height="20">
                    <expression><![CDATA[$F{NAME}]]></expression>
                  </element>
                </band>
              </detail>
            </jasperReport>
            """;

    private Connection raw;
    private final AtomicInteger queriesPrepared = new AtomicInteger();

    @BeforeEach
    void setUp() throws Exception {
        raw = DriverManager.getConnection("jdbc:h2:mem:rowtap;DB_CLOSE_DELAY=-1");
        try (Statement st = raw.createStatement()) {
            st.execute("CREATE TABLE ROW_TAP_T (NAME VARCHAR(50), QTY NUMERIC(10,2))");
            st.execute("INSERT INTO ROW_TAP_T VALUES ('A', 1), ('B', 2), ('C', 3)");
        }
    }

    @AfterEach
    void tearDown() throws Exception {
        try (Statement st = raw.createStatement()) {
            st.execute("DROP TABLE ROW_TAP_T");
        }
        raw.close();
    }

    /** Đếm mọi lần chuẩn bị câu query của template trên connection fill. */
    private Connection countingConnection() {
        return (Connection) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {Connection.class},
                (proxy, method, args) -> {
                    if ((method.getName().equals("prepareStatement") || method.getName().equals("prepareCall"))
                            && String.valueOf(args[0]).contains("ROW_TAP_T")) {
                        queriesPrepared.incrementAndGet();
                    }
                    return method.invoke(raw, args);
                });
    }

    private JasperReport compile() throws Exception {
        return JasperCompileManager.compileReport(new ByteArrayInputStream(JRXML.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void fill_coRowTap_queryChayMotLan_nhanDungCacDong() throws Exception {
        List<Map<String, Object>> rows = new ArrayList<>();
        List<Integer> rowNos = new ArrayList<>();
        Map<String, Object> params = new HashMap<>();
        params.put("minQty", 2);
        params.put(RowTap.PARAM, (RowTap.Handler) (rowNo, row) -> {
            rowNos.add(rowNo);
            rows.add(row);
        });

        var print = JasperFillManager.fillReport(compile(), params, countingConnection());

        assertThat(queriesPrepared.get()).isEqualTo(1);
        assertThat(rowNos).containsExactly(1, 2);
        assertThat(rows).extracting(r -> r.get("NAME")).containsExactly("B", "C");
        assertThat(rows.get(0)).containsOnlyKeys("NAME", "QTY");
        assertThat(print.getPages()).hasSize(1);
    }

    @Test
    void fill_khongRowTap_chayNhuCu() throws Exception {
        Map<String, Object> params = new HashMap<>();
        params.put("minQty", 1);

        var print = JasperFillManager.fillReport(compile(), params, countingConnection());

        assertThat(queriesPrepared.get()).isEqualTo(1);
        assertThat(print.getPages()).hasSize(1);
    }

    @Test
    void wrap_khongCoHandler_traNguyenNguon() {
        var source = new JRMapCollectionDataSource(List.of());
        assertThat(RowTap.wrap(source, null, null)).isSameAs(source);
        assertThat(RowTap.wrap(source, null, "khong-phai-handler")).isSameAs(source);
    }
}
