package com.fis.configengine.service.validation;

import com.fis.configengine.dto.DocFieldRuleConfigDto;
import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@code SUM_SCOPED}: cột giới hạn do BE tự tính (nguồn SQL, chỉ đọc luôn) lấy từ nguồn, KHÔNG từ giá trị client gửi
 * (E2E 30/10 G-02: gọi API không gửi / sửa {@code CONTRACT_QTY} thì luật tổng ≤ SL hợp đồng bị bỏ qua).
 */
class DocFieldValidationServiceSumScopedServerLimitTest {

    private final MessageHelper messages = mock(MessageHelper.class, i -> i.getArgument(0));
    private final DocUniqueValueChecker checker = mock(DocUniqueValueChecker.class);
    private final DocGridServerValues serverValues = mock(DocGridServerValues.class);
    private final DocFieldValidationService service = new DocFieldValidationService(messages, checker);

    @BeforeEach
    void setUp() {
        service.setGridServerValues(serverValues);
        when(checker.sumInOtherDocsInScope(any(), any(), any(), any(), any(), any(), any())).thenReturn(new BigDecimal("600"));
    }

    private static DocTypeConfigDto config() {
        DocFieldRuleConfigDto rule = new DocFieldRuleConfigDto();
        rule.setFieldKey("DOC_QTY");
        rule.setGridKey("GOODS");
        rule.setRuleKind("SUM_SCOPED");
        rule.setRuleParam("CONTRACT_NO;GOODS_ID");
        rule.setCompareField("CONTRACT_QTY");
        rule.setSeverity("ERROR");
        DocTypeConfigDto config = new DocTypeConfigDto();
        config.setCode("CT_A");
        config.setRules(List.of(rule));
        return config;
    }

    private static DocHeaderDto dto(List<Map<String, String>> rows) {
        return DocHeaderDto.builder().direction("IMPORT").attrs(Map.of("CONTRACT_NO", "HD-1"))
                .gridAttrs(Map.of("GOODS", rows)).build();
    }

    private static Map<String, String> row(String goods, String qty, String limit) {
        Map<String, String> r = new HashMap<>(Map.of("GOODS_ID", goods, "DOC_QTY", qty));
        if (limit != null) {
            r.put("CONTRACT_QTY", limit);
        }
        return r;
    }

    private void derivedLimit(String value) {
        when(serverValues.isServerDerived("CT_A", "GOODS", "CONTRACT_QTY")).thenReturn(true);
        when(serverValues.valueFor(eq("CT_A"), eq("GOODS"), eq("CONTRACT_QTY"), anyMap(), anyMap())).thenReturn(value);
    }

    @Test
    void serverDerivedLimitIsUsedWhenClientOmitsIt() {
        derivedLimit("1000");

        var cfg = config();
        var header = dto(List.of(row("7", "500", null)));
        assertThatThrownBy(() -> service.validate(cfg, header))
                .isInstanceOf(ValidationException.class).hasMessageContaining("1100").hasMessageContaining("1000");
        assertThatCode(() -> service.validate(config(), dto(List.of(row("7", "400", null))))).doesNotThrowAnyException();
    }

    @Test
    void serverDerivedLimitIgnoresATamperedClientValue() {
        derivedLimit("1000");

        var cfg = config();
        var header = dto(List.of(row("7", "500", "999999")));
        assertThatThrownBy(() -> service.validate(cfg, header))
                .isInstanceOf(ValidationException.class).hasMessageContaining("1000");
    }

    @Test
    void sourceIsQueriedOncePerRowKeyWithHeaderAndRowValues() {
        derivedLimit("1000");

        assertThatCode(() -> service.validate(config(), dto(List.of(row("7", "100", null), row("7", "100", null)))))
                .doesNotThrowAnyException();
        verify(serverValues, times(1)).valueFor("CT_A", "GOODS", "CONTRACT_QTY", Map.of("CONTRACT_NO", "HD-1"),
                row("7", "100", null));
    }

    @Test
    void serverDerivedLimitWithoutSourceRowSkipsTheCheck() {
        derivedLimit(null);

        assertThatCode(() -> service.validate(config(), dto(List.of(row("7", "5000", "1"))))).doesNotThrowAnyException();
        verify(checker, never()).sumInOtherDocsInScope(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void editableLimitColumnKeepsTheRowValue() {
        when(serverValues.isServerDerived("CT_A", "GOODS", "CONTRACT_QTY")).thenReturn(false);

        var cfg = config();
        var header = dto(List.of(row("7", "500", "1000")));
        assertThatThrownBy(() -> service.validate(cfg, header))
                .isInstanceOf(ValidationException.class).hasMessageContaining("1100");
        verify(serverValues, never()).valueFor(any(), any(), any(), any(), any());
    }
}
