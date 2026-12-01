package com.fis.approval.engine;

import com.fis.approval.model.ApprovalTarget;
import com.fis.approval.model.AssignedTask;
import com.fis.approval.resolve.ApproverResolver;
import com.fis.bpm.client.dto.TaskViewDto;
import com.fis.bpm.client.service.TaskFacadeService;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Giao MỌI task đang mở mà chưa có người nhận — bước song song mở nhiều task cùng lúc, mỗi task giao riêng.
 * Gọi sau khi start instance và sau mỗi lần hoàn tất một bước; không cần {@code TaskListener} trong engine.
 *
 * <p>Vai có <b>nhiều</b> người giữ ở đơn vị tìm được thì chặn kèm thông điệp, <b>không</b> lặng lẽ gán cho một người
 * trong nhóm — {@code bpm-client} chỉ có {@code claim(taskId, user)}, chưa gắn được nhóm ứng viên vào task đang chạy.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TaskAssigner {

    private final TaskFacadeService taskFacadeService;
    private final ApproverResolver approverResolver;
    private final MessageHelper messageHelper;

    /** Người nhận không cần chọn: đích danh, hoặc ứng viên duy nhất; null = phải chọn. */
    private static String soleUser(ApproverResolver.Assignment a) {
        if (a.assignee() != null) {
            return a.assignee();
        }
        return a.candidates().size() == 1 ? a.candidates().get(0) : null;
    }

    /** @return các task VỪA giao trong lượt này (task đã có người nhận từ trước không nằm trong danh sách) */
    public List<AssignedTask> assignOpen(ApprovalTarget target) {
        List<AssignedTask> assigned = new ArrayList<>();
        for (TaskViewDto task : taskFacadeService.activeTasksByBusinessKey(target.businessKey())) {
            if (task.getAssignee() != null && !task.getAssignee().isBlank()) {
                continue;
            }
            ApproverResolver.Assignment a =
                    approverResolver.resolve(target, task.getTaskDefinitionKey(), task.getName());
            String user = soleUser(a);
            if (user == null) {
                throw new ValidationException(messageHelper.getMessage("approval.roleScopeAmbiguous",
                        a.stepName(), a.candidateGroup(), String.join(", ", a.candidates())));
            }
            taskFacadeService.claim(task.getTaskId(), user);
            log.info("Giao bước {} của {} cho {}", task.getTaskDefinitionKey(), target.businessKey(), user);
            assigned.add(new AssignedTask(task.getTaskId(), task.getTaskDefinitionKey(), task.getName(), user));
        }
        return assigned;
    }
}
