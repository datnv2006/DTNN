package com.fis.category.service.impl;

import com.fis.category.dto.DocFieldRuleDto;
import com.fis.category.dto.DocTemplateFieldDto;
import com.fis.category.dto.DocTypeDto;
import com.fis.category.dto.DocTypeFieldDto;
import com.fis.category.dto.DocTypeFieldParamDto;
import com.fis.category.dto.DocTypeGridDto;
import com.fis.category.dto.DocTypeGridParamDto;
import com.fis.category.dto.DocTypeListColDto;
import com.fis.category.dto.DocTypeLookupDto;
import com.fis.category.dto.DocTypeLookupMapDto;
import com.fis.category.dto.DocTypeSectionDto;
import com.business.common.constants.DocContextKeys;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Kiểm tra tham chiếu chéo của cấu hình chứng từ (cau-hinh-chung-tu.md §5). DB không có FOREIGN KEY nên
 * đây là chốt chặn duy nhất: mỗi luật có một ca hợp lệ và một ca vi phạm.
 */
@ExtendWith(MockitoExtension.class)
class DocTypeConfigValidatorTest {

    @Mock
    private MessageHelper messageHelper;

    @Mock
    private com.business.common.repository.ApDomainRepository domains;
    private DocTypeConfigValidator validator;

