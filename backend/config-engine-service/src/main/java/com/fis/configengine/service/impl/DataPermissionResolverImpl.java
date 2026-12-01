package com.fis.configengine.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.configengine.dto.DataPermissionRuleDto;
import com.fis.configengine.repository.DataPermissionJdbcReader;
import com.fis.datapermission.model.RuleDefinition;
import com.fis.datapermission.spi.DataPermissionResolver;
import com.fis.security.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Cài đặt SPI {@link DataPermissionResolver} cho business-service — self-contained, KHÔNG gọi
 * admin-service (rule + assignment nằm trong schema dtnn_business).
 *
 * <p>Khác bản admin-service: chỉ xử lý SUBJECT_TYPE = GLOBAL và USER, nên KHÔNG cần đọc cây nhóm
 * và KHÔNG expand toán tử {@code intree} (người khai phải liệt kê đủ id).
 *
 * <p>Mọi method đều fail-open: không xác định được user / lỗi DB / rule không parse được thì trả
 * rỗng và log — enforcement bị bỏ chứ không làm vỡ nghiệp vụ.
 *
 * @author system
 * @since 2026-08-04
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class    DataPermissionResolverImpl implements DataPermissionResolver {

    private final DataPermissionJdbcReader jdbcReader;
    private final DataPermissionCacheHelper cacheHelper;
    private final ObjectMapper objectMapper;

    @Override
    public Set<String> scopedEntities() {
        Optional<Set<String>> cached = cacheHelper.readScopedEntities();
        if (cached.isPresent()) {
            return cached.get();
        }
        Set<String> entities;
        try {
            entities = jdbcReader.findActiveEntityNames();
        } catch (Exception e) {
            log.warn("Không đọc được danh sách bảng cần phân quyền (bỏ enforce): {}", e.getMessage());
            return Set.of();
        }
        cacheHelper.writeScopedEntities(entities);
        return entities;
    }

    @Override
    public List<RuleDefinition> resolveForCurrentUser(String entityName) {
        String userId = currentSubject();
        if (userId == null) {
            log.warn("Không xác định được user hiện tại khi phân quyền bảng {} -> bỏ enforce", entityName);
            return List.of();
        }
        List<DataPermissionRuleDto> rules = effectiveRules(entityName, userId);
        if (rules.isEmpty()) {
            return List.of();
        }
        List<RuleDefinition> result = new ArrayList<>();
        for (DataPermissionRuleDto dto : rules) {
            RuleDefinition definition = parse(dto);
            if (definition != null) {
                result.add(definition);
            }
        }
        return result;
    }

    /**
     * Rule hiệu lực của user cho 1 bảng, có cache theo "thế hệ".
     * Đọc bằng {@link DataPermissionJdbcReader} (JDBC thuần, connection riêng) chứ KHÔNG qua
     * repository JPA: method này chạy trong StatementInspector, lúc Hibernate đang chuẩn bị một
     * statement khác — dùng JPA ở đây là tái nhập vào session đang dở.
     */
    private List<DataPermissionRuleDto> effectiveRules(String entityName, String userId) {
        String entity = entityName == null ? "" : entityName.trim().toUpperCase();
        String cacheKey = cacheHelper.effectiveRulesKey(entity, userId);
        EffectiveRules cached = cacheHelper.read(cacheKey, EffectiveRules.class);
        if (cached != null && cached.getRules() != null) {
            return cached.getRules();
        }
        List<DataPermissionRuleDto> rules = jdbcReader.findEffectiveRules(entity, userId);
        cacheHelper.write(cacheKey, new EffectiveRules(rules));
        return rules;
    }

    /** Rule lỗi cú pháp bị bỏ RIÊNG, các rule khác của cùng user vẫn được áp. */
    private RuleDefinition parse(DataPermissionRuleDto dto) {
        if (dto.getRuleJson() == null || dto.getRuleJson().isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(dto.getRuleJson(), RuleDefinition.class);
        } catch (Exception e) {
            log.warn("Rule {} (bảng {}) có ruleJson không đọc được, bỏ rule này: {}",
                    dto.getRuleCode(), dto.getEntityName(), e.getMessage());
            return null;
        }
    }

    @Override
    public String currentSubject() {
        try {
            String subject = SecurityUtils.getSubject();
            return (subject == null || subject.isBlank()) ? null : subject;
        } catch (Exception e) {
            return null;
        }
    }
}
