package com.fis.bpm.client.model.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request payload for the deploy-facade proxy {@code POST /bpm/deploy}.
 * Mirrors bpm-service {@code com.fis.bpm.deploy.model.DeployRequest}.
 *
 * @author system
 * @since 2026-07-06
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WorkflowDeployRequest {

    /**
     * Process definition key ({@code bpmn:process id}); also used as the deployment resource name.
     */
    private String key;

    /**
     * Deployment display name (defaults to {@code key} on the bpm-service side if blank).
     */
    private String name;

    /**
     * Raw BPMN 2.0 XML content.
     */
    private String bpmnXml;

    /**
     * Khoá quy trình trước khi sửa; bỏ trống = tạo mới. bpm-service dùng nó để từ chối khoá
     * đã thuộc quy trình khác — xem {@code com.fis.bpm.deploy.model.DeployRequest#getOriginalKey()}.
     */
    private String originalKey;
}