    @Test
    void acceptsConfiguredAccessAndActionPolicies() {
        var dto = new DocTypeDto();
        dto.setRules(List.of(DocFieldRuleDto.builder().fieldKey("AREA").ruleKind("ACCESS_SCOPE")
                .ruleParam("{\"readSource\":\"CUSTOM_READ\",\"writeSource\":\"CUSTOM_WRITE\"}").build(),
                DocFieldRuleDto.builder().fieldKey("DOC_NO").ruleKind("ACTION_POLICY")
                        .ruleParam("{\"cancelPending\":false,\"editRejected\":true}").build()));
        assertThatCode(() -> validator.validate(dto)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"invalid", "{}", "{\"readSource\":\"X\"}",
            "{\"readSource\":\"X\",\"writeSource\":\"Y\",\"contextFor\":[\"AREA\"]}"})
    void rejectsMalformedOrIncompleteAccessPolicy(String json) {
        var dto = new DocTypeDto();
        dto.setRules(List.of(DocFieldRuleDto.builder().fieldKey("AREA").ruleKind("ACCESS_SCOPE").ruleParam(json).build()));
        assertThatThrownBy(() -> validator.validate(dto)).isInstanceOf(ValidationException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"QUALITY_POLICY", "SIGNER_ROLE"})
    void jsonObjectRules_acceptObject_rejectBrokenEmptyOrNonObject(String kind) {
        var ok = new DocTypeDto();
        ok.setRules(List.of(DocFieldRuleDto.builder().fieldKey("F").ruleKind(kind).ruleParam("{\"kind\":\"HANDOVER\"}").build()));
        assertThatCode(() -> validator.validate(ok)).doesNotThrowAnyException();
        for (String bad : new String[] {"{\"kind\":", "", "[]", "\"x\"", "12"}) {
            var dto = new DocTypeDto();
            dto.setRules(List.of(DocFieldRuleDto.builder().fieldKey("F").ruleKind(kind).ruleParam(bad).build()));
            assertThatThrownBy(() -> validator.validate(dto)).as(bad).isInstanceOf(ValidationException.class);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"readOnlyRecord\":true}", "{\"previewFields\":[\"REPORT_CONTENT\"]}",
            "{\"previewFields\":[]}", "{\"cancelPending\":false,\"previewFields\":[\"REPORT_CONTENT\"]}"})
    void acceptsReadOnlyAndPreviewPoliciesInTheSystemConfiguration(String json) {
        var dto = DocTypeDto.builder().fields(List.of(field("REPORT_CONTENT", null))).grids(List.of())
                .rules(List.of(DocFieldRuleDto.builder().fieldKey("REPORT_CONTENT").ruleKind("ACTION_POLICY").ruleParam(json).build())).build();
        assertThatCode(() -> validator.validate(dto)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"readOnlyRecord\":\"true\"}", "{\"previewFields\":null}",
            "{\"previewFields\":[\"MISSING\"]}", "{\"previewFields\":[\"REPORT_CONTENT\",\"REPORT_CONTENT\"]}",
            "{\"previewFields\":[23]}", "{\"editRejected\":false,\"typo\":true}"})
    void rejectsInvalidPreviewPoliciesBeforeTheyCanBreakTheRuntime(String json) {
        var dto = DocTypeDto.builder().fields(List.of(field("REPORT_CONTENT", null))).grids(List.of())
                .rules(List.of(DocFieldRuleDto.builder().fieldKey("REPORT_CONTENT").ruleKind("ACTION_POLICY").ruleParam(json).build())).build();
        assertThatThrownBy(() -> validator.validate(dto)).isInstanceOf(ValidationException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"approvalMethods\":[\"SIM\"]}", "{\"approvalMethods\":[\"SIM\",\"USB\",\"REMOTE\",\"EXTERNAL\"],\"defaultApprovalMethod\":\"SIM\"}", "{\"approvalMethods\":[\"EXTERNAL\"]}", "{\"approvalMethods\":[\"USB\",\"REMOTE\"]}",
            "{\"cancelPending\":false,\"approvalMethods\":[\"REMOTE\",\"EXTERNAL\"],\"defaultApprovalMethod\":\"EXTERNAL\"}"})
    void acceptsApprovalMethodsPolicy(String json) {
        var dto = new DocTypeDto();
        dto.setRules(List.of(DocFieldRuleDto.builder().fieldKey("DOC_NO").ruleKind("ACTION_POLICY").ruleParam(json).build()));
        assertThatCode(() -> validator.validate(dto)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"externalStaysPending\":true}", "{\"listDateFilterByDay\":true}", "{\"pinExempt\":true}",
            "{\"serialDownload\":true}", "{\"headerKindInTemplate\":true}", "{\"bulkDelete\":true}", "{\"statusTabs\":true}",
            "{\"qtyUnitByCategory\":true}", "{\"hideFirstSectionTitle\":true}", "{\"gridSourceSuggest\":true}",
            "{\"abstractMaxChars\":500}", "{\"derivedRefDocTypes\":{\"SAMPLING_MINUTES_NO\":[\"BBLM\",\"BBLM_VT\"]}}",
            "{\"emptyGridMessages\":{\"GOODS\":\"Chưa khai báo hàng hóa.\"}}", "{\"listFieldAlias\":{\"DOC_DATE\":\"EXPORT_END_DATE\"}}",
            "{\"hideUntilTurn\":true}", "{\"listFilterPlaceholders\":true}", "{\"listSelectedDeleteText\":true}",
            "{\"exportFileWithoutDate\":true}", "{\"listStatusFromAppStatus\":false}",
            "{\"previewButtonLabel\":\"Xem văn bản\"}", "{\"closeButtonLabel\":\"Đóng\"}", "{\"viewLocationPath\":true}", "{\"listPlainValueKeys\":[\"CONTRACT_NO\",\"ORDER_NO\"]}",
            "{\"emptyGridMessagesView\":{\"GOODS\":\"Chưa có dữ liệu.\"}}",
            "{\"emptyGridMessagesNoData\":{\"CRITERIA\":\"Chưa có bộ chỉ tiêu hiệu lực cho {GOODS_NAME}\"}}",
            "{\"deleteInEdit\":true}", "{\"nextStep\":true}", "{\"exportNumericCells\":true}", "{\"exportHeaderLabels\":false}",
            "{\"clearRowsOnChange\":{\"INSPECTION_KIND\":[\"GOODS\",\"CRITERIA\"]}}"})
    void acceptsTheKeysThatReplaceHardCodedDocTypeLists(String json) {
        var dto = policyDto(json);
        assertThatCode(() -> validator.validate(dto)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"externalStaysPending\":\"true\"}", "{\"pinExempt\":1}", "{\"serialDownload\":null}",
            "{\"abstractMaxChars\":0}", "{\"abstractMaxChars\":\"500\"}", "{\"abstractMaxChars\":-3}",
            "{\"derivedRefDocTypes\":[]}", "{\"derivedRefDocTypes\":{}}", "{\"derivedRefDocTypes\":{\"sampling\":[\"BBLM\"]}}",
            "{\"derivedRefDocTypes\":{\"SAMPLING_MINUTES_NO\":[]}}", "{\"derivedRefDocTypes\":{\"SAMPLING_MINUTES_NO\":[1]}}",
            "{\"emptyGridMessages\":{\"GOODS\":\"\"}}", "{\"listFieldAlias\":{}}", "{\"listFieldAlias\":{\"doc_date\":\"X\"}}", "{\"listFieldAlias\":{\"DOC_DATE\":1}}", "{\"listFieldAlias\":{\"DOC_DATE\":\"bad key\"}}", "{\"emptyGridMessages\":\"x\"}", "{\"noSuchKey\":true}",
            "{\"hideUntilTurn\":\"true\"}", "{\"hideUntilTurn\":1}", "{\"listFilterPlaceholders\":null}",
            "{\"exportFileWithoutDate\":\"1\"}", "{\"listStatusFromAppStatus\":[]}",
            "{\"previewButtonLabel\":\"\"}", "{\"previewButtonLabel\":3}", "{\"closeButtonLabel\":\" \"}", "{\"closeButtonLabel\":true}", "{\"viewLocationPath\":\"true\"}", "{\"listPlainValueKeys\":[]}",
            "{\"listPlainValueKeys\":\"CONTRACT_NO\"}", "{\"listPlainValueKeys\":[\"bad key\"]}", "{\"listPlainValueKeys\":[1]}",
            "{\"emptyGridMessagesView\":{}}", "{\"emptyGridMessagesView\":{\"GOODS\":\"\"}}", "{\"emptyGridMessagesView\":\"x\"}",
            "{\"emptyGridMessagesNoData\":{}}", "{\"emptyGridMessagesNoData\":{\"GOODS\":\"\"}}", "{\"emptyGridMessagesNoData\":{\"goods\":\"x\"}}", "{\"emptyGridMessagesNoData\":\"x\"}",
            "{\"deleteInEdit\":\"true\"}", "{\"nextStep\":1}", "{\"exportNumericCells\":\"true\"}", "{\"exportHeaderLabels\":1}", "{\"clearRowsOnChange\":[]}", "{\"clearRowsOnChange\":{}}",
            "{\"clearRowsOnChange\":{\"kind\":[\"GOODS\"]}}", "{\"clearRowsOnChange\":{\"KIND\":\"GOODS\"}}",
            "{\"clearRowsOnChange\":{\"KIND\":[]}}", "{\"clearRowsOnChange\":{\"KIND\":[1]}}",
            "{\"clearRowsOnChange\":{\"KIND\":[\"GOODS\",\"GOODS\"]}}", "{\"clearRowsOnChange\":{\"KIND\":[\"bad grid\"]}}"})
    void rejectsBadValuesForTheKeysThatReplaceHardCodedDocTypeLists(String json) {
        var dto = new DocTypeDto();
        dto.setRules(List.of(DocFieldRuleDto.builder().fieldKey("DOC_NO").ruleKind("ACTION_POLICY").ruleParam(json).build()));
        assertThatThrownBy(() -> validator.validate(dto)).isInstanceOf(ValidationException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"approvalMethods\":[]}", "{\"approvalMethods\":\"SIM\"}", "{\"approvalMethods\":[\"sim\"]}",
            "{\"approvalMethods\":[\"FAX\"]}", "{\"approvalMethods\":[\"SIM\",\"SIM\"]}", "{\"approvalMethods\":[1]}",
            "{\"approvalMethods\":[\"SIM\"],\"defaultApprovalMethod\":\"REMOTE\"}",
            "{\"approvalMethods\":[\"SIM\"],\"defaultApprovalMethod\":1}",
            "{\"defaultApprovalMethod\":\"SIM\"}"})
    void rejectsInvalidApprovalMethodsPolicy(String json) {
        var dto = policyDto(json);
        assertThatThrownBy(() -> validator.validate(dto)).isInstanceOf(ValidationException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"approvalMethods\":[\"USB\"]}", "{\"approvalMethods\":[\"USB\",\"EXTERNAL\"]}"})
    void rejectsApprovalMethodsWithoutAnyUsableInternalMethod(String json) {
        var dto = new DocTypeDto();
        dto.setRules(List.of(DocFieldRuleDto.builder().fieldKey("DOC_NO").ruleKind("ACTION_POLICY").ruleParam(json).build()));
        assertThatThrownBy(() -> validator.validate(dto)).isInstanceOf(ValidationException.class);
        verify(messageHelper).getMessage("docType.config.validation.noInternalApprovalMethod");
    }

