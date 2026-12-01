package com.fis.logging.processor.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

import com.fis.common.model.request.SearchRequest;
import com.fis.logging.processor.entity.HttpExchangeLog;
import com.fis.logging.processor.model.request.HttpExchangeLogFilterRequest;
import com.fis.logging.processor.model.response.HttpExchangeLogRes;
import com.fis.logging.processor.repository.HttpExchangeLogRepository;

/**
 * Kiểm điều kiện Mongo của API tra log HTTP và cách map {@code targetService}.
 *
 * <p>Bám 2 lỗi tester báo 13/10/2026: mốc "Đến" chẵn giây bỏ sót lượt trong giây cuối; lượt Gọi ra
 * hiện Service đích "—".
 */
@ExtendWith(MockitoExtension.class)
class HttpExchangeLogServiceImplTest {

    @Mock
    private HttpExchangeLogRepository repository;

    @Mock
    private MongoTemplate mongoTemplate;

    @InjectMocks
    private HttpExchangeLogServiceImpl service;

    @Test
    void search_toAtWholeSecond_coversWholeSecondWithLtNextSecond() {
        HttpExchangeLogFilterRequest f = new HttpExchangeLogFilterRequest();
        f.setStartedAtFrom(LocalDateTime.of(2026, 10, 13, 9, 5, 39));
        f.setStartedAtTo(LocalDateTime.of(2026, 10, 13, 9, 5, 39));

        Document startedAt = startedAtCondition(f);

        assertThat(startedAt)
                .containsEntry("$gte", LocalDateTime.of(2026, 10, 13, 9, 5, 39))
                .containsEntry("$lt", LocalDateTime.of(2026, 10, 13, 9, 5, 40))
                .doesNotContainKey("$lte");
    }

    @Test
    void search_toWithFraction_keepsLteAsSent() {
        HttpExchangeLogFilterRequest f = new HttpExchangeLogFilterRequest();
        LocalDateTime to = LocalDateTime.of(2026, 10, 13, 23, 59, 59, 500_000_000);
        f.setStartedAtTo(to);

        Document startedAt = startedAtCondition(f);

        assertThat(startedAt).containsEntry("$lte", to).doesNotContainKey("$lt");
    }

    @Test
    void search_clientWithoutTargetHeader_fallsBackToHost() {
        HttpExchangeLog client = HttpExchangeLog.builder()
                .id("c1").origin(HttpExchangeLog.Origin.CLIENT).host("bpm-service-api").build();
        HttpExchangeLog server = HttpExchangeLog.builder()
                .id("s1").origin(HttpExchangeLog.Origin.SERVER).host("config-engine-service-api").build();
        HttpExchangeLog tagged = HttpExchangeLog.builder()
                .id("c2").origin(HttpExchangeLog.Origin.CLIENT).host("10.0.0.1").targetService("bpm").build();
        when(mongoTemplate.count(any(Query.class), eq(HttpExchangeLog.class))).thenReturn(3L);
        when(mongoTemplate.find(any(Query.class), eq(HttpExchangeLog.class))).thenReturn(List.of(client, server, tagged));

        List<HttpExchangeLogRes> rows = service.search(new SearchRequest<>()).getContent();

        assertThat(rows).extracting(HttpExchangeLogRes::getTargetService)
                .containsExactly("bpm-service-api", null, "bpm");
    }

    @Test
    void findById_clientWithoutTargetHeader_fallsBackToHost() {
        HttpExchangeLog client = HttpExchangeLog.builder()
                .id("c1").origin(HttpExchangeLog.Origin.CLIENT).host("bpm-service-api").build();
        when(repository.findById("c1")).thenReturn(Optional.of(client));

        assertThat(service.findById("c1").getTargetService()).isEqualTo("bpm-service-api");
    }

    /** Chạy search với filter, bắt Query gửi Mongo rồi rút điều kiện của {@code startedAt}. */
    private Document startedAtCondition(HttpExchangeLogFilterRequest f) {
        SearchRequest<HttpExchangeLogFilterRequest> req = new SearchRequest<>();
        req.setFilter(f);
        service.search(req);

        ArgumentCaptor<Query> captor = ArgumentCaptor.forClass(Query.class);
        verify(mongoTemplate).count(captor.capture(), eq(HttpExchangeLog.class));
        @SuppressWarnings("unchecked")
        List<Document> and = (List<Document>) captor.getValue().getQueryObject().get("$and");
        return (Document) and.stream()
                .filter(d -> d.containsKey("startedAt"))
                .findFirst()
                .orElseThrow()
                .get("startedAt");
    }
}
