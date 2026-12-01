package com.fis.report.controller;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fis.core.config.properties.BackendProperties;
import com.fis.report.entity.ReportConfig;
import com.fis.report.entity.ReportGroup;
import com.fis.report.repository.ReportConfigRepository;
import com.fis.report.repository.ReportGroupRepository;
import com.fis.report.service.FunctionPermissionService;
import com.fis.report.service.impl.ReportMenuServiceImpl;
import com.fis.security.config.SecurityConfig;
import com.fis.security.config.properties.KeycloakProperties;
import com.fis.security.config.properties.SecurityProperties;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Xác thực + chính sách "đăng nhập là đủ quyền" của report-service, qua filter chain THẬT của fis-security và
 * cấu hình THẬT của {@code backend.yml} (không đặt tay {@code require-authentication}):
 * không token ⇒ 401; có token nhưng KHÔNG có claim {@code report_functions} ⇒ thấy đủ menu, {@code /my} = all.
 */
@WebMvcTest(ReportFunctionController.class)
// Không dùng ReportServiceApplication làm cấu hình (nó quét cả dự án -> kéo DB/Flowable): chỉ dựng đúng phần cần.
@ContextConfiguration(classes = {ReportFunctionController.class, SecurityConfig.class, SecurityProperties.class,
        KeycloakProperties.class, BackendProperties.class, FunctionPermissionService.class, ReportMenuServiceImpl.class})
@TestPropertySource(properties = {
        "spring.config.import=classpath:backend.yml",
        "BUSINESS_BASIC_PASSWORD=test"
})
class ReportAuthenticationWebTest {

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private ReportConfigRepository reportConfigRepository;
    @MockitoBean
    private ReportGroupRepository reportGroupRepository;

    @Test
    void khongToken_401() throws Exception {
        mvc.perform(get("/report-functions/menu")).andExpect(status().isUnauthorized());
        mvc.perform(get("/report-functions/my")).andExpect(status().isUnauthorized());
    }

    @Test
    void coTokenKhongCoReportFunctions_thayDuMenuVaMyLaAll() throws Exception {
        ReportGroup group = new ReportGroup();
        group.setReportGroupId(1L);
        group.setCode("G1");
        group.setName("Nhóm 1");
        group.setStatus(1);
        when(reportGroupRepository.findByStatusOrderByNameAsc(1)).thenReturn(List.of(group));
        when(reportConfigRepository.findByStatusOrderByNameAsc(1)).thenReturn(List.of(
                report("BC_A", 1L), report("BC_B", 1L), report("BC_LE", null)));

        mvc.perform(get("/report-functions/menu").with(jwt().jwt(j -> j.subject("u1").claim("preferred_username", "u1"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].code").value("G1"))
                .andExpect(jsonPath("$.data[0].children[0].code").value("BC_A"))
                .andExpect(jsonPath("$.data[0].children[1].code").value("BC_B"))
                .andExpect(jsonPath("$.data[1].code").value("BC_LE"));

        mvc.perform(get("/report-functions/my").with(jwt().jwt(j -> j.subject("u1"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.all").value(true));
    }

    private static ReportConfig report(String code, Long groupId) {
        ReportConfig r = new ReportConfig();
        r.setCode(code);
        r.setName("Báo cáo " + code);
        r.setReportGroupId(groupId);
        r.setStatus(1);
        return r;
    }
}
