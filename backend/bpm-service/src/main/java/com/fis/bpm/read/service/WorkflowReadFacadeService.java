package com.fis.bpm.read.service;

import com.fis.bpm.read.model.ApprovalSource;
import com.fis.bpm.read.model.ApprovalStepDef;
import com.fis.bpm.read.model.InstanceState;
import com.fis.bpm.read.model.InstanceSummary;
import com.fis.bpm.read.model.WfDefinition;
import org.springframework.lang.NonNull;
import org.springframework.lang.Nullable;

import java.util.List;

/**
 * In-JVM aggregation of Flowable engine reads (Repository/Runtime/History services) into
 * single responses, so {@code business-service} makes exactly 1 network hop per screen
 * instead of fanning out 6-7 sequential engine calls. See phase-07-bpm-service-read-facade.md.
 *
 * @author Phuc Vu Minh
 * @since 06/07/2026
 */
public interface WorkflowReadFacadeService {

    /**
     * List process instances, optionally filtered by definition key and running/finished state.
     *
     * @param procDefKey optional process definition key filter
     * @param active     optional filter: {@code true} = only running instances (runtime query),
     *                   {@code false} = only finished instances (historic query),
     *                   {@code null} = both (running + finished, deduplicated by instance id)
     * @return instance summaries, empty list if none found
     */
    @NonNull
    List<InstanceSummary> listInstances(@Nullable String procDefKey, @Nullable Boolean active);

    /**
     * Aggregate token/diagram state for a single process instance (Monitor screen).
     *
     * @param instanceId process instance id (runtime or historic)
     * @return aggregated state, or {@code null} if the instance does not exist (runtime or historic)
     */
    @Nullable
    InstanceState instanceState(@NonNull String instanceId);

    /**
     * Resolve an instance by business key (runtime first, then historic fallback) and aggregate
     * everything {@code business-service} needs to build the {@code ApprovalHistory} contract.
     *
     * @param businessKey business key, convention {@code {entityType}:{entityId}}
     * @return aggregated approval source; {@link ApprovalSource#isInstanceFound()} is {@code false}
     *         when the business record has not started a process yet (never {@code null})
     */
    @NonNull
    ApprovalSource approvalSource(@NonNull String businessKey);

    /**
     * List the BPMN {@code userTask} steps of the LATEST deployed process definition for a key,
     * in flow order (BFS from the StartEvent). Powers the FE "approver count" badge +
     * approver-assignment dialog.
     *
     * <p>Degrade-safe: returns an EMPTY list when the process definition or its BPMN model
     * cannot be resolved — callers treat this as "no steps", not an error (never {@code null}).</p>
     *
     * @param procDefKey process definition key
     * @return ordered approval steps, empty list if none resolved
     */
    @NonNull
    List<ApprovalStepDef> definitionSteps(@NonNull String procDefKey);

    /**
     * Như {@link #definitionSteps(String)} nhưng GHIM theo version của instance: nếu {@code businessKey} đang có
     * process instance chạy thì đọc bước từ definition instance đó đã start (triển khai lại quy trình không đổi
     * người ký bước chưa tới); chưa có instance đang chạy thì dùng bản latest (= bản instance mới sẽ start).
     *
     * @param businessKey null/blank = như {@link #definitionSteps(String)}
     */
    @NonNull
    List<ApprovalStepDef> definitionSteps(@NonNull String procDefKey, @Nullable String businessKey);

    /**
     * Đọc CÂY BƯỚC nghiệp vụ của một luồng từ BPMN đã deploy (bản {@code latestVersion}).
     *
     * <p>Thay cho cấu hình khai cứng ở FE ({@code services/workflow-config/flows/*.ts}). Runner
     * gọi endpoint này để dựng tab tra cứu + cây tiến trình, thay vì đọc hằng số trong code.
     *
     * <p><b>Chỉ đọc ĐỊNH NGHĨA, không chạm runtime.</b> Không có process instance nào được khởi
     * tạo cho tầng luồng — trạng thái từng bước vẫn suy từ {@code APPROVAL_STATUS} của bản ghi
     * nghiệp vụ. Xem {@link com.fis.bpm.read.model.WfNode} để biết vì sao tách như vậy.
     *
     * @param flowId {@code process.id} trong BPMN (= process definition key), vd {@code lt-dau-thau}
     * @return cây bước; {@code null} khi chưa deploy definition nào mang key đó
     */
    @Nullable
    WfDefinition flowDefinition(@NonNull String flowId);
}
