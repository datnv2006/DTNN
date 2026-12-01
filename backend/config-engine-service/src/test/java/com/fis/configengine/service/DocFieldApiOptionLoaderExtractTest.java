package com.fis.configengine.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.configengine.dto.DocFieldOptionDto;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Trích {value,label} từ JSON của điểm kết nối LOOKUP (VALUE_FIELD / LABEL_FIELD).
 */
class DocFieldApiOptionLoaderExtractTest {

    private final ObjectMapper mapper = new ObjectMapper();

    private List<DocFieldOptionDto> extract(String json, String valueField, String labelField) {
        return DocFieldApiOptionLoader.extractOptions(mapper, json, valueField, labelField);
    }

    @Test
    void readsRootArray() {
        List<DocFieldOptionDto> out = extract("[{\"id\":1,\"name\":\"Kho A\"},{\"id\":2,\"name\":\"Kho B\"}]", "id", "name");
        assertEquals(2, out.size());
        assertEquals("1", out.get(0).getValue());
        assertEquals("Kho A", out.get(0).getLabel());
    }

    @Test
    void readsEnvelopeData() {
        List<DocFieldOptionDto> out = extract("{\"status\":200,\"data\":[{\"id\":7,\"name\":\"X\"}]}", "id", "name");
        assertEquals(1, out.size());
        assertEquals("7", out.get(0).getValue());
    }

    @Test
    void readsPagedContentInsideData() {
        List<DocFieldOptionDto> out =
                extract("{\"data\":{\"content\":[{\"code\":\"A\",\"title\":\"Alpha\"}],\"totalElements\":1}}", "code", "title");
        assertEquals(1, out.size());
        assertEquals("Alpha", out.get(0).getLabel());
    }

    @Test
    void supportsNestedFieldNames() {
        List<DocFieldOptionDto> out = extract("[{\"ref\":{\"id\":9},\"info\":{\"name\":\"Deep\"}}]", "ref.id", "info.name");
        assertEquals("9", out.get(0).getValue());
        assertEquals("Deep", out.get(0).getLabel());
    }

    @Test
    void usesValueAsLabelWhenLabelMissingAndSkipsItemsWithoutValueOrDuplicates() {
        List<DocFieldOptionDto> out = extract(
                "[{\"id\":1},{\"name\":\"no id\"},{\"id\":1,\"name\":\"dup\"},{\"id\":2,\"name\":\"\"}]", "id", "name");
        assertEquals(2, out.size());
        assertEquals("1", out.get(0).getLabel());
        assertEquals("2", out.get(1).getLabel());
    }

    @Test
    void emptyWhenNoArrayOrBlankBody() {
        assertTrue(extract("{\"message\":\"ok\"}", "id", "name").isEmpty());
        assertTrue(extract("   ", "id", "name").isEmpty());
        assertTrue(extract(null, "id", "name").isEmpty());
    }

    @Test
    void rejectsNonJson() {
        assertThrows(IllegalStateException.class, () -> extract("<html>502</html>", "id", "name"));
    }
}
