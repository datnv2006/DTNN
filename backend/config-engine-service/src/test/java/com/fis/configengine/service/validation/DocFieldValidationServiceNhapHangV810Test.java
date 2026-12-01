package com.fis.configengine.service.validation;

import com.fis.configengine.dto.DocFieldRuleConfigDto;
import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.repository.DocAttrRepository;
import com.fis.configengine.repository.DocAttrValueScopeQuery;
import com.fis.configengine.repository.DocGridAttrRepository;
import com.fis.configengine.repository.DocGridValuesScopeQuery;
import com.fis.configengine.repository.DocScopeFilter;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Engine luật trường động cho nhập hàng vòng 8–10: {@code UNIQUE_SCOPED} trên trường đầu form (một Ngăn/Lô một BB kiểm kê
 * trong một QĐ, kể cả Dự thảo; một nhà kho một BC kiểm kê) và EXPR {@code FIELD op HÀM(...)} (serial không vượt Số lượng
 * thực nhập — lưu dở được).
 */
class DocFieldValidationServiceNhapHangV810Test {

    private final MessageHelper messages = mock(MessageHelper.class, i -> i.getArgument(0));
    private final DocUniqueValueChecker checker = mock(DocUniqueValueChecker.class);
    private final DocFieldValidationService service = new DocFieldValidationService(messages, checker);

    private static DocTypeConfigDto config(String fieldKey, String kind, String param) {
        DocFieldRuleConfigDto rule = new DocFieldRuleConfigDto();
        rule.setFieldKey(fieldKey);
        rule.setRuleKind(kind);
        rule.setRuleParam(param);
        rule.setSeverity("ERROR");
        DocTypeConfigDto config = new DocTypeConfigDto();
        config.setCode("BBKK");
        config.setRules(List.of(rule));
        return config;
    }

    private static DocHeaderDto dto(Long id, Map<String, String> attrs, Map<String, List<Map<String, String>>> grids) {
        return DocHeaderDto.builder().docHeaderId(id).direction("IMPORT").attrs(attrs).gridAttrs(grids).build();
    }

    // ---- UNIQUE_SCOPED trên trường đầu form ----

    @Test
    void headerValueIsUniqueWithinItsScopeOnCreateAndUpdate() {
        var config = config("WAREHOUSE_ID", "UNIQUE_SCOPED", "DECISION_NO");
        when(checker.existsHeaderInScope(any(), any(), any(), any(), any())).thenReturn(true);

        var created = dto(null, Map.of("WAREHOUSE_ID", "309", "DECISION_NO", "QD-KK"), Map.of());
        assertThatThrownBy(() -> service.validate(config, created)).isInstanceOf(ValidationException.class);
        var updated = dto(77L, Map.of("WAREHOUSE_ID", "309", "DECISION_NO", "QD-KK"), Map.of());
        assertThatThrownBy(() -> service.validate(config, updated)).isInstanceOf(ValidationException.class);

        verify(checker).existsHeaderInScope(new DocUniqueValueChecker.UniqueScope("BBKK", "IMPORT", 77L),
                "WAREHOUSE_ID", "309", "DECISION_NO", "QD-KK");
    }

    @Test
    void headerScopeOrValueMissingSkipsTheCheck() {
        var config = config("WAREHOUSE_ID", "UNIQUE_SCOPED", "DECISION_NO");

        assertThatCode(() -> service.validate(config, dto(null, Map.of("WAREHOUSE_ID", "309"), Map.of())))
                .doesNotThrowAnyException();
        assertThatCode(() -> service.validate(config, dto(null, Map.of("DECISION_NO", "QD"), Map.of())))
                .doesNotThrowAnyException();
        verify(checker, never()).existsHeaderInScope(any(), any(), any(), any(), any());
    }

    @Test
    void headerCheckerExcludesCancelledAndRejectedAndSelf() {
        var attrs = mock(DocAttrRepository.class);
        var real = new DocUniqueValueChecker(attrs, mock(DocGridAttrRepository.class));

        real.existsHeaderInScope(new DocUniqueValueChecker.UniqueScope("BBKK", "IMPORT", 5L), "WAREHOUSE_ID", "309",
                "DECISION_NO", "QD-KK");

        verify(attrs).existsValueInScope(new DocAttrValueScopeQuery("WAREHOUSE_ID", "309",
                new DocScopeFilter("DECISION_NO", "QD-KK", "BBKK", "IMPORT", List.of("DaHuy", "TuChoi"), 5L)));
    }

    // ---- EXPR FIELD op HÀM(...) ----

    private static Map<String, List<Map<String, String>>> serials(int n) {
        return Map.of("SERIAL", java.util.stream.IntStream.range(0, n)
                .mapToObj(i -> Map.of("SERIAL_NO", "S" + i)).toList());
    }

    @Test
    void fieldMayBeGreaterOrEqualToTheGridFunction() {
        var config = config("ACTUAL_QTY", "EXPR", "ACTUAL_QTY >= ROW_COUNT(SERIAL)");

        assertThatCode(() -> service.validate(config, dto(null, Map.of("ACTUAL_QTY", "3"), serials(2))))
                .doesNotThrowAnyException();
        assertThatCode(() -> service.validate(config, dto(null, Map.of("ACTUAL_QTY", "3"), serials(3))))
                .doesNotThrowAnyException();
        var tooMany = dto(null, Map.of("ACTUAL_QTY", "3"), serials(4));
        assertThatThrownBy(() -> service.validate(config, tooMany))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("(3)").hasMessageContaining("4");
    }

