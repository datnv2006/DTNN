package com.fis.category.service;

import com.fis.category.dto.DataPermissionRuleDto;
import com.fis.category.entity.DataPermissionRule;
import com.fis.category.model.request.DataPermissionRuleFilterRequest;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.data.service.BaseService;

import java.util.List;

/**
 * @author system
 * @since 2026-08-04
 */
public interface DataPermissionRuleService extends BaseService<DataPermissionRule, Long> {

    DataPermissionRuleDto getRuleById(Long id);

    PageableResponse<DataPermissionRuleDto> searchRules(SearchRequest<DataPermissionRuleFilterRequest> request);

    DataPermissionRuleDto addNewRule(DataPermissionRuleDto dto);

    DataPermissionRuleDto updateRule(DataPermissionRuleDto dto);

    void deleteRule(Long id);

    DataPermissionRuleDto toggleStatus(Long id);

    /** Rule đang hoạt động của 1 bảng (nguồn dropdown khi gán assignment). */
    List<DataPermissionRuleDto> getActiveRulesByEntity(String entityName);

    /** Tập bảng ĐANG bị enforce (có rule status=1) — để soi hiện trạng. */
    List<String> getScopedEntities();

    /**
     * Danh sách bảng hợp lệ để khai rule, lấy từ metadata JPA (không hardcode).
     * Khai ENTITY_NAME ngoài danh sách này thì rule sẽ không bao giờ có tác dụng.
     */
    List<String> getAllowedEntityTables();

    /**
     * Danh sách cột của 1 bảng để build query trong frontend.
     * Trả về metadata: field name, label, type (NUMBER/VARCHAR/DATE/TIMESTAMP).
     */
    List<EntityColumnMetadata> getEntityColumns(String entityName);

    /** DTO metadata cột */
    record EntityColumnMetadata(String field, String label, String type) {}
}
