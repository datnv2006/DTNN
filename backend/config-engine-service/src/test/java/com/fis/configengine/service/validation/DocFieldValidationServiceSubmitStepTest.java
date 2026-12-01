package com.fis.configengine.service.validation;

import com.fis.configengine.dto.DocFieldRuleConfigDto;
import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.dto.DocTypeFieldConfigDto;
import com.fis.configengine.dto.DocTypeGridConfigDto;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ReloadableResourceBundleMessageSource;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

/**
 * Luật chỉ áp dụng khi GỬI DUYỆT: {@code APPLY_WHEN} nhắc biến {@code STEP} ({@code 'SAVE'} khi Lưu, {@code 'SUBMIT'}
 * khi Gửi duyệt). Cấu hình dưới đây là bản của PKNCL (phiếu kiểm nghiệm chất lượng, MD dòng "Lưu và gửi duyệt"):
 * Quy chuẩn bắt buộc Kết quả thực tế mọi chỉ tiêu; Hợp đồng có ≥ 1 chỉ tiêu và dòng đã nhập phải đủ 3 cột.
 * Thông báo lấy từ bộ messages thật của config-engine-service.
 */
class DocFieldValidationServiceSubmitStepTest {

    private static final String SUBMIT_STANDARD = "STEP = 'SUBMIT' AND CRITERIA_BASIS = 'STANDARD'";
    private static final String SUBMIT_CONTRACT = "STEP = 'SUBMIT' AND CRITERIA_BASIS = 'CONTRACT'";
    private static final String MSG_STANDARD = "businessMinutes.validation.pkncl.submit.standardResultRequired";
    private static final String MSG_MIN_ONE = "businessMinutes.validation.pkncl.submit.contractMinOne";
    private static final String MSG_ROW = "businessMinutes.validation.pkncl.submit.contractRowIncomplete";

    private static final String TEXT_STANDARD =
            "Vui lòng nhập đầy đủ Kết quả thực tế cho tất cả chỉ tiêu trước khi gửi duyệt.";
    private static final String TEXT_MIN_ONE = "Vui lòng nhập ít nhất 1 chỉ tiêu chất lượng trước khi gửi duyệt.";
    private static final String TEXT_ROW =
            "Vui lòng nhập đầy đủ Chỉ tiêu, Kết quả thực tế và Đánh giá cho tất cả chỉ tiêu trước khi gửi duyệt.";

    private final MessageHelper messages = realMessages();
    private final DocFieldValidationService service =
            new DocFieldValidationService(messages, mock(DocUniqueValueChecker.class));

    @BeforeEach
    void useVietnamese() {
        LocaleContextHolder.setLocale(Locale.forLanguageTag("vi"));
    }

    @AfterEach
    void resetLocale() {
        LocaleContextHolder.resetLocaleContext();
    }

    private static MessageHelper realMessages() {
        var source = new ReloadableResourceBundleMessageSource();
        source.setBasenames("classpath:messages/messages");
        source.setDefaultEncoding(StandardCharsets.UTF_8.name());
        source.setUseCodeAsDefaultMessage(true);
        source.setFallbackToSystemLocale(false); // en ⇒ messages.properties, không phụ thuộc locale máy chạy test
        return new MessageHelper(source);
    }

    // ==== cấu hình PKNCL thu nhỏ ====

    private static DocFieldRuleConfigDto rule(String kind, String fieldKey, String gridKey, String param,
                                              String applyWhen, String msgKey) {
        var rule = new DocFieldRuleConfigDto();
        rule.setRuleKind(kind);
        rule.setFieldKey(fieldKey);
        rule.setGridKey(gridKey);
        rule.setRuleParam(param);
        rule.setApplyWhen(applyWhen);
        rule.setMsgKey(msgKey);
        rule.setSeverity("ERROR");
        return rule;
    }

    private static DocTypeGridConfigDto grid(String gridKey, String... cols) {
        var grid = new DocTypeGridConfigDto();
        grid.setGridKey(gridKey);
        grid.setCols(List.of(cols));
        return grid;
    }