    @Test
    void rejectsAccessPolicyReferencingMissingContextField() {
        var dto = new DocTypeDto();
        dto.setFields(List.of(field("AREA", null))); dto.setGrids(List.of());
        dto.setRules(List.of(DocFieldRuleDto.builder().fieldKey("AREA").ruleKind("ACCESS_SCOPE")
                .ruleParam("{\"readSource\":\"X\",\"writeSource\":\"Y\",\"requireAny\":[\"MISSING\"]}").build()));
        assertThatThrownBy(() -> validator.validate(dto)).isInstanceOf(ValidationException.class);
    }

    @Test
    void acceptsConfiguredSourceListApprovalStates() {
        var dto = new DocTypeDto();
        dto.setRules(List.of(DocFieldRuleDto.builder().fieldKey("DOC_NO").ruleKind("ACTION_POLICY")
                .ruleParam("{\"readOnlyRecord\":true,\"listApprovalStatuses\":[\"DaDuyet\"]}").build()));
        assertThatCode(() -> validator.validate(dto)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"[]", "null", "\"DaDuyet\"", "[\"DADUYET\"]", "[1]", "[\"DaDuyet\",\"DaDuyet\"]"})
    void rejectsInvalidSourceListApprovalStates(String states) {
        var dto = new DocTypeDto();
        dto.setRules(List.of(DocFieldRuleDto.builder().fieldKey("DOC_NO").ruleKind("ACTION_POLICY")
                .ruleParam("{\"listApprovalStatuses\":" + states + "}").build()));
        assertThatThrownBy(() -> validator.validate(dto)).isInstanceOf(ValidationException.class);
    }

