package com.fis.category.service.impl;

import com.fis.category.dto.DocFieldRuleDto;
import com.fis.category.entity.DocFieldRule;
import com.fis.category.entity.DocTypeField;
import com.fis.category.model.mapper.DocFieldRuleMapper;
import com.fis.category.repository.DocFieldRuleRepository;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import java.util.List;
import java.util.Map;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.anyList;

class DocFieldRuleIdentityTest {
    @Test
    void loadSaveKeepsRulesOnTheSecondGridWithAHeaderAndDuplicateColumnKeys() {
        var repo = mock(DocFieldRuleRepository.class);
        var sync = new DocFieldRuleSync(repo, Mappers.getMapper(DocFieldRuleMapper.class), mock(MessageHelper.class));
        var header = DocTypeField.builder().docTypeFieldId(1L).fieldKey("QTY").build();
        var goods = DocTypeField.builder().docTypeFieldId(2L).fieldKey("QTY").gridKey("GOODS").build();
        var weigh = DocTypeField.builder().docTypeFieldId(3L).fieldKey("QTY").gridKey("WEIGH").build();
        when(repo.findByDocTypeFieldIdInOrderBySortOrderAsc(anyList())).thenReturn(List.of(
                DocFieldRule.builder().docTypeFieldId(3L).ruleKind("MAX").ruleParam("10").build(),
                DocFieldRule.builder().docTypeFieldId(2L).ruleKind("MIN").ruleParam("0").build()));
        var loaded = sync.load(List.of(header, goods, weigh));
        assertThat(loaded).extracting(DocFieldRuleDto::getGridKey).containsExactly("WEIGH", "GOODS");
        sync.insert(loaded, Map.of("QTY", 11L, "GOODS::QTY", 12L, "WEIGH::QTY", 13L));
        ArgumentCaptor<Iterable<DocFieldRule>> saved = ArgumentCaptor.captor();
        verify(repo).saveAll(saved.capture());
        assertThat(saved.getValue()).extracting(DocFieldRule::getDocTypeFieldId).containsExactly(13L, 12L);
    }

    @Test
    void ambiguousLegacyColumnAndExplicitMissingGridAreRejectedInsteadOfRebinding() {
        var repo = mock(DocFieldRuleRepository.class);
        var sync = new DocFieldRuleSync(repo, Mappers.getMapper(DocFieldRuleMapper.class), mock(MessageHelper.class));
        var ids = Map.of("GOODS::QTY", 12L, "WEIGH::QTY", 13L);
        var ambiguous = List.of(DocFieldRuleDto.builder().fieldKey("QTY").ruleKind("REQUIRED").build());
        var missingGrid = List.of(DocFieldRuleDto.builder()
                .fieldKey("QTY").gridKey("MISSING").ruleKind("REQUIRED").build());
        assertThatThrownBy(() -> sync.insert(ambiguous, ids)).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> sync.insert(missingGrid, ids)).isInstanceOf(ValidationException.class);
        verify(repo, never()).saveAll(anyList());
    }
}
