package com.fis.report.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReportGroupDto {

    private Long reportGroupId;
    private String code;
    private String name;
    private String description;
    private Long parentId;
    private boolean parentIdSpecified;
    /** Tên nhóm cha (chỉ để hiển thị). */
    private String parentName;
    private Integer status;
    private String createdBy;
    private LocalDateTime createdAt;
    private String updatedBy;
    private LocalDateTime updatedAt;

    public void setParentId(Long parentId) {
        this.parentId = parentId;
        this.parentIdSpecified = true;
    }

    @JsonIgnore
    public boolean isParentIdSpecified() {
        return parentIdSpecified;
    }
}
