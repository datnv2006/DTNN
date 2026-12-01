package com.fis.configengine.service.approval;

import com.fis.approval.engine.ApprovalEngine;
import com.fis.bpm.client.dto.TaskViewDto;
import com.fis.bpm.client.service.TaskFacadeService;
import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocSignatureRepository;
import com.fis.core.util.CoreUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * Cờ {@code canSign} của chứng từ: người đang đăng nhập là người được giao bước đang chờ ⇒ được Phê duyệt /
 * Từ chối (giống {@code ReportInstanceDto.canSign} của report-service). Tính lúc ĐỌC từ task Flowable, không lưu
 * cột, không tính ở đường ghi. FE dựa vào cờ này để ẩn nút; chặn thật vẫn là {@code ApprovalEngine.taskForCaller}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DocSignPermission {

    private final ApprovalEngine approvalEngine;
    private final TaskFacadeService taskFacadeService;
    private final DocApprovalEngineAdapter approvalAdapter;
    private final DocSignatureRepository signatureRepository;

    /** Chờ duyệt + ký trong hệ thống — chỉ trạng thái này mới có task để ký. */
    public static boolean isPending(DocHeader entity) {
        return entity != null
                && AppConstants.ApprovalStatus.PENDING.equals(entity.getApprovalStatus())
                && AppConstants.SignSubmitMode.INTERNAL.equals(entity.getSignSubmitMode());
    }

    /**
     * 1 chứng từ (màn chi tiết): cùng truy vấn với {@code ApprovalEngine.taskForCaller} — task đang mở của instance,
     * so assignee không phân biệt hoa thường ⇒ nút hiện đúng khi và chỉ khi API Phê duyệt cho qua.
     */
    public boolean canSign(DocHeader entity) {
        if (!isPending(entity)) {
            return false;
        }
        String username = CoreUtils.getUsername();
        if (username == null || username.isBlank()) {
            return false;
        }
        try {
            List<TaskViewDto> tasks = taskFacadeService.activeTasksByBusinessKey(businessKey(entity.getDocHeaderId()));
            if (tasks.stream().anyMatch(t -> t.getAssignee() == null || t.getAssignee().isBlank())) {
                tasks = assignStalled(entity, tasks);
            }
            return tasks.stream().anyMatch(t -> username.equalsIgnoreCase(t.getAssignee()));
        } catch (RuntimeException e) {
            // bpm-service lỗi thì chỉ ẩn nút ký, không làm hỏng màn chi tiết.
            log.warn("Không lấy được task đang chờ ký của chứng từ {}: {}", entity.getDocHeaderId(), e.getMessage());
            return false;
        }
    }

    /**
     * Người đang đăng nhập là người được giao một bước ĐANG MỞ của chứng từ (task Flowable, so assignee không phân biệt
     * hoa thường) — không xét trạng thái bản ghi, không giao lại bước treo. bpm-service lỗi ⇒ {@code false}.
     */
    public boolean isAssignedSigner(Long docHeaderId) {
        String username = CoreUtils.getUsername();
        if (docHeaderId == null || username == null || username.isBlank()) {
            return false;
        }
        try {
            return taskFacadeService.activeTasksByBusinessKey(businessKey(docHeaderId)).stream()
                    .anyMatch(t -> username.equalsIgnoreCase(t.getAssignee()));
        } catch (RuntimeException e) {
            log.warn("Không lấy được task đang chờ ký của chứng từ {}: {}", docHeaderId, e.getMessage());
            return false;
        }
    }

    /**
     * Người đang đăng nhập ĐÃ ký hoặc từ chối một bước của chứng từ (có dòng DOC_SIGNATURE do mình tạo) — FE khoá nút Từ chối.
     * Chỉ đọc, không đổi quyền; lỗi đọc ⇒ {@code false}.
     */
    public boolean signedByCurrentUser(Long docHeaderId) {
        String username = CoreUtils.getUsername();
        if (docHeaderId == null || username == null || username.isBlank()) {
            return false;
        }
        try {
            return signatureRepository.existsByOwnerTableAndOwnerIdAndCreatedByIgnoreCase(
                    AppConstants.DocOwnerTable.DOC_HEADER, docHeaderId, username);
        } catch (RuntimeException e) {
            log.warn("Không đọc được chữ ký của chứng từ {}: {}", docHeaderId, e.getMessage());
            return false;
        }
    }

    /**
     * Danh sách: id chứng từ có bước đang mở giao cho người đang đăng nhập — 1 lần gọi bpm cho cả trang. Không có
     * dòng nào đang chờ ký thì không gọi.
     */
    public Set<Long> signableIds(Collection<DocHeader> entities) {
        if (entities.stream().noneMatch(DocSignPermission::isPending)) {
            return Set.of();
        }
        try {
            return approvalEngine.signableOwnerIds(AppConstants.DocOwnerTable.DOC_HEADER, CoreUtils.getUsername());
        } catch (RuntimeException e) {
            log.warn("Không lấy được task đang chờ ký của {}: {}", CoreUtils.getUsername(), e.getMessage());
            return Set.of();
        }
    }

    /**
     * Bước đang mở chưa ai nhận: lượt Phê duyệt trước đã ký nhưng chưa giao được bước kế (cấu hình người ký) ⇒ mở chứng
     * từ thì giao lại + báo người ký. Cấu hình vẫn lỗi thì giữ nguyên, lần mở sau thử lại.
     */
    private List<TaskViewDto> assignStalled(DocHeader entity, List<TaskViewDto> tasks) {
        try {
            approvalEngine.assignStalled(
                    approvalAdapter.target(entity, entity.getProcessKey(), DocChosenSigners.Mode.LENIENT));
            return taskFacadeService.activeTasksByBusinessKey(businessKey(entity.getDocHeaderId()));
        } catch (RuntimeException e) {
            log.warn("Chưa giao lại được bước đang chờ của chứng từ {}: {}", entity.getDocHeaderId(), e.getMessage());
            return tasks;
        }
    }

    /**
     * Id chứng từ có bước đang mở giao cho người đang đăng nhập (không xét trạng thái bản ghi) — nguồn của luật danh sách
     * {@code hideUntilTurn}. Lỗi bpm-service được ném ra để nơi gọi tự quyết định (danh sách ẩn bản chưa đến lượt).
     */
    public Set<Long> openTaskOwnerIds() {
        return approvalEngine.signableOwnerIds(AppConstants.DocOwnerTable.DOC_HEADER, CoreUtils.getUsername());
    }

    public boolean canSign(DocHeader entity, Set<Long> signableIds) {
        return isPending(entity) && signableIds.contains(entity.getDocHeaderId());
    }

    private static String businessKey(Long docHeaderId) {
        return AppConstants.DocOwnerTable.DOC_HEADER + ":" + docHeaderId;
    }
}
