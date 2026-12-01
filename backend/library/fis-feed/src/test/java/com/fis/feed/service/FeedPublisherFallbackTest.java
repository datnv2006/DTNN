package com.fis.feed.service;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.feed.config.FeedProperties;
import com.fis.feed.model.FeedChange;
import com.fis.feed.model.FeedDefinition;
import com.fis.feed.model.FeedKind;
import com.fis.messaging.core.MessagePublisher;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * S4/D2: dòng FEED_FALLBACK CHỈ chứa metadata (bang, khoa_nguon, topic, kích thước, lý do), không bao giờ có payload.
 * S2: topic/connection ngoài lan can KHÔNG được gửi. A1: hàng đợi đầy ghi khoá bị bỏ.
 */
class FeedPublisherFallbackTest {

    private static final String SECRET = "BI-MAT-NGHIEP-VU-123";

    private final MessagePublisher kafka = mock(MessagePublisher.class);
    @SuppressWarnings("unchecked")
    private final ObjectProvider<MessagePublisher> provider = mock(ObjectProvider.class);
    private final FeedProperties properties = new FeedProperties();
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
    private final Logger fallbackLogger = (Logger) LoggerFactory.getLogger(FeedProperties.FALLBACK_LOGGER);
    private final ObjectMapper mapper = new ObjectMapper();

    private FeedDefinition def(String topic, String connection) {
        return new FeedDefinition(1L, FeedKind.DOC, "PNK", null, List.of(), "pl28_pnk", "QLHDT", "1.0", connection, topic,
                true, List.of());
    }

    private Map<String, Object> payload() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("bang", "pl28_pnk");
        m.put("nguoi_giao_hang", SECRET);
        m.put("du_lieu", Map.of("ghi_chu", SECRET));
        return m;
    }

    @BeforeEach
    void setUp() {
        when(provider.getIfAvailable()).thenReturn(kafka);
        appender.start();
        fallbackLogger.addAppender(appender);
        fallbackLogger.setLevel(Level.ERROR);
    }

    @AfterEach
    void tearDown() {
        fallbackLogger.detachAppender(appender);
    }

    private FeedPublisher publisher() {
        return new FeedPublisher(provider, mapper, properties);
    }

    private Map<String, Object> onlyFallbackLine() throws Exception {
        assertThat(appender.list).hasSize(1);
        String line = appender.list.getFirst().getFormattedMessage();
        assertThat(line).doesNotContain(SECRET).doesNotContain("nguoi_giao_hang").doesNotContain("payload");
        return mapper.readValue(line, new com.fasterxml.jackson.core.type.TypeReference<>() { });
    }

    @Test
    void guiKafkaLoiChiGhiMetadataKhongGhiPayload() throws Exception {
        doThrow(new IllegalStateException("broker")).when(kafka)
                .publishToKafka(anyString(), anyString(), anyString(), any(), any());

        publisher().publish(def("dtnn.dwh.pl28_pnk", "dwh"), "42", payload());

        Map<String, Object> line = onlyFallbackLine();
        assertThat(line).containsEntry("reason", "send-failed")
                .containsEntry("bang", "pl28_pnk")
                .containsEntry("khoa_nguon", "42")
                .containsEntry("topic", "dtnn.dwh.pl28_pnk")
                .containsEntry("key", "QLHDT#pl28_pnk#42");
        assertThat(((Number) line.get("bytes")).intValue()).isPositive();
    }

    @Test
    void banTinQuaCoChiGhiMetadata() throws Exception {
        properties.setMaxMessageBytes(50);

        publisher().publish(def("dtnn.dwh.pl28_pnk", "dwh"), "7", payload());

        Map<String, Object> line = onlyFallbackLine();
        assertThat(line).containsEntry("reason", "too-large");
        assertThat(((Number) line.get("bytes")).intValue()).isGreaterThan(50);
        verify(kafka, never()).publishToKafka(anyString(), anyString(), anyString(), any(), any());
    }

    @Test
    void thieuPublisherChiGhiMetadata() throws Exception {
        when(provider.getIfAvailable()).thenReturn(null);

        publisher().publish(def("dtnn.dwh.pl28_pnk", "dwh"), "7", payload());

        assertThat(onlyFallbackLine()).containsEntry("reason", "no-publisher");
    }

    @Test
    void topicNoiBoKhongBaoGioDuocGui() throws Exception {
        boolean sent = publisher().publish(def("dtnn.doc.cancelled", "dwh"), "7", payload());

        assertThat(sent).isFalse();
        verify(kafka, never()).publishToKafka(anyString(), anyString(), anyString(), any(), any());
        assertThat(onlyFallbackLine()).containsEntry("reason", "topic-or-connection-not-allowed");
    }

    @Test
    void connectionNoiBoKhongBaoGioDuocGui() {
        boolean sent = publisher().publish(def("dtnn.dwh.pl28_pnk", "audit"), "7", payload());

        assertThat(sent).isFalse();
        verify(kafka, never()).publishToKafka(anyString(), anyString(), anyString(), any(), any());
    }

    @Test
    void hangDoiDayGhiKhoaBiBoKhongGhiPayload() throws Exception {
        publisher().fallbackDropped(List.of(new FeedChange(FeedKind.DOC, null, "9", false),
                new FeedChange(FeedKind.REPORT, "#3", "10", true)));

        assertThat(appender.list).hasSize(2);
        Map<String, Object> first = mapper.readValue(appender.list.getFirst().getFormattedMessage(),
                new com.fasterxml.jackson.core.type.TypeReference<>() { });
        assertThat(first).containsEntry("reason", "queue-full")
                .containsEntry("kind", "DOC")
                .containsEntry("khoa_nguon", "9");
    }

    @Test
    void tatFallbackThiKhongGhiGi() {
        properties.setFallbackFileEnabled(false);
        properties.setMaxMessageBytes(1);

        publisher().publish(def("dtnn.dwh.pl28_pnk", "dwh"), "7", payload());

        assertThat(appender.list).isEmpty();
    }
}
