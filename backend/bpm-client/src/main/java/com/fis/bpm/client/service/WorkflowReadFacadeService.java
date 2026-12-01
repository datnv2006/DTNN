package com.fis.bpm.client.service;

import com.fis.bpm.client.dto.ApprovalSourceDto;
import com.fis.bpm.client.dto.ApprovalStepDefDto;
import com.fis.bpm.client.dto.InstanceStateDto;
import com.fis.bpm.client.dto.InstanceSummaryDto;
import com.fis.bpm.client.dto.WfDefinitionDto;
import org.springframework.lang.NonNull;
import org.springframework.lang.Nullable;

import java.util.List;

/**
 * Thin proxy SDK for bpm-service's internal read-facade ({@code /bpm/read/*}).
 * Callers (business-service) get a single aggregated response per screen instead of
 * fanning out multiple Flowable REST calls. See phase-07-bpm-service-read-facade.md.
 *
 * @author Phuc Vu Minh
 * @since 06/07/2026
 */
public interface WorkflowReadFacadeService {

    /**
     * List process instances, optionally filtered by definition key and running/finished state.
     *
     * @param procDefKey optional process definition key filter
     * @param active     optional filter: true = running only, false = finished only, null = both
     * @return instance summaries (never null, possibly empty)
     */
    @NonNull
    List<InstanceSummaryDto> listInstances(@Nullable String procDefKey, @Nullable Boolean active);

    /**
     * Get aggregated token/diagram state for a single process instance.
     *
     * @param instanceId process instance id (runtime or historic)
     * @return aggregated state, or {@code null} if the instance does not exist
     */
    @Nullable
    InstanceStateDto instanceState(@NonNull String instanceId);

    /**
     * Get aggregated approval source data (diagram state + historic tasks + decision vars)
     * for a business record, resolved by businessKey.
     *
     * @param businessKey business key, convention {@code {entityType}:{entityId}}
     * @return aggregated approval source (never null; {@code instanceFound=false} if no process started)
     */
    @NonNull
    ApprovalSourceDto approvalSource(@NonNull String businessKey);

    /**
     * List the userTask steps of the LATEST deployed process definition for a key (in flow order).
     *
     * @param procDefKey process definition key
     * @return ordered approval steps (never null, possibly empty)
     */
    @NonNull
    List<ApprovalStepDefDto> definitionSteps(@NonNull String procDefKey);

    /**
     * Như {@link #definitionSteps(String)} nhưng GHIM theo version instance: {@code businessKey} đang có process
     * instance chạy thì đọc bước từ definition instance đó đã start (deploy lại quy trình không đổi người ký bước chưa
     * tới); chưa có instance đang chạy thì bản latest (= bản instance mới sẽ start).
     *
     * @param businessKey null/blank = như {@link #definitionSteps(String)}
     */
    @NonNull
    List<ApprovalStepDefDto> definitionSteps(@NonNull String procDefKey, String businessKey);

    /**
     * Đọc CÂY BƯỚC nghiệp vụ của một luồng từ BPMN đã deploy.
     *
     * <p>Thay cho cấu hình khai cứng ở FE. Chỉ đọc ĐỊNH NGHĨA — không khởi tạo process instance.
     *
     * @param flowId {@code process.id} trong BPMN (= process definition key), vd {@code lt-dau-thau}
     * @return cây bước; {@code null} khi chưa deploy luồng nào mang key đó (bpm-service trả 404)
     */
    @Nullable
    WfDefinitionDto flowDefinition(@NonNull String flowId);
}
