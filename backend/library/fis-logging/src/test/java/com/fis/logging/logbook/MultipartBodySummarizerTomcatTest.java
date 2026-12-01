package com.fis.logging.logbook;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.logging.config.properties.LoggingProperties;
import com.fis.logging.model.HttpLogMessage;
import com.fis.logging.model.LogEvent;
import com.fis.logging.runtime.ModuleIdentityProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.http.HttpMessageConvertersAutoConfiguration;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.DispatcherServletAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.HttpEncodingAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.MultipartAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.ServletWebServerFactoryAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.WebMvcAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;
import org.springframework.web.multipart.MultipartFile;
import org.zalando.logbook.Logbook;
import org.zalando.logbook.servlet.LogbookFilter;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Như {@link MultipartBodySummarizerTest} nhưng trên Tomcat THẬT + {@code MultipartAutoConfiguration}.
 *
 * <p>Bắt cái MockMvc không bắt được: Spring xoá file tạm của part sau khi controller chạy
 * ({@code cleanupMultipart}); Spring Boot để {@code file-size-threshold=0} nên mọi part có tên file
 * đều nằm trên đĩa. Bản đầu đọc part ở pha response ⇒ test này đỏ (FileNotFoundException).
 * Đồng thời kiểm controller vẫn nhận đúng file + tiếng Việt khi part đã bị tách sớm.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        classes = MultipartBodySummarizerTomcatTest.App.class)
class MultipartBodySummarizerTomcatTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @LocalServerPort
    private int port;

    @Autowired
    private List<HttpLogMessage> published;

    @Test
    void realTomcat_textFieldsAndFileMetaSurviveMultipartCleanup() throws Exception {
        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("name", "Kho Hà Nội");
        form.add("password", "secret");
        form.add("file", new ByteArrayResource(new byte[4321]) {
            @Override
            public String getFilename() {
                return "bien-ban.pdf";
            }
        });
        HttpHeaders jsonHeaders = new HttpHeaders();
        jsonHeaders.setContentType(MediaType.APPLICATION_JSON);
        form.add("data", new HttpEntity<>(new ByteArrayResource("{\"code\":\"K01\"}".getBytes()) {
            @Override
            public String getFilename() {
                return "blob";
            }
        }, jsonHeaders));

        String result = RestClient.create("http://localhost:" + port).post().uri("/upload")
                .contentType(MediaType.MULTIPART_FORM_DATA).body(form).retrieve().body(String.class);
        assertThat(result).isEqualTo("Kho Hà Nội:4321");

        await().until(() -> published.stream().anyMatch(m -> m.getPhase() == HttpLogMessage.Phase.RESPONSE));
        LogEvent event = published.stream()
                .filter(m -> m.getPhase() == HttpLogMessage.Phase.RESPONSE)
                .map(HttpLogMessage::getPayload).findFirst().orElseThrow();
        JsonNode body = MAPPER.readTree(event.getRequestBody());

        assertThat(body.at("/fields/name").asText()).isEqualTo("Kho Hà Nội");
        assertThat(body.at("/fields/password").asText()).isEqualTo("XXX");
        assertThat(body.at("/files/0/fileName").asText()).isEqualTo("bien-ban.pdf");
        assertThat(body.at("/files/0/size").asLong()).isEqualTo(4321);
        assertThat(MAPPER.readTree(body.at("/fields/data").asText()).at("/code").asText()).isEqualTo("K01");
    }

    @Configuration
    @ImportAutoConfiguration({
            ServletWebServerFactoryAutoConfiguration.class,
            DispatcherServletAutoConfiguration.class,
            WebMvcAutoConfiguration.class,
            HttpMessageConvertersAutoConfiguration.class,
            JacksonAutoConfiguration.class,
            MultipartAutoConfiguration.class,
            HttpEncodingAutoConfiguration.class,
    })
    static class App {

        @Bean
        List<HttpLogMessage> published() {
            return new CopyOnWriteArrayList<>();
        }

        @Bean
        FilterRegistrationBean<LogbookFilter> logbookFilter(List<HttpLogMessage> published, Environment env) {
            LoggingProperties properties = new LoggingProperties();
            properties.getHttp().setCaptureEnabled(true);
            ExternalLogbookSink sink = new ExternalLogbookSink(properties, new ModuleIdentityProvider(env),
                    published::add, new MultipartBodySummarizer(Set.of("password"), "XXX"));
            return new FilterRegistrationBean<>(new LogbookFilter(Logbook.builder().sink(sink).build()));
        }

        @Bean
        UploadController uploadController() {
            return new UploadController();
        }
    }

    @RestController
    static class UploadController {

        @PostMapping("/upload")
        String upload(@RequestParam("file") MultipartFile file, @RequestParam("name") String name) {
            return name + ":" + file.getSize();
        }
    }
}
