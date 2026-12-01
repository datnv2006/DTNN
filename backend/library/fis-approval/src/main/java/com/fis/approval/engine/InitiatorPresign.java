package com.fis.approval.engine;

import com.fis.approval.model.ApprovalTarget;
import com.fis.approval.model.AssignedTask;
import com.fis.approval.resolve.InitiatorStepFinder;
import com.fis.approval.store.SignatureStore;
import com.fis.bpm.client.dto.InstanceStateDto;
import com.fis.bpm.client.dto.TaskViewDto;
import com.fis.bpm.client.service.WorkflowReadFacadeService;
import com.fis.bpm.client.service.WorkflowStartService;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Chân người lập ký trước khi tới lượt ({@link ApprovalTarget#isInitiatorPresign()}, md QLCL Tổng quan §4): người lập là
 * chân thứ 3 thì ký chân thứ 3 ngay lúc gửi, trước chân 1, 2; tới lượt chân đó (Flowable vẫn đi tuần tự) bước được hoàn
 * tất luôn, không ký lại.
 *
 * <p>Dấu "đã ký trước" là BIẾN của instance ({@code presigned_<khoá bước> = người ký}), không phải dòng
 * {@code DOC_SIGNATURE}: dòng ký ghi được qua API lưu chứng từ, còn biến chỉ máy chủ đặt và mất theo instance — Từ chối
 * rồi gửi lại là instance mới, không còn dấu của vòng trước (review 02/11 H1, M1).</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class InitiatorPresign {

    /** Tiền tố biến instance đánh dấu chân đã ký trước. */
    static final String MARK_PREFIX = "presigned_";

    /**
     * Chỉ để CHẶN thêm (không bao giờ dùng để hoàn tất bước): người lập đã có dòng ký từ lúc start instance trừ độ lệch
     * đồng hồ giữa config-engine và bpm-service ⇒ đã ký một chân vòng này, không ký trước nữa.
     */
    static final Duration CLOCK_SKEW = Duration.ofSeconds(60);

    private final InitiatorStepFinder finder;
    private final SignatureStore signatureStore;
    private final WorkflowReadFacadeService workflowReadService;
    private final WorkflowStartService workflowStartService;

    /**
     * Chân {@code username} được ký trước ngay lúc này, hoặc null: không bật, đang có bước mở giao cho chính họ (ký như
     * thường), đã ký một chân trong vòng này (người lập chỉ ký trước MỘT chân), hoặc không là người nhận của bước nào còn lại.
     *
     * @param open bước đang mở của instance (không rỗng)
     */
    InitiatorStepFinder.Step pending(ApprovalTarget target, String username, List<TaskViewDto> open) {
        if (!target.isInitiatorPresign() || username == null || username.isBlank() || open.isEmpty()
                || open.stream().anyMatch(t -> username.equalsIgnoreCase(t.getAssignee()))) {
            return null;
        }
        InstanceStateDto state = state(open);
        // degraded: bpm không đọc được lịch sử ⇒ completedActivityIds rỗng, không loại được chân đã ký xong ⇒ không ký trước.
        LocalDateTime since = state == null || state.isDegraded() ? null : roundStart(state);
        if (since == null
                || signatureStore.signedSince(target.getOwnerTable(), target.getOwnerId(), null, username, since)
                || marks(open).values().stream().anyMatch(v -> username.equalsIgnoreCase(String.valueOf(v)))) {
            return null;
        }
        Set<String> excluded = new HashSet<>();
        open.forEach(t -> excluded.add(t.getTaskDefinitionKey()));
        if (state.getCompletedActivityIds() != null) {
            excluded.addAll(state.getCompletedActivityIds());
        }
        return finder.firstStepOf(target, username, excluded);
    }

    /** Đánh dấu {@code username} đã ký trước chân {@code stepKey} — gọi cùng lúc ghi dòng ký; lỗi thì ném để huỷ cả lượt ký. */
    void mark(List<TaskViewDto> open, String stepKey, String username) {
        workflowStartService.setVariables(open.get(0).getProcessInstanceId(), Map.of(MARK_PREFIX + stepKey, username));
    }

    /** Các bước trong {@code assigned} mà chính người nhận đã ký trước trong instance này (có dấu, đúng người). */
    List<AssignedTask> presigned(ApprovalTarget target, List<AssignedTask> assigned, List<TaskViewDto> open) {
        if (!target.isInitiatorPresign() || assigned.isEmpty() || open.isEmpty()) {
            return List.of();
        }
        Map<String, Object> marks = marks(open);
        return assigned.stream().filter(t -> t.assignee() != null
                && t.assignee().equalsIgnoreCase(String.valueOf(marks.get(MARK_PREFIX + t.taskDefKey())))).toList();
    }

    /** Dấu ký trước của instance; bpm lỗi ⇒ rỗng — coi như không có (người lập ký lại khi tới lượt), không chặn thao tác. */
    private Map<String, Object> marks(List<TaskViewDto> open) {
        String instanceId = open.get(0).getProcessInstanceId();
        if (instanceId == null) {
            return Map.of();
        }
        try {
            return workflowStartService.variables(instanceId, MARK_PREFIX);
        } catch (RuntimeException e) {
            log.warn("Không đọc được dấu ký trước của instance {}: {}", instanceId, e.getMessage());
            return Map.of();
        }
    }

    /** Trạng thái instance; bpm lỗi ⇒ null — coi như không có chân ký trước (ký như thường), không chặn thao tác. */
    private InstanceStateDto state(List<TaskViewDto> open) {
        String instanceId = open.get(0).getProcessInstanceId();
        if (instanceId == null) {
            return null;
        }
        try {
            return workflowReadService.instanceState(instanceId);
        } catch (RuntimeException e) {
            log.warn("Không đọc được instance {} để xét chân người lập ký trước: {}", instanceId, e.getMessage());
            return null;
        }
    }

    /** Giờ start instance theo múi giờ máy này (cùng múi với {@code DOC_SIGNATURE.SIGNED_AT}), đã trừ độ lệch đồng hồ. */
    private static LocalDateTime roundStart(InstanceStateDto state) {
        if (state.getStartTime() == null) {
            return null;
        }
        return state.getStartTime().atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime().minus(CLOCK_SKEW);
    }
}