    @Test
    void lotQuantitiesAreSummedForTheComparison() {
        var config = config("ACTUAL_QTY", "EXPR", "ACTUAL_QTY >= SUM(SERIAL_LOT.LOT_QTY)");
        var grids = Map.of("SERIAL_LOT", List.of(Map.of("LOT_QTY", "2"), Map.of("LOT_QTY", "5")));

        var tooFewLots = dto(null, Map.of("ACTUAL_QTY", "6"), grids);

        assertThatThrownBy(() -> service.validate(config, tooFewLots))
                .isInstanceOf(ValidationException.class);
        assertThatCode(() -> service.validate(config, dto(null, Map.of("ACTUAL_QTY", "7"), grids)))
                .doesNotThrowAnyException();
    }

    @Test
    void equalityFormKeepsItsOldBehaviour() {
        var config = config("ACTUAL_QTY", "EXPR", "ACTUAL_QTY = ROW_COUNT(SERIAL)");

        var notEqual = dto(null, Map.of("ACTUAL_QTY", "3"), serials(2));

        assertThatThrownBy(() -> service.validate(config, notEqual))
                .isInstanceOf(ValidationException.class);
        assertThatCode(() -> service.validate(config, dto(null, Map.of("ACTUAL_QTY", "2"), serials(2))))
                .doesNotThrowAnyException();
    }

    @Test
    void blankFieldIsLeftToTheRequiredRule() {
        var config = config("ACTUAL_QTY", "EXPR", "ACTUAL_QTY <= ROW_COUNT(SERIAL)");

        assertThatCode(() -> service.validate(config, dto(null, Map.of(), serials(2)))).doesNotThrowAnyException();
    }
    // ---- SUM_SCOPED: nhiều Lệnh nhập kho cùng hàng, tổng ≤ SL trên hợp đồng ----

    private static DocTypeConfigDto sumConfig() {
        DocTypeConfigDto config = config("DOC_QTY", "SUM_SCOPED", "CONTRACT_NO,DECISION_NO;GOODS_ID");
        config.getRules().getFirst().setGridKey("GOODS");
        config.getRules().getFirst().setCompareField("CONTRACT_QTY");
        config.setCode("LNK");
        return config;
    }

    private static Map<String, List<Map<String, String>>> goods(String... rows) {
        List<Map<String, String>> out = new java.util.ArrayList<>();
        for (int i = 0; i + 2 < rows.length; i += 3) {
            out.add(Map.of("GOODS_ID", rows[i], "DOC_QTY", rows[i + 1], "CONTRACT_QTY", rows[i + 2]));
        }
        return Map.of("GOODS", out);
    }

    @Test
    void ordersOfTheSameGoodsMayNotExceedTheContractQuantity() {
        when(checker.sumInOtherDocsInScope(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(new java.math.BigDecimal("60"));

        assertThatCode(() -> service.validate(sumConfig(), dto(null, Map.of("CONTRACT_NO", "HD-1"), goods("7", "40", "100"))))
                .doesNotThrowAnyException();
        var cfg = sumConfig();
        var overContract = dto(null, Map.of("CONTRACT_NO", "HD-1"), goods("7", "30", "100", "7", "11", "100"));
        assertThatThrownBy(() -> service.validate(cfg, overContract))
                .isInstanceOf(ValidationException.class).hasMessageContaining("101").hasMessageContaining("100");
        verify(checker, org.mockito.Mockito.atLeastOnce()).sumInOtherDocsInScope(
                new DocUniqueValueChecker.UniqueScope("LNK", "IMPORT", null), "GOODS", "DOC_QTY", "GOODS_ID", "7",
                "CONTRACT_NO", "HD-1");
    }

    @Test
    void sumScopedNeedsScopeAndLimit() {
        assertThatCode(() -> service.validate(sumConfig(), dto(null, Map.of(), goods("7", "500", "100"))))
                .doesNotThrowAnyException();
        assertThatCode(() -> service.validate(sumConfig(),
                dto(null, Map.of("CONTRACT_NO", "HD-1"), Map.of("GOODS", List.of(Map.of("GOODS_ID", "7", "DOC_QTY", "500"))))))
                .doesNotThrowAnyException();
        verify(checker, never()).sumInOtherDocsInScope(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void sumCheckerExcludesOnlyCancelledDocuments() {
        var grids = mock(DocGridAttrRepository.class);
        when(grids.valuesInScope(any()))
                .thenReturn(List.of("10", " 2,5 ", "x"));
        var real = new DocUniqueValueChecker(mock(DocAttrRepository.class), grids);

        org.assertj.core.api.Assertions.assertThat(real.sumInOtherDocsInScope(
                new DocUniqueValueChecker.UniqueScope("LNK", "IMPORT", 4L), "GOODS", "DOC_QTY", "GOODS_ID", "7",
                "CONTRACT_NO", "HD-1")).isEqualByComparingTo("35");
        verify(grids).valuesInScope(new DocGridValuesScopeQuery("GOODS", "DOC_QTY", "GOODS_ID", "7",
                new DocScopeFilter("CONTRACT_NO", "HD-1", "LNK", "IMPORT", List.of("DaHuy"), 4L)));
    }
}
