package com.fis.configengine.service.impl;

import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.entity.DocType;
import com.fis.configengine.entity.DocTypeField;
import com.fis.configengine.repository.DocFieldKeyRepository;
import com.fis.configengine.repository.DocFieldRuleRepository;
import com.fis.configengine.repository.DocTemplateFieldRepository;
import com.fis.configengine.repository.DocTypeFieldRepository;
import com.fis.configengine.repository.DocTypeGridRepository;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.configengine.repository.DocTypeSectionRepository;
import com.fis.core.helper.MessageHelper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Cấu hình loại chứng từ đệm DỮ LIỆU theo request (P5): một lần đọc DB / request, DTO vẫn là bản mới mỗi lần gọi. */
class DocTypeConfigServiceRequestCacheTest {
    private final DocTypeRepository types = mock(DocTypeRepository.class);
    private final DocTypeFieldRepository fields = mock(DocTypeFieldRepository.class);
    private DocTypeConfigServiceImpl service;

    @BeforeEach
    void setUp() {
        DocType type = new DocType();
        type.setDocTypeId(7L);
        type.setCode("PNK");
        when(types.findByCodeIgnoreCase(anyString())).thenReturn(Optional.of(type));
        DocTypeField field = DocTypeField.builder().docTypeFieldId(1L).docTypeId(7L).fieldKey("DOC_NO").status(1).build();
        when(fields.findByDocTypeId(anyLong())).thenReturn(List.of(field));
        service = new DocTypeConfigServiceImpl(types, fields, mock(DocTypeGridRepository.class),
                mock(DocFieldRuleRepository.class), mock(DocFieldKeyRepository.class), mock(DocTemplateFieldRepository.class),
                mock(DocTypeSectionRepository.class), mock(MessageHelper.class));
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void sameRequestReadsDbOnceButReturnsFreshDto() {
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));

        DocTypeConfigDto first = service.fetch("PNK");
        first.setRules(List.of());
        DocTypeConfigDto second = service.fetch("pnk");

        assertThat(second).isNotSameAs(first);
        assertThat(second.getFields()).hasSize(1);
        verify(types, times(1)).findByCodeIgnoreCase(anyString());
        verify(fields, times(1)).findByDocTypeId(anyLong());
    }

    @Test
    void outsideRequestOrWhenDisabledReadsEveryTime() {
        service.fetch("PNK");
        service.fetch("PNK");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
        service.setRequestCache(false);
        service.fetch("PNK");

        verify(types, times(3)).findByCodeIgnoreCase(anyString());
    }
}
