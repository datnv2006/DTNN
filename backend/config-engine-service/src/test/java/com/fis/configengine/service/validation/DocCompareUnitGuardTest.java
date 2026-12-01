package com.fis.configengine.service.validation;

import com.fis.configengine.dto.DocFieldRuleConfigDto;
import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.dto.DocTypeFieldConfigDto;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

/**
 * P-10 (XH1 30/10): luật COMPARE "Tổng SL thực xuất = Tổng khối lượng Bảng kê (kg)" chỉ so khi mọi dòng hàng cùng ĐVT với Bảng
 * kê — danh mục ĐVT chưa có hệ số quy đổi nên khác ĐVT thì không so (không cảnh báo giả).
 */
class DocCompareUnitGuardTest {

    private static final String PARAM = "SAME_UNIT(GOODS.UOM, 'kg')";

    private static Map<String, List<Map<String, String>>> goods(String... uoms) {
        return Map.of("GOODS", java.util.Arrays.stream(uoms).map(u -> Map.of("ACTUAL_QTY", "10", "UOM", u)).toList());
    }

    @Test
    void sameUnitIgnoringCaseIsCompared() {
        assertThat(DocCompareUnitGuard.allows(PARAM, Map.of(), goods("KG", "Kg"))).isTrue();
        assertThat(DocCompareUnitGuard.allows("same_unit(goods.uom,TALLY_UOM)", Map.of("TALLY_UOM", " kg "), goods("KG")))
                .isTrue();
    }

    @Test
    void otherUnitMissingUnitOrMissingGridIsNotCompared() {
        assertThat(DocCompareUnitGuard.allows(PARAM, Map.of(), goods("KG", "TAN"))).isFalse();
        assertThat(DocCompareUnitGuard.allows(PARAM, Map.of(), goods("chiếc"))).isFalse();
        assertThat(DocCompareUnitGuard.allows(PARAM, Map.of(), goods(""))).isFalse();
        assertThat(DocCompareUnitGuard.allows(PARAM, Map.of(), Map.of())).isFalse();
        assertThat(DocCompareUnitGuard.allows(PARAM, Map.of(), Map.of("GOODS", List.of()))).isFalse();
        assertThat(DocCompareUnitGuard.allows("SAME_UNIT(GOODS.UOM, TALLY_UOM)", Map.of(), goods("KG"))).isFalse();
    }

    @Test
    void blankRowsAreIgnoredAndRuleWithoutParamComparesAsBefore() {
        var rows = Map.of("GOODS", List.of(Map.of("ACTUAL_QTY", "10", "UOM", "kg"), Map.of("ACTUAL_QTY", "", "UOM", "")));
        assertThat(DocCompareUnitGuard.allows(PARAM, Map.of(), rows)).isTrue();
        assertThat(DocCompareUnitGuard.allows(null, Map.of(), Map.of())).isTrue();
        assertThat(DocCompareUnitGuard.allows("  ", Map.of(), Map.of())).isTrue();
        assertThat(DocCompareUnitGuard.allows("ABC", Map.of(), Map.of())).isTrue();
    }

    @Test
    void headerCompareRuleIsSkippedWhenUnitsDiffer() {
        var rule = new DocFieldRuleConfigDto();
        rule.setFieldKey("TOTAL_QTY");
        rule.setRuleKind("COMPARE");
        rule.setRuleParam(PARAM);
        rule.setCompareField("TALLY_NET_QTY");
        rule.setCompareOp("EQ");
        rule.setSeverity("ERROR");
        var total = new DocTypeFieldConfigDto();
        total.setFieldKey("TOTAL_QTY");
        var tally = new DocTypeFieldConfigDto();
        tally.setFieldKey("TALLY_NET_QTY");
        var cfg = new DocTypeConfigDto();
        cfg.setCode("ANY_DOC");
        cfg.setFields(List.of(total, tally));
        cfg.setDataTypeByFieldKey(Map.of("TOTAL_QTY", "NUMBER", "TALLY_NET_QTY", "NUMBER"));
        cfg.setRules(List.of(rule));
        var service = new DocFieldValidationService(mock(MessageHelper.class), mock(DocUniqueValueChecker.class));

        var kgDoc = doc(goods("KG"));

        assertThatThrownBy(() -> service.validate(cfg, kgDoc))
                .isInstanceOf(ValidationException.class);
        assertThatCode(() -> service.validate(cfg, doc(goods("TAN")))).doesNotThrowAnyException();
    }

    private static DocHeaderDto doc(Map<String, List<Map<String, String>>> grids) {
        return DocHeaderDto.builder().direction("EXPORT").attrs(Map.of("TOTAL_QTY", "20", "TALLY_NET_QTY", "30"))
                .gridAttrs(grids).build();
    }
}
