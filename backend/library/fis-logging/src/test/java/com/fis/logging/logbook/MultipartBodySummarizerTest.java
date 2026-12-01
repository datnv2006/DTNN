package com.fis.logging.logbook;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.logging.config.properties.LoggingProperties;
import com.fis.logging.model.HttpLogMessage;
import com.fis.logging.model.LogEvent;
import com.fis.logging.runtime.ModuleIdentityProvider;
import com.fis.logging.spi.LogEventBus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockPart;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.zalando.logbook.Logbook;
import org.zalando.logbook.servlet.LogbookFilter;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Chạy THẬT qua {@link LogbookFilter} → controller → {@link ExternalLogbookSink}, bắt {@link LogEvent}
 * pha RESPONSE rồi soi {@code requestBody}.
 *
 * <p>Bám ghi chú tester 13/10/2026: request multipart (Thêm/Sửa có đính kèm) chỉ lưu Body gửi là
 * {@code <multipart>}, không có trường nào.
 */
class MultipartBodySummarizerTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final List<HttpLogMessage> published = new ArrayList<>();
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        LoggingProperties properties = new LoggingProperties();
        properties.getHttp().setCaptureEnabled(true);
        LogEventBus bus = published::add;
        MultipartBodySummarizer summarizer = new MultipartBodySummarizer(Set.of("password", "token"), "XXX");
        ExternalLogbookSink sink = new ExternalLogbookSink(properties,
                new ModuleIdentityProvider(new MockEnvironment().withProperty("spring.application.name", "test-service")),
                bus, summarizer);
        Logbook logbook = Logbook.builder().sink(sink).build();

        mockMvc = MockMvcBuilders.standaloneSetup(new UploadController())
                .addFilters(new LogbookFilter(logbook))
                .build();
    }

    @Test
    void multipart_keepsTextFields_masksSecrets_describesFiles() throws Exception {
        mockMvc.perform(multipart("/upload")
                        .part(filePart("file", "bien-ban.pdf", new byte[1234]))
                        .part(new MockPart("name", "Kho Hà Nội".getBytes(StandardCharsets.UTF_8)))
                        .part(new MockPart("tag", "a".getBytes(StandardCharsets.UTF_8)))
                        .part(new MockPart("tag", "b".getBytes(StandardCharsets.UTF_8)))
                        .part(new MockPart("password", "secret".getBytes(StandardCharsets.UTF_8)))
                        .part(jsonBlob("{\"code\":\"K01\",\"auth\":{\"token\":\"abc\"}}"))
                        .characterEncoding("UTF-8"))
                .andExpect(status().isOk());

        JsonNode body = MAPPER.readTree(responseEvent().getRequestBody());

        assertThat(body.at("/fields/name").asText()).isEqualTo("Kho Hà Nội");
        assertThat(body.at("/fields/tag/0").asText()).isEqualTo("a");
        assertThat(body.at("/fields/tag/1").asText()).isEqualTo("b");
        assertThat(body.at("/fields/password").asText()).isEqualTo("XXX");
        JsonNode data = MAPPER.readTree(body.at("/fields/data").asText());
        assertThat(data.at("/code").asText()).isEqualTo("K01");
        assertThat(data.at("/auth/token").asText()).isEqualTo("XXX");
        assertThat(body.at("/files/0/fileName").asText()).isEqualTo("bien-ban.pdf");
        assertThat(body.at("/files/0/size").asLong()).isEqualTo(1234);
        assertThat(body.at("/files/0/contentType").asText()).isEqualTo("application/pdf");
        assertThat(body.toString()).doesNotContain("secret").doesNotContain("abc");
    }

    @Test
    void json_requestBodyUnchanged() throws Exception {
        mockMvc.perform(post("/json").contentType(MediaType.APPLICATION_JSON).content("{\"a\":1}"))
                .andExpect(status().isOk());

        assertThat(responseEvent().getRequestBody()).isEqualTo("{\"a\":1}");
    }

    /**
     * File gửi bằng {@link MockPart} có tên file — giống Tomcat thật (file là một {@code Part}).
     * {@code MockMultipartFile} của MockMvc KHÔNG hiện ra qua {@code getParts()}.
     */
    private static MockPart filePart(String name, String fileName, byte[] content) {
        MockPart part = new MockPart(name, fileName, content);
        part.getHeaders().setContentType(MediaType.APPLICATION_PDF);
        return part;
    }

    /** Part JSON dạng Blob như FE gửi (`formData.append('data', new Blob([json]))`): có tên file `blob`. */
    private static MockPart jsonBlob(String json) {
        MockPart part = new MockPart("data", "blob", json.getBytes(StandardCharsets.UTF_8));
        part.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        return part;
    }

    private LogEvent responseEvent() {
        return published.stream()
                .filter(m -> m.getPhase() == HttpLogMessage.Phase.RESPONSE)
                .map(HttpLogMessage::getPayload)
                .findFirst()
                .orElseThrow();
    }

    @RestController
    static class UploadController {

        @PostMapping("/upload")
        String upload(@RequestParam("file") MultipartFile file, @RequestParam("name") String name) {
            return name + ":" + file.getSize();
        }

        @PostMapping("/json")
        String json(@RequestBody String body) {
            return body;
        }
    }
}
