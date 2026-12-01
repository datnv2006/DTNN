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

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

/**
 * G2 29/10: APPLY_WHEN dạng {@code NOT IN} / {@code IN} / {@code AND} đọc đúng như FE (NHVK luật 5995 kiểu lô 1 luôn bị
 * áp ⇒ không lưu được); ô ngày giờ (BBXNKL Xác nhận hoàn thành) so sánh được, gõ sai dạng báo 400 chứ không 500.
 */
class DocFieldValidationServiceApplyWhenAndDateTest {

    private final DocFieldValidationService service = new DocFieldValidationService(
            mock(MessageHelper.class), mock(DocUniqueValueChecker.class));

    private static DocTypeFieldConfigDto field(String key) {
        var f = new DocTypeFieldConfigDto();
        f.setFieldKey(key);
        return f;
    }

    private static DocFieldRuleConfigDto rule(String key, String kind, String param, String applyWhen) {
        var r = new DocFieldRuleConfigDto();
        r.setFieldKey(key);
        r.setRuleKind(kind);
        r.setRuleParam(param);
        r.setApplyWhen(applyWhen);
        r.setSeverity("ERROR");
        return r;
    }

    private static DocTypeConfigDto config(String code, List<DocTypeFieldConfigDto> fields, Map<String, String> types,
                                           DocFieldRuleConfigDto... rules) {
        var c = new DocTypeConfigDto();
        c.setCode(code);
        c.setFields(fields);
        c.setDataTypeByFieldKey(types);
        c.setLabelByFieldKey(new HashMap<>());
        c.setRules(List.of(rules));
        return c;
    }

    private static DocHeaderDto doc(String method, Map<String, String> attrs) {
        return DocHeaderDto.builder().direction("IMPORT").method(method).attrs(attrs).build();
    }

    // ===== APPLY_WHEN =====

    private static DocTypeConfigDto nhvk() {
        return config("NHVK", List.of(field("ACTUAL_QTY"), field("SERIAL_TYPE")), Map.of("ACTUAL_QTY", "NUMBER"),
                // 5995: ô thực nhập = số dòng serial thiết bị, trừ kiểu lô (kiểu lô đã có luật SUM lô riêng)
                rule("ACTUAL_QTY", "REQUIRED", null, "SERIAL_TYPE NOT IN ('1')"));
    }

    @Test
    void notInConditionSkipsTheRuleForTheListedValue() {
        assertThatCode(() -> service.validate(nhvk(), doc(null, Map.of("SERIAL_TYPE", "1"))))
                .doesNotThrowAnyException();
    }

