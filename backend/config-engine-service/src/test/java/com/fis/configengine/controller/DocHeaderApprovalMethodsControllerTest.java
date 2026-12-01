package com.fis.configengine.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fis.configengine.service.DocHeaderService;
import com.fis.configengine.service.approval.DocApprovalMethodService;
import com.fis.configengine.service.approval.DocAssignedSignerAccess;
import com.fis.configengine.service.approval.DocApprovalMethodService.Methods;
import java.util.List;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** Hình dạng JSON của {@code GET /business-minutes/approval-methods} và body {@code signMethod} của Phê duyệt. */
@ExtendWith(MockitoExtension.class)
class DocHeaderApprovalMethodsControllerTest {

    @Mock
    private DocApprovalMethodService approvalMethods;
    @Mock
    private DocHeaderService docHeaderService;
    @Mock
    private DocAssignedSignerAccess signerAccess;
    @InjectMocks
    private DocHeaderController controller;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        // Chứng từ trong phạm vi: chạy thẳng lời gọi service
        lenient().when(signerAccess.run(any(), any())).thenAnswer(inv -> ((Supplier<?>) inv.getArgument(1)).get());
        lenient().when(signerAccess.read(any(), any())).thenAnswer(inv -> ((Supplier<?>) inv.getArgument(1)).get());
        mvc = MockMvcBuilders.standaloneSetup(controller).defaultRequest(get("/").accept(MediaType.APPLICATION_JSON)).build();
    }

    @Test
    void approvalMethods_khongId_truyenMaLoai_traDungHinhDang() throws Exception {
        when(approvalMethods.resolve("BBKN", null))
                .thenReturn(new Methods(List.of("INTERNAL", "EXTERNAL"), List.of("SIM", "REMOTE"), "SIM", true, true));

        mvc.perform(get("/business-minutes/approval-methods").param("docTypeCode", "BBKN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.submitModes[0]").value("INTERNAL"))
                .andExpect(jsonPath("$.data.submitModes[1]").value("EXTERNAL"))
                .andExpect(jsonPath("$.data.signMethods[0]").value("SIM"))
                .andExpect(jsonPath("$.data.signMethods[1]").value("REMOTE"))
                .andExpect(jsonPath("$.data.defaultSignMethod").value("SIM"))
                .andExpect(jsonPath("$.data.pinOnWeb").value(true))
                .andExpect(jsonPath("$.data.externalStaysPending").value(true));
    }

    @Test
    void approvalMethods_coId_truyenId_qlvbChiMotMinh() throws Exception {
        when(approvalMethods.resolve("BBKN", 7L))
                .thenReturn(new Methods(List.of("EXT_SYSTEM"), List.of(), null, false, false));

        mvc.perform(get("/business-minutes/approval-methods").param("docTypeCode", "BBKN").param("id", "7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.submitModes[0]").value("EXT_SYSTEM"))
                .andExpect(jsonPath("$.data.signMethods").isEmpty())
                .andExpect(jsonPath("$.data.defaultSignMethod").doesNotExist())
                .andExpect(jsonPath("$.data.pinOnWeb").value(false));
    }

    @Test
    void approve_bodyPinVaSignMethod_duocChuyenXuongService() throws Exception {
        mvc.perform(put("/business-minutes/7/approve").contentType(MediaType.APPLICATION_JSON)
                .content("{\"pin\":\"123456\",\"signMethod\":\"REMOTE\"}")).andExpect(status().isOk());

        verify(docHeaderService).approve(7L, "123456", "REMOTE");
    }

    @Test
    void approve_bodyCu_chiCoPin_signMethodNull() throws Exception {
        mvc.perform(put("/business-minutes/7/approve").contentType(MediaType.APPLICATION_JSON)
                .content("{\"pin\":\"123456\"}")).andExpect(status().isOk());

        verify(docHeaderService).approve(7L, "123456", null);
    }
}
