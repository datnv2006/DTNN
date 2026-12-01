package com.business.common.model;

import com.business.common.model.request.NotifyRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Các trường Map của payload thông báo là {@code transient} (Java serialization), nhưng vẫn PHẢI đi qua JSON
 * (RabbitMQ + REST dùng Jackson) và vẫn tham gia equals/hashCode.
 */
class NotifyPayloadSerializationTest {

    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();

    @Test
    void notifyRequestMapsSurviveJsonRoundTrip() throws Exception {
        NotifyRequest request = NotifyRequest.builder()
                .eventCode("E_TEST")
                .variables(Map.of("name", "A"))
                .extra(Map.of("priority", "HIGH"))
                .links(Map.of("WEB", "/document-dynamic/import/1"))
                .build();

        NotifyRequest copy = mapper.readValue(mapper.writeValueAsString(request), NotifyRequest.class);

        assertThat(copy.getVariables()).containsEntry("name", "A");
        assertThat(copy.getExtra()).containsEntry("priority", "HIGH");
        assertThat(copy.getLinks()).containsEntry("WEB", "/document-dynamic/import/1");
        assertThat(copy).isEqualTo(request);
    }

    @Test
    void notifyRequestEqualityStillComparesMaps() {
        NotifyRequest a = NotifyRequest.builder().eventCode("E").links(Map.of("WEB", "/a")).build();
        NotifyRequest b = NotifyRequest.builder().eventCode("E").links(Map.of("WEB", "/b")).build();
        NotifyRequest c = NotifyRequest.builder().eventCode("E").variables(Map.of("k", "v")).build();
        NotifyRequest d = NotifyRequest.builder().eventCode("E").extra(Map.of("k", "v")).build();

        assertThat(a).isNotEqualTo(b);
        assertThat(c).isNotEqualTo(d);
    }

    @Test
    void notifyMessageDataSurvivesJsonRoundTripAndEquality() throws Exception {
        NotifyMessage message = NotifyMessage.builder().eventCode("E").data(Map.of("k", "v")).build();
        NotifyMessage other = NotifyMessage.builder().eventCode("E").data(Map.of("k", "w")).build();

        NotifyMessage copy = mapper.readValue(mapper.writeValueAsString(message), NotifyMessage.class);

        assertThat(copy.getData()).containsEntry("k", "v");
        assertThat(copy).isEqualTo(message).isNotEqualTo(other);
    }
}
