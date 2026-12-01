package com.fis.category.controller;

import com.fis.category.dto.WarehousePermissionDto.*;
import com.fis.category.service.WarehousePermissionAccess;
import com.fis.category.service.WarehousePermissionService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.util.List;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Bật MethodSecurity để kiểm tra controller không còn yêu cầu mã chức năng riêng. */
@SpringJUnitConfig(WarehousePermissionControllerTest.Config.class)
@TestPropertySource(properties = "backend.security.require-authentication=true")
class WarehousePermissionControllerTest {
    @Configuration @EnableMethodSecurity
    static class Config {
        @Bean WarehousePermissionService service() { return mock(WarehousePermissionService.class); }
        @Bean WarehousePermissionController controller(WarehousePermissionService service) { return new WarehousePermissionController(service); }
        @Bean(name = "warehousePermissionAccess") WarehousePermissionAccess access() { return new WarehousePermissionAccess(); }
    }
    @Autowired WarehousePermissionController controller;
    @Autowired WarehousePermissionService service;
    MockMvc mvc;
    @BeforeEach void setup() {
        reset(service);
        mvc = MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new WarehousePermissionExceptionHandler()).build();
    }
    @AfterEach void cleanup() { SecurityContextHolder.clearContext(); }
    void login(Object codes) {
        var jwt = Jwt.withTokenValue("test-token").header("alg", "none").subject("current-user").claim("report_functions", codes).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }
    @Test void usersWithoutFunctionCodesCanRead() throws Exception {
        login(List.of());
        when(service.tree()).thenReturn(List.of());
        when(service.searchUsers("", 1, 20)).thenReturn(new UserPage(List.of(), 0, 1, 20));
        when(service.panel(1L)).thenReturn(new Panel(List.of(), List.of()));
        mvc.perform(get("/warehouse-permission/tree")).andExpect(status().isOk());
        mvc.perform(get("/warehouse-permission/users")).andExpect(status().isOk());
        mvc.perform(get("/warehouse-permission/node/1")).andExpect(status().isOk());
        verify(service).tree();
        verify(service).searchUsers("", 1, 20);
        verify(service).panel(1L);
        verifyNoMoreInteractions(service);
    }
    @Test void viewCodeDoesNotRestrictMutations() throws Exception {
        login(List.of("WAREHOUSE_PERMISSION_VIEW"));
        mvc.perform(post("/warehouse-permission/node/1").contentType("application/json").content("{\"userIds\":[\"uuid-an\"]}"))
                .andExpect(status().isOk());
        mvc.perform(put("/warehouse-permission/1").contentType("application/json").content("{\"canView\":true,\"canEdit\":false,\"status\":1}"))
                .andExpect(status().isOk());
        mvc.perform(delete("/warehouse-permission/1")).andExpect(status().isOk());
        verify(service).add(1L, new Add(List.of("uuid-an")));
        verify(service).update(1L, new Update(true, false, 1));
        verify(service).remove(1L);
        verifyNoMoreInteractions(service);
    }
    @Test void manageCodeCanReadAndAssign() throws Exception {
        login("WAREHOUSE_PERMISSION_UPDATE, OTHER_CODE");
        when(service.tree()).thenReturn(List.of());
        when(service.add(1L, new Add(List.of("uuid-an")))).thenReturn(new Panel(List.of(), List.of()));
        mvc.perform(get("/warehouse-permission/tree")).andExpect(status().isOk());
        mvc.perform(post("/warehouse-permission/node/1").contentType("application/json").content("{\"userIds\":[\"uuid-an\"]}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.direct").isArray());
        verify(service).add(1L, new Add(List.of("uuid-an")));
    }
    @Test void myEndpointUsesAuthenticatedSubjectAndDoesNotAllowImpersonation() throws Exception {
        login(List.of());
        when(service.resolve(4L, "current-user")).thenReturn(new Effective("current-user", null, true, false, List.of()));
        mvc.perform(get("/warehouse-permission/my/4").param("userId", "another-user"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.userId").value("current-user"));
        verify(service).resolve(4L, "current-user");
    }
}
