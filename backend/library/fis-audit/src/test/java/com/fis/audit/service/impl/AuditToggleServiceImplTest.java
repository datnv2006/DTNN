package com.fis.audit.service.impl;

import com.fis.audit.entity.AuditConfig;
import com.fis.audit.repository.jpa.AuditConfigRepository;
import com.fis.cache.helper.RedisHelper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * Test cho {@link AuditToggleServiceImpl} — tập trung vào hai chỗ đã/suýt làm sập hệ thống.
 *
 * <p>Hành vi cô lập transaction của {@code isOn()} được chứng minh bằng transaction thật ở
 * {@code AuditToggleServiceIsOnTest}; ở đây chỉ kiểm logic chọn Redis/DB.</p>
 *
 * @since 12/08/2026
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AuditToggleServiceImplTest {

    @Mock
    private RedisHelper redisHelper;
    @Mock
    private AuditConfigRepository repository;

    @InjectMocks
    private AuditToggleServiceImpl service;

    @Test
    @DisplayName("isOn: Redis trả lời được thì KHÔNG chạm DB")
    void isOn_uu_tien_redis() {
        when(redisHelper.setIsMember(anyString(), any())).thenReturn(true);

        assertThat(service.isOn("Plan", "UPDATE")).isTrue();
        org.mockito.Mockito.verifyNoInteractions(repository);
    }

    @Test
    @DisplayName("isOn: Redis lỗi thì fallback DB")
    void isOn_redis_loi_thi_fallback_db() {
        when(redisHelper.setIsMember(anyString(), any())).thenThrow(new IllegalStateException("redis down"));
        when(repository.findByEntityName("Plan")).thenReturn(Optional.of(AuditConfig.builder()
                .entityName("Plan").enabled(AuditConfig.YES)
                .logInsert(AuditConfig.YES).logUpdate(AuditConfig.YES).logDelete(AuditConfig.NO).build()));

        assertThat(service.isOn("Plan", "UPDATE")).isTrue();
        assertThat(service.isOn("Plan", "DELETE")).isFalse();
    }

    @Test
    @DisplayName("isOn: Redis lỗi VÀ DB lỗi — ném ra để capture() nuốt, không trả kết quả sai")
    void isOn_ca_hai_loi() {
        when(redisHelper.setIsMember(anyString(), any())).thenThrow(new IllegalStateException("redis down"));
        when(repository.findByEntityName(anyString())).thenThrow(new IllegalStateException("ORA-00942"));

        assertThatCode(() -> service.isOn("Plan", "UPDATE")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("isOn: entityName/action null -> false, không chạm hạ tầng nào")
    void isOn_tham_so_null() {
        assertThat(service.isOn(null, "UPDATE")).isFalse();
        assertThat(service.isOn("Plan", null)).isFalse();
        org.mockito.Mockito.verifyNoInteractions(redisHelper, repository);
    }
}
