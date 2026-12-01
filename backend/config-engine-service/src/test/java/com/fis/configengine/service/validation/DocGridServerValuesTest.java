package com.fis.configengine.service.validation;

import com.fis.configengine.dto.DocFieldOptionDto;
import com.fis.configengine.entity.DocFieldKey;
import com.fis.configengine.entity.DocType;
import com.fis.configengine.entity.DocTypeField;
import com.fis.configengine.repository.DocFieldKeyRepository;
import com.fis.configengine.repository.DocTypeFieldRepository;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.configengine.service.DocFieldOptionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Cột lưới BE tự tính = nguồn SQL (khai ở trường hoặc từ điển khoá) + {@code READONLY_WHEN = ALWAYS}. */
class DocGridServerValuesTest {

    private final DocTypeRepository types = mock(DocTypeRepository.class);
    private final DocTypeFieldRepository fields = mock(DocTypeFieldRepository.class);
    private final DocFieldKeyRepository keys = mock(DocFieldKeyRepository.class);
    private final DocFieldOptionService options = mock(DocFieldOptionService.class);
    private final DocGridServerValues values = new DocGridServerValues(types, fields, keys, options);

    @BeforeEach
    void setUp() {
        when(types.findByCodeIgnoreCase("CT_A")).thenReturn(Optional.of(DocType.builder().docTypeId(9L).code("CT_A").build()));
        when(keys.findByFieldKeyIn(any())).thenReturn(List.of());
    }

    private static DocTypeField col(String key, String kind, String ref, String readonly, int status) {
        return DocTypeField.builder().docTypeId(9L).gridKey("GOODS").fieldKey(key).sourceKind(kind).sourceRef(ref)
                .readonlyWhen(readonly).status(status).build();
    }

    @Test
    void onlyActiveReadonlyAlwaysSqlColumnsAreServerDerived() {
        when(fields.findByDocTypeId(9L)).thenReturn(List.of(
                col("A", "SQL", "SELECT 1 VALUE FROM DUAL", "ALWAYS", 1),
                col("B", "SQL", "SELECT 1 VALUE FROM DUAL", null, 1),
                col("C", null, null, "ALWAYS", 1),
                col("D", "SQL", "SELECT 1 VALUE FROM DUAL", "ALWAYS", 0),
                col("E", null, null, "always", 1)));
        DocFieldKey keyE = new DocFieldKey();
        keyE.setFieldKey("E");
        keyE.setSourceKind("SQL");
        keyE.setSourceRef("SELECT 2 VALUE FROM DUAL");
        when(keys.findByFieldKeyIn(any())).thenReturn(List.of(keyE));

        assertThat(values.isServerDerived("CT_A", "GOODS", "A")).isTrue();
        assertThat(values.isServerDerived("CT_A", "goods", "a")).isTrue();
        assertThat(values.isServerDerived("CT_A", "GOODS", "B")).as("người dùng nhập được").isFalse();
        assertThat(values.isServerDerived("CT_A", "GOODS", "C")).as("không có nguồn").isFalse();
        assertThat(values.isServerDerived("CT_A", "GOODS", "D")).as("trường đã tắt").isFalse();
        assertThat(values.isServerDerived("CT_A", "GOODS", "E")).as("nguồn khai ở từ điển khoá").isTrue();
        assertThat(values.isServerDerived("CT_A", "OTHER", "A")).isFalse();
        assertThat(values.isServerDerived(null, "GOODS", "A")).isFalse();
    }

    @Test
    void valueComesFromTheFirstSourceRowWithRowValuesOverridingHeader() {
        DocFieldOptionDto first = new DocFieldOptionDto();
        first.setValue("1000");
        DocFieldOptionDto second = new DocFieldOptionDto();
        second.setValue("5");
        when(options.getOptions(eq("CT_A"), eq("A"), eq("GOODS"), any())).thenReturn(List.of(first, second));

        assertThat(values.valueFor("CT_A", "GOODS", "A", Map.of("CONTRACT_NO", "HD-1", "GOODS_ID", "head"),
                Map.of("GOODS_ID", "7"))).isEqualTo("1000");
        verify(options).getOptions("CT_A", "A", "GOODS", Map.of("CONTRACT_NO", "HD-1", "GOODS_ID", "7"));
    }

    @Test
    void emptySourceGivesNull() {
        when(options.getOptions(any(), any(), any(), any())).thenReturn(List.of());
        assertThat(values.valueFor("CT_A", "GOODS", "A", null, null)).isNull();
    }
}
