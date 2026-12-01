package com.fis.report.service;

import com.fis.report.entity.ReportConfig;
import com.fis.report.entity.ReportParameter;
import com.fis.report.repository.ReportConfigRepository;
import com.fis.report.repository.ReportInstanceRepository;
import com.fis.report.repository.ReportParameterRepository;
import com.fis.report.service.impl.ReportInstanceServiceImpl;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ReportMaintenanceReadOnlyTest {
    @Test void maintenancePolicyRejectsCreateBeforeAnyInstanceOrFileIsWritten() {
        var configs=mock(ReportConfigRepository.class);
        var parameters=mock(ReportParameterRepository.class);
        var instances=mock(ReportInstanceRepository.class);
        var service=new ReportInstanceServiceImpl(configs,parameters,null,null,null,null,null,null,null,null,null,null);
        ReflectionTestUtils.setField(service,"repo",instances);
        when(configs.findById(45L)).thenReturn(Optional.of(ReportConfig.builder().reportConfigId(45L).code("VTDKBD").build()));
        var org=new ReportParameter();org.setHiddenName("p_OrgUnitId");
        org.setScriptOnChange("{\"reportParamRules\":1,\"reportView\":{\"viewOnly\":true}}");
        when(parameters.findByReportConfigIdAndStatus(45L,1)).thenReturn(List.of(org));
        var params=Map.<String,Object>of("p_OrgUnitId",141L);
        assertThatThrownBy(()->service.create(45L,141L,"Chi cục",params))
                .isInstanceOf(ValidationException.class).hasMessage("Báo cáo này chỉ xem và xuất, không lập báo cáo.");
        verifyNoInteractions(instances);
    }
}
