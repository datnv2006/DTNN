package com.fis.bpm.start.service;

import com.fis.bpm.start.model.EndResult;
import com.fis.bpm.start.model.StartResult;
import org.springframework.lang.NonNull;
import org.springframework.lang.Nullable;

import java.util.Map;

/**
 * In-JVM write-facade over the embedded Flowable engine — start a process instance with a
 * businessKey, and query active-instance existence by businessKey (for the "1 active
 * instance per record" guard). No REST hop, no business-domain knowledge (entity-agnostic,
 * engine-focused only), mirroring {@code com.fis.bpm.deploy.WorkflowDeployService}.
 * See phase-04-start-process-businesskey.md.
 *
 * @author system
 * @since 2026-07-06
 */
public interface WorkflowStartService {

    /**
     * Start a new process instance for the latest deployed version of {@code processKey},
     * attaching {@code businessKey} and seeding {@code variables}.
     *
     * @param processKey  process definition key ({@code bpmn:process id}) (not null/blank)
     * @param businessKey business key, convention {@code {entityType}:{entityId}} (not null/blank)
     * @param variables   process variables to seed the instance with (nullable)
     * @return the resulting process instance identifiers
     * @throws com.fis.core.exception.BadRequestException when {@code processKey}/{@code businessKey}
     *                                                     is blank or the engine rejects the start
     *                                                     (e.g. no deployed definition for the key)
     */
    @NonNull
    StartResult start(@NonNull String processKey, @NonNull String businessKey, @Nullable Map<String, Object> variables);

    /**
     * Check whether an active (not-yet-ended) process instance already exists for the given
     * businessKey — used by the caller to enforce "1 active instance per business record".
     *
     * @param businessKey business key, convention {@code {entityType}:{entityId}} (not null/blank)
     * @return {@code true} if at least one active instance has this businessKey
     */
    boolean existsActiveByBusinessKey(@NonNull String businessKey);

    /**
     * Kết thúc MỌI instance đang chạy (active lẫn suspended) của {@code businessKey} mà không đi
     * qua user task — task đang mở bị xoá khỏi hộp việc, {@code reason} lưu vào lịch sử.
     * Không có instance nào thì: có {@code processKey} → start rồi kết thúc ngay trong cùng
     * transaction; không có → không làm gì.
     *
     * @param businessKey business key (not null/blank)
     * @param reason      lý do kết thúc (not null/blank)
     * @param processKey  process key để start khi chưa có instance (nullable)
     * @param variables   biến seed khi start (nullable)
     * @return các instance đã kết thúc
     * @throws com.fis.core.exception.BadRequestException tham số thiếu hoặc engine từ chối
     */
    @NonNull
    EndResult endByBusinessKey(@NonNull String businessKey, @NonNull String reason,
                               @Nullable String processKey, @Nullable Map<String, Object> variables);

    /**
     * Biến của instance đang chạy có tên bắt đầu bằng {@code prefix} (null/rỗng = mọi biến). Instance không còn chạy ⇒
     * map rỗng (biến sống theo instance — vòng duyệt đã kết thúc thì không còn gì).
     *
     * @throws com.fis.core.exception.BadRequestException thiếu {@code processInstanceId}
     */
    @NonNull
    Map<String, Object> variables(String processInstanceId, @Nullable String prefix);

    /**
     * Đặt biến lên instance đang chạy (ghi đè biến cùng tên).
     *
     * @throws com.fis.core.exception.BadRequestException thiếu tham số hoặc instance không còn chạy
     */
    void setVariables(String processInstanceId, Map<String, Object> variables);
}
