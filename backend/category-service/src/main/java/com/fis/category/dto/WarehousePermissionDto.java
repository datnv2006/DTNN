package com.fis.category.dto;

import java.time.LocalDateTime;
import java.util.List;

/** Hợp đồng của màn phân quyền kho; không nhận thông tin người dùng từ client để lưu. */
public final class WarehousePermissionDto {
    private WarehousePermissionDto() { }

    public record User(String userId, String employeeCode, String username, String fullName,
                       String orgUnitName, String positionName, boolean active) { }
    public record UserPage(List<User> content, long totalElements, int page, int size) { }
    public record Node(Long id, String code, String name, String whLevel, Long parentId, int status,
                       long assignedCount, List<Node> children) { }
    public record Assignment(Long id, String userId, Long warehouseId, User user, boolean canView,
                             boolean canEdit, int status, String createdBy, LocalDateTime createdAt,
                             String updatedBy, LocalDateTime updatedAt) { }
    public record Source(Long permissionId, Long warehouseId, String warehouseName, String warehouseCode,
                         boolean canView, boolean canEdit, boolean inherited) { }
    public record Effective(String userId, User user, boolean canView, boolean canEdit, List<Source> sources) { }
    public record Panel(List<Assignment> direct, List<Effective> effective) { }
    public record Add(List<String> userIds) { }
    public record Update(Boolean canView, Boolean canEdit, Integer status) { }
}
