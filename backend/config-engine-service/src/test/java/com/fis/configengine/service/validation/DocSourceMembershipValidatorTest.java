package com.fis.configengine.service.validation;

import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.dto.DocFieldRuleConfigDto;
import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.dto.DocTypeGridConfigDto;
import com.fis.configengine.entity.DocFieldKey;
import com.fis.configengine.entity.DocType;
import com.fis.configengine.entity.DocTypeField;
import com.fis.configengine.repository.DocFieldKeyRepository;
import com.fis.configengine.repository.DocTypeFieldRepository;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.configengine.service.DocFieldOptionService;
import com.fis.configengine.service.DocConfiguredAccessService;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DocSourceMembershipValidatorTest {
    private final DocTypeRepository types = mock(DocTypeRepository.class);
    private final DocTypeFieldRepository fields = mock(DocTypeFieldRepository.class);
    private final DocFieldKeyRepository keys = mock(DocFieldKeyRepository.class);
    private final DocFieldOptionService options = mock(DocFieldOptionService.class);
    private final MessageHelper messages = mock(MessageHelper.class);
    private final DocConfiguredAccessService scope = mock(DocConfiguredAccessService.class);
    private final DocSourceMembershipValidator validator = new DocSourceMembershipValidator(types, fields, keys, options, messages, scope);
    private final DocTypeConfigDto config = new DocTypeConfigDto();
    private final DocHeaderDto dto = new DocHeaderDto();
    private final DocTypeGridConfigDto grid = new DocTypeGridConfigDto();
    private final DocTypeField column = DocTypeField.builder().fieldKey("GOODS_ID").gridKey("ALLOCATION")
            .widget("SELECT").sourceKind("SQL").dependsOn("DOC_NO,DECISION_NO,BRANCH_UNIT_ID").status(1).build();

    @BeforeEach
    void setup() {
        config.setCode("QDNH");
        var rule = new DocFieldRuleConfigDto();
        rule.setFieldKey("GOODS_ID"); rule.setGridKey("ALLOCATION"); rule.setRuleKind("SOURCE_MEMBER");
        config.setRules(List.of(rule));
        grid.setGridKey("ALLOCATION");
        grid.setCols(List.of("BRANCH_UNIT_ID", "GOODS_ID", "DOC_QTY", "UOM"));
        config.setGrids(List.of(grid));
        dto.setDirection("IMPORT");
        dto.setAttrs(Map.of("DOC_NO", "DEMO-261016-LT-CUC-01/2026", "DECISION_NO", "372/QĐ-CDTKV1"));
        dto.setGridAttrs(Map.of("ALLOCATION", List.of(Map.of("GOODS_ID", "56", "BRANCH_UNIT_ID", "6"))));
        when(types.findByCodeIgnoreCase("QDNH")).thenReturn(Optional.of(DocType.builder().docTypeId(1L).build()));
        when(fields.findByDocTypeId(1L)).thenReturn(List.of(column));
        when(keys.findByFieldKeyIn(anySet())).thenReturn(List.of(DocFieldKey.builder().fieldKey("GOODS_ID").build()));
        when(scope.visibleGrids(anyString(), anyMap(), anyMap())).thenAnswer(i -> i.getArgument(2));
        when(messages.getMessage(eq("docSourceMembership.invalid"), any(), any(), any()))
                .thenReturn("Goods do not belong to the selected decision");
    }

    @Test
    void rejectsRice56AgainstTheParentDecisionEvenWhenTheOwnNumberIsDifferent() {
        assertThrows(ValidationException.class, () -> validator.validate(config, dto));
        verify(options).containsSqlOption(eq(column), any(), argThat(p ->
                "372/QĐ-CDTKV1".equals(p.get("DECISION_NO")) && "6".equals(p.get("BRANCH_UNIT_ID"))), eq("56"));
    }

    @Test
    void supportsAnArbitraryConfiguredFieldName() {
        column.setFieldKey("CUSTOM_ITEM");
        config.getRules().getFirst().setFieldKey("CUSTOM_ITEM");
        grid.setCols(List.of("CUSTOM_ITEM"));
        dto.setGridAttrs(Map.of("ALLOCATION", List.of(Map.of("CUSTOM_ITEM", "56"))));
        assertThrows(ValidationException.class, () -> validator.validate(config, dto));
    }

    @Test
    void acceptsSalt2FromTheConfiguredSource() {
        dto.setGridAttrs(Map.of("ALLOCATION", List.of(Map.of("GOODS_ID", "2", "BRANCH_UNIT_ID", "6"))));
        when(options.containsSqlOption(eq(column), any(), anyMap(), eq("2"))).thenReturn(true);
        assertDoesNotThrow(() -> validator.validate(config, dto));
    }

    @Test
    void alsoRejectsUnchangedInvalidGoodsOnAnExistingDocument() {
        dto.setDocHeaderId(1234L);
        assertThrows(ValidationException.class, () -> validator.validate(config, dto));
    }

    @Test
    void doesNotLetAnUnconfiguredRowKeyOverrideTheSelectedParentDecision() {
        dto.setGridAttrs(Map.of("ALLOCATION", List.of(Map.of("GOODS_ID", "56", "DECISION_NO", "FORGED"))));
        assertThrows(ValidationException.class, () -> validator.validate(config, dto));
        verify(options).containsSqlOption(eq(column), any(), argThat(p ->
                "372/QĐ-CDTKV1".equals(p.get("DECISION_NO"))), eq("56"));
    }

    @Test
    void evaluatesOptionalAndHiddenParentsInSqlInsteadOfSkippingValidation() {
        dto.setAttrs(Map.of("DOC_NO", "372/QĐ-CDTKV1"));
        assertThrows(ValidationException.class, () -> validator.validate(config, dto));
        verify(options).containsSqlOption(eq(column), any(), anyMap(), eq("56"));
    }

    @Test
    void ignoresInactiveFieldsAndHiddenGrids() {
        column.setStatus(0);
        assertDoesNotThrow(() -> validator.validate(config, dto));
        column.setStatus(1);
        grid.setVisibleWhen("FALSE");
        assertDoesNotThrow(() -> validator.validate(config, dto));
        verifyNoInteractions(options);
    }

    @Test
    void onlyConfiguredRulesAndVisibleRowsAreValidated() {
        config.setRules(List.of());
        assertDoesNotThrow(() -> validator.validate(config, dto));
        setup();
        when(scope.visibleGrids(anyString(), anyMap(), anyMap())).thenReturn(Map.of());
        assertDoesNotThrow(() -> validator.validate(config, dto));
        verifyNoInteractions(options);
    }

    @Test
    void headerFieldMessageHasNoGridOrRowPart() {
        // G-05 30/10: ô đầu form (Số HĐ dịch vụ) trước in "Trường …, lưới , dòng 0 …"
        DocTypeField header = DocTypeField.builder().fieldKey("SERVICE_CONTRACT_NO").widget("SELECT").sourceKind("SQL")
                .status(1).build();
        when(fields.findByDocTypeId(1L)).thenReturn(List.of(header));
        var rule = new DocFieldRuleConfigDto();
        rule.setFieldKey("SERVICE_CONTRACT_NO"); rule.setRuleKind("SOURCE_MEMBER");
        config.setRules(List.of(rule));
        dto.setAttrs(Map.of("SERVICE_CONTRACT_NO", "HD-MUA-BAN"));
        when(messages.getMessage(eq("docSourceMembership.invalidField"), any()))
                .thenReturn("Trường Số hợp đồng dịch vụ không thuộc nguồn dữ liệu đã cấu hình.");

        ValidationException e = assertThrows(ValidationException.class, () -> validator.validate(config, dto));

        assertEquals("Trường Số hợp đồng dịch vụ không thuộc nguồn dữ liệu đã cấu hình.", e.getMessage());
        verify(messages, never()).getMessage(eq("docSourceMembership.invalid"), any(), any(), any());
    }
}
