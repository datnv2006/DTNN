package com.fis.configengine.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fis.approval.sim.SimSignClient;
import com.fis.approval.sim.SimSignCreateRequest;
import com.fis.approval.sim.SimSignService;
import com.fis.approval.sim.SimSignTransactions;
import com.fis.configengine.service.approval.DocSimSignFlow;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** {@code POST /business-minutes/{id}/sim-sign/transactions}: JSON → record, header chuyển xuống, trả nguyên phản hồi. */
class DocSimSignControllerTest {

    private final SimSignTransactions transactions = mock(SimSignTransactions.class);
    private final DocSimSignFlow flow = mock(DocSimSignFlow.class);
    private final MockMvc mvc = MockMvcBuilders
            .standaloneSetup(new DocSimSignController(mock(SimSignService.class), transactions, flow)).build();

    @Test
    void taoGiaoDich_chuyenBodyVaHeader_traNguyenStatusVaBody() throws Exception {
        when(transactions.create(eq(flow), eq(12L), any(), eq("key-12345678"), eq("1234")))
                .thenReturn(new SimSignClient.Upstream(201, "application/json", null, null,
                        "{\"transactionId\":\"t1\"}".getBytes(StandardCharsets.UTF_8)));

        mvc.perform(post("/business-minutes/12/sim-sign/transactions").contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", "key-12345678").header("X-Sim-Pin", "1234")
                .content("{\"page\":1,\"rect\":[360,60,560,116],\"templateId\":\"2cbf858c-6f0e-4b8e-9d5a-3b8f1f0d2a11\","
                        + "\"fileName\":\"x.pdf\"}"))
                .andExpect(status().isCreated()).andExpect(content().json("{\"transactionId\":\"t1\"}", true))
                .andExpect(header().string("Cache-Control", "no-store"));

        ArgumentCaptor<SimSignCreateRequest> body = ArgumentCaptor.forClass(SimSignCreateRequest.class);
        verify(transactions).create(eq(flow), eq(12L), body.capture(), eq("key-12345678"), eq("1234"));
        org.assertj.core.api.Assertions.assertThat(body.getValue().page()).isEqualTo(1);
        org.assertj.core.api.Assertions.assertThat(body.getValue().rect()).isEqualTo(List.of(360d, 60d, 560d, 116d));
    }

    @Test
    void taoGiaoDich_khongCoHeader_vanGoiService_deServiceTuTraLoi400() throws Exception {
        when(transactions.create(eq(flow), eq(12L), any(), eq(null), eq(null)))
                .thenReturn(new SimSignClient.Upstream(502, null, null, null, new byte[0]));

        mvc.perform(post("/business-minutes/12/sim-sign/transactions").contentType(MediaType.APPLICATION_JSON)
                .content("{}")).andExpect(status().isBadGateway());
    }
}
