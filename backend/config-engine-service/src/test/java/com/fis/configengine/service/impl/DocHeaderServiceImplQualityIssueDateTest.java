package com.fis.configengine.service.impl;

import com.fis.configengine.dto.DocFieldRuleConfigDto;
import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.service.quality.QualityDocumentPolicy;
import com.fis.configengine.service.quality.QualityDocumentService;
import com.fis.configengine.service.DocTypeConfigService;
import com.fis.configengine.service.StockPostingService;
import com.fis.configengine.service.validation.DocFieldValidationService;
import com.fis.configengine.service.validation.DocSourceMembershipValidator;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class DocHeaderServiceImplQualityIssueDateTest {
    @Test void submittingSavedLabKeepsItsOldIssueDateWithoutSkippingRequiredOrMaximum() {
        var service = mock(DocHeaderServiceImpl.class, CALLS_REAL_METHODS);
        var quality = mock(QualityDocumentService.class);
        var workflow = mock(DocWorkflowSupport.class);
        var configs = mock(DocTypeConfigService.class);
        var validator = mock(DocFieldValidationService.class);
        var membership = mock(DocSourceMembershipValidator.class);
        var stock = mock(StockPostingService.class);
        ReflectionTestUtils.setField(service, "qualityDocuments", quality);
        ReflectionTestUtils.setField(service, "workflow", workflow);
        ReflectionTestUtils.setField(service, "docTypeConfigService", configs);
        ReflectionTestUtils.setField(service, "docFieldValidationService", validator);
        ReflectionTestUtils.setField(service, "sourceMembershipValidator", membership);
        ReflectionTestUtils.setField(service, "stockPostingService", stock);
        ReflectionTestUtils.setField(service, "guards", new DocHeaderGuards(workflow, null, null, null, null, null));
        var entity = new DocHeader();
        entity.setDocHeaderId(3338L);
        entity.setDocTypeCode("PKNCL");
        var config = new DocTypeConfigDto();
        config.setRules(List.of(rule("MIN", "TODAY-1"), rule("MAX", "TODAY"), rule("REQUIRED", null)));
        when(configs.fetch("PKNCL")).thenReturn(config);
        when(workflow.getAttrs(entity)).thenReturn(Map.of("DOC_DATE", "2026-10-29"));
        when(workflow.getGridAttrs(3338L)).thenReturn(Map.of());
        when(quality.policy(config)).thenReturn(new QualityDocumentPolicy("LAB", "quality-test", List.of()));
        when(stock.postsThroughVoucher(entity)).thenReturn(true);

        ReflectionTestUtils.invokeMethod(service, "validateStoredForSubmit", entity);

        assertThat(config.getRules()).extracting(DocFieldRuleConfigDto::getRuleKind)
                .containsExactly("MAX", "REQUIRED");
        verify(validator).validateForSubmit(eq(config), argThat(dto -> "2026-10-29".equals(dto.getAttrs().get("DOC_DATE"))));
    }

    @Test void unchangedLabIssueDateKeepsTheSavedDateAndStillChecksMaximum() {
        var config = apply("LAB", "2026-10-29", "2026-10-29");
        assertThat(config.getRules()).extracting(DocFieldRuleConfigDto::getRuleKind)
                .containsExactly("MAX", "REQUIRED");
    }

    @Test void changedLabIssueDateStillChecksMinimum() {
        var config = apply("LAB", "2026-10-29", "2026-10-30");
        assertThat(config.getRules()).extracting(DocFieldRuleConfigDto::getRuleKind)
                .containsExactly("MIN", "MAX", "REQUIRED");
    }

    @Test void emptySavedLabIssueDateDoesNotDisableMinimum() {
        var config = apply("LAB", "", "");
        assertThat(config.getRules()).extracting(DocFieldRuleConfigDto::getRuleKind).contains("MIN", "REQUIRED");
    }

    @Test void unchangedHandoverIssueDateStillKeepsExistingBehavior() {
        var config = apply("HANDOVER", "2026-10-29", "2026-10-29");
        assertThat(config.getRules()).extracting(DocFieldRuleConfigDto::getRuleKind)
                .containsExactly("MAX", "REQUIRED");
    }

    private DocTypeConfigDto apply(String kind, String savedDate, String currentDate) {
        var service = mock(DocHeaderServiceImpl.class, CALLS_REAL_METHODS);
        var quality = mock(QualityDocumentService.class);
        ReflectionTestUtils.setField(service, "qualityDocuments", quality);
        var config = new DocTypeConfigDto();
        config.setRules(List.of(rule("MIN", "TODAY-1"), rule("MAX", "TODAY"), rule("REQUIRED", null)));
        when(quality.policy(config)).thenReturn(new QualityDocumentPolicy(kind, "quality-test", List.of()));
        var validation = new DocHeaderDto();
        validation.setAttrs(Map.of("DOC_DATE", currentDate));
        var dto = new DocHeaderDto();
        ReflectionTestUtils.invokeMethod(service, "applyQualityDocuments", config, dto, validation,
                new DocHeader(), Map.of("DOC_DATE", savedDate));
        assertThat(dto.getAttrs()).containsEntry("DOC_DATE", currentDate);
        return config;
    }

    private DocFieldRuleConfigDto rule(String kind, String param) {
        var rule = new DocFieldRuleConfigDto();
        rule.setFieldKey("DOC_DATE");
        rule.setRuleKind(kind);
        rule.setRuleParam(param);
        return rule;
    }
}
