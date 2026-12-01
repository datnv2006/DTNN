package com.fis.configengine.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.configengine.dto.DocLookupResultDto;
import com.fis.configengine.entity.DocType;
import com.fis.configengine.entity.DocTypeLookup;
import com.fis.configengine.entity.DocTypeLookupMap;
import com.fis.configengine.model.request.DocLookupRequest;
import com.fis.configengine.repository.DocTypeLookupMapRepository;
import com.fis.configengine.repository.DocTypeLookupRepository;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.core.helper.MessageHelper;
import com.fis.integration.entity.ItgEndpoint;
import com.fis.integration.repository.ItgEndpointRepository;
import com.fis.integration.template.ResponseExtractor;
import com.fis.integration.template.TemplateService;
import jakarta.validation.ValidationException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** Lấy dữ liệu ngoài: trích JSON_PATH → FIELD_KEY, biến đổi, và cách giá trị kích hoạt đến được API. */
class DocLookupServiceTest {

    private static final long DOC_TYPE_ID = 1L;
    private static final long LOOKUP_ID = 10L;

    private DocTypeLookupRepository lookupRepo;
    private DocTypeLookupMapRepository mapRepo;
    private ItgEndpointRepository endpointRepo;
    private DocFieldApiOptionLoader apiLoader;
    private TemplateService templateService;
    private DocLookupService service;

    @BeforeEach
    void setUp() {
        DocTypeRepository docTypeRepo = mock(DocTypeRepository.class);
        lookupRepo = mock(DocTypeLookupRepository.class);
        mapRepo = mock(DocTypeLookupMapRepository.class);
        endpointRepo = mock(ItgEndpointRepository.class);
        apiLoader = mock(DocFieldApiOptionLoader.class);
        templateService = mock(TemplateService.class);
        MessageHelper messages = mock(MessageHelper.class);
        when(messages.getMessage(any(String.class), any(Object[].class))).thenAnswer(i -> i.getArgument(0));
        when(messages.getMessage(any(String.class))).thenAnswer(i -> i.getArgument(0));

        ObjectMapper objectMapper = new ObjectMapper();
        service = new DocLookupService(docTypeRepo, lookupRepo, mapRepo, endpointRepo, apiLoader, templateService,
                new ResponseExtractor(objectMapper), objectMapper, messages);

        when(docTypeRepo.findByCodeIgnoreCase(any()))
                .thenReturn(Optional.of(DocType.builder().docTypeId(DOC_TYPE_ID).code("BBBGHSO").build()));
        when(lookupRepo.findByDocTypeId(DOC_TYPE_ID)).thenReturn(List.of(
                DocTypeLookup.builder().docTypeLookupId(LOOKUP_ID).docTypeId(DOC_TYPE_ID).triggerField("CONTRACT_NO")
                        .endpointCode("API_CONTRACT").onEditMode("KEEP_SNAPSHOT").fillMode("FILL_IF_EMPTY").status(1)
                        .build()));
        when(mapRepo.findByDocTypeLookupIdIn(any())).thenReturn(List.of(
                map("$.contract.supplier", "SUPPLIER", "UPPER", 2),
                map("$.contract.goods", "GOODS_NAME", null, 1),
                map("$.contract.signDate", "SIGN_DATE", "DATE_VI", 3),
                map("$.contract.qty", "QTY", "NUMBER", 4),
                map("$.contract.missing", "NOTE", null, 5)));
    }

    private static DocTypeLookupMap map(String jsonPath, String fieldKey, String transform, int sort) {
        return DocTypeLookupMap.builder().docTypeLookupId(LOOKUP_ID).jsonPath(jsonPath).fieldKey(fieldKey)
                .transform(transform).sortOrder(sort).status(1).build();
    }

    private static ItgEndpoint endpoint(String type, String method, String path) {
        return ItgEndpoint.builder().code("API_CONTRACT").endpointType(type).httpMethod(method).path(path)
                .baseUrl("https://partner.example").active(1).build();
    }

    private static DocLookupRequest request(String value) {
        DocLookupRequest r = new DocLookupRequest();
        r.setCode("BBBGHSO");
        r.setTriggerField("CONTRACT_NO");
        r.setValue(value);
        return r;
    }

    private void stubEndpoint(ItgEndpoint e, String body) {
        when(endpointRepo.findByCodeAndActive("API_CONTRACT", 1)).thenReturn(Optional.of(e));
        when(apiLoader.fetchBody(any(), anyMap(), any())).thenReturn(body);
    }

    @Test
    void mapsJsonPathsToFieldKeysAppliesTransformsAndSkipsMissingValues() {
        stubEndpoint(endpoint("EXTERNAL_LOOKUP", "GET", "/contracts"),
                "{\"contract\":{\"supplier\":\"cong ty abc\",\"goods\":\"Gạo\","
                        + "\"signDate\":\"2026-03-05T00:00:00\",\"qty\":\"1200.500\"}}");

        DocLookupResultDto out = service.execute(request("HD-01"));

        assertEquals("FILL_IF_EMPTY", out.getFillMode());
        assertEquals("CONTRACT_NO", out.getTriggerField());
        assertEquals("CONG TY ABC", out.getValues().get("SUPPLIER"));
        assertEquals("Gạo", out.getValues().get("GOODS_NAME"));
        assertEquals("05/03/2026", out.getValues().get("SIGN_DATE"));
        assertEquals("1200.5", out.getValues().get("QTY"));
        assertFalse(out.getValues().containsKey("NOTE"), "khoá API không trả về ⇒ không đưa vào kết quả");
        assertEquals(List.of("GOODS_NAME", "SUPPLIER", "SIGN_DATE", "QTY"),
                List.copyOf(out.getValues().keySet()), "thứ tự theo SORT_ORDER của ánh xạ");
    }

