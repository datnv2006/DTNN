package com.fis.feed.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.feed.config.FeedProperties;
import com.fis.feed.model.FeedDefinition;
import com.fis.feed.model.FeedKind;
import com.fis.messaging.core.MessagePublisher;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FeedPublisherTest {

    private final MessagePublisher kafka = mock(MessagePublisher.class);
    @SuppressWarnings("unchecked")
    private final ObjectProvider<MessagePublisher> provider = mock(ObjectProvider.class);
    private final FeedProperties properties = new FeedProperties();
    private final FeedDefinition def = new FeedDefinition(1L, FeedKind.DOC, "PNK", null, List.of(), "pl28_pnk", "QLHDT",
            "1.0", "dwh", "dtnn.dwh.pl28_pnk", true, List.of());

    private FeedPublisher publisher() {
        when(provider.getIfAvailable()).thenReturn(kafka);
        return new FeedPublisher(provider, new ObjectMapper(), properties);
    }

    @Test
    void khoaLaMaNguonBangKhoaNguonVaHeadersNull() {
        boolean ok = publisher().publish(def, "123", Map.of("bang", "pl28_pnk"));

        assertThat(ok).isTrue();
        verify(kafka).publishToKafka(org.mockito.ArgumentMatchers.eq("dwh"),
                org.mockito.ArgumentMatchers.eq("dtnn.dwh.pl28_pnk"),
                org.mockito.ArgumentMatchers.eq("QLHDT#pl28_pnk#123"), any(), isNull());
    }

    @Test
    void truongNullVanCoMatKhiMapperUngDungLaNonNull() throws Exception {
        // ObjectMapper ứng dụng (MapperUtils) đặt NON_NULL — E2E DEV lần 3: Map gửi thẳng làm MẤT trường null
        ObjectMapper appMapper = new ObjectMapper()
                .setSerializationInclusion(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL);
        when(provider.getIfAvailable()).thenReturn(kafka);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("ghi_chu", null);
        Map<String, Object> msg = new LinkedHashMap<>();
        msg.put("bang", "pl28_pnk");
        msg.put("so_phieu", null);
        msg.put("du_lieu", data);
        msg.put("ds", List.of(Map.of("so_dong", 1)));

        assertThat(new FeedPublisher(provider, appMapper, properties).publish(def, "1", msg)).isTrue();

        org.mockito.ArgumentCaptor<Object> sent = org.mockito.ArgumentCaptor.forClass(Object.class);
        verify(kafka).publishToKafka(anyString(), anyString(), anyString(), sent.capture(), isNull());
        String json = appMapper.writeValueAsString(sent.getValue()); // đúng cách JsonSerializer của connection ghi
        assertThat(json).contains("\"so_phieu\":null").contains("\"ghi_chu\":null").contains("\"so_dong\":1");
    }

    @Test
    void kafkaLoiRoiXuongFallbackKhongNem() {
        doThrow(new IllegalStateException("broker down")).when(kafka)
                .publishToKafka(anyString(), anyString(), anyString(), any(), any());

        assertThatCode(() -> assertThat(publisher().publish(def, "1", Map.of("a", 1))).isFalse())
                .doesNotThrowAnyException();
    }

    @Test
    void banTinQuaCoRecordTooLargeRoiXuongFallbackVaKhongGuiKafka() {
        properties.setMaxMessageBytes(100);
        Map<String, Object> big = new LinkedHashMap<>();
        big.put("x", "a".repeat(500));

        boolean ok = publisher().publish(def, "1", big);

        assertThat(ok).isFalse();
        verify(kafka, never()).publishToKafka(anyString(), anyString(), anyString(), any(), any());
    }

    @Test
    void thieuMessagePublisherKhongNem() {
        when(provider.getIfAvailable()).thenReturn(null);

        assertThat(new FeedPublisher(provider, new ObjectMapper(), properties).publish(def, "1", Map.of()))
                .isFalse();
    }
}