    private static DocTypeFieldDto linkField(String key, String linkType) {
        var f = new DocTypeFieldDto();
        f.setFieldKey(key);
        f.setLinkType(linkType);
        return f;
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  ", "NONE", "DECISION"})
    void acceptsEmptyNoneOrActiveLinkTypeOnAHeaderField(String linkType) {
        org.mockito.Mockito.lenient().when(domains.findByTypeActive("LINK_TYPE")).thenReturn(
                List.of(com.business.common.entity.ApDomain.builder().type("LINK_TYPE").code("DECISION").build()));
        var dto = new DocTypeDto();
        dto.setFields(List.of(linkField("DECISION_NO", linkType)));
        assertThatCode(() -> validator.validate(dto)).doesNotThrowAnyException();
    }

    @Test
    void rejectsUnknownOrTooLongLinkType() {
        when(domains.findByTypeActive("LINK_TYPE")).thenReturn(
                List.of(com.business.common.entity.ApDomain.builder().type("LINK_TYPE").code("DECISION").build()));
        var unknown = new DocTypeDto();
        unknown.setFields(List.of(linkField("DECISION_NO", "decision")));
        assertThatThrownBy(() -> validator.validate(unknown)).isInstanceOf(ValidationException.class);
        verify(messageHelper).getMessage("docType.config.validation.linkTypeInvalid", "DECISION_NO", "decision");
        // engine bỏ vai dài hơn 30 ký tự (DOC_CROSS_REF.LINK_TYPE) ⇒ validator cùng giới hạn, dù AP_DOMAIN cho CODE dài hơn
        String longCode = "L".repeat(31);
        when(domains.findByTypeActive("LINK_TYPE")).thenReturn(
                List.of(com.business.common.entity.ApDomain.builder().type("LINK_TYPE").code(longCode).build()));
        var tooLong = new DocTypeDto();
        tooLong.setFields(List.of(linkField("DECISION_NO", longCode)));
        assertThatThrownBy(() -> validator.validate(tooLong)).isInstanceOf(ValidationException.class);
    }

    @Test
    void aHeaderFieldSharingItsKeyWithAGridColumnMayStillDeclareALinkType() {
        var dto = new DocTypeDto();
        dto.setFields(List.of(linkField("GOODS_ID", "NONE")));
        dto.setGrids(List.of(DocTypeGridDto.builder().gridKey("GOODS").cols(List.of("GOODS_ID")).build()));
        assertThatCode(() -> validator.validate(dto)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"DIRECTION = 'EXPORT'", "PROCESS_KEY LIKE 'NHAP_VT_%'", "PROCESS_KEY IN ('A','B') AND NOT (DIRECTION = 'IMPORT')",
            "DIRECTION = 'It''s'", "GOODS = 'Gạo, (thóc)'",
            // khoá trường bắt đầu bằng IN / OR / AND / LIKE (35 khoá trên DEV) — không phải toán tử
            "INSPECTION_KIND = '1'", "ORDER_TYPE = 'A'", "ORG_LEVEL IN ('4')", "ANDROID_ID != 'x'", "LIKED = 'y'", "ORDER_NO <> 'z'"})
    void acceptsWellFormedApplyWhenOnPolicyRules(String when) {
        var dto = new DocTypeDto();
        dto.setRules(List.of(DocFieldRuleDto.builder().fieldKey("DOC_NO").ruleKind("ACTION_POLICY")
                .ruleParam("{\"pinExempt\":true}").applyWhen(when).build(),
                DocFieldRuleDto.builder().fieldKey("DOC_NO").ruleKind("QUALITY_POLICY")
                        .ruleParam("{\"labStyle\":true}").applyWhen(when).build()));
        assertThatCode(() -> validator.validate(dto)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"DIRECTION = 'EXPORT", "(DIRECTION = 'EXPORT'", "DIRECTION = 'EXPORT')", "AND DIRECTION = 'X'",
            "DIRECTION = 'X' AND", "DIRECTION =", "DIRECTION LIKE", "DIRECTION = 'X'; DROP", "DIRECTION = 'X' $$",
            "DIRECTION == 'EXPORT'", "ORDER_NO >= 'A'", "DIRECTION ! 'X'", "IN ('A')", "OR X = 'a'"})
    void rejectsMalformedApplyWhenOnPolicyRules(String when) {
        var dto = new DocTypeDto();
        dto.setRules(List.of(DocFieldRuleDto.builder().fieldKey("DOC_NO").ruleKind("ACTION_POLICY")
                .ruleParam("{\"pinExempt\":true}").applyWhen(when).build()));
        assertThatThrownBy(() -> validator.validate(dto)).isInstanceOf(ValidationException.class);
        verify(messageHelper).getMessage("docType.config.validation.applyWhenInvalid", "DOC_NO", "ACTION_POLICY");
    }

    @BeforeEach
    void setUp() {
        validator = new DocTypeConfigValidator(messageHelper, new com.fasterxml.jackson.databind.ObjectMapper(), domains);
    }

    private static DocTypeSectionDto fieldsSection(String code) {
        return DocTypeSectionDto.builder().sectionCode(code).kind("FIELDS").build();
    }

    private static DocTypeSectionDto gridSection(String code, String gridKey) {
        return DocTypeSectionDto.builder().sectionCode(code).kind("GRID").gridKey(gridKey).build();
    }

    private static DocTypeFieldDto field(String key, String section) {
        return DocTypeFieldDto.builder().fieldKey(key).sectionCode(section).build();
    }

    private static DocTypeGridDto grid(String key, String... cols) {
        return DocTypeGridDto.builder().gridKey(key).cols(List.of(cols)).build();
    }

    private static DocTypeGridDto gridIn(String key, String section, String... cols) {
        return DocTypeGridDto.builder().gridKey(key).sectionCode(section).cols(List.of(cols)).build();
    }

    private static DocTemplateFieldDto templateRow(String placeholder, String gridKey) {
        return DocTemplateFieldDto.builder().placeholder(placeholder).gridKey(gridKey).build();
    }

    private static DocTypeListColDto listCol(String key, Integer isDefault) {
        return DocTypeListColDto.builder().fieldKey(key).isDefault(isDefault).build();
    }

    @Test
    void optionalDependencyCanBeSavedFromTheConfigurationScreen() {
        DocTypeDto dto = new DocTypeDto();
        dto.setFields(List.of(DocTypeFieldDto.builder().fieldKey("GOODS_ID")
                .dependsOn("DECISION_NO?,PROCESS_INSTANCE_ID?").build(), field("DECISION_NO", null)));
        dto.setGrids(List.of());
        assertThatCode(() -> validator.validate(dto)).doesNotThrowAnyException();
        dto.getFields().getFirst().setDependsOn("UNKNOWN?");
        assertThatThrownBy(() -> validator.validate(dto)).isInstanceOf(ValidationException.class);
    }

    @Test
    void emptyRequest_isValid() {
        assertThatCode(() -> validator.validate(new DocTypeDto())).doesNotThrowAnyException();
        assertThatCode(() -> validator.validate(null)).doesNotThrowAnyException();
    }

    @Test
    void omittedGridsKeepReferencesButExplicitEmptyGridsRejectThem() {
        DocTypeDto omitted = DocTypeDto.builder()
                .sections(List.of(gridSection("GOODS", "GOODS")))
                .templateFields(List.of(templateRow("${QTY}", "GOODS")))
                .build();
        assertThatCode(() -> validator.validate(omitted)).doesNotThrowAnyException();
        omitted.setGrids(List.of());
        assertThatThrownBy(() -> validator.validate(omitted)).isInstanceOf(ValidationException.class);
        verify(messageHelper).getMessage("docType.config.validation.sectionGridNotFound", "GOODS", "GOODS");
    }

    @Test
    void consistentConfig_isValid() {
        DocTypeDto dto = DocTypeDto.builder()
                .sections(List.of(fieldsSection("BASIS"), gridSection("GOODS", "GOODS")))
                .grids(List.of(grid("GOODS", "GOODS_ID", "ACTUAL_QTY")))
                .fields(List.of(field("CONTRACT_NO", "BASIS"), field("WAREHOUSE_ID", "BASIS")))
                .templateFields(List.of(templateRow("${GOODS_ID}", "GOODS"), templateRow("${CONTRACT_NO}", null)))
                .listCols(List.of(listCol("DOC_NO", 1), listCol("UPDATED_AT", 0)))
                .build();

        assertThatCode(() -> validator.validate(dto)).doesNotThrowAnyException();
    }

    @Test
    void gridSection_pointingToMissingGrid_throws() {
        DocTypeDto dto = DocTypeDto.builder()
                .sections(List.of(gridSection("GOODS", "GOODS")))
                .grids(List.of(grid("OTHER", "GOODS_ID")))
                .build();

        assertThatThrownBy(() -> validator.validate(dto)).isInstanceOf(ValidationException.class);
        verify(messageHelper).getMessage("docType.config.validation.sectionGridNotFound", "GOODS", "GOODS");
    }

    @Test
    void field_inMissingSection_throws() {
        DocTypeDto dto = DocTypeDto.builder()
                .sections(List.of(fieldsSection("BASIS")))
                .fields(List.of(field("CONTRACT_NO", "RENAMED")))
                .build();

        assertThatThrownBy(() -> validator.validate(dto)).isInstanceOf(ValidationException.class);
        verify(messageHelper).getMessage("docType.config.validation.fieldSectionNotFound", "CONTRACT_NO", "RENAMED");
    }

    @Test
    void field_inSectionHoldingGrids_isAllowed() {
        // 29/10: một khối trộn trường + nhiều lưới
        DocTypeDto dto = DocTypeDto.builder()
                .sections(List.of(fieldsSection("QUALITY")))
                .grids(List.of(gridIn("SENSORY", "QUALITY", "CRITERIA_NAME"), gridIn("TECH", "QUALITY", "CRITERIA_NAME")))
                .fields(List.of(field("CRITERIA_SUMMARY", "QUALITY")))
                .build();

        assertThatCode(() -> validator.validate(dto)).doesNotThrowAnyException();
    }

    @Test
    void grid_inMissingSection_throws() {
        DocTypeDto dto = DocTypeDto.builder()
                .sections(List.of(fieldsSection("BASIS")))
                .grids(List.of(gridIn("GOODS", "RENAMED", "GOODS_ID")))
                .build();

        assertThatThrownBy(() -> validator.validate(dto)).isInstanceOf(ValidationException.class);
        verify(messageHelper).getMessage("docType.config.validation.gridSectionNotFound", "GOODS", "RENAMED");
    }

    @Test
    void grid_sectionCheckedOnlyWhenSectionsSent() {
        DocTypeDto dto = DocTypeDto.builder().grids(List.of(gridIn("GOODS", "ANY", "GOODS_ID"))).build();

        assertThatCode(() -> validator.validate(dto)).doesNotThrowAnyException();
    }

    @Test
    void grid_groupByMustBeOwnColumn() {
        DocTypeGridDto ok = gridIn("CRITERIA", null, "CRITERIA_GROUP", "CRITERIA_NAME");
        ok.setGroupByField("criteria_group");
        assertThatCode(() -> validator.validate(DocTypeDto.builder().grids(List.of(ok)).build())).doesNotThrowAnyException();

        DocTypeGridDto bad = gridIn("CRITERIA", null, "CRITERIA_NAME");
        bad.setGroupByField("CRITERIA_GROUP");
        DocTypeDto badDto = DocTypeDto.builder().grids(List.of(bad)).build();
        assertThatThrownBy(() -> validator.validate(badDto))
                .isInstanceOf(ValidationException.class);
        verify(messageHelper).getMessage("docType.config.validation.gridGroupByNotColumn", "CRITERIA", "CRITERIA_GROUP");
    }

    @Test
    void field_withoutSection_isAllowed() {
        DocTypeDto dto = DocTypeDto.builder()
                .sections(List.of())
                .fields(List.of(field("CONTRACT_NO", "")))
                .build();

        assertThatCode(() -> validator.validate(dto)).doesNotThrowAnyException();
    }

    @Test
    void dependsOn_missingField_throws() {
        DocTypeFieldDto child = field("SHELF_ID", "BASIS");
        child.setDependsOn("POINT_ID");
        DocTypeDto dto = DocTypeDto.builder()
                .sections(List.of(fieldsSection("BASIS")))
                .fields(List.of(child))
                .grids(List.of())
                .build();

        assertThatThrownBy(() -> validator.validate(dto)).isInstanceOf(ValidationException.class);
        verify(messageHelper).getMessage("docType.config.validation.fieldRefNotFound", "DEPENDS_ON", "SHELF_ID", "POINT_ID");
    }

    @Test
    void fieldParam_fromGridColumn_isAllowed() {
        DocTypeFieldDto f = field("LOT_ID", "BASIS");
        f.setParams(List.of(DocTypeFieldParamDto.builder().paramName("goodsId").fromFieldKey("GOODS_ID").build()));
        DocTypeDto dto = DocTypeDto.builder()
                .sections(List.of(fieldsSection("BASIS")))
                .fields(List.of(f))
                .grids(List.of(grid("GOODS", "GOODS_ID")))
                .build();

        assertThatCode(() -> validator.validate(dto)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"PROCESS_INSTANCE_ID", "METHOD", "GOODS_CLASS", "CATEGORY_CODE", "CATEGORY_CODES", "MENU_CODE",
            "FORM_MODE", "ENTRY_SOURCE", "DIRECTION"})
    void dependsOn_contextKeyWithoutDocumentField_isAllowed(String contextKey) {
        DocTypeFieldDto child = field("DECISION_NO", null);
        child.setDependsOn(contextKey);
        DocTypeDto dto = DocTypeDto.builder().fields(List.of(child)).grids(List.of()).build();

        assertThatCode(() -> validator.validate(dto)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"DECISION_NO,WAREHOUSE_ID", " DECISION_NO , WAREHOUSE_ID , GOODS_ID ",
            "PROCESS_INSTANCE_ID, DECISION_NO, WAREHOUSE_ID, METHOD", " , , ", ""})
    void dependsOn_multipleParentsAndContext_isAllowed(String dependsOn) {
        DocTypeFieldDto child = field("LOT_ID", null);
        child.setDependsOn(dependsOn);
        DocTypeDto dto = DocTypeDto.builder()
                .fields(List.of(child, field("DECISION_NO", null), field("WAREHOUSE_ID", null)))
                .grids(List.of(grid("GOODS", "GOODS_ID")))
                .build();

        assertThatCode(() -> validator.validate(dto)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"PROCESS_INSTNACE_ID", "WAREHOUSE_IDD"})
    void dependsOn_typoAmongValidParents_isRejected(String typo) {
        DocTypeFieldDto child = field("DECISION_NO", null);
        child.setDependsOn("PROCESS_INSTANCE_ID, WAREHOUSE_ID, " + typo);
        DocTypeDto dto = DocTypeDto.builder()
                .fields(List.of(child, field("WAREHOUSE_ID", null))).grids(List.of()).build();

        assertThatThrownBy(() -> validator.validate(dto)).isInstanceOf(ValidationException.class);
        verify(messageHelper).getMessage("docType.config.validation.fieldRefNotFound", "DEPENDS_ON", "DECISION_NO", typo);
    }

    /**
     * Khoá ngữ cảnh chỉ được nhận ở nơi ĐỌC giá trị làm tham số nguồn (DEPENDS_ON, FROM_FIELD_KEY). Tham chiếu GHI/so
     * vào ô của form (COMPARE_FIELD, TRIGGER_FIELD, MAP.FIELD_KEY) vẫn phải là khoá chứng từ có.
     * (30/10: FROM_FIELD_KEY chuyển sang nhóm được nhận — runtime cấp ngữ cảnh cho tham số như cho DEPENDS_ON.)
     */
    @Test
    void contextAllowance_doesNotRelaxOtherFieldReferences() {
        DocTypeDto dto = DocTypeDto.builder()
                .fields(List.of(field("END_DATE", null)))
                .grids(List.of())
                .rules(List.of(DocFieldRuleDto.builder().fieldKey("END_DATE").ruleKind("COMPARE").compareField("PROCESS_INSTANCE_ID").build()))
                .build();

        assertThatThrownBy(() -> validator.validate(dto)).isInstanceOf(ValidationException.class);
        verify(messageHelper).getMessage("docType.config.validation.fieldRefNotFound",
                "COMPARE_FIELD", "END_DATE", "PROCESS_INSTANCE_ID");
    }

    @Test
    void contextAllowance_doesNotRelaxLookupReferences() {
        DocTypeLookupDto lookup = DocTypeLookupDto.builder()
                .triggerField("CONTRACT_NO")
                .map(List.of(DocTypeLookupMapDto.builder().jsonPath("$.a").fieldKey("DIRECTION").build()))
                .build();
        DocTypeDto dto = DocTypeDto.builder()
                .fields(List.of(field("CONTRACT_NO", null)))
                .grids(List.of())
                .lookups(List.of(lookup))
                .build();

        assertThatThrownBy(() -> validator.validate(dto)).isInstanceOf(ValidationException.class);
        verify(messageHelper).getMessage("docType.config.validation.fieldRefNotFound", "MAP.FIELD_KEY", "CONTRACT_NO", "DIRECTION");
    }

    /** Cấu hình thật trên DEV (BCKQ ISSUE_PLACE ← DIRECTION, LXK ← METHOD, QDXH ← FORM_MODE…): runtime cấp các khoá này. */
    @ParameterizedTest
    @MethodSource("contextKeys")
    void fieldParam_fromContextKey_isAllowed(String contextKey) {
        DocTypeFieldDto child = field("ISSUE_PLACE", null);
        child.setParams(List.of(DocTypeFieldParamDto.builder().paramName(contextKey).fromFieldKey(contextKey).build()));
        DocTypeDto dto = DocTypeDto.builder().fields(List.of(child)).grids(List.of()).build();

        assertThatCode(() -> validator.validate(dto)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"direction", " DIRECTION ", "Process_Instance_Id"})
    void fieldParam_fromContextKey_ignoresCaseAndSpaces(String contextKey) {
        DocTypeFieldDto child = field("ISSUE_PLACE", null);
        child.setParams(List.of(DocTypeFieldParamDto.builder().paramName("p").fromFieldKey(contextKey).build()));
        DocTypeDto dto = DocTypeDto.builder().fields(List.of(child)).grids(List.of()).build();

        assertThatCode(() -> validator.validate(dto)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @MethodSource("contextKeys")
    void gridParam_fromContextKey_isAllowed(String contextKey) {
        DocTypeGridDto g = grid("GOODS", "GOODS_ID");
        g.setParams(List.of(DocTypeGridParamDto.builder().paramName(contextKey).fromFieldKey(contextKey).build()));
        DocTypeDto dto = DocTypeDto.builder().fields(List.of()).grids(List.of(g)).build();

        assertThatCode(() -> validator.validate(dto)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"GHOST", "DIRECTIONS", "PROCESS_INSTNACE_ID", "GOODS_GROUP"})
    void fieldParam_fromUnknownKey_isRejected(String unknown) {
        DocTypeFieldDto child = field("ISSUE_PLACE", null);
        child.setParams(List.of(DocTypeFieldParamDto.builder().paramName("p").fromFieldKey(unknown).build()));
        DocTypeDto dto = DocTypeDto.builder().fields(List.of(child)).grids(List.of()).build();

        assertThatThrownBy(() -> validator.validate(dto)).isInstanceOf(ValidationException.class);
        verify(messageHelper).getMessage("docType.config.validation.fieldRefNotFound", "FROM_FIELD_KEY", "ISSUE_PLACE", unknown);
    }

    @Test
    void gridParam_fromUnknownKey_isRejected() {
        DocTypeGridDto g = grid("GOODS", "GOODS_ID");
        g.setParams(List.of(DocTypeGridParamDto.builder().paramName("p").fromFieldKey("GHOST").build()));
        DocTypeDto dto = DocTypeDto.builder().fields(List.of()).grids(List.of(g)).build();

        assertThatThrownBy(() -> validator.validate(dto)).isInstanceOf(ValidationException.class);
        verify(messageHelper).getMessage("docType.config.validation.fieldRefNotFound", "FROM_FIELD_KEY", "GOODS", "GHOST");
    }

    /** Validator và runtime (config-engine) dùng CÙNG tập khoá — nguồn duy nhất {@link DocContextKeys}. */
    static Stream<String> contextKeys() {
        return DocContextKeys.ALL.stream().sorted();
    }

    @Test
    void compareRule_withMissingCompareField_throws() {
        DocTypeDto dto = DocTypeDto.builder()
                .fields(List.of(field("END_DATE", null)))
                .grids(List.of())
                .rules(List.of(DocFieldRuleDto.builder().fieldKey("END_DATE").ruleKind("COMPARE").compareField("START_DATE").build()))
                .build();

        assertThatThrownBy(() -> validator.validate(dto)).isInstanceOf(ValidationException.class);
        verify(messageHelper).getMessage("docType.config.validation.fieldRefNotFound", "COMPARE_FIELD", "END_DATE", "START_DATE");
    }

    @Test
    void lookup_triggerAndMapMustBeOwnFields() {
        DocTypeLookupDto lookup = DocTypeLookupDto.builder()
                .triggerField("CONTRACT_NO")
                .map(List.of(DocTypeLookupMapDto.builder().jsonPath("$.a").fieldKey("GHOST").build()))
                .build();
        DocTypeDto dto = DocTypeDto.builder()
                .fields(List.of(field("CONTRACT_NO", null)))
                .grids(List.of())
                .lookups(List.of(lookup))
                .build();

        assertThatThrownBy(() -> validator.validate(dto)).isInstanceOf(ValidationException.class);
        verify(messageHelper).getMessage("docType.config.validation.fieldRefNotFound", "MAP.FIELD_KEY", "CONTRACT_NO", "GHOST");
    }

    @Test
    void referenceChecks_areSkippedWhenFieldsOrGridsNotSent() {
        DocTypeFieldDto child = field("SHELF_ID", null);
        child.setDependsOn("POINT_ID");
        // grids == null = "giữ nguyên" nên không đủ dữ liệu để biết POINT_ID có hay không.
        DocTypeDto dto = DocTypeDto.builder().fields(List.of(child)).build();

        assertThatCode(() -> validator.validate(dto)).doesNotThrowAnyException();
    }

    @Test
    void template_gridMustExist() {
        DocTypeDto dto = DocTypeDto.builder()
                .grids(List.of(grid("GOODS", "GOODS_ID")))
                .templateFields(List.of(templateRow("${X}", "WEIGH")))
                .build();

        assertThatThrownBy(() -> validator.validate(dto)).isInstanceOf(ValidationException.class);
        verify(messageHelper).getMessage("docType.config.validation.templateGridNotFound", "${X}", "WEIGH");
    }

    @Test
    void template_repeatingOverTwoGrids_isAllowed() {
        DocTypeDto dto = DocTypeDto.builder()
                .grids(List.of(grid("GOODS", "GOODS_ID"), grid("WEIGH", "ACTUAL_QTY")))
                .templateFields(List.of(templateRow("${A}", "GOODS"), templateRow("${B}", "WEIGH")))
                .build();

        assertThatCode(() -> validator.validate(dto)).doesNotThrowAnyException();
    }

    @Test
    void listCols_noneShownByDefault_throws() {
        DocTypeDto dto = DocTypeDto.builder().listCols(List.of(listCol("DOC_NO", 0), listCol("DOC_DATE", 0))).build();

        assertThatThrownBy(() -> validator.validate(dto)).isInstanceOf(ValidationException.class);
        verify(messageHelper).getMessage("docType.config.validation.listColNoDefault");
    }

    @Test
    void listCols_blankIsDefaultCountsAsDefault_andEmptyListIsAllowed() {
        assertThatCode(() -> validator.validate(DocTypeDto.builder().listCols(List.of(listCol("DOC_NO", null))).build()))
                .doesNotThrowAnyException();
        assertThatCode(() -> validator.validate(DocTypeDto.builder().listCols(List.of()).build()))
                .doesNotThrowAnyException();
    }

    private static DocTypeDto policyDto(String json) {
        var dto = new DocTypeDto();
        dto.setRules(List.of(DocFieldRuleDto.builder().fieldKey("DOC_NO").ruleKind("ACTION_POLICY").ruleParam(json).build()));
        return dto;
    }
}
