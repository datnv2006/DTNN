package com.fis.configengine.service.validation;

import com.fis.configengine.dto.DocFieldRuleConfigDto;
import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.dto.DocTypeFieldConfigDto;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

/**
 * Câu báo nguyên văn của luật chèn giá trị ô khác bằng {@code {FIELD_KEY}} — PKNCL md 03: thiếu Bộ chỉ tiêu ⇒ "Chưa có bộ
 * chỉ tiêu hiệu lực cho &lt;Tên hàng&gt;". {@code {0}} vẫn là nhãn trường; ô trống ⇒ chuỗi rỗng.
 */
class DocFieldValidationServiceFieldTokenMessageTest {

    private final DocFieldValidationService service =
            new DocFieldValidationService(mock(MessageHelper.class), mock(DocUniqueValueChecker.class));

    private static DocTypeConfigDto config(String msgKey) {
        var rule = new DocFieldRuleConfigDto();
        rule.setFieldKey("CRITERIA_SET_ID");
        rule.setRuleKind("REQUIRED");
        rule.setMsgKey(msgKey);
        rule.setSeverity("ERROR");
        var set = new DocTypeFieldConfigDto();
        set.setFieldKey("CRITERIA_SET_ID");
        var goods = new DocTypeFieldConfigDto();
        goods.setFieldKey("GOODS_NAME");
        var c = new DocTypeConfigDto();
        c.setCode("PKNCL");
        c.setFields(List.of(set, goods));
        c.setDataTypeByFieldKey(Map.of());
        c.setLabelByFieldKey(Map.of("CRITERIA_SET_ID", "Bộ chỉ tiêu", "GOODS_NAME", "Tên hàng"));
        c.setRules(List.of(rule));
        return c;
    }

    private static DocHeaderDto doc(String goodsName) {
        Map<String, String> attrs = new HashMap<>();
        attrs.put("GOODS_NAME", goodsName);
        return DocHeaderDto.builder().direction("IMPORT").attrs(attrs).build();
    }

    @Test
    void literalMessageNamesTheGoods() {
        assertThatThrownBy(() -> service.validate(config("Chưa có bộ chỉ tiêu hiệu lực cho {GOODS_NAME}."), doc("Thóc tẻ")))
                .isInstanceOf(ValidationException.class)
                .hasMessage("Chưa có bộ chỉ tiêu hiệu lực cho Thóc tẻ.");
    }

    @Test
    void fieldLabelPlaceholderStillWorks() {
        assertThatThrownBy(() -> service.validate(config("Vui lòng nhập: {0} ({GOODS_NAME})"), doc(null)))
                .isInstanceOf(ValidationException.class)
                .hasMessage("Vui lòng nhập: Bộ chỉ tiêu ()");
    }

    @Test
    void tokensOnlyMatchUpperCaseFieldKeys() {
        Map<String, String> values = Map.of("GOODS_NAME", " Muối ăn ");
        assertThat(DocFieldValidationService.fillFieldTokens("{0} {abc} {GOODS_NAME} $1", values::get))
                .isEqualTo("{0} {abc} Muối ăn $1");
    }
}
