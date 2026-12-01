package com.fis.category.service.impl;

import com.fis.category.dto.DocFieldKeyDto;
import com.fis.category.entity.DocFieldKey;
import com.fis.category.entity.DocType;
import com.fis.category.entity.DocTypeField;
import com.fis.category.model.mapper.DocFieldKeyMapper;
import com.fis.category.repository.*;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.List;
import java.util.Optional;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DocFieldKeyServiceImplTest {
    private final DocFieldKeyRepository keys = mock(DocFieldKeyRepository.class);
    private final DocTypeFieldRepository fields = mock(DocTypeFieldRepository.class);
    private final DocTypeRepository types = mock(DocTypeRepository.class);
    private final MessageHelper messages = mock(MessageHelper.class);
    private final DocFieldKeySourceValidator sources = mock(DocFieldKeySourceValidator.class);
    private final DocFieldKeyServiceImpl service = new DocFieldKeyServiceImpl(messages,
            Mappers.getMapper(DocFieldKeyMapper.class), fields, types, sources);
    private DocFieldKey key;
    @BeforeEach
    void setup() {
        ReflectionTestUtils.setField(service, "repo", keys);
        key = DocFieldKey.builder().docFieldKeyId(1L).fieldKey("QTY").labelVi("Lượng").dataType("NUMBER").storage("ATTR").status(1).build();
        when(keys.findById(1L)).thenReturn(Optional.of(key));
    }

    private DocFieldKeyDto dto() { return DocFieldKeyDto.builder().docFieldKeyId(1L).fieldKey("QTY")
            .labelVi("Lượng").dataType("NUMBER").storage("ATTR").status(1).build(); }
    private void used() {
        when(fields.findByFieldKeyOrderByDocTypeIdAscGridKeyAsc("QTY")).thenReturn(List.of(
                DocTypeField.builder().docTypeId(2L).fieldKey("QTY").build(),
                DocTypeField.builder().docTypeId(2L).fieldKey("QTY").gridKey("GOODS").build()));
        when(types.findAllByIds(any())).thenReturn(List.of(DocType.builder().docTypeId(2L).code("PNK").build()));
    }

    @Test void deletingUnusedKeyKeepsItsIdAndRecord() {
        service.deleteDocFieldKey(1L);
        assertThat(key.getStatus()).isZero(); assertThat(key.getDocFieldKeyId()).isEqualTo(1L);
        assertThat(key.getUpdatedAt()).isNotNull(); verify(keys).save(key); verify(keys, never()).deleteById(any());
    }
    @Test void rejectsDeletingOrRenamingUsedKeyAndIncludesDistinctDocumentCode() {
        used(); var dto = dto(); dto.setFieldKey("NEW_QTY");
        assertThatThrownBy(() -> service.updateDocFieldKey(dto)).isInstanceOf(ValidationException.class);
        verify(messages).getMessage("docFieldKey.validation.rename.inUse", "QTY", 1, "PNK");
        assertThatThrownBy(() -> service.deleteDocFieldKey(1L)).isInstanceOf(ValidationException.class);
        verify(messages).getMessage("docFieldKey.validation.delete.inUse", "QTY", 1, "PNK");
        assertThat(key.getFieldKey()).isEqualTo("QTY"); assertThat(key.getStatus()).isEqualTo(1);
        verify(keys, never()).save(any());
    }
    @Test void cannotBypassDeleteGuardBySelectingInactiveInTheEditForm() {
        used(); var dto = dto(); dto.setStatus(0);
        assertThatThrownBy(() -> service.updateDocFieldKey(dto)).isInstanceOf(ValidationException.class);
        verify(keys, never()).save(any());
    }
    @Test void inactiveKeyIsReadOnlyEvenForDirectUpdateAndDelete() {
        key.setStatus(0);
        var dto = dto();
        assertThatThrownBy(() -> service.updateDocFieldKey(dto)).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> service.deleteDocFieldKey(1L)).isInstanceOf(ValidationException.class);
        verify(keys, never()).save(any());
    }
    @Test void normalizesRenamedKeyAndPreservesInactiveStatusZero() {
        when(keys.save(any())).thenAnswer(inv -> inv.getArgument(0));
        var dto = dto(); dto.setFieldKey("new qty-x"); dto.setStatus(0);
        var saved = service.updateDocFieldKey(dto);
        assertThat(saved.getFieldKey()).isEqualTo("NEW_QTY_X"); assertThat(saved.getStatus()).isZero();
        verify(sources).validate(dto);
    }
    @Test void usedByCombinesHeaderAndGridWithinOneDocument() {
        used(); var usage = service.getUsedBy(1L);
        assertThat(usage).hasSize(1); assertThat(usage.getFirst().isInHeader()).isTrue();
        assertThat(usage.getFirst().getGridKeys()).containsExactly("GOODS");
    }
}