    private static DocTypeConfigDto config(DocFieldRuleConfigDto... rules) {
        var basis = new DocTypeFieldConfigDto();
        basis.setFieldKey("CRITERIA_BASIS");
        var config = new DocTypeConfigDto();
        config.setCode("PKNCL");
        config.setFields(List.of(basis));
        config.setGrids(List.of(
                grid("CRITERIA", "QUALITY_CRITERIA_ID", "CRITERIA_VALUE"),
                grid("CRITERIA_SENSORY", "CRITERIA_NAME", "CRITERIA_VALUE", "CRITERIA_RESULT"),
                grid("CRITERIA_TECH", "CRITERIA_NAME", "CRITERIA_VALUE", "CRITERIA_RESULT")));
        config.setLabelByFieldKey(Map.of("CRITERIA_VALUE", "Kết quả thực tế", "CRITERIA_NAME", "Chỉ tiêu",
                "CRITERIA_RESULT", "Đánh giá", "CRITERIA_BASIS", "Chỉ số chất lượng theo"));
        config.setGridNameByKey(Map.of("CRITERIA", "Kết quả kiểm nghiệm", "CRITERIA_SENSORY", "Chỉ tiêu cảm quan",
                "CRITERIA_TECH", "Chỉ tiêu kỹ thuật"));
        config.setRules(List.of(rules));
        return config;
    }

    /** Bộ luật submit-only của PKNCL, đúng như script cấu hình sẽ ghi. */
    private static DocTypeConfigDto pkncl() {
        List<DocFieldRuleConfigDto> rules = new ArrayList<>();
        rules.add(rule("REQUIRED", "CRITERIA_VALUE", "CRITERIA", null, SUBMIT_STANDARD, MSG_STANDARD));
        rules.add(rule("EXPR", "CRITERIA_BASIS", null,
                "ROW_COUNT(CRITERIA_SENSORY) + ROW_COUNT(CRITERIA_TECH) >= 1", SUBMIT_CONTRACT, MSG_MIN_ONE));
        for (String grid : List.of("CRITERIA_SENSORY", "CRITERIA_TECH")) {
            for (String col : List.of("CRITERIA_NAME", "CRITERIA_VALUE", "CRITERIA_RESULT")) {
                rules.add(rule("REQUIRED", col, grid, null, SUBMIT_CONTRACT, MSG_ROW));
            }
        }
        return config(rules.toArray(DocFieldRuleConfigDto[]::new));
    }

