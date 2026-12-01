package com.fis.audit.service.impl;

import com.fis.audit.dto.AuditClientAppDto;
import com.fis.audit.entity.AuditClientApp;
import com.fis.audit.model.mapper.AuditClientAppMapper;
import com.fis.audit.repository.jpa.AuditClientAppRepository;
import com.fis.audit.service.AuditClientAppRegistry;
import com.fis.core.exception.NotFoundException;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Luật của danh mục ứng dụng ghi vết: mã chuẩn hoá HOA + đúng mẫu + không trùng + không sửa; mã nội bộ
 * (FPT) không ngừng được; mọi lần ghi phải bỏ bộ đệm của consumer.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AuditClientAppServiceImplTest {

    @Mock
    private AuditClientAppRepository repository;
    @Mock
    private AuditClientAppMapper mapper;
    @Mock
    private AuditClientAppRegistry registry;
    @Mock
    private MessageHelper messageHelper;

    private AuditClientAppServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new AuditClientAppServiceImpl(repository, mapper, registry, messageHelper, "fpt");
        when(messageHelper.getMessage(anyString())).thenAnswer(i -> i.getArgument(0));
        when(messageHelper.getMessage(anyString(), any())).thenAnswer(i -> i.getArgument(0));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(mapper.toDto(any())).thenAnswer(i -> {
            AuditClientApp a = i.getArgument(0);
            return AuditClientAppDto.builder().id(a.getId()).appCode(a.getAppCode()).appName(a.getAppName())
                    .description(a.getDescription()).status(a.getStatus()).build();
        });
    }

    @Test
    @DisplayName("create: chuẩn hoá mã HOA, mặc định đang dùng, bỏ bộ đệm consumer")
    void create_chuan_hoa_ma_va_bo_bo_dem() {
        when(repository.findByAppCode("QLVB")).thenReturn(Optional.empty());

        AuditClientAppDto out = service.create(dto(" qlvb ", "  Quản lý văn bản ", null));

        ArgumentCaptor<AuditClientApp> saved = ArgumentCaptor.forClass(AuditClientApp.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getAppCode()).isEqualTo("QLVB");
        assertThat(saved.getValue().getAppName()).isEqualTo("Quản lý văn bản");
        assertThat(saved.getValue().getStatus()).isEqualTo(AuditClientApp.STATUS_ACTIVE);
        assertThat(out.getAppCode()).isEqualTo("QLVB");
        verify(registry).invalidate();
    }

    @Test
    @DisplayName("create: chặn mã sai mẫu, trùng mã, thiếu tên")
    void create_chan_du_lieu_sai() {
        when(repository.findByAppCode("FPT")).thenReturn(Optional.of(app(1L, "FPT", 1)));

        AuditClientAppDto badCode = dto("Q-L", "x", 1);

        assertThatThrownBy(() -> service.create(badCode))
                .isInstanceOf(ValidationException.class).hasMessage("auditClientApp.validation.appCodeInvalid");
        assertThatThrownBy(() -> service.create(dto("A", "x", 1)))
                .hasMessage("auditClientApp.validation.appCodeInvalid");
        assertThatThrownBy(() -> service.create(dto("fpt", "x", 1)))
                .hasMessage("auditClientApp.validation.appCodeDuplicate");
        assertThatThrownBy(() -> service.create(dto("HDDT", " ", 1)))
                .hasMessage("auditClientApp.validation.appNameRequired");
        assertThatThrownBy(() -> service.create(dto("HDDT", "x", 2)))
                .hasMessage("auditClientApp.validation.statusInvalid");
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("update: không cho đổi mã, cho ngừng app ngoài")
    void update_khong_doi_ma() {
        when(repository.findById(5L)).thenReturn(Optional.of(app(5L, "QLVB", 1)));

        assertThatThrownBy(() -> service.update(5L, dto("HDDT", "x", 1)))
                .hasMessage("auditClientApp.validation.appCodeImmutable");

        AuditClientAppDto out = service.update(5L, dto("qlvb", "QLVB mới", 0));
        assertThat(out.getStatus()).isZero();
        assertThat(out.getAppName()).isEqualTo("QLVB mới");
        verify(registry).invalidate();
    }

    @Test
    @DisplayName("Mã nội bộ FPT: không ngừng được qua update lẫn delete")
    void ma_noi_bo_khong_ngung_duoc() {
        when(repository.findById(1L)).thenReturn(Optional.of(app(1L, "FPT", 1)));

        assertThatThrownBy(() -> service.update(1L, dto(null, "DTNN", 0)))
                .hasMessage("auditClientApp.validation.internalLocked");
        assertThatThrownBy(() -> service.delete(1L))
                .hasMessage("auditClientApp.validation.internalLocked");
        verify(repository, never()).save(any());

        // sửa tên mà vẫn đang dùng thì được
        assertThat(service.update(1L, dto(null, "Hệ thống DTNN", 1)).getAppName()).isEqualTo("Hệ thống DTNN");
    }

    @Test
    @DisplayName("delete: xoá mềm STATUS=0, không xoá dòng")
    void delete_xoa_mem() {
        AuditClientApp qlvb = app(5L, "QLVB", 1);
        when(repository.findById(5L)).thenReturn(Optional.of(qlvb));

        service.delete(5L);

        assertThat(qlvb.getStatus()).isEqualTo(AuditClientApp.STATUS_INACTIVE);
        verify(repository).save(qlvb);
        verify(repository, never()).delete(any(AuditClientApp.class));
        verify(registry).invalidate();
    }

    @Test
    void khong_tim_thay_thi_NotFound() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getById(99L)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.delete(99L)).isInstanceOf(NotFoundException.class);
    }

    private static AuditClientAppDto dto(String code, String name, Integer status) {
        return AuditClientAppDto.builder().appCode(code).appName(name).status(status).build();
    }

    private static AuditClientApp app(Long id, String code, int status) {
        return AuditClientApp.builder().id(id).appCode(code).appName(code).status(status).build();
    }
}
