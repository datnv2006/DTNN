package com.fis.bpm.deploy.service;

import com.fis.bpm.deploy.model.ProcessDefinitionView;
import org.springframework.lang.NonNull;

import java.util.List;

/**
 * In-JVM write-facade over the embedded Flowable engine — deploy BPMN XML and read back
 * process definitions. No REST hop, no business-domain knowledge (entity-agnostic,
 * engine-focused only), mirroring {@code com.fis.bpm.read.WorkflowReadFacadeService}.
 * See phase-02-deploy-and-definitions.md.
 *
 * @author system
 * @since 2026-07-06
 */
public interface WorkflowDeployService {

    /**
     * Deploy a BPMN 2.0 XML resource. The engine auto-bumps the version for an existing key
     * (duplicate-filtering enabled — deploying byte-identical XML again does not bump version).
     *
     * <p><b>Chặn trùng khoá.</b> Lên phiên bản là tính năng, nhưng chỉ đúng khi người dùng
     * <i>cố ý</i> sửa quy trình đó. {@code originalKey} phân biệt hai ý định; xem
     * {@link com.fis.bpm.deploy.model.DeployRequest#getOriginalKey()}.
     *
     * @param key         process definition key ({@code bpmn:process id}); also the deployment resource name
     * @param name        deployment display name (falls back to {@code key} when blank)
     * @param bpmnXml     raw BPMN 2.0 XML content (not null/blank)
     * @param originalKey khoá trước khi sửa; {@code null} = tạo mới
     * @return the resulting (or unchanged, if duplicate-filtered) process definition
     * @throws com.fis.core.exception.BadRequestException when the XML is invalid/unparsable by the engine,
     *                                                   or when {@code key} đã thuộc quy trình khác
     */
    @NonNull
    ProcessDefinitionView deploy(@NonNull String key, String name, @NonNull String bpmnXml, String originalKey);

    /**
     * List the latest version of every deployed process definition.
     *
     * @return process definitions, empty list if none deployed
     */
    @NonNull
    List<ProcessDefinitionView> listLatestDefinitions();

    /**
     * Tạm dừng MỌI phiên bản của {@code key} trong engine — dùng khi xoá (mềm) quy trình.
     *
     * <p>Sau khi dừng: không khởi động được hồ sơ mới theo khoá này; hồ sơ đang chạy dở vẫn đi tiếp
     * tới hết (không truyền {@code suspendProcessInstances}). Khoá vẫn bị giữ, nên không ai tạo được
     * quy trình mới trùng khoá đã xoá.
     *
     * @param key process definition key
     * @return số phiên bản vừa bị dừng; 0 nếu khoá chưa từng deploy hoặc đã dừng hết từ trước
     */
    int suspendByKey(@NonNull String key);
}