    @Test
    void notInConditionStillAppliesForOtherValues() {
        var cfg = nhvk();
        var header = doc(null, Map.of("SERIAL_TYPE", "2"));
        assertThatThrownBy(() -> service.validate(cfg, header))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void inConditionAppliesOnlyForListedValues() {
        var cfg = config("PKTCL", List.of(field("CONTRACT_NO"), field("INSPECTION_KIND")), Map.of(),
                rule("CONTRACT_NO", "REQUIRED", null, "INSPECTION_KIND IN ('','0')"));
        var header = doc(null, Map.of("INSPECTION_KIND", "0"));
        assertThatThrownBy(() -> service.validate(cfg, header))
                .isInstanceOf(ValidationException.class);
        assertThatCode(() -> service.validate(cfg, doc(null, Map.of("INSPECTION_KIND", "1"))))
                .doesNotThrowAnyException();
    }

    @Test
    void andConditionReadsMethodFromTheDocumentContextLikeTheFrontEnd() {
        var cfg = config("QDXH", List.of(field("SEMESTER"), field("LY_DO_XUAT")), Map.of(),
                rule("SEMESTER", "REQUIRED", null, "METHOD = 'XUAT_CTRO' AND LY_DO_XUAT = 'Hỗ trợ học sinh'"));
        var header = doc("XUAT_CTRO", Map.of("LY_DO_XUAT", "Hỗ trợ học sinh"));
        assertThatThrownBy(() -> service.validate(cfg, header))
                .isInstanceOf(ValidationException.class);
        assertThatCode(() -> service.validate(cfg, doc("XUAT_CTRO", Map.of("LY_DO_XUAT", "Khác"))))
                .doesNotThrowAnyException();
    }

    @Test
    void simpleEqualityKeepsWorking() {
        var cfg = config("QDNH", List.of(field("DECISION_NO"), field("DECISION_KIND")), Map.of(),
                rule("DECISION_NO", "REQUIRED", null, "DECISION_KIND = 'Quyết định nhập kho'"));
        var header = doc(null, Map.of("DECISION_KIND", "Quyết định nhập kho"));
        assertThatThrownBy(() -> service.validate(cfg, header))
                .isInstanceOf(ValidationException.class);
        assertThatCode(() -> service.validate(cfg, doc(null, Map.of("DECISION_KIND", "Khác"))))
                .doesNotThrowAnyException();
    }

    // ===== Ngày giờ =====

    private static DocTypeConfigDto bbxnkl() {
        var compare = rule("CONFIRM_END_TIME", "COMPARE", null, null);
        compare.setCompareField("CONFIRM_START_TIME");
        compare.setCompareOp("GTE");
        var c = config("BBXNKL", List.of(field("CONFIRM_START_TIME"), field("CONFIRM_END_TIME")),
                Map.of("CONFIRM_START_TIME", "DATE", "CONFIRM_END_TIME", "DATE"), compare);
        c.setLabelByFieldKey(Map.of("CONFIRM_END_TIME", "Xác nhận hoàn thành — Kết thúc",
                "CONFIRM_START_TIME", "Xác nhận hoàn thành — Bắt đầu"));
        return c;
    }

    @Test
    void dateTimeValuesFromThePickerCompareWithTheirTime() {
        assertThatCode(() -> service.validate(bbxnkl(), doc(null, Map.of(
                "CONFIRM_START_TIME", "2026-10-29T08:00", "CONFIRM_END_TIME", "2026-10-29T10:30"))))
                .doesNotThrowAnyException();
        var cfg = bbxnkl();
        var reversed = doc(null, Map.of("CONFIRM_START_TIME", "2026-10-29T10:30", "CONFIRM_END_TIME", "2026-10-29T08:00"));
        assertThatThrownBy(() -> service.validate(cfg, reversed))
                .isInstanceOf(ValidationException.class).hasMessageContaining("Kết thúc");
    }

    @Test
    void typedVietnameseDateIsReadInsteadOfFailingWithServerError() {
        assertThatCode(() -> service.validate(bbxnkl(), doc(null, Map.of(
                "CONFIRM_START_TIME", "29/10/2026", "CONFIRM_END_TIME", "30/10/2026 07:15"))))
                .doesNotThrowAnyException();
    }

    @Test
    void unreadableDateIsABusinessValidationError() {
        var cfg = bbxnkl();
        var header = doc(null, Map.of("CONFIRM_START_TIME", "29/10/2026", "CONFIRM_END_TIME", "hôm nay"));
        assertThatThrownBy(() -> service.validate(cfg, header))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("không đúng định dạng ngày");
    }

    @Test
    void unreadableComparedDateNamesTheComparedField() {
        // H2 29/10: Bắt đầu gõ rác ⇒ lỗi nêu "Bắt đầu", không nêu "Kết thúc" (ô mang luật COMPARE)
        var cfg = bbxnkl();
        var header = doc(null, Map.of("CONFIRM_START_TIME", "abc", "CONFIRM_END_TIME", "29/10/2026 08:00"));
        assertThatThrownBy(() -> service.validate(cfg, header))
                .isInstanceOf(ValidationException.class)
                .hasMessageStartingWith("Xác nhận hoàn thành — Bắt đầu không đúng định dạng ngày")
                .hasMessageEndingWith(": abc");
    }

    @Test
    void dateOnlyBoundComparesByDayEvenWhenTheValueHasATime() {
        var cfg = config("PNK", List.of(field("HANDOVER_TIME")), Map.of("HANDOVER_TIME", "DATE"),
                rule("HANDOVER_TIME", "MAX", "2026-10-29", null));
        assertThatCode(() -> service.validate(cfg, doc(null, Map.of("HANDOVER_TIME", "2026-10-29T23:10"))))
                .doesNotThrowAnyException();
        var nextDay = doc(null, Map.of("HANDOVER_TIME", "2026-10-30T00:10"));
        assertThatThrownBy(() -> service.validate(cfg, nextDay))
                .isInstanceOf(ValidationException.class);
    }
}
