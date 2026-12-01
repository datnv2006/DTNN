package com.fis.bpm.client.dto;

import lombok.Data;

import java.util.List;

/**
 * Bản sao phía client của {@code com.fis.bpm.read.model.WfDefinition} (bpm-service).
 * Trả bởi proxy {@code GET /bpm/read/flow-definition/{flowId}}.
 *
 * <p>Định nghĩa một luồng nghiệp vụ (cây bước) đọc từ BPMN đã deploy — thay cho
 * {@code FLOW_REGISTRY} khai cứng ở FE.
 *
 * @author system
 * @since 2026-08-21
 */
@Data
public class WfDefinitionDto {

    /** = {@code process.id} trong BPMN, cũng là process definition key. */
    private String flowId;

    /** = {@code process.name}; rỗng thì bằng {@link #flowId}. */
    private String flowName;

    /** {@code IMPORT} / {@code EXPORT}. */
    private String direction;

    /** {@code luong-thuc} / {@code vat-tu}. */
    private String goodsType;

    /** {@code dau-thau} / {@code truc-tiep} / {@code khac} / … */
    private String method;

    /** {@code dual} (tra cứu + tiến trình) hoặc {@code stepper}. */
    private String runnerMode;

    /** Version definition trong engine — tăng mỗi lần deploy lại. FE dùng làm khoá cache. */
    private int version;

    /** Id definition trong engine — để đọc lại đúng bản này cho hồ sơ cũ. */
    private String processDefinitionId;

    private List<WfNodeDto> rootNodes;
}
