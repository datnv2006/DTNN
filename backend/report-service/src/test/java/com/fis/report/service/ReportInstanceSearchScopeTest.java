package com.fis.report.service;

import com.fis.report.entity.ReportParameter;
import com.fis.report.repository.ReportParameterRepository;
import com.fis.report.service.impl.ReportInstanceSearchScope;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import java.util.List;
import java.util.Map;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ReportInstanceSearchScopeTest {
    private ReportParameter param(String name,String filter) {
        var p=new ReportParameter();p.setHiddenName(name);p.setScriptOnChange("{\"reportParamRules\":1,\"listFilter\":\""+filter+"\"}");return p;
    }
    @Test void decisionsAndDatesAreBoundAndScopeIncludesDescendants() {
        var jdbc=mock(NamedParameterJdbcTemplate.class);var repo=mock(ReportParameterRepository.class);
        when(repo.findByReportConfigIdAndStatus(35L,1)).thenReturn(List.of(param("p_SoQD","CONTAINS"),param("p_NgayBH","DATE_EQ"),param("p_NamXuat","YEAR_EQ")));
        when(jdbc.queryForList(anyString(),anyMap(),eq(Long.class))).thenReturn(List.of(77L));
        var scope=new ReportInstanceSearchScope(jdbc,repo);
        assertThat(scope.matchingIds(35L,16L,Map.of("p_SoQD","QĐ_100%';--","p_NgayBH","08/04/2025","p_NamXuat","2025"))).containsExactly(77L);
        var sql=ArgumentCaptor.forClass(String.class);var binds=ArgumentCaptor.forClass(Map.class);
        verify(jdbc).queryForList(sql.capture(),binds.capture(),eq(Long.class));
        assertThat(sql.getValue()).contains("CONNECT BY NOCYCLE","JSON_VALUE","DEFAULT NULL ON CONVERSION ERROR").doesNotContain("QĐ_100");
        assertThat(binds.getValue()).containsEntry("p0","%qđ\\_100\\%';--%").containsEntry("p1",java.sql.Date.valueOf("2025-04-08")).containsEntry("p2",2025);
    }
    @Test void blankOrAllSearchValuesLeaveTheListUnfiltered() {
        var jdbc=mock(NamedParameterJdbcTemplate.class);var repo=mock(ReportParameterRepository.class);
        when(repo.findByReportConfigIdAndStatus(35L,1)).thenReturn(List.of(param("p_NamXuat","YEAR_EQ")));
        assertThat(new ReportInstanceSearchScope(jdbc,repo).matchingIds(35L,null,Map.of("p_NamXuat","ALL"))).isNull();
        verifyNoInteractions(jdbc);
    }
    @Test void metadataCannotInjectAJsonPath() {
        var jdbc=mock(NamedParameterJdbcTemplate.class);var repo=mock(ReportParameterRepository.class);
        when(repo.findByReportConfigIdAndStatus(35L,1)).thenReturn(List.of(param("x') OR 1=1 --","CONTAINS")));
        assertThat(new ReportInstanceSearchScope(jdbc,repo).matchingIds(35L,null,Map.of("x') OR 1=1 --","x"))).isNull();
        verifyNoInteractions(jdbc);
    }
}
