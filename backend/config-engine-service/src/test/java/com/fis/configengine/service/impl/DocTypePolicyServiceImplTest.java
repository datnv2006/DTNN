package com.fis.configengine.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.configengine.dto.DocFieldRuleConfigDto;
import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.service.DocTypeConfigService;
import com.fis.configengine.service.DocTypePolicyService;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class DocTypePolicyServiceImplTest {
    @Test void readOnlyAndPreviewFieldsAreConfiguredForAnyDocumentCode() {
        var configs = mock(DocTypeConfigService.class);
        var config = new DocTypeConfigDto();
        var rule = new DocFieldRuleConfigDto();
        rule.setRuleKind("ACTION_POLICY");
        rule.setRuleParam("{\"readOnlyRecord\":true,\"previewFields\":[\" REPORT_CONTENT \",\"REPORT_CONTENT\"],\"listApprovalStatuses\":[\"DaDuyet\"]}");
        config.setRules(List.of(rule));
        when(configs.fetch("CUSTOM")).thenReturn(config);
        var policy = new DocTypePolicyServiceImpl(configs, new ObjectMapper(), mock(MessageHelper.class), TestExecConfig.seeded());
        assertThat(policy.readOnlyRecord("CUSTOM")).isTrue();
        assertThat(policy.previewFields("CUSTOM")).containsExactly("REPORT_CONTENT");
        assertThat(policy.allowEditOnReject("CUSTOM")).isFalse();
        config.setRules(List.of());
        assertThat(policy.readOnlyRecord("CUSTOM")).isFalse();
        assertThat(policy.previewFields("CUSTOM")).isEmpty();
    }
    @Test void anyDocumentCodeUsesEditableConfiguration() {
        var configs = mock(DocTypeConfigService.class);
        var config = new DocTypeConfigDto();
        var rule = new DocFieldRuleConfigDto();
        rule.setRuleKind("ACTION_POLICY");
        rule.setRuleParam("{\"editRejected\":true,\"cancelPending\":false}");
        config.setRules(List.of(rule));
        when(configs.fetch("CUSTOM")).thenReturn(config);
        var policy = new DocTypePolicyServiceImpl(configs, new ObjectMapper(), mock(MessageHelper.class), TestExecConfig.seeded());
        assertThat(policy.allowEditOnReject("CUSTOM")).isTrue();
        assertThat(policy.allowCancelWhilePending("CUSTOM")).isFalse();
        config.setRules(List.of());
        assertThat(policy.allowEditOnReject("CUSTOM")).isFalse();
        assertThat(policy.allowCancelWhilePending("CUSTOM")).isTrue();
        config.setRules(List.of(rule)); rule.setRuleParam("invalid");
        assertThatThrownBy(() -> policy.allowCancelWhilePending("CUSTOM")).isInstanceOf(ValidationException.class);
    }

    private static DocFieldRuleConfigDto rule(String json, String applyWhen) {
        var rule = new DocFieldRuleConfigDto();
        rule.setRuleKind("ACTION_POLICY");
        rule.setRuleParam(json);
        rule.setApplyWhen(applyWhen);
        return rule;
    }

    private DocTypePolicyServiceImpl policyOf(DocFieldRuleConfigDto... rules) {
        var configs = mock(DocTypeConfigService.class);
        var config = new DocTypeConfigDto();
        config.setCode("CUSTOM");
        config.setRules(List.of(rules));
        when(configs.fetch("CUSTOM")).thenReturn(config);
        return new DocTypePolicyServiceImpl(configs, new ObjectMapper(), mock(MessageHelper.class), TestExecConfig.seeded());
    }

    @Test void approvalMethodsAreParsedNormalizedAndKeepConfiguredOrder() {
        var policy = policyOf(rule("{\"approvalMethods\":[\" remote \",\"SIM\",\"USB\",\"EXTERNAL\"],\"defaultApprovalMethod\":\"sim\"}", null));
        var config = policy.approvalMethodConfig("CUSTOM", java.util.Map.of());
        assertThat(config.methods()).containsExactly("REMOTE", "SIM", "USB", "EXTERNAL");
        assertThat(config.defaultMethod()).isEqualTo("SIM");
    }

    @Test void approvalMethodsAbsentMeansUnsetAndOtherKeysStillWork() {
        var policy = policyOf(rule("{\"editRejected\":true}", null));
        assertThat(policy.approvalMethodConfig("CUSTOM", java.util.Map.of()).methods()).isNull();
        assertThat(policy.allowEditOnReject("CUSTOM")).isTrue();
        assertThat(policy.approvalMethodConfig(" ", java.util.Map.of()).methods()).isNull();
    }

    @Test void approvalMethodsHonourApplyWhenAndLaterRuleOverrides() {
        var policy = policyOf(rule("{\"approvalMethods\":[\"SIM\"]}", null),
                rule("{\"approvalMethods\":[\"REMOTE\"],\"defaultApprovalMethod\":\"REMOTE\"}", "DIRECTION='IMPORT'"));
        assertThat(policy.approvalMethodConfig("CUSTOM", java.util.Map.of("DIRECTION", "IMPORT")).methods())
                .containsExactly("REMOTE");
        assertThat(policy.approvalMethodConfig("CUSTOM", java.util.Map.of("DIRECTION", "EXPORT")).methods())
                .containsExactly("SIM");
    }

    @Test void approvalMethodsApplyWhenCanTestADynamicFieldOfTheDocument() {
        var configs = mock(DocTypeConfigService.class);
        var config = new DocTypeConfigDto();
        config.setRules(List.of(rule("{\"approvalMethods\":[\"SIM\"]}", null),
                rule("{\"approvalMethods\":[\"REMOTE\"]}", "LOAI_HANG='VT'")));
        var policy = new DocTypePolicyServiceImpl(configs, new ObjectMapper(), mock(MessageHelper.class), TestExecConfig.seeded());
        // ngữ cảnh đầy đủ = cột đầu + trường động (DocConfiguredAccessService.context(header, workflow.getAttrs(header)))
        assertThat(policy.approvalMethodConfig(config, java.util.Map.of("DIRECTION", "IMPORT", "LOAI_HANG", "VT")).methods())
                .containsExactly("REMOTE");
        assertThat(policy.approvalMethodConfig(config, java.util.Map.of("DIRECTION", "IMPORT", "LOAI_HANG", "LT")).methods())
                .containsExactly("SIM");
        // thiếu trường động trong ngữ cảnh ⇒ luật theo trường đó không khớp (đúng lỗi review P1-M3 nếu không truyền attrs)
        assertThat(policy.approvalMethodConfig(config, java.util.Map.of("DIRECTION", "IMPORT")).methods())
                .containsExactly("SIM");
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"{\"approvalMethods\":[\"FAX\"]}",
            "{\"approvalMethods\":[\"SIM\",\"sim\"]}", "{\"approvalMethods\":[null]}",
            "{\"approvalMethods\":[\"SIM\"],\"defaultApprovalMethod\":\"REMOTE\"}"})
    void invalidApprovalMethodsFailAsInvalidPolicy(String json) {
        var policy = policyOf(rule(json, null));
        assertThatThrownBy(() -> policy.approvalMethodConfig("CUSTOM", java.util.Map.of()))
                .isInstanceOf(ValidationException.class);
    }

    // ==== Khoá ACTION_POLICY thay cho hằng mã (bo-hard-code 30/10) ====

    private static com.fis.configengine.entity.DocHeader header(String docType, String direction, String processKey) {
        return com.fis.configengine.entity.DocHeader.builder().docTypeCode(docType).direction(direction)
                .processKey(processKey).build();
    }

    @Test void externalStaysPendingFollowsTheRuleAndTheProcessKeyOfTheDocument() {
        var policy = policyOf(rule("{\"externalStaysPending\":true}",
                "PROCESS_KEY IN ('NHAP_VT_DCNB','NHAP_VT_DTHAU','NHAP_VT_KHAC')"));
        assertThat(policy.externalStaysPending(header("CUSTOM", "IMPORT", "NHAP_VT_DTHAU"))).isTrue();
        assertThat(policy.externalStaysPending(header("CUSTOM", "IMPORT", "NHAP_LTM_DTHAU"))).isFalse();
        assertThat(policy.externalStaysPending(header("CUSTOM", "IMPORT", null))).isFalse();
    }

    @Test void flagsAreOffWhenTheDocTypeDeclaresNoRule() {
        var policy = policyOf(rule("{\"editRejected\":true}", null));
        assertThat(policy.externalStaysPending(header("CUSTOM", "IMPORT", "NHAP_VT_DTHAU"))).isFalse();
        assertThat(policy.listDateFilterByDay("CUSTOM", java.util.Map.of())).isFalse();
        assertThat(policy.pinExempt(header("CUSTOM", "EXPORT", null))).isFalse();
        assertThat(policy.serialDownload("CUSTOM", java.util.Map.of())).isFalse();
        assertThat(policy.headerKindInTemplate("CUSTOM", java.util.Map.of())).isFalse();
        assertThat(policy.derivedRefDocTypes(new DocTypeConfigDto(), java.util.Map.of())).isEmpty();
    }

    @Test void clearHiddenOnSaveIsOffByDefaultAndReadFromTheRule() {
        assertThat(policyOf(rule("{\"readOnlyRecord\":true}", null)).clearHiddenOnSave("CUSTOM")).isFalse();
        assertThat(policyOf(rule("{\"clearHiddenOnSave\":true}", null)).clearHiddenOnSave("CUSTOM")).isTrue();
    }

    @Test void externalDocNoIsOffByDefaultAndReadFromTheRule() {
        assertThat(policyOf(rule("{\"readOnlyRecord\":true}", null)).externalDocNo("CUSTOM")).isFalse();
        assertThat(policyOf(rule("{\"externalDocNo\":true}", null)).externalDocNo("CUSTOM")).isTrue();
    }

    @Test void pinExemptOnlyForTheDirectionTheRuleNames() {
        var policy = policyOf(rule("{\"pinExempt\":true}", "DIRECTION = 'EXPORT'"));
        assertThat(policy.pinExempt(header("CUSTOM", "EXPORT", null))).isTrue();
        assertThat(policy.pinExempt(header("CUSTOM", "IMPORT", null))).isFalse();
    }

    @Test void listDateFilterAndSerialDownloadAndHeaderKindAreReadFromTheRule() {
        var policy = policyOf(rule("{\"listDateFilterByDay\":true,\"serialDownload\":true,\"headerKindInTemplate\":true}", null));
        assertThat(policy.listDateFilterByDay("CUSTOM", java.util.Map.of())).isTrue();
        assertThat(policy.serialDownload("CUSTOM", java.util.Map.of())).isTrue();
        assertThat(policy.headerKindInTemplate("CUSTOM", java.util.Map.of())).isTrue();
        assertThat(policy.listDateFilterByDay(" ", java.util.Map.of())).isFalse();
    }

    @Test void derivedRefDocTypesAreReadAndALaterRuleOverridesAnEarlierOne() {
        var configs = mock(DocTypeConfigService.class);
        var config = new DocTypeConfigDto();
        config.setRules(List.of(rule("{\"derivedRefDocTypes\":{\"SAMPLING_MINUTES_NO\":[\"BBLM\",\"BBLM_VT\"]}}", null)));
        var policy = new DocTypePolicyServiceImpl(configs, new ObjectMapper(), mock(MessageHelper.class), TestExecConfig.seeded());
        assertThat(policy.derivedRefDocTypes(config, java.util.Map.of())).containsEntry("SAMPLING_MINUTES_NO", List.of("BBLM", "BBLM_VT"));
        config.setRules(List.of(rule("{\"derivedRefDocTypes\":{\"SAMPLING_MINUTES_NO\":[\"BBLM\"]}}", null),
                rule("{\"derivedRefDocTypes\":{\"SAMPLING_MINUTES_NO\":[\"X\"]}}", null)));
        assertThat(policy.derivedRefDocTypes(config, java.util.Map.of())).containsEntry("SAMPLING_MINUTES_NO", List.of("X"));
    }

    @Test void frontendOnlyKeysAreAcceptedAndUnknownKeysAreIgnored() {
        var policy = policyOf(rule("{\"bulkDelete\":true,\"statusTabs\":true,\"qtyUnitByCategory\":true,\"abstractMaxChars\":500,"
                + "\"hideFirstSectionTitle\":true,\"gridSourceSuggest\":true,\"listFieldAlias\":{\"DOC_DATE\":\"EXPORT_END_DATE\"},"
                + "\"emptyGridMessages\":{\"GOODS\":\"Chưa khai báo hàng hóa.\"},\"serialDownload\":true,"
                + "\"hideUntilTurn\":true,\"listFilterPlaceholders\":true,\"listSelectedDeleteText\":true,"
                + "\"exportFileWithoutDate\":true,\"listPlainValueKeys\":[\"CONTRACT_NO\"],\"listStatusFromAppStatus\":true,"
                + "\"previewButtonLabel\":\"Xem văn bản\",\"closeButtonLabel\":\"Đóng\",\"viewLocationPath\":true,\"emptyGridMessagesView\":{\"GOODS\":\"Chưa có dữ liệu.\"},"
                + "\"emptyGridMessagesNoData\":{\"GOODS\":\"Chưa có dữ liệu cho {X}\"},\"deleteInEdit\":true,\"nextStep\":true,\"clearRowsOnChange\":{\"KIND\":[\"GOODS\"]},"
                + "\"exportNumericCells\":true,\"exportHeaderLabels\":true}", null));
        assertThat(policy.serialDownload("CUSTOM", java.util.Map.of())).isTrue();
        var unknown = policyOf(rule("{\"noSuchKey\":true}", null));
        assertThat(unknown.allowCancelWhilePending("CUSTOM")).isTrue();
    }

    // ==== D-8 (tester lần 6, 03/11): khoá lạ ở runtime bỏ qua, không làm hỏng mọi thao tác của loại chứng từ ====

    @Test void unknownKeysAreIgnoredAndKnownKeysOfTheSameRuleStillApply() {
        // nguyên văn DOC_FIELD_RULE 7316 (NHVK) — confirmOnChange BE chưa biết
        var policy = policyOf(rule("{\"editRejected\":false,\"cancelPending\":true,"
                + "\"clearRowsOnChange\":{\"SERIAL_TYPE\":[\"SERIAL\",\"SERIAL_LOT\",\"SERIAL_PART\"]},"
                + "\"confirmOnChange\":{\"SERIAL_TYPE\":[\"SERIAL\",\"SERIAL_LOT\",\"SERIAL_PART\"]}}", null));
        assertThat(policy.allowEditOnReject("CUSTOM")).isFalse();
        assertThat(policy.allowCancelWhilePending("CUSTOM")).isTrue();
        var mixed = policyOf(rule("{\"editRejected\":true,\"futureFlag\":{\"a\":[1]}}", null));
        assertThat(mixed.allowEditOnReject("CUSTOM")).isTrue();
    }

    @Test void anUnknownKeyNeverLoosensAnyFlag() {
        // khoá lạ mang tên gần giống cờ nới quyền ⇒ không có tác dụng: mọi cờ giữ mặc định
        var policy = policyOf(rule("{\"pinExemptAll\":true,\"editRejectedAlways\":true,\"readOnly\":false,"
                + "\"approvalMethod\":[\"EXTERNAL\"]}", null));
        var exportHeader = header("CUSTOM", "EXPORT", null);
        assertThat(policy.pinExempt(exportHeader)).isFalse();
        assertThat(policy.allowEditOnReject("CUSTOM")).isFalse();
        assertThat(policy.allowCancelWhilePending("CUSTOM")).isTrue();
        assertThat(policy.readOnlyRecord("CUSTOM")).isFalse();
        assertThat(policy.externalStaysPending(exportHeader)).isFalse();
        assertThat(policy.approvalMethodConfig("CUSTOM", java.util.Map.of()).methods()).isNull();
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"{\"ReadOnlyRecord\":true}", "{\"PINEXEMPT\":true}",
            "{\"editrejected\":true}", "{\"editRejected\":\"abc\"}", "{\"previewFields\":{\"a\":1}}",
            "{\"approvalMethods\":\"SIM\"}", "[]", "\"x\"", "null", ""})
    void knownKeysWithWrongCaseOrTypeAndNonObjectJsonStillFail(String json) {
        var policy = policyOf(rule(json, null));
        assertThatThrownBy(() -> policy.allowCancelWhilePending("CUSTOM")).isInstanceOf(ValidationException.class);
    }

    @Test void unknownKeyIsLoggedOncePerDocTypeAndKeyWithoutTheValue() {
        var logger = (ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger(ActionPolicyKeyGuard.class);
        var appender = new ch.qos.logback.core.read.ListAppender<ch.qos.logback.classic.spi.ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        try {
            var policy = policyOf(rule("{\"confirmOnChange\":{\"SECRET_VALUE\":[\"x\"]}}", null));
            policy.allowCancelWhilePending("CUSTOM");
            policy.allowCancelWhilePending("CUSTOM");
            policy.allowEditOnReject("CUSTOM");
            var warns = appender.list.stream().filter(e -> e.getLevel() == ch.qos.logback.classic.Level.WARN).toList();
            assertThat(warns).hasSize(1);
            assertThat(warns.get(0).getFormattedMessage()).contains("'CUSTOM'", "'confirmOnChange'")
                    .doesNotContain("SECRET_VALUE");
        } finally {
            logger.detachAppender(appender);
        }
    }

    @Test void loggedNamesCannotInjectLogLines() {
        assertThat(ActionPolicyKeyGuard.clean("a\r\nFAKE log")).isEqualTo("a??FAKE?log");
        assertThat(ActionPolicyKeyGuard.clean(null)).isEmpty();
        assertThat(ActionPolicyKeyGuard.clean("x".repeat(100))).hasSize(64);
    }

    @Test void readOnlyRecordStillAppliesOutsideAnEditingScreenRequest() {
        var configs = mock(DocTypeConfigService.class);
        var config = new DocTypeConfigDto();
        config.setRules(List.of(rule("{\"readOnlyRecord\":true}", null)));
        when(configs.fetch("CUSTOM")).thenReturn(config);
        var exec = new TestExecConfig().set("doc-policy.editing-screens", "SCREEN_A, SCREEN_B");
        var policy = new DocTypePolicyServiceImpl(configs, new ObjectMapper(), mock(MessageHelper.class), exec);
        // ngoài request HTTP ⇒ không phải màn soạn văn bản ⇒ vẫn chỉ đọc
        assertThat(policy.readOnlyRecord("CUSTOM")).isTrue();
    }

    // ==== M2 / M4 / M7 / L3 (rà soát 30/10) ====

    @Test void brokenApplyWhenNeverMatchesSoAMistypedRuleCannotLoosenPinExempt() {
        var policy = policyOf(rule("{\"pinExempt\":true}", "DIRECTION = 'EXPORT"));
        assertThat(policy.pinExempt(header("CUSTOM", "EXPORT", null))).isFalse();
        var good = policyOf(rule("{\"pinExempt\":true}", "DIRECTION = 'EXPORT'"));
        assertThat(good.pinExempt(header("CUSTOM", "EXPORT", null))).isTrue();
    }

    @Test void readOnlyFlagsGetTheRealContextSoApplyWhenCanMatch() {
        var policy = policyOf(rule("{\"listDateFilterByDay\":true,\"serialDownload\":true,\"headerKindInTemplate\":true}",
                "DIRECTION = 'EXPORT' AND PROCESS_KEY LIKE 'XUAT_%'"));
        var export = java.util.Map.of("DIRECTION", "EXPORT", "PROCESS_KEY", "XUAT_LTM_DTHAU");
        assertThat(policy.listDateFilterByDay("CUSTOM", export)).isTrue();
        assertThat(policy.serialDownload("CUSTOM", export)).isTrue();
        assertThat(policy.headerKindInTemplate("CUSTOM", export)).isTrue();
        assertThat(policy.listDateFilterByDay("CUSTOM", java.util.Map.of("DIRECTION", "IMPORT"))).isFalse();
        assertThat(policy.listDateFilterByDay("CUSTOM", java.util.Map.of())).isFalse();
    }

    @Test void readPathsFallBackToTheDefaultWhenTheDocTypeOrItsJsonIsBroken() {
        var configs = mock(DocTypeConfigService.class);
        when(configs.fetch("GONE")).thenThrow(new ValidationException("docType.notFound"));
        var policy = new DocTypePolicyServiceImpl(configs, new ObjectMapper(), mock(MessageHelper.class), TestExecConfig.seeded());
        assertThat(policy.listDateFilterByDay("GONE", java.util.Map.of())).isFalse();
        assertThat(policy.serialDownload("GONE", null)).isFalse();
        assertThat(policy.previewFields("GONE")).isEmpty();
        var broken = policyOf(rule("not json", null));
        assertThat(broken.headerKindInTemplate("CUSTOM", java.util.Map.of())).isFalse();
        assertThat(broken.derivedRefDocTypes(new DocTypeConfigDto() {{ setRules(List.of(rule("not json", null))); }},
                java.util.Map.of())).isEmpty();
    }

    @Test void writePathsStillFailOnBrokenPolicy() {
        var broken = policyOf(rule("not json", null));
        assertThatThrownBy(() -> broken.allowCancelWhilePending("CUSTOM")).isInstanceOf(ValidationException.class);
        var customHeader = header("CUSTOM", "EXPORT", null);
        assertThatThrownBy(() -> broken.pinExempt(customHeader)).isInstanceOf(ValidationException.class);
    }

    @Test void exportPolicyIsOffByDefaultAndReadsTheTwoFlagsAndPlainKeys() {
        var config = new DocTypeConfigDto();
        config.setRules(List.of(rule("{\"editRejected\":false}", null)));
        var policy = policyOf();
        assertThat(policy.exportPolicy(config, null)).isEqualTo(DocTypePolicyService.ExportPolicy.OFF);
        assertThat(policy.exportPolicy(null, null)).isEqualTo(DocTypePolicyService.ExportPolicy.OFF);

        config.setRules(List.of(rule("{\"exportNumericCells\":true,\"listPlainValueKeys\":[\" contract_no \",\"\",5]}", null),
                rule("{\"exportHeaderLabels\":true}", null)));
        var on = policy.exportPolicy(config, java.util.Map.of());
        assertThat(on.numericCells()).isTrue();
        assertThat(on.headerLabels()).isTrue();
        assertThat(on.plainKeys()).containsExactlyInAnyOrder("CONTRACT_NO", "5");
    }

    @Test void exportPolicyFallsBackToOffWhenTheRuleJsonIsBroken() {
        var config = new DocTypeConfigDto();
        config.setRules(List.of(rule("not json", null)));
        assertThat(policyOf().exportPolicy(config, java.util.Map.of())).isEqualTo(DocTypePolicyService.ExportPolicy.OFF);
    }

    @Test void documentTypeCodeIsTrimmedBeforeTheLookup() {
        var configs = mock(DocTypeConfigService.class);
        var config = new DocTypeConfigDto();
        config.setRules(List.of(rule("{\"headerKindInTemplate\":true}", null)));
        when(configs.fetch("BBLM")).thenReturn(config);
        var policy = new DocTypePolicyServiceImpl(configs, new ObjectMapper(), mock(MessageHelper.class), TestExecConfig.seeded());
        assertThat(policy.headerKindInTemplate(" BBLM ", java.util.Map.of())).isTrue();
        assertThat(policy.headerKindInTemplate("PNK", java.util.Map.of())).isFalse();
    }
}
