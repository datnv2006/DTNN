package com.fis.fakesms;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class SmsMessageControllerTest {

    @TempDir
    static Path dataDir;

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("fake-sms.data-dir", () -> dataDir.toString());
    }

    @Autowired
    MockMvc mvc;

    private static final String CONTENT = "DTNN: Phieu nhap kho 01/PNK-2026 da duoc duyet \"ngoac kep\"";

    @Test
    void nhanTinGhiFileVaTraMessageIdChoResultCheck() throws Exception {
        mvc.perform(post("/api/v1/messages").contentType(MediaType.APPLICATION_JSON)
                        .header("X-Request-Id", "req-001").header("X-Api-Key", "bi-mat-khong-duoc-ghi")
                        .content("{\"brandname\":\"DTNN\",\"to\":\"0912345678\",\"message\":\""
                                + CONTENT.replace("\"", "\\\"") + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.messageId").isNotEmpty())
                .andExpect(jsonPath("$.data.status").value("ACCEPTED"));

        String file = Files.readString(dataDir.resolve("sms-" + LocalDate.now() + ".jsonl"), StandardCharsets.UTF_8);
        assertThat(file).contains("\"phone\":\"0912345678\"").contains("\"requestId\":\"req-001\"")
                .contains("ngoac kep").containsIgnoringCase("\"auth\":\"header x-api-key\"")
                .doesNotContain("bi-mat-khong-duoc-ghi");

        mvc.perform(get("/api/v1/messages").param("requestId", "req-001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1))
                .andExpect(jsonPath("$.items[0].message").value(CONTENT));
    }

    @Test
    void tenTruongKieuNhaCungCapKhacVanNhanDuoc() throws Exception {
        mvc.perform(post("/api/v1/messages").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sender\":\"DTNN\",\"phone\":\"0987000111\",\"content\":\"xin chao\",\"type\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
    }

    @Test
    void giaLapLoi() throws Exception {
        mvc.perform(post("/api/v1/messages").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"to\":\"0912340000\",\"message\":\"x\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.data").doesNotExist());
        mvc.perform(post("/api/v1/messages").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"to\":\"0912349999\",\"message\":\"x\"}"))
                .andExpect(status().isServiceUnavailable());
        mvc.perform(post("/api/v1/messages").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"to\":\"0912345678\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(2));
        mvc.perform(get("/api/v1/messages").param("phone", "0912340000"))
                .andExpect(jsonPath("$.items[0].status").value("FAILED"));
    }

    @Test
    void taiFileVaTrangXem() throws Exception {
        mvc.perform(post("/api/v1/messages").contentType(MediaType.APPLICATION_JSON)
                .content("{\"to\":\"0900000001\",\"message\":\"tai file\"}"));
        mvc.perform(get("/api/v1/messages/file"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/messages/file").param("date", "2000-01-01"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/messages/file").param("date", "../../etc/passwd"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/index.html")).andExpect(status().isOk());
    }
}
