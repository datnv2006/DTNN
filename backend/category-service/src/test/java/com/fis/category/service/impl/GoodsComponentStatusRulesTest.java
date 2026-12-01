package com.fis.category.service.impl;

import com.business.common.service.support.EquipmentGoodsCategories;
import com.fis.category.dto.GoodsComponentDto;
import com.fis.category.entity.GoodsComponent;
import com.fis.category.model.mapper.GoodsComponentMapper;
import com.fis.category.repository.GoodsCategoryRepository;
import com.fis.category.repository.GoodsComponentRepository;
import com.fis.category.repository.GoodsRepository;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Trạng thái CAT_STATUS: chỉ Hết hiệu lực (0) bị khóa sửa/xóa; Chưa hiệu lực (3, sheet BA) sửa/xóa được như Hiệu lực (1). */
class GoodsComponentStatusRulesTest {

    private GoodsComponentRepository repo;
    private GoodsComponentMapper mapper;
    private GoodsComponentServiceImpl service;

    @BeforeEach
    void setUp() {
        repo = mock(GoodsComponentRepository.class);
        mapper = mock(GoodsComponentMapper.class);
        MessageHelper messages = mock(MessageHelper.class);
        when(messages.getMessage(anyString())).thenAnswer(call -> call.getArgument(0));
        service = new GoodsComponentServiceImpl(messages, mapper, mock(GoodsRepository.class),
                mock(GoodsCategoryRepository.class), mock(EquipmentGoodsCategories.class), null);
        ReflectionTestUtils.setField(service, "repo", repo);
        when(repo.save(any(GoodsComponent.class))).thenAnswer(call -> call.getArgument(0));
        when(mapper.toDto(any(GoodsComponent.class))).thenReturn(new GoodsComponentDto());
    }

    private GoodsComponent component(Integer status) {
        GoodsComponent c = new GoodsComponent();
        c.setComponentId(5L);
        c.setCode("BP01");
        c.setStatus(status);
        when(repo.findById(5L)).thenReturn(Optional.of(c));
        return c;
    }

    private GoodsComponentDto dto() {
        GoodsComponentDto dto = new GoodsComponentDto();
        dto.setId(5L);
        dto.setName("Tên mới");
        return dto;
    }

    @Test
    void updateAllowedForHieuLucAndChuaHieuLuc() {
        for (int status : new int[] {1, 3}) {
            GoodsComponent c = component(status);
            service.update(dto());
            assertThat(c.getName()).as("status " + status).isEqualTo("Tên mới");
        }
    }

    @Test
    void updateBlockedForHetHieuLuc() {
        component(0);
        GoodsComponentDto request = dto();
        assertThatThrownBy(() -> service.update(request))
                .isInstanceOf(ValidationException.class).hasMessage("goodsComponent.update.inactive");
        verify(repo, never()).save(any());
    }

    @Test
    void deleteAllowedForHieuLucAndChuaHieuLucThenBecomesHetHieuLuc() {
        for (int status : new int[] {1, 3}) {
            GoodsComponent c = component(status);
            service.delete(5L);
            assertThat(c.getStatus()).as("status " + status).isZero();
        }
    }

    @Test
    void deleteBlockedWhenAlreadyHetHieuLuc() {
        component(0);
        assertThatThrownBy(() -> service.delete(5L))
                .isInstanceOf(ValidationException.class).hasMessage("goodsComponent.delete.alreadyInactive");
    }
}
