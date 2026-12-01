package com.fis.configengine.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.configengine.dto.*;
import com.fis.configengine.entity.DocFieldKey;
import com.fis.configengine.repository.DocFieldKeyRepository;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DocConfiguredAccessServiceTest {
    final DocTypeConfigService configs = mock(DocTypeConfigService.class);
    final DocFieldKeyRepository keys = mock(DocFieldKeyRepository.class);
    final DocFieldOptionService options = mock(DocFieldOptionService.class);
    final DocTypeConfigDto config = new DocTypeConfigDto();
    final DocConfiguredAccessService access = new DocConfiguredAccessService(configs, keys, options,
            new ObjectMapper(), mock(MessageHelper.class));
    final Map<String,String> edit = Map.of("AREA", "10", "QTY", "1");
    final Map<String,String> view = Map.of("AREA", "11", "QTY", "2");
    final Map<String,String> hidden = Map.of("AREA", "12", "QTY", "3");
    DocFieldRuleConfigDto rule(String field, String grid, String json) {
        var r = new DocFieldRuleConfigDto();
        r.setFieldKey(field); r.setGridKey(grid); r.setRuleKind("ACCESS_SCOPE"); r.setRuleParam(json);
        return r;
    }
    Map<String,List<Map<String,String>>> grid(Map<String,String>... rows) { return Map.of("LINES", List.of(rows)); }
    @BeforeEach void setup() {
        config.setRules(List.of(rule("AREA", "LINES", "{\"readSource\":\"READ\",\"writeSource\":\"WRITE\"}")));
        when(configs.fetch(anyString())).thenReturn(config);
        when(keys.findByFieldKeyIn(anySet())).thenReturn(List.of(
                DocFieldKey.builder().fieldKey("READ").sourceKind("SQL").sourceRef("SELECT 1 VALUE FROM X").build(),
                DocFieldKey.builder().fieldKey("WRITE").sourceKind("SQL").sourceRef("SELECT 1 VALUE FROM Y").build()));
        when(options.getOptionsForLabel(isNull(), any(), anyString(), anyMap())).thenAnswer(i ->
                i.getArgument(2).equals("READ") ? choices("10", "11") : choices("10"));
    }
    List<DocFieldOptionDto> choices(String... values) {
        return Arrays.stream(values).map(v -> DocFieldOptionDto.builder().value(v).label(v).build()).toList();
    }
    @Test void arbitraryConfiguredKeysFilterReadsAndRestrictWrites() {
        assertThat(access.visibleGrids("CUSTOM", Map.of(), grid(edit, view, hidden))).isEqualTo(grid(edit, view));
        access.validateCreate("CUSTOM", Map.of(), grid(edit));
        Map<String,String> noAttrs = Map.of();
        var viewGrid = grid(view);
        var hiddenGrid = grid(hidden);
        assertThatThrownBy(() -> access.validateCreate("CUSTOM", noAttrs, viewGrid)).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> access.validateCreate("CUSTOM", noAttrs, hiddenGrid)).isInstanceOf(ValidationException.class);
    }
    @Test void updatePreservesHiddenAndViewOnlyRowsWhileReplacingEditableRows() {
        var changed = Map.of("AREA", "10", "QTY", "9");
        assertThat(access.mergeForUpdate("CUSTOM", Map.of(), grid(edit, view, hidden), grid(changed, view)))
                .isEqualTo(grid(changed, view, hidden));
        assertThat(access.mergeForUpdate("CUSTOM", Map.of(), grid(edit, view, hidden), grid()))
                .isEqualTo(grid(view, hidden));
    }
    @Test void rejectsChangedViewOnlyRowsHiddenEchoAndDuplicateEcho() {
        Map<String,String> noAttrs = Map.of();
        var viewGrid = grid(view);
        var changedView = grid(Map.of("AREA", "11", "QTY", "99"));
        var hiddenGrid = grid(hidden);
        var duplicateView = grid(view, view);
        assertThatThrownBy(() -> access.mergeForUpdate("CUSTOM", noAttrs, viewGrid, changedView))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> access.mergeForUpdate("CUSTOM", noAttrs, hiddenGrid, hiddenGrid))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> access.mergeForUpdate("CUSTOM", noAttrs, viewGrid, duplicateView))
                .isInstanceOf(ValidationException.class);
    }
    @Test void cannotDeleteARecordContainingProtectedRows() {
        access.validateDelete("CUSTOM", Map.of(), grid(edit));
        Map<String,String> noAttrs = Map.of();
        var mixedGrid = grid(edit, view);
        var viewGrid = grid(view);
        assertThatThrownBy(() -> access.validateDelete("CUSTOM", noAttrs, mixedGrid))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> access.requireRecord("CUSTOM", noAttrs, viewGrid, true))
                .isInstanceOf(ValidationException.class);
        access.requireRecord("CUSTOM", Map.of(), grid(view), false);
    }
    @Test void removingTheRuleRemovesImplicitBehavior() {
        config.setRules(List.of());
        access.validateCreate("CUSTOM", Map.of(), grid(hidden));
        assertThat(access.visibleGrids("CUSTOM", Map.of(), grid(hidden))).isEqualTo(grid(hidden));
        verifyNoInteractions(options);
    }
    @Test void headersUseTheSameConfiguredSources() {
        config.setRules(List.of(rule("AREA", null, "{\"readSource\":\"READ\",\"writeSource\":\"WRITE\"}")));
        access.requireRecord("CUSTOM", view, Map.of(), false);
        assertThatThrownBy(() -> access.validateHeader("CUSTOM", view)).isInstanceOf(ValidationException.class);
    }
    @Test void cannotBypassRequiredScopeByOmittingOrBlankingTheLocation() {
        config.getRules().getFirst().setRuleParam("{\"readSource\":\"READ\",\"writeSource\":\"WRITE\",\"requireAny\":[\"AREA\"]}");
        Map<String,String> noAttrs = Map.of();
        var omitted = grid(Map.of("QTY", "1"));
        var blank = grid(Map.of("AREA", ""));
        assertThatThrownBy(() -> access.validateCreate("CUSTOM", noAttrs, omitted))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> access.validateCreate("CUSTOM", noAttrs, blank))
                .isInstanceOf(ValidationException.class);
    }
    @Test void policyConditionComesFromTheRuleAndIsIndependentOfFieldVisibility() {
        // Seeded ACCESS_SCOPE rules have no APPLY_WHEN, including those bound to hidden columns.
        access.validateCreate("CUSTOM", Map.of(), grid(edit));
        Map<String,String> noAttrs = Map.of();
        var hiddenGrid = grid(hidden);
        assertThatThrownBy(() -> access.validateCreate("CUSTOM", noAttrs, hiddenGrid))
                .isInstanceOf(ValidationException.class);
        config.getRules().getFirst().setApplyWhen("FALSE");
        access.validateCreate("CUSTOM", Map.of(), grid(hidden));
    }
    @Test void conditionalScopeAllowsAParentlessRootButRequiresABranchAtTheApplicableLevel() {
        var rule = config.getRules().getFirst();
        rule.setApplyWhen("ISSUER_LEVEL = 'CUC'");
        rule.setRuleParam("{\"readSource\":\"READ\",\"writeSource\":\"WRITE\",\"requireAny\":[\"AREA\"]}");
        var rootRow = Map.of("QTY", "400");
        access.validateCreate("CUSTOM", Map.of("ISSUER_LEVEL", "BO"), grid(rootRow));
        assertThat(access.visibleGrids("CUSTOM", Map.of("ISSUER_LEVEL", "BO"), grid(rootRow))).isEqualTo(grid(rootRow));
        var cucIssuer = Map.of("ISSUER_LEVEL", "CUC");
        var rootGrid = grid(rootRow);
        assertThatThrownBy(() -> access.validateCreate("CUSTOM", cucIssuer, rootGrid))
                .isInstanceOf(ValidationException.class);
    }
    @Test void organizationalParentMustBeAnAncestorAndChildMustBeWritable() {
        var parent = rule("PARENT", "LINES", "{\"readSource\":\"READ\",\"writeSource\":\"WRITE\",\"contextFor\":[\"AREA\"],\"contextSource\":\"ANCESTOR\"}");
        config.setRules(List.of(config.getRules().getFirst(), parent));
        var read = DocFieldKey.builder().fieldKey("READ").sourceKind("SQL").sourceRef("SELECT 1 VALUE FROM X").build();
        var write = DocFieldKey.builder().fieldKey("WRITE").sourceKind("SQL").sourceRef("SELECT 1 VALUE FROM Y").build();
        var ancestor = DocFieldKey.builder().fieldKey("ANCESTOR").sourceKind("SQL")
                .sourceRef("SELECT ID VALUE FROM TREE WHERE CHILD=:ACCESS_VALUE").build();
        when(keys.findByFieldKeyIn(anySet())).thenReturn(List.of(read, write, ancestor));
        when(options.getOptionsForLabel(isNull(), eq(ancestor), anyString(), anyMap())).thenAnswer(i ->
                "10".equals(((Map<?,?>) i.getArgument(3)).get("ACCESS_VALUE")) ? choices("11") : choices());
        access.validateCreate("CUSTOM", Map.of(), grid(Map.of("PARENT", "11", "AREA", "10")));
        Map<String,String> noAttrs = Map.of();
        var notAncestor = grid(Map.of("PARENT", "10", "AREA", "10"));
        var notWritable = grid(Map.of("PARENT", "11", "AREA", "11"));
        assertThatThrownBy(() -> access.validateCreate("CUSTOM", noAttrs, notAncestor))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> access.validateCreate("CUSTOM", noAttrs, notWritable))
                .isInstanceOf(ValidationException.class);
    }
    @Test void fullOptionPageFallsBackToMembershipQuery() {
        when(options.getOptionsForLabel(isNull(), any(), anyString(), anyMap())).thenReturn(
                java.util.stream.IntStream.range(1000, 1000 + DocFieldOptionService.MAX_ROWS)
                        .mapToObj(v -> DocFieldOptionDto.builder().value("" + v).build()).toList());
        when(options.containsSqlOption(any(), any(), anyMap(), eq("10"))).thenReturn(true);
        access.validateCreate("CUSTOM", Map.of(), grid(edit));
        verify(options).containsSqlOption(any(), any(), anyMap(), eq("10"));
    }
    @Test void multiValuedFieldRequiresEveryPartToPass() {
        // READ cho phép 10, 11; WRITE chỉ 10
        access.validateCreate("CUSTOM", Map.of(), grid(Map.of("AREA", "10, ,10")));
        assertThat(access.visibleGrids("CUSTOM", Map.of(), grid(Map.of("AREA", "10,11"), Map.of("AREA", "10,99"))))
                .isEqualTo(grid(Map.of("AREA", "10,11")));
        var partlyDenied = grid(Map.of("AREA", "10,11"));
        assertThatThrownBy(() -> access.validateCreate("CUSTOM", Map.of(), partlyDenied))
                .isInstanceOf(ValidationException.class);
        var allDenied = grid(Map.of("AREA", "10,99"));
        assertThatThrownBy(() -> access.validateCreate("CUSTOM", Map.of(), allDenied))
                .isInstanceOf(ValidationException.class);
    }
    @Test void multiValuedContextChildChecksEveryChild() {
        var parent = rule("PARENT", "LINES", "{\"readSource\":\"READ\",\"writeSource\":\"WRITE\",\"contextFor\":[\"AREA\"],\"contextSource\":\"ANCESTOR\"}");
        config.setRules(List.of(config.getRules().getFirst(), parent));
        var read = DocFieldKey.builder().fieldKey("READ").sourceKind("SQL").sourceRef("SELECT 1 VALUE FROM X").build();
        var write = DocFieldKey.builder().fieldKey("WRITE").sourceKind("SQL").sourceRef("SELECT 1 VALUE FROM Y").build();
        var ancestor = DocFieldKey.builder().fieldKey("ANCESTOR").sourceKind("SQL")
                .sourceRef("SELECT ID VALUE FROM TREE WHERE CHILD=:ACCESS_VALUE").build();
        when(keys.findByFieldKeyIn(anySet())).thenReturn(List.of(read, write, ancestor));
        when(options.getOptionsForLabel(isNull(), eq(ancestor), anyString(), anyMap())).thenAnswer(i ->
                "10".equals(((Map<?,?>) i.getArgument(3)).get("ACCESS_VALUE")) ? choices("11") : choices());
        // AREA nhiều giá trị: mọi con phải có PARENT làm tổ tiên ("10" có, "12" không)
        access.validateCreate("CUSTOM", Map.of(), grid(Map.of("PARENT", "11", "AREA", "10, 10")));
        var notDescendant = grid(Map.of("PARENT", "11", "AREA", "10,12"));
        assertThatThrownBy(() -> access.validateCreate("CUSTOM", Map.of(), notDescendant))
                .isInstanceOf(ValidationException.class);
    }
    @Test void malformedOrMissingSourceFailsClosed() {
        config.setRules(List.of(rule("AREA", "LINES", "{}")));
        Map<String,String> noAttrs = Map.of();
        var editGrid = grid(edit);
        assertThatThrownBy(() -> access.visibleGrids("CUSTOM", noAttrs, editGrid)).isInstanceOf(ValidationException.class);
        setup();
        when(keys.findByFieldKeyIn(anySet())).thenReturn(List.of());
        assertThatThrownBy(() -> access.validateCreate("CUSTOM", noAttrs, editGrid)).isInstanceOf(ValidationException.class);
    }

    /** G2 #10: người được giao bước ký đang mở đọc được chứng từ ngoài luật đọc; luật ghi giữ nguyên. */
    @Test void assignedSignerReadsOutsideTheReadRuleButCannotWrite() {
        Map<String,String> noAttrs = Map.of();
        var hiddenGrid = grid(hidden);
        assertThatThrownBy(() -> access.requireRecord("CUSTOM", noAttrs, hiddenGrid, false))
                .isInstanceOf(ValidationException.class);
        var repo = mock(com.fis.configengine.repository.DocHeaderRepository.class);
        when(repo.existsActiveById(7L)).thenAnswer(inv -> com.fis.datapermission.context.DataScopeContext.isBypassed());
        var permission = mock(com.fis.configengine.service.approval.DocSignPermission.class);
        when(permission.isAssignedSigner(7L)).thenReturn(true);
        var signer = new com.fis.configengine.service.approval.DocAssignedSignerAccess(repo, permission,
                mock(com.fis.configengine.repository.DocSignatureRepository.class));
        signer.run(7L, () -> {
            access.requireRecord("CUSTOM", noAttrs, hiddenGrid, false);
            assertThat(access.visibleGrids("CUSTOM", noAttrs, hiddenGrid)).isEqualTo(hiddenGrid);
            assertThatThrownBy(() -> access.requireRecord("CUSTOM", noAttrs, hiddenGrid, true))
                    .isInstanceOf(ValidationException.class);
            return null;
        });
        assertThatThrownBy(() -> access.requireRecord("CUSTOM", noAttrs, hiddenGrid, false))
                .isInstanceOf(ValidationException.class);
    }
}
