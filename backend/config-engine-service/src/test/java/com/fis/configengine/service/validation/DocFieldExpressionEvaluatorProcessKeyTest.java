package com.fis.configengine.service.validation;

import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.service.DocConfiguredAccessService;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** APPLY_WHEN của ACTION_POLICY thấy biến PROCESS_KEY ở cả hai đường dựng ngữ cảnh (DTO và entity). */
class DocFieldExpressionEvaluatorProcessKeyTest {

    private static final String WHEN = "PROCESS_KEY IN ('NHAP_VT_DTHAU', 'NHAP_VT_KHAC')";

    @Test
    void dtoContextCarriesTheStoredProcessKey() {
        var dto = new DocHeaderDto();
        dto.setProcessKey(" NHAP_VT_DTHAU ");
        var ctx = DocConfiguredAccessService.context(dto, Map.of());
        assertThat(ctx).containsEntry("PROCESS_KEY", "NHAP_VT_DTHAU");
        assertThat(DocFieldExpressionEvaluator.appliesWhen(WHEN, ctx)).isTrue();
    }

    @Test
    void entityContextCarriesTheProcessKey() {
        var header = DocHeader.builder().direction("IMPORT").processKey("NHAP_LTM_DTHAU").build();
        var ctx = DocConfiguredAccessService.context(header, Map.of());
        assertThat(ctx).containsEntry("PROCESS_KEY", "NHAP_LTM_DTHAU");
        assertThat(DocFieldExpressionEvaluator.appliesWhen(WHEN, ctx)).isFalse();
    }

    @Test
    void missingProcessKeyIsEmptyNotMatching() {
        var ctx = DocConfiguredAccessService.context(new DocHeaderDto(), Map.of());
        assertThat(ctx).doesNotContainKey("PROCESS_KEY");
        assertThat(DocFieldExpressionEvaluator.appliesWhen(WHEN, ctx)).isFalse();
    }

    @Test
    void attrsCannotInjectProcessKeyThroughTheDtoPath() {
        var dto = new DocHeaderDto();
        dto.setProcessKey("NHAP_LTM_DTHAU");
        var ctx = DocConfiguredAccessService.context(dto, Map.of("PROCESS_KEY", "NHAP_VT_DTHAU"));
        assertThat(ctx).containsEntry("PROCESS_KEY", "NHAP_LTM_DTHAU");
    }

    @Test
    void dtoWithoutStoredProcessKeyDropsAFakeOneFromAttrs() {
        var ctx = DocConfiguredAccessService.context(new DocHeaderDto(), Map.of("PROCESS_KEY", "NHAP_VT_DTHAU"));
        assertThat(ctx).doesNotContainKey("PROCESS_KEY");
        assertThat(DocFieldExpressionEvaluator.appliesWhen("PROCESS_KEY LIKE 'NHAP_VT_%'", ctx)).isFalse();
    }

    @Test
    void entityContextIgnoresSystemKeysSmuggledInAttrs() {
        var header = DocHeader.builder().direction("IMPORT").build();
        var ctx = DocConfiguredAccessService.context(header,
                Map.of("PROCESS_KEY", "NHAP_VT_DTHAU", "DIRECTION", "EXPORT", "GOODS", "x"));
        assertThat(ctx).doesNotContainKey("PROCESS_KEY").containsEntry("DIRECTION", "IMPORT").containsEntry("GOODS", "x");
        var noDirection = DocConfiguredAccessService.context(DocHeader.builder().build(), Map.of("DIRECTION", "EXPORT"));
        assertThat(noDirection).doesNotContainKey("DIRECTION");
    }

    @Test
    void smuggledSystemKeysAreDroppedRegardlessOfCase() {
        var ctx = DocConfiguredAccessService.context(DocHeader.builder().direction("IMPORT").build(),
                Map.of("process_key", "NHAP_VT_DTHAU", "Direction", "EXPORT"));
        assertThat(ctx).doesNotContainKey("process_key").doesNotContainKey("Direction").containsEntry("DIRECTION", "IMPORT");
        assertThat(DocFieldExpressionEvaluator.appliesWhen("PROCESS_KEY LIKE 'NHAP_VT_%'", ctx)).isFalse();
    }
}
