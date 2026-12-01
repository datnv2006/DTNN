package com.fis.category.service;

import com.fis.category.dto.DataPermissionAssignmentDto;
import com.fis.category.dto.DataPermissionRuleDto;
import com.fis.category.entity.DataPermissionAssignment;
import com.fis.category.model.request.DataPermissionAssignmentFilterRequest;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.data.service.BaseService;

import java.util.List;

/**
 * @author system
 * @since 2026-08-04
 */
public interface DataPermissionAssignmentService extends BaseService<DataPermissionAssignment, Long> {

    DataPermissionAssignmentDto getAssignmentById(Long id);

    PageableResponse<DataPermissionAssignmentDto> searchAssignments(
            SearchRequest<DataPermissionAssignmentFilterRequest> request);

    DataPermissionAssignmentDto addNewAssignment(DataPermissionAssignmentDto dto);

    DataPermissionAssignmentDto updateAssignment(DataPermissionAssignmentDto dto);

    void deleteAssignment(Long id);

    DataPermissionAssignmentDto toggleStatus(Long id);

    /**
     * Rule hiệu lực (GLOBAL + USER) của 1 user cho 1 bảng, đã cache theo "thế hệ".
     * Được gọi từ {@code DataPermissionResolverImpl} trên đường enforcement.
     */
    List<DataPermissionRuleDto> resolveEffectiveRules(String entityName, String userId);
}
