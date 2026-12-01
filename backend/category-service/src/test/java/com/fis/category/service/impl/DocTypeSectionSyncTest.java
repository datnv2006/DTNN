package com.fis.category.service.impl;

import com.fis.category.dto.DocTypeSectionDto;
import com.fis.category.model.mapper.DocTypeSectionMapper;
import com.fis.category.repository.DocTypeSectionRepository;
import com.fis.core.helper.MessageHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class DocTypeSectionSyncTest {

    @Mock
    private DocTypeSectionRepository repository;

    @Mock
    private DocTypeSectionMapper mapper;

    @Mock
    private MessageHelper messageHelper;

    private DocTypeSectionSync sync;

    @BeforeEach
    void setUp() {
        sync = new DocTypeSectionSync(repository, mapper, messageHelper);
    }

    @Test
    void replace_flushesDeleteBeforeReinsertingSameSectionCode() {
        DocTypeSectionDto section = DocTypeSectionDto.builder()
                .sectionCode("THONG_TIN_CHUNG")
                .name("Thông tin chung")
                .kind("FIELDS")
                .build();

        sync.replace(7L, List.of(section));

        InOrder order = inOrder(repository);
        order.verify(repository).deleteByDocTypeId(7L);
        order.verify(repository).flush();
        order.verify(repository).saveAll(anyList());
    }

    @Test
    void replace_emptyList_stillFlushesDeleteAndDoesNotInsert() {
        sync.replace(7L, List.of());

        InOrder order = inOrder(repository);
        order.verify(repository).deleteByDocTypeId(7L);
        order.verify(repository).flush();
        verify(repository, never()).saveAll(anyList());
    }
}