    @Test
    void reservedApplyWhenRowIsNotExtractedAsAField() {
        stubEndpoint(endpoint("EXTERNAL_LOOKUP", "GET", "/contracts"), "{\"contract\":{\"goods\":\"Gạo\"}}");
        when(mapRepo.findByDocTypeLookupIdIn(any())).thenReturn(List.of(
                map("$.contract.goods", "GOODS_NAME", null, 1),
                map("INSPECTION_KIND <> '0'", DocTypeLookupMap.APPLY_WHEN_KEY, null, 0)));

        DocLookupResultDto out = service.execute(request("HD-01"));

        assertEquals(List.of("GOODS_NAME"), List.copyOf(out.getValues().keySet()));
    }

    @Test
    void plainPathSendsTriggerValueAsQueryParamNamedAfterTriggerField() {
        stubEndpoint(endpoint("EXTERNAL_LOOKUP", "GET", "/contracts"), "{}");

        service.execute(request("  HD-01  "));

        verify(apiLoader).fetchBody(any(), eq(Map.of("CONTRACT_NO", "HD-01")), eq(null));
    }

    @Test
    @SuppressWarnings("unchecked")
    void templatedPathUsesUrlEncodedInputSoValueCannotChangeThePathSegments() {
        stubEndpoint(endpoint("INTERNAL_LOOKUP", "GET", "/contracts/${input.value}"), "{}");
        DocLookupRequest r = request("../admin/x y");
        r.setValues(Map.of("SUPPLIER", "A&B"));

        service.execute(r);

        ArgumentCaptor<UnaryOperator<String>> renderer = ArgumentCaptor.forClass(UnaryOperator.class);
        verify(apiLoader).fetchBody(any(), eq(Map.of()), renderer.capture());
        when(templateService.renderStrict(any(), anyMap())).thenReturn("/rendered");
        assertEquals("/rendered", renderer.getValue().apply("/contracts/${input.value}"));

        ArgumentCaptor<Map<String, Object>> model = ArgumentCaptor.forClass(Map.class);
        verify(templateService).renderStrict(eq("/contracts/${input.value}"), model.capture());
        Map<String, String> input = (Map<String, String>) model.getValue().get("input");
        assertEquals("..%2Fadmin%2Fx%20y", input.get("value"));
        assertEquals("..%2Fadmin%2Fx%20y", input.get("CONTRACT_NO"));
        assertEquals("A%26B", input.get("SUPPLIER"));
    }

    @Test
    void rejectsEndpointThatIsSendOnlyOrNotGet() {
        DocLookupRequest request = request("A");

        stubEndpoint(endpoint("EXTERNAL_SEND", "GET", "/x"), "{}");
        assertEquals("docLookup.endpointInvalid",
                assertThrows(ValidationException.class, () -> service.execute(request)).getMessage());

        stubEndpoint(endpoint("EXTERNAL_LOOKUP", "POST", "/x"), "{}");
        assertThrows(ValidationException.class, () -> service.execute(request));
        verify(apiLoader, never()).fetchBody(any(), anyMap(), any());
    }

    @Test
    void rejectsTriggerFieldWithoutActiveLookupAndBlankValue() {
        DocLookupRequest other = request("A");
        other.setTriggerField("SUPPLIER");
        assertEquals("docLookup.notConfigured",
                assertThrows(ValidationException.class, () -> service.execute(other)).getMessage());

        DocLookupRequest blank = request("   ");
        assertEquals("docLookup.validation.value.required",
                assertThrows(ValidationException.class, () -> service.execute(blank)).getMessage());
    }

    @Test
    void callFailureIsReportedWithoutLeakingThePartnerError() {
        when(endpointRepo.findByCodeAndActive("API_CONTRACT", 1))
                .thenReturn(Optional.of(endpoint("EXTERNAL_LOOKUP", "GET", "/contracts")));
        when(apiLoader.fetchBody(any(), anyMap(), any())).thenThrow(new IllegalStateException("401 https://secret-host/x"));

        DocLookupRequest request = request("A");

        ValidationException e = assertThrows(ValidationException.class, () -> service.execute(request));

        assertEquals("docLookup.failed", e.getMessage());
    }

    @Test
    void transformsKeepValueWhenUnknownOrNotConvertible() {
        assertEquals("abc", service.applyTransform("NO_SUCH", "abc"));
        assertEquals("not-a-date", service.applyTransform("DATE_VI", "not-a-date"));
        assertEquals("12abc", service.applyTransform("NUMBER", "12abc"));
        assertEquals("1200", service.applyTransform("NUMBER", "1200.00"));
        assertEquals(7, service.applyTransform(null, 7));
        assertEquals("{\"a\":1}", service.applyTransform(null, Map.of("a", 1)));
        assertNull(service.applyTransform(null, null));
        assertEquals("AB", service.applyTransform("upper", "ab"), "TRANSFORM không phân biệt hoa thường");
    }
}
