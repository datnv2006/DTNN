package com.fis.audit.service.impl;

import com.fis.audit.dto.AuditConfigDto;
import com.fis.audit.entity.AuditConfig;
import com.fis.audit.model.mapper.AuditConfigMapper;
import com.fis.audit.repository.jpa.AuditConfigRepository;
import com.fis.audit.service.AuditToggleService;
import com.fis.core.exception.NotFoundException;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit test cho 2 thao tác mới của {@link AuditConfigServiceImpl}: update và delete.
 *
 * <p>Trọng tâm là chỗ hỏng mà không có gì báo: xoá/sửa xong quên nạp lại Redis — listener vẫn
 * dùng cấu hình cũ cho tới lần reload sau.</p>
 *
 * <p>Danh sách bảng ({@code GET /tables}) test ở {@code AuditConfigControllerApiTest} — chạy thật
 * trên H2 nên không cần mock ở đây.</p>
 *
 * @since 12/08/2026
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AuditConfigServiceImplTest {

    @Mock
    private AuditConfigRepository repository;
    @Mock
    private AuditConfigMapper mapper;
    @Mock
    private MessageHelper messageHelper;
    @Mock
    private ObjectProvider<AuditToggleService> toggleProvider;
    @Mock
    private AuditToggleService toggleService;

    private AuditConfigServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new AuditConfigServiceImpl(repository, mapper, messageHelper, toggleProvider);
        when(toggleProvider.getIfAvailable()).thenReturn(toggleService);
        when(messageHelper.getMessage(anyString())).thenReturn("msg");
        when(messageHelper.getMessage(anyString(), any())).thenReturn("msg");
        when(mapper.toAuditConfigDto(any())).thenAnswer(i -> {
            AuditConfig c = i.getArgument(0);
            return AuditConfigDto.builder().id(c.getId()).entityName(c.getEntityName())
                    .tableName(c.getTableName()).enabled(c.getEnabled()).build();
        });
    }

    // region update

    @Test
    @DisplayName("update: sửa cờ theo id và nạp lại Redis")
    void update_sua_co_va_nap_lai_cache() {
        AuditConfig existing = cfg(1L, "Plan", "PLAN", AuditConfig.YES);
        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        when(repository.findByEntityName("Plan")).thenReturn(Optional.of(existing));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));

        service.updateAuditConfig(1L, AuditConfigDto.builder()
                .entityName("Plan").tableName("PLAN")
                .enabled(AuditConfig.YES).logInsert(AuditConfig.NO)
                .logUpdate(AuditConfig.YES).logDelete(AuditConfig.NO).build());

        assertThat(existing.getLogInsert()).isEqualTo(AuditConfig.NO);
        assertThat(existing.getLogDelete()).isEqualTo(AuditConfig.NO);
        assertThat(existing.getUpdatedAt()).isNotNull();
        // không nạp lại thì listener vẫn dùng cấu hình cũ tới lần reload sau
        verify(toggleService).reload();
    }

    @Test
    @DisplayName("update: id không tồn tại -> NotFoundException, KHÔNG tự tạo mới như /save")
    void update_khong_ton_tai_thi_nem_NotFound() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        AuditConfigDto dto = AuditConfigDto.builder().entityName("Moi").build();
        assertThatThrownBy(() -> service.updateAuditConfig(99L, dto))
                .isInstanceOf(NotFoundException.class);

        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("update: đổi entityName sang tên đã thuộc bản ghi khác -> chặn trùng")
    void update_doi_sang_entityName_da_ton_tai_thi_chan() {
        when(repository.findById(1L)).thenReturn(Optional.of(cfg(1L, "Plan", "PLAN", AuditConfig.YES)));
        when(repository.findByEntityName("Goods")).thenReturn(Optional.of(cfg(2L, "Goods", "GOODS", AuditConfig.YES)));

        AuditConfigDto dto = AuditConfigDto.builder().entityName("Goods").tableName("GOODS").build();
        assertThatThrownBy(() -> service.updateAuditConfig(1L, dto))
                .isInstanceOf(ValidationException.class);

        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("update: giữ nguyên entityName của chính nó thì KHÔNG báo trùng")
    void update_giu_nguyen_entityName_khong_bao_trung() {
        AuditConfig existing = cfg(1L, "Plan", "PLAN", AuditConfig.YES);
        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        when(repository.findByEntityName("Plan")).thenReturn(Optional.of(existing));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));

        // dto không mang id -> phải lấy id từ path, nếu không sẽ tự báo trùng với chính mình
        assertThat(service.updateAuditConfig(1L,
                AuditConfigDto.builder().entityName("Plan").tableName("PLAN").build())).isNotNull();
    }

    // endregion

    // region delete

    @Test
    @DisplayName("delete: xoá theo id rồi nạp lại Redis")
    void delete_xoa_va_nap_lai_cache() {
        when(repository.findById(1L)).thenReturn(Optional.of(cfg(1L, "Plan", "PLAN", AuditConfig.YES)));

        service.deleteAuditConfig(1L);

        verify(repository).deleteById(1L);
        // Redis còn member "Plan:UPDATE" của dòng vừa xoá -> bắt buộc nạp lại
        verify(toggleService).reload();
    }

    @Test
    @DisplayName("delete: id không tồn tại -> NotFoundException, không xoá gì")
    void delete_khong_ton_tai_thi_nem_NotFound() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deleteAuditConfig(99L)).isInstanceOf(NotFoundException.class);

        verify(repository, never()).deleteById(any());
        verify(toggleService, never()).reload();
    }

    // endregion

    // region helpers

    private AuditConfig cfg(Long id, String entityName, String tableName, String enabled) {
        return AuditConfig.builder()
                .id(id).entityName(entityName).tableName(tableName).enabled(enabled)
                .logInsert(AuditConfig.YES).logUpdate(AuditConfig.YES).logDelete(AuditConfig.YES)
                .build();
    }

    // endregion
}
