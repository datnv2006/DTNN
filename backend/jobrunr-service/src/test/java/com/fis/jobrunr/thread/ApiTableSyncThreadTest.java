package com.fis.jobrunr.thread;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.integration.entity.ItgEndpoint;
import com.fis.integration.model.IntegrationResult;
import com.fis.integration.repository.ItgEndpointRepository;
import com.fis.integration.service.IntegrationService;
import com.fis.jobrunr.thread.ApiTableSyncThread.Paging;
import com.fis.jobrunr.thread.ApiTableSyncThread.TableConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ApiTableSyncThreadTest {

    private final ObjectMapper mapper = new ObjectMapper();
    private IntegrationService integrationService;
    private ItgEndpointRepository endpointRepository;
    private ApiTableSyncThread thread;

    // Dựng sẵn ngoài lambda của assertThatThrownBy để lambda chỉ còn đúng 1 lời gọi có thể ném lỗi.
    private static final TableConfig NOT_PAGED = table(null);
    private static final TableConfig PAGED_WITH_TOTAL = table(new Paging(2, 1, 10, "total"));
    private static final TableConfig PAGED_MAX_3 = table(new Paging(2, 1, 3, null));

    @BeforeEach
    void setUp() {
        integrationService = mock(IntegrationService.class);
        endpointRepository = mock(ItgEndpointRepository.class);
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        DataSource dataSource = mock(DataSource.class);
        when(jdbc.getDataSource()).thenReturn(dataSource);
        thread = new ApiTableSyncThread(jdbc, mapper, integrationService, endpointRepository);
    }

    private static TableConfig table(Paging paging) {
        return new TableConfig("SYNC_X", "EP_X", Map.of("status", "A"), null, paging, null, null, null, null,
                null, null, null, null, null, null, null);
    }

    private static IntegrationResult itemsWithTotal(long total, Object... rows) {
        return IntegrationResult.ok(Map.of("items", List.of(rows), "total", total), "{}");
    }

    private static IntegrationResult items(Object... rows) {
        return IntegrationResult.ok(Map.of("items", List.of(rows)), "{}");
    }

    private static Map<String, Object> row(String code) {
        return Map.of("code", code);
    }

    @Test
    void withoutPaging_callsOnceWithInputOnly() {
        when(integrationService.execute(eq("EP_X"), any(Map.class))).thenReturn(items(row("a"), row("b")));

        List<JsonNode> records = thread.fetchRecords(table(null));

        assertThat(records).hasSize(2);
        verify(integrationService, times(1)).execute("EP_X", Map.of("status", "A"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void paging_passesPageAndSize_andStopsOnEmptyPage() {
        when(integrationService.execute(eq("EP_X"), any(Map.class)))
                .thenReturn(items(row("a"), row("b")))
                .thenReturn(items(row("c")))
                .thenReturn(items());

        List<JsonNode> records = thread.fetchRecords(table(new Paging(2, 1, 10, null)));

        assertThat(records).hasSize(3);
        ArgumentCaptor<Map<String, Object>> input = ArgumentCaptor.forClass(Map.class);
        verify(integrationService, times(3)).execute(eq("EP_X"), input.capture());
        assertThat(input.getAllValues().get(0)).containsEntry("page", 1).containsEntry("size", 2)
                .containsEntry("status", "A");
        assertThat(input.getAllValues().get(1)).containsEntry("page", 2);
    }

    /** API tự hạ size (xin 200, trả 100): trang ngắn KHÔNG được coi là trang cuối. */
    @Test
    void paging_doesNotStopOnShortPage_whenApiCapsSize() {
        when(integrationService.execute(eq("EP_X"), any(Map.class)))
                .thenReturn(items(row("a"), row("b")))
                .thenReturn(items(row("c"), row("d")))
                .thenReturn(items(row("e")))
                .thenReturn(items());

        List<JsonNode> records = thread.fetchRecords(table(new Paging(200, 1, 10, null)));

        assertThat(records).hasSize(5);
    }

    @Test
    void paging_totalField_stopsWithoutExtraCall() {
        when(integrationService.execute(eq("EP_X"), any(Map.class)))
                .thenReturn(itemsWithTotal(3, row("a"), row("b")))
                .thenReturn(itemsWithTotal(3, row("c")));

        List<JsonNode> records = thread.fetchRecords(table(new Paging(2, 1, 10, "total")));

        assertThat(records).hasSize(3);
        verify(integrationService, times(2)).execute(eq("EP_X"), any(Map.class));
    }

    @Test
    void paging_totalField_failsWhenMoreThanTotal() {
        when(integrationService.execute(eq("EP_X"), any(Map.class)))
                .thenReturn(itemsWithTotal(3, row("a"), row("b")))
                .thenReturn(itemsWithTotal(3, row("a"), row("b")));

        assertThatThrownBy(() -> thread.fetchRecords(PAGED_WITH_TOTAL))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("nhiều hơn tổng");
    }

    @Test
    void paging_totalField_failsWhenNotNumeric() {
        when(integrationService.execute(eq("EP_X"), any(Map.class)))
                .thenReturn(IntegrationResult.ok(Map.of("items", List.of(row("a")), "total", "abc"), "{}"));

        assertThatThrownBy(() -> thread.fetchRecords(PAGED_WITH_TOTAL))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("tổng số");
    }

    /** Trang rỗng mà tổng > đã nhận: thiếu dữ liệu, KHÔNG được coi là "hết" (soft-delete sẽ khoá nhầm phần còn lại). */
    @Test
    void paging_emptyPageBeforeTotal_isAnError() {
        when(integrationService.execute(eq("EP_X"), any(Map.class)))
                .thenReturn(itemsWithTotal(5, row("a"), row("b")))
                .thenReturn(itemsWithTotal(5));

        assertThatThrownBy(() -> thread.fetchRecords(PAGED_WITH_TOTAL))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("2/5");
    }

    @Test
    void paging_failsWhenNeverReachesEmptyPage() {
        when(integrationService.execute(eq("EP_X"), any(Map.class))).thenReturn(items(row("a"), row("b")));

        assertThatThrownBy(() -> thread.fetchRecords(PAGED_MAX_3))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("maxPages");
        verify(integrationService, times(3)).execute(eq("EP_X"), any(Map.class));
    }

    @Test
    void endpointFailure_reportsErrorCodeAndMessage() {
        when(integrationService.execute(eq("EP_X"), any(Map.class)))
                .thenReturn(IntegrationResult.fail("CALL_FAILED", "timeout"));

        assertThatThrownBy(() -> thread.fetchRecords(NOT_PAGED))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("CALL_FAILED")
                .hasMessageContaining("timeout");
    }

    @Test
    void missingItemsField_isAnError() {
        when(integrationService.execute(eq("EP_X"), any(Map.class)))
                .thenReturn(IntegrationResult.ok(Map.of("other", List.of()), "{}"));

        assertThatThrownBy(() -> thread.fetchRecords(NOT_PAGED))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("items");
    }

    @Test
    void requireSyncEndpoint_rejectsWrongTypeAndInactive() {
        ItgEndpoint send = new ItgEndpoint();
        send.setEndpointType("EXTERNAL_SEND");
        ItgEndpoint sync = new ItgEndpoint();
        sync.setEndpointType("EXTERNAL_SYNC");
        when(endpointRepository.findByCodeAndActive("SEND", 1)).thenReturn(Optional.of(send));
        when(endpointRepository.findByCodeAndActive("SYNC", 1)).thenReturn(Optional.of(sync));
        when(endpointRepository.findByCodeAndActive("OFF", 1)).thenReturn(Optional.empty());

        thread.requireSyncEndpoint("SYNC");
        assertThatThrownBy(() -> thread.requireSyncEndpoint("SEND"))
                .hasMessageContaining("SEND").hasMessageContaining("EXTERNAL_SEND");
        assertThatThrownBy(() -> thread.requireSyncEndpoint("OFF"))
                .hasMessageContaining("OFF").hasMessageContaining("ACTIVE");
    }

    @Test
    void convert_handlesNumbersDatesAndNulls() throws Exception {
        assertThat(ApiTableSyncThread.convert(mapper.readTree("\"12.5\""), Types.NUMERIC, "C"))
                .isEqualTo(new BigDecimal("12.5"));
        assertThat(ApiTableSyncThread.convert(mapper.readTree("\"2026-10-01\""), Types.TIMESTAMP, "C"))
                .isInstanceOf(Timestamp.class);
        assertThat(ApiTableSyncThread.convert(mapper.readTree("\"01/10/2026\""), Types.TIMESTAMP, "C"))
                .isInstanceOf(Timestamp.class);
        assertThat(ApiTableSyncThread.convert(mapper.readTree("null"), Types.VARCHAR, "C")).isNull();
        JsonNode notANumber = mapper.readTree("\"abc\"");
        assertThatThrownBy(() -> ApiTableSyncThread.convert(notANumber, Types.NUMERIC, "C"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void normalize_ignoresCaseAndUnderscore() {
        assertThat(ApiTableSyncThread.normalize("supplierCode")).isEqualTo(ApiTableSyncThread.normalize("SUPPLIER_CODE"));
    }
}