    private static Map<String, String> row(String... keyValues) {
        Map<String, String> row = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            row.put(keyValues[i], keyValues[i + 1]);
        }
        return row;
    }

    private static DocHeaderDto doc(String basis, Map<String, List<Map<String, String>>> grids) {
        Map<String, String> attrs = new LinkedHashMap<>();
        if (basis != null) {
            attrs.put("CRITERIA_BASIS", basis);
        }
        return DocHeaderDto.builder().docHeaderId(7L).direction("IMPORT").attrs(attrs).gridAttrs(grids).build();
    }

    private static Map<String, List<Map<String, String>>> grids(List<Map<String, String>> criteria,
                                                                List<Map<String, String>> sensory,
                                                                List<Map<String, String>> tech) {
        return Map.of("CRITERIA", criteria, "CRITERIA_SENSORY", sensory, "CRITERIA_TECH", tech);
    }

    private static final Map<String, String> FULL_ROW = row("CRITERIA_NAME", "Màu sắc", "CRITERIA_VALUE", "Đạt",
            "CRITERIA_RESULT", "Đạt");

    // ==== VISIBLE_WHEN: luôn ẩn (FALSE) vẫn kiểm luật; ẩn theo điều kiện thì bỏ qua ====

    @Test
    @DisplayName("VISIBLE_WHEN = FALSE (luôn ẩn, tự suy giá trị) vẫn kiểm luật; ẩn theo điều kiện thì bỏ qua")
    void alwaysHiddenFieldStillValidatedConditionallyHiddenSkipped() {
        var config = config(rule("REQUIRED", "AUTO_FIELD", null, null, null, null));
        var auto = field("AUTO_FIELD");
        auto.setVisibleWhen(" false ");
        config.setFields(List.of(field("CRITERIA_BASIS"), auto));
        config.setLabelByFieldKey(Map.of("AUTO_FIELD", "Ô tự suy"));

        var contract = doc("CONTRACT", Map.of());
        assertThatThrownBy(() -> service.validate(config, contract))
                .isInstanceOf(ValidationException.class).hasMessageContaining("Ô tự suy");

        auto.setVisibleWhen("CRITERIA_BASIS = 'STANDARD'");
        assertThatCode(() -> service.validate(config, doc("CONTRACT", Map.of()))).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("MSG_KEY có khoảng trắng là câu nguyên văn, {0} = nhãn trường; khoá i18n giữ hành vi cũ")
    void literalMsgKeyIsUsedAsSentence() {
        var config = config(rule("REQUIRED", "CRITERIA_BASIS", null, null, null, "Vui lòng nhập {0} trước."));

        var noType = doc(null, Map.of());
        assertThatThrownBy(() -> service.validate(config, noType))
                .isInstanceOf(ValidationException.class)
                .hasMessage("Vui lòng nhập Chỉ số chất lượng theo trước.");

        var unknownKey = config(rule("REQUIRED", "CRITERIA_BASIS", null, null, null, "validation.required"));
        var noTypeAgain = doc(null, Map.of());
        assertThatThrownBy(() -> service.validate(unknownKey, noTypeAgain))
                .isInstanceOf(ValidationException.class).hasMessageContaining("Chỉ số chất lượng theo");
    }

    // ==== (a) luật không nhắc STEP: hành vi không đổi ====

    @Test
    @DisplayName("luật không có APPLY_WHEN áp dụng ở cả Lưu lẫn Gửi duyệt")
    void ruleWithoutApplyWhenAppliesAtBothSteps() {
        var config = config(rule("REQUIRED", "CRITERIA_BASIS", null, null, null, null));
        var empty = doc(null, Map.of());

        assertThatThrownBy(() -> service.validate(config, empty)).isInstanceOf(ValidationException.class)
                .hasMessageContaining("Chỉ số chất lượng theo");
        assertThatThrownBy(() -> service.validateForSubmit(config, empty)).isInstanceOf(ValidationException.class)
                .hasMessageContaining("Chỉ số chất lượng theo");
    }

    @Test
    @DisplayName("APPLY_WHEN cũ (FIELD = 'giá trị', không nhắc STEP) áp dụng như trước ở cả hai bước")
    void legacyApplyWhenBehavesTheSameAtBothSteps() {
        var config = config(rule("REQUIRED", "UNIT", null, null, "CRITERIA_BASIS = 'STANDARD'", null));
        config.setFields(List.of(field("CRITERIA_BASIS"), field("UNIT")));

        var standard = doc("STANDARD", Map.of());
        assertThatThrownBy(() -> service.validate(config, standard))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> service.validateForSubmit(config, standard))
                .isInstanceOf(ValidationException.class);
        assertThatCode(() -> service.validate(config, doc("CONTRACT", Map.of()))).doesNotThrowAnyException();
        assertThatCode(() -> service.validateForSubmit(config, doc("CONTRACT", Map.of()))).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("luật trên cột lưới có APPLY_WHEN cũ vẫn luôn áp dụng (không nhắc STEP): giữ nguyên hành vi cũ")
    void legacyGridRuleWithApplyWhenStillAlwaysApplies() {
        var config = config(rule("REQUIRED", "CRITERIA_VALUE", "CRITERIA", null, "CRITERIA_BASIS = 'STANDARD'", null));
        var blank = doc("CONTRACT", grids(List.of(row("QUALITY_CRITERIA_ID", "1", "CRITERIA_VALUE", "")), List.of(),
                List.of()));

        assertThatThrownBy(() -> service.validate(config, blank)).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> service.validateForSubmit(config, blank)).isInstanceOf(ValidationException.class);
    }

    @Test
    @DisplayName("validate() hai tham số là bước Lưu: STEP = 'SAVE'")
    void twoArgValidateIsTheSaveStep() {
        var config = config(rule("REQUIRED", "CRITERIA_BASIS", null, null, "STEP = 'SAVE'", null));

        assertThatThrownBy(() -> service.validate(config, doc(null, Map.of()))).isInstanceOf(ValidationException.class);
        assertThatCode(() -> service.validateForSubmit(config, doc(null, Map.of()))).doesNotThrowAnyException();
    }

    // ==== (b) submit-only không chặn Lưu nháp ====

    @Test
    @DisplayName("Quy chuẩn thiếu Kết quả thực tế: Lưu nháp vẫn qua")
    void standardWithBlankResultsCanBeSaved() {
        var draft = doc("STANDARD", grids(
                List.of(row("QUALITY_CRITERIA_ID", "1", "CRITERIA_VALUE", ""), row("QUALITY_CRITERIA_ID", "2")),
                List.of(), List.of()));

        assertThatCode(() -> service.validate(pkncl(), draft)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Hợp đồng chưa có chỉ tiêu nào hoặc dòng thiếu cột: Lưu nháp vẫn qua")
    void contractWithoutOrWithIncompleteRowsCanBeSaved() {
        assertThatCode(() -> service.validate(pkncl(), doc("CONTRACT", grids(List.of(), List.of(), List.of()))))
                .doesNotThrowAnyException();
        assertThatCode(() -> service.validate(pkncl(), doc("CONTRACT", grids(List.of(),
                List.of(row("CRITERIA_NAME", "Màu sắc")), List.of())))).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("STEP lấy từ nơi gọi, không lấy từ dữ liệu form: ô attrs tên STEP không đổi kết quả")
    void formValueNamedStepCannotChangeTheStep() {
        var draftClaimingSubmit = doc("STANDARD", grids(List.of(row("QUALITY_CRITERIA_ID", "1")), List.of(), List.of()));
        draftClaimingSubmit.getAttrs().put("STEP", "SUBMIT");
        assertThatCode(() -> service.validate(pkncl(), draftClaimingSubmit)).doesNotThrowAnyException();

        var submitClaimingSave = doc("STANDARD", grids(List.of(row("QUALITY_CRITERIA_ID", "1")), List.of(), List.of()));
        submitClaimingSave.getAttrs().put("STEP", "SAVE");
        var config = pkncl();
        assertThatThrownBy(() -> service.validateForSubmit(config, submitClaimingSave))
                .isInstanceOf(ValidationException.class).hasMessage(TEXT_STANDARD);
    }

    // ==== (c) submit-only chặn khi gửi duyệt, đúng chữ MD ====

    @Test
    @DisplayName("Quy chuẩn: còn chỉ tiêu chưa nhập Kết quả thực tế ⇒ chặn gửi duyệt đúng chữ MD")
    void standardMissingResultBlocksSubmitWithMdMessage() {
        var doc = doc("STANDARD", grids(
                List.of(row("QUALITY_CRITERIA_ID", "1", "CRITERIA_VALUE", "12"),
                        row("QUALITY_CRITERIA_ID", "2", "CRITERIA_VALUE", "  ")),
                List.of(), List.of()));
        var config = pkncl();

        assertThatThrownBy(() -> service.validateForSubmit(config, doc))
                .isInstanceOf(ValidationException.class).hasMessage(TEXT_STANDARD);
    }

    @Test
    @DisplayName("Quy chuẩn: dòng thiếu hẳn khoá CRITERIA_VALUE cũng bị chặn")
    void standardRowWithoutResultKeyBlocksSubmit() {
        var doc = doc("STANDARD", grids(List.of(row("QUALITY_CRITERIA_ID", "1")), List.of(), List.of()));
        var config = pkncl();

        assertThatThrownBy(() -> service.validateForSubmit(config, doc))
                .isInstanceOf(ValidationException.class).hasMessage(TEXT_STANDARD);
    }

    @Test
    @DisplayName("Quy chuẩn: nhập đủ Kết quả thực tế mọi chỉ tiêu ⇒ gửi duyệt qua")
    void standardWithAllResultsPassesSubmit() {
        var doc = doc("STANDARD", grids(
                List.of(row("QUALITY_CRITERIA_ID", "1", "CRITERIA_VALUE", "12"),
                        row("QUALITY_CRITERIA_ID", "2", "CRITERIA_VALUE", "Đạt")),
                List.of(), List.of()));

        assertThatCode(() -> service.validateForSubmit(pkncl(), doc)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Hợp đồng: chưa có chỉ tiêu nào ở cả hai khung ⇒ chặn gửi duyệt đúng chữ MD")
    void contractWithoutAnyCriterionBlocksSubmitWithMdMessage() {
        var config = pkncl();
        var emptyFrames = doc("CONTRACT", grids(List.of(), List.of(), List.of()));
        assertThatThrownBy(() -> service.validateForSubmit(config, emptyFrames))
                .isInstanceOf(ValidationException.class).hasMessage(TEXT_MIN_ONE);
        // lưới không có mặt trong dữ liệu gửi lên cũng tính là 0 dòng
        var noGrids = doc("CONTRACT", Map.of());
        assertThatThrownBy(() -> service.validateForSubmit(config, noGrids))
                .isInstanceOf(ValidationException.class).hasMessage(TEXT_MIN_ONE);
    }

    @ParameterizedTest
    @ValueSource(strings = {"CRITERIA_SENSORY", "CRITERIA_TECH"})
    @DisplayName("Hợp đồng: tổng hai khung ≥ 1 — chỉ một khung có chỉ tiêu là đủ")
    void contractNeedsOneCriterionInEitherFrame(String frame) {
        var oneFrame = "CRITERIA_SENSORY".equals(frame)
                ? grids(List.of(), List.of(FULL_ROW), List.of())
                : grids(List.of(), List.of(), List.of(FULL_ROW));

        assertThatCode(() -> service.validateForSubmit(pkncl(), doc("CONTRACT", oneFrame))).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"CRITERIA_NAME", "CRITERIA_VALUE", "CRITERIA_RESULT"})
    @DisplayName("Hợp đồng: dòng đã nhập thiếu Chỉ tiêu / Kết quả / Đánh giá ⇒ chặn gửi duyệt đúng chữ MD, ở cả hai khung")
    void contractRowMissingAnyOfThreeColumnsBlocksSubmit(String missing) {
        Map<String, String> incomplete = new LinkedHashMap<>(FULL_ROW);
        incomplete.put(missing, "");

        var config = pkncl();
        var incompleteSensory = doc("CONTRACT", grids(List.of(), List.of(incomplete), List.of()));
        var incompleteTech = doc("CONTRACT", grids(List.of(), List.of(), List.of(FULL_ROW, incomplete)));
        assertThatThrownBy(() -> service.validateForSubmit(config, incompleteSensory))
                .isInstanceOf(ValidationException.class).hasMessage(TEXT_ROW);
        assertThatThrownBy(() -> service.validateForSubmit(config, incompleteTech))
                .isInstanceOf(ValidationException.class).hasMessage(TEXT_ROW);
    }

    @Test
    @DisplayName("Hợp đồng: mọi dòng đủ 3 cột ở cả hai khung ⇒ gửi duyệt qua")
    void contractWithCompleteRowsPassesSubmit() {
        assertThatCode(() -> service.validateForSubmit(pkncl(),
                doc("CONTRACT", grids(List.of(), List.of(FULL_ROW), List.of(FULL_ROW, FULL_ROW)))))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("bộ message thật có đủ ba khoá ở cả bản vi lẫn bản en, và bản vi đúng chữ MD")
    void messageBundleHasTheThreeKeys() {
        for (String[] pair : new String[][]{{MSG_STANDARD, TEXT_STANDARD}, {MSG_MIN_ONE, TEXT_MIN_ONE},
                {MSG_ROW, TEXT_ROW}}) {
            LocaleContextHolder.setLocale(Locale.forLanguageTag("vi"));
            assertThat(messages.getMessage(pair[0], "x")).isEqualTo(pair[1]);
            LocaleContextHolder.setLocale(Locale.ENGLISH);
            assertThat(messages.getMessage(pair[0], "x")).isNotEqualTo(pair[0]).isNotEqualTo(pair[1])
                    .endsWith("before submitting for approval.");
        }
    }

    // ==== (d) lưới: điều kiện lấy từ ô đầu form ====

    @Test
    @DisplayName("lưới: luật cột lưới chỉ áp khi ô đầu form khớp điều kiện — Hợp đồng không bị luật Quy chuẩn chặn")
    void gridRuleFollowsHeaderCondition() {
        // CRITERIA (Quy chuẩn) còn dòng trống nhưng phiếu đang ở Hợp đồng và đã đủ chỉ tiêu ⇒ qua
        var contract = doc("CONTRACT", grids(List.of(row("QUALITY_CRITERIA_ID", "1", "CRITERIA_VALUE", "")),
                List.of(FULL_ROW), List.of()));
        assertThatCode(() -> service.validateForSubmit(pkncl(), contract)).doesNotThrowAnyException();

        // khung Hợp đồng còn dòng thiếu nhưng phiếu đang ở Quy chuẩn đã đủ kết quả ⇒ qua
        var standard = doc("STANDARD", grids(List.of(row("QUALITY_CRITERIA_ID", "1", "CRITERIA_VALUE", "5")),
                List.of(row("CRITERIA_NAME", "Màu sắc")), List.of()));
        assertThatCode(() -> service.validateForSubmit(pkncl(), standard)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("lưới: chưa chọn Chỉ số chất lượng theo (phiếu cũ) ⇒ không luật submit-only nào áp dụng")
    void blankBasisAppliesNoSubmitOnlyRule() {
        var legacy = doc(null, grids(List.of(row("QUALITY_CRITERIA_ID", "1")), List.of(row("CRITERIA_NAME", "x")),
                List.of()));

        assertThatCode(() -> service.validateForSubmit(pkncl(), legacy)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("lưới: luật chỉ định gridKey không lẫn sang lưới khác có cùng khoá cột")
    void gridRuleStaysInsideItsOwnGrid() {
        // CRITERIA_VALUE có ở cả 3 lưới; luật của CRITERIA không được bắt dòng của khung cảm quan
        var config = config(rule("REQUIRED", "CRITERIA_VALUE", "CRITERIA", null, SUBMIT_STANDARD, MSG_STANDARD));
        var doc = doc("STANDARD", grids(List.of(row("QUALITY_CRITERIA_ID", "1", "CRITERIA_VALUE", "9")),
                List.of(row("CRITERIA_NAME", "x", "CRITERIA_VALUE", "")), List.of()));

        assertThatCode(() -> service.validateForSubmit(config, doc)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("điều kiện hỗ trợ đủ AND / OR / NOT / IN / != và khoá STEP không phân biệt hoa thường")
    void stepConditionUsesFullExpressionGrammar() {
        var block = doc("STANDARD", grids(List.of(row("QUALITY_CRITERIA_ID", "1")), List.of(), List.of()));
        for (String applyWhen : List.of(
                "step = 'SUBMIT' OR CRITERIA_BASIS = 'X'",
                "STEP IN ('SUBMIT', 'APPROVE') AND NOT CRITERIA_BASIS = 'CONTRACT'",
                "STEP != 'SAVE' AND CRITERIA_BASIS <> 'CONTRACT'",
                "(STEP = 'SUBMIT')")) {
            var config = config(rule("REQUIRED", "CRITERIA_VALUE", "CRITERIA", null, applyWhen, MSG_STANDARD));
            assertThatCode(() -> service.validate(config, block)).as("lưu: %s", applyWhen).doesNotThrowAnyException();
            assertThatThrownBy(() -> service.validateForSubmit(config, block)).as("gửi duyệt: %s", applyWhen)
                    .isInstanceOf(ValidationException.class);
        }
    }

    @Test
    @DisplayName("luật submit-only trên ô đầu form đang ẩn theo VISIBLE_WHEN vẫn không kiểm")
    void hiddenHeaderFieldIsStillSkipped() {
        var config = config(rule("REQUIRED", "UNIT", null, null, "STEP = 'SUBMIT'", null));
        var unit = field("UNIT");
        unit.setVisibleWhen("CRITERIA_BASIS = 'CONTRACT'"); // ẩn theo ĐIỀU KIỆN (FALSE luôn ẩn thì vẫn kiểm)
        config.setFields(List.of(field("CRITERIA_BASIS"), unit));

        assertThatCode(() -> service.validateForSubmit(config, doc("STANDARD", Map.of()))).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("biểu thức STEP hỏng ⇒ luật vẫn áp dụng (cùng chính sách APPLY_WHEN cũ: an toàn hơn bỏ qua)")
    void brokenStepExpressionStillApplies() {
        var config = config(rule("REQUIRED", "CRITERIA_BASIS", null, null, "STEP = 'SUBMIT' AND (", null));
        var blank = doc(null, Map.of());

        assertThatThrownBy(() -> service.validate(config, blank)).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> service.validateForSubmit(config, blank))
                .isInstanceOf(ValidationException.class);
    }

    // ==== EXPR cộng nhiều hàm ====

    @Test
    @DisplayName("EXPR: tổng hai ROW_COUNT so ngưỡng; thông báo mặc định nêu cả hai bảng")
    void exprSumOfTwoRowCountsDefaultMessage() {
        var config = config(rule("EXPR", "CRITERIA_BASIS", null,
                "ROW_COUNT(CRITERIA_SENSORY) + ROW_COUNT(CRITERIA_TECH) >= 1", null, null));
        var emptyFrames = doc("CONTRACT", grids(List.of(), List.of(), List.of()));

        assertThatThrownBy(() -> service.validate(config, emptyFrames))
                .isInstanceOf(ValidationException.class)
                .hasMessage("Số dòng của bảng Chỉ tiêu cảm quan + số dòng của bảng Chỉ tiêu kỹ thuật "
                        + "phải lớn hơn hoặc bằng 1 (hiện là 0)");
        assertThatCode(() -> service.validate(config,
                doc("CONTRACT", grids(List.of(), List.of(FULL_ROW), List.of())))).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("EXPR: cộng SUM + SUM và hàm lạ trong tổng thì bỏ qua luật như trước")
    void exprSumOfSumsAndUnknownTermIgnored() {
        var sums = config(rule("EXPR", "CRITERIA_BASIS", null, "SUM(A.QTY) + SUM(B.QTY) <= 5", null, null));
        var data = Map.of("A", List.of(row("QTY", "2")), "B", List.of(row("QTY", "4")));
        var sumsDoc = doc("X", data);
        assertThatThrownBy(() -> service.validate(sums, sumsDoc)).isInstanceOf(ValidationException.class)
                .hasMessageContaining("phải nhỏ hơn hoặc bằng 5 (hiện là 6)");

        var unknown = config(rule("EXPR", "CRITERIA_BASIS", null, "FOO(A.QTY) + ROW_COUNT(A) <= 0", null, null));
        assertThatCode(() -> service.validate(unknown, doc("X", data))).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("EXPR một hàm so ngưỡng giữ nguyên kết quả và thông báo cũ")
    void exprSingleAggregateUnchanged() {
        var config = config(rule("EXPR", "CRITERIA_BASIS", null, "ROW_COUNT(CRITERIA_SENSORY) >= 1", null, null));
        var emptyFrames = doc("CONTRACT", grids(List.of(), List.of(), List.of()));

        assertThatThrownBy(() -> service.validate(config, emptyFrames))
                .isInstanceOf(ValidationException.class)
                .hasMessage("Số dòng của bảng Chỉ tiêu cảm quan phải lớn hơn hoặc bằng 1 (hiện là 0)");
    }

    private static DocTypeFieldConfigDto field(String key) {
        var field = new DocTypeFieldConfigDto();
        field.setFieldKey(key);
        return field;
    }
}
