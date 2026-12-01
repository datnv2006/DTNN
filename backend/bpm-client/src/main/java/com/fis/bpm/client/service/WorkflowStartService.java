package com.fis.bpm.client.service;

import com.fis.bpm.client.dto.EndResultDto;
import com.fis.bpm.client.dto.StartResultDto;
import org.springframework.lang.NonNull;
import org.springframework.lang.Nullable;

import java.util.Map;

/**
 * Thin proxy SDK for bpm-service's internal start-facade ({@code /bpm/start/*}).
 * Calls bpm-service's own endpoints (NOT {@code /engine-rest}) — write goes in-JVM inside
 * bpm-service, this is only the HTTP hop between business-service and bpm-service.
 * See phase-04-start-process-businesskey.md.
 *
 * @author system
 * @since 2026-07-06
 */
public interface WorkflowStartService {

    /**
     * Start a new process instance for the latest deployed version of {@code processKey}.
     *
     * @param processKey  process definition key ({@code bpmn:process id}) (not null/blank)
     * @param businessKey business key, convention {@code {entityType}:{entityId}} (not null/blank)
     * @param variables   process variables to seed the instance with (nullable)
     * @return the resulting process instance identifiers
     * @throws org.springframework.web.client.RestClientException mapped domain exception on 4xx/5xx
     *                                                            (e.g. no deployed definition -> BadRequestException)
     */
    @NonNull
    StartResultDto start(@NonNull String processKey, @NonNull String businessKey, @Nullable Map<String, Object> variables);

    /**
     * Check whether an active (not-yet-ended) process instance already exists for the given businessKey.
     *
     * @param businessKey business key, convention {@code {entityType}:{entityId}} (not null/blank)
     * @return {@code true} if at least one active instance has this businessKey
     */
    boolean existsActiveByBusinessKey(@NonNull String businessKey);

    /**
     * Kết thúc mọi instance đang chạy của {@code businessKey} mà không đi qua user task
     * (vd chứng từ được duyệt ngoài hệ thống). Chưa có instance nào: có {@code processKey} thì
     * bpm-service start rồi kết thúc ngay để lịch sử vẫn ghi nhận; không có thì không làm gì.
     *
     * @param businessKey business key (not null/blank)
     * @param reason      lý do kết thúc, lưu vào lịch sử Flowable (not null/blank)
     * @param processKey  process key để start khi chưa có instance (nullable)
     * @param variables   biến seed khi start (nullable)
     * @return các instance đã kết thúc
     */
    @NonNull
    EndResultDto endByBusinessKey(@NonNull String businessKey, @NonNull String reason,
                                  @Nullable String processKey, @Nullable Map<String, Object> variables);

    /**
     * Biến của instance đang chạy có tên bắt đầu bằng {@code prefix} (null = mọi biến). Instance không còn chạy ⇒ map rỗng.
     */
    @NonNull
    Map<String, Object> variables(@NonNull String processInstanceId, @Nullable String prefix);

    /** Đặt biến lên instance đang chạy (ghi đè biến cùng tên); instance không còn chạy ⇒ lỗi 400. */
    void setVariables(@NonNull String processInstanceId, @NonNull Map<String, Object> variables);
}
