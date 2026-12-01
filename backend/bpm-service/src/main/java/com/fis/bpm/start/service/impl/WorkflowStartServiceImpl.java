package com.fis.bpm.start.service.impl;

import com.fis.bpm.start.model.EndResult;
import com.fis.bpm.start.model.StartResult;
import com.fis.bpm.start.service.WorkflowStartService;
import com.fis.core.exception.BadRequestException;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.flowable.common.engine.api.FlowableException;
import org.flowable.common.engine.api.FlowableObjectNotFoundException;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.runtime.ProcessInstance;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@link WorkflowStartService} implementation backed directly by Flowable's embedded
 * {@link RuntimeService} — no REST hop. Mirrors
 * {@code com.fis.bpm.deploy.service.impl.WorkflowDeployServiceImpl}.
 *
 * @author system
 * @since 2026-07-06
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WorkflowStartServiceImpl implements WorkflowStartService {

    /** {@code ACT_HI_PROCINST.DELETE_REASON_} là NVARCHAR2(2000) trong DDL Oracle của Flowable. */
    private static final int MAX_DELETE_REASON_LENGTH = 2000;

    private final RuntimeService runtimeService;

    @NonNull
    @Override
    public StartResult start(@NonNull String processKey, @NonNull String businessKey, @Nullable Map<String, Object> variables) {
        if (!StringUtils.hasText(processKey)) {
            throw new BadRequestException("Process definition key must not be empty");
        }
        if (!StringUtils.hasText(businessKey)) {
            throw new BadRequestException("Business key must not be empty");
        }

        Map<String, Object> vars = variables != null ? variables : Collections.emptyMap();

        ProcessInstance instance;
        try {
            instance = runtimeService.startProcessInstanceByKey(processKey, businessKey, vars);
        } catch (FlowableObjectNotFoundException ex) {
            log.warn("Start failed, no deployed definition for key='{}': {}", processKey, ex.getMessage());
            throw new BadRequestException("Không tìm thấy process definition đã deploy cho key: " + processKey, ex);
        } catch (FlowableException ex) {
            log.warn("Start failed for key='{}' businessKey='{}': {}", processKey, businessKey, ex.getMessage());
            throw new BadRequestException("Start process thất bại: " + ex.getMessage(), ex);
        }

        log.info("Started processKey='{}' businessKey='{}' -> instanceId='{}'",
                processKey, businessKey, instance.getId());

        return StartResult.builder()
                .processInstanceId(instance.getId())
                .businessKey(instance.getBusinessKey())
                .processDefinitionId(instance.getProcessDefinitionId())
                .build();
    }

    @Override
    public boolean existsActiveByBusinessKey(@NonNull String businessKey) {
        if (!StringUtils.hasText(businessKey)) {
            throw new BadRequestException("Business key must not be empty");
        }
        long count = runtimeService.createProcessInstanceQuery()
                .processInstanceBusinessKey(businessKey)
                .active()
                .count();
        return count > 0;
    }

    /**
     * Start + delete nằm trong CÙNG transaction: delete lỗi thì instance vừa start cũng rollback,
     * không để lại task mồ côi trong hộp việc.
     */
    @NonNull
    @Override
    @Transactional
    public EndResult endByBusinessKey(String businessKey, String reason,
                                      @Nullable String processKey, @Nullable Map<String, Object> variables) {
        // Cố ý KHÔNG gắn lombok @NonNull: thiếu tham số phải ra 400 (BadRequest), không phải NPE → 500.
        if (!StringUtils.hasText(businessKey)) {
            throw new BadRequestException("Business key must not be empty");
        }
        if (!StringUtils.hasText(reason)) {
            throw new BadRequestException("End reason must not be empty");
        }
        if (reason.length() > MAX_DELETE_REASON_LENGTH) {
            throw new BadRequestException("End reason must not exceed " + MAX_DELETE_REASON_LENGTH + " characters");
        }

        // Không gọi .active(): instance đang suspended cũng phải kết thúc, nếu không task vẫn treo.
        // excludeSubprocesses: instance con (callActivity) bị xoá theo cha; xoá con trước thì cha
        // lại chạy sang bước kế tiếp trước khi kịp xoá.
        List<String> ids = runtimeService.createProcessInstanceQuery()
                .processInstanceBusinessKey(businessKey)
                .excludeSubprocesses(true)
                .list()
                .stream()
                .map(ProcessInstance::getId)
                .toList();

        boolean startedForRecord = false;
        if (ids.isEmpty()) {
            if (!StringUtils.hasText(processKey)) {
                log.info("End skipped, no running instance for businessKey='{}' and no processKey", businessKey);
                return EndResult.builder().processInstanceIds(List.of()).startedForRecord(false).build();
            }
            ids = List.of(start(processKey, businessKey, variables).getProcessInstanceId());
            startedForRecord = true;
        }

        for (String id : ids) {
            try {
                runtimeService.deleteProcessInstance(id, reason);
            } catch (FlowableObjectNotFoundException ex) {
                // Đã tự kết thúc (luồng không có bước chờ nào) — đích "không còn chạy" đã đạt.
                log.info("Instance '{}' already ended, nothing to delete", id);
            } catch (FlowableException ex) {
                log.warn("End failed for instanceId='{}' businessKey='{}': {}", id, businessKey, ex.getMessage());
                throw new BadRequestException("Kết thúc process thất bại: " + ex.getMessage(), ex);
            }
        }

        log.info("Ended businessKey='{}' instanceIds={} startedForRecord={} reason='{}'",
                businessKey, ids, startedForRecord, reason);
        return EndResult.builder().processInstanceIds(ids).startedForRecord(startedForRecord).build();
    }

    @NonNull
    @Override
    public Map<String, Object> variables(String processInstanceId, @Nullable String prefix) {
        if (!StringUtils.hasText(processInstanceId)) {
            throw new BadRequestException("Process instance id must not be empty");
        }
        Map<String, Object> all;
        try {
            all = runtimeService.getVariables(processInstanceId);
        } catch (FlowableObjectNotFoundException ex) {
            return Collections.emptyMap();
        }
        Map<String, Object> result = new LinkedHashMap<>();
        all.forEach((name, value) -> {
            if (!StringUtils.hasText(prefix) || name.startsWith(prefix)) {
                result.put(name, value);
            }
        });
        return result;
    }

    @Override
    public void setVariables(String processInstanceId, Map<String, Object> variables) {
        if (!StringUtils.hasText(processInstanceId)) {
            throw new BadRequestException("Process instance id must not be empty");
        }
        if (variables == null || variables.isEmpty()) {
            throw new BadRequestException("Variables must not be empty");
        }
        try {
            runtimeService.setVariables(processInstanceId, variables);
        } catch (FlowableObjectNotFoundException ex) {
            throw new BadRequestException("Instance không còn chạy: " + processInstanceId, ex);
        } catch (FlowableException ex) {
            log.warn("Set variables failed for instanceId='{}': {}", processInstanceId, ex.getMessage());
            throw new BadRequestException("Đặt biến quy trình thất bại: " + ex.getMessage(), ex);
        }
        log.info("Set variables {} on instanceId='{}'", variables.keySet(), processInstanceId);
    }
}
