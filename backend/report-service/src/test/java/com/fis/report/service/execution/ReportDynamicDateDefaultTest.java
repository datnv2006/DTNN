package com.fis.report.service.execution;

import com.fis.report.entity.ReportParameter;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import static org.assertj.core.api.Assertions.*;

class ReportDynamicDateDefaultTest {
    private final ReportExecutionService service=new ReportExecutionService(null,null,null,null,null,null,null,null,null);

    @Test void missingMaintenanceMonthGetsTheCurrentNextMonthAtTheJasperBoundary() {
        var p=new ReportParameter();p.setHiddenName("p_TIME");p.setType("Date");p.setFormat("dd/MM/yyyy");
        p.setScriptOnChange("{\"reportParamRules\":1,\"defaultExpr\":\"NEXT_MONTH\"}");
        Map<String,Object> result=ReflectionTestUtils.invokeMethod(service,"convertParams",List.of(p),Map.of());
        assertThat(result).containsEntry("p_TIME",java.sql.Date.valueOf(LocalDate.now().withDayOfMonth(1).plusMonths(1)));
    }

    @Test void suppliedMaintenanceMonthAndExplicitSearchNullArePreserved() {
        var p=new ReportParameter();p.setHiddenName("p_TIME");p.setType("Date");p.setFormat("dd/MM/yyyy");
        p.setScriptOnChange("{\"reportParamRules\":1,\"defaultExpr\":\"NEXT_MONTH\"}");
        Map<String,Object> supplied=ReflectionTestUtils.invokeMethod(service,"convertParams",List.of(p),Map.of("p_TIME","01/04/2025"));
        assertThat(com.fis.report.utils.ReportParameterRules.dateOf(supplied.get("p_TIME"))).isEqualTo(LocalDate.of(2025,4,1));
        p.setParamUsage("SEARCH");var raw=new HashMap<String,Object>();raw.put("p_TIME",null);
        Map<String,Object> preserved=ReflectionTestUtils.invokeMethod(service,"convertParams",List.of(p),raw);
        assertThat(preserved).containsEntry("p_TIME",null);
    }
}
