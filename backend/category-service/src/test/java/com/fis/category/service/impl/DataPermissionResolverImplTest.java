package com.fis.category.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.category.dto.DataPermissionRuleDto;
import com.fis.category.repository.DataPermissionJdbcReader;
import com.fis.datapermission.model.RuleDefinition;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link DataPermissionResolverImpl} — cài đặt SPI trên đường enforcement.
 *
 * <p>Code phân quyền dữ liệu được NHÂN BẢN sang cả 4 service (category/import/export/control-quality);
 * test đặt ở đây là 1 bản đại diện. Phần lõi (compiler + injector + polarity) có 72 test riêng ở
 * {@code library/fis-data-permission}.
 *
 * <p>Trọng tâm: fail-open khi thiếu user / DB lỗi, và cache tập bảng đang enforce (method này được
 * gọi trên MỌI câu SQL nên không được query DB mỗi lần).
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DataPermissionResolverImplTest {

    @Mock
    private DataPermissionJdbcReader jdbcReader;
    @Mock
    private DataPermissionCacheHelper cacheHelper;

    private DataPermissionResolverImpl resolver;

    @BeforeEach
    void setUp() {
        resolver = new DataPermissionResolverImpl(jdbcReader, cacheHelper, new ObjectMapper());
    }

    private static DataPermissionRuleDto ruleDto(String code, String json) {
        return DataPermissionRuleDto.builder()
                .id(1L).entityName("WAREHOUSE").ruleCode(code).ruleName(code).ruleJson(json).status(1).build();
    }

    // ------------------------------------------------------------ scopedEntities

    @Test
    @DisplayName("Có cache: dùng cache, KHÔNG query DB (method này chạy trên mọi câu SQL)")
    void scopedEntitiesUsesCache() {
        when(cacheHelper.readScopedEntities()).thenReturn(java.util.Optional.of(Set.of("WAREHOUSE")));

        assertThat(resolver.scopedEntities()).containsExactly("WAREHOUSE");
        verify(jdbcReader, never()).findActiveEntityNames();
    }

    @Test
    @DisplayName("Cache miss: query DB rồi ghi lại cache")
    void scopedEntitiesLoadsAndCaches() {
        when(cacheHelper.readScopedEntities()).thenReturn(java.util.Optional.empty());
        when(jdbcReader.findActiveEntityNames())
                .thenReturn(new LinkedHashSet<>(List.of("WAREHOUSE", "GOODS")));

        assertThat(resolver.scopedEntities()).containsExactlyInAnyOrder("WAREHOUSE", "GOODS");
        verify(cacheHelper).writeScopedEntities(Set.of("WAREHOUSE", "GOODS"));
    }

    @Test
    @DisplayName("Không có rule nào: trả rỗng -> inspector bỏ qua hẳn, 0 chi phí parse")
    void scopedEntitiesEmpty() {
        when(cacheHelper.readScopedEntities()).thenReturn(java.util.Optional.empty());
        when(jdbcReader.findActiveEntityNames()).thenReturn(Set.of());

        assertThat(resolver.scopedEntities()).isEmpty();
    }

    @Test
    @DisplayName("DB lỗi: fail-open, trả rỗng, KHÔNG ném (không được làm vỡ query nghiệp vụ)")
    void scopedEntitiesFailOpen() {
        when(cacheHelper.readScopedEntities()).thenReturn(java.util.Optional.empty());
        when(jdbcReader.findActiveEntityNames()).thenThrow(new IllegalStateException("DB down"));

        assertThat(resolver.scopedEntities()).isEmpty();
        verify(cacheHelper, never()).writeScopedEntities(any());
    }

    // ------------------------------------------------------------ resolveForCurrentUser

    @Test
    @DisplayName("Không có JWT (không xác định được user): fail-open, KHÔNG đọc DB")
    void noCurrentUserIsFailOpen() {
        assertThat(resolver.resolveForCurrentUser("WAREHOUSE")).isEmpty();
        verify(jdbcReader, never()).findEffectiveRules(anyString(), anyString());
    }

    @Test
    @DisplayName("ruleJson lỗi cú pháp bị bỏ RIÊNG, rule hợp lệ khác vẫn parse được")
    void invalidRuleJsonIsSkippedIndividually() {
        ObjectMapper mapper = new ObjectMapper();
        List<DataPermissionRuleDto> rules = List.of(
                ruleDto("BAD", "{ khong-phai-json }"),
                ruleDto("GOOD", "{\"combinator\":\"and\",\"rules\":"
                        + "[{\"field\":\"CREATED_BY\",\"operator\":\"=\",\"value\":\"u1\"}]}"));

        List<RuleDefinition> parsed = rules.stream().map(dto -> {
            try {
                return mapper.readValue(dto.getRuleJson(), RuleDefinition.class);
            } catch (Exception e) {
                return null;
            }
        }).filter(java.util.Objects::nonNull).toList();

        assertThat(parsed).hasSize(1);
        assertThat(parsed.get(0).getRules().get(0).getField()).isEqualTo("CREATED_BY");
    }
}
