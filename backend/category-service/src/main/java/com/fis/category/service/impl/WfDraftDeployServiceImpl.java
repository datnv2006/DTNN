package com.fis.category.service.impl;

import com.fis.bpm.client.dto.ProcessDefinitionViewDto;
import com.fis.bpm.client.service.WorkflowDeployService;
import com.fis.category.constants.AppConstants.WfDraftStatus;
import com.fis.category.dto.WfDraftDto;
import com.fis.category.entity.WfDraft;
import com.fis.category.model.request.WfDraftDeployRequest;
import com.fis.category.repository.WfDraftRepository;
import com.fis.category.service.WfDraftDeployService;
import com.fis.category.service.WfDraftService;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import jakarta.validation.ValidationException;
import java.time.ZoneId;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Xem {@link WfDraftDeployService}.
 *
 * <p>{@link WorkflowDeployService} lấy qua {@link ObjectProvider}: bean của bpm-client gắn
 * {@code @ConditionalOnBean}, thiếu cấu hình {@code bpm.client} thì inject thẳng sẽ làm sập cả
 * category-service lúc khởi động, kéo theo mọi màn danh mục. Ở đây chỉ nút Đồng bộ báo lỗi.
 *
 * @author hanx4
 * @since 2026-10-02
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WfDraftDeployServiceImpl implements WfDraftDeployService {

    private final WfDraftService wfDraftService;
    private final WfDraftRepository repo;
    private final ObjectProvider<WorkflowDeployService> workflowDeployService;
    private final MessageHelper messageHelper;

    @Override
    @Transactional
    public ProcessDefinitionViewDto deploy(WfDraftDeployRequest request) {
        WorkflowDeployService engine = workflowDeployService.getIfAvailable();
        if (engine == null) {
            throw new ValidationException(messageHelper.getMessage("wfDraft.deploy.engineUnavailable"));
        }
        // Đọc qua WfDraftService: cùng luật validate processKey + đọc XML từ MinIO như màn designer.
        WfDraftDto draft = wfDraftService.getWfDraftByProcessKey(request == null ? null : request.getProcessKey());

        // Gọi engine TRƯỚC khi đổi trạng thái: engine từ chối XML thì ném ra ngay, WF_DRAFT giữ nguyên.
        ProcessDefinitionViewDto definition = engine.deploy(
                draft.getProcessKey(), draft.getName(), draft.getBpmnXml(), request.getOriginalKey());

        WfDraft entity = repo.findById(draft.getId())
                .orElseThrow(() -> new ValidationException(messageHelper.getMessage("wfDraft.notFound")));
        entity.setDraftStatus(WfDraftStatus.PUBLISHED);
        entity.setUpdatedBy(CoreUtils.getUsername());
        entity.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        repo.save(entity);

        log.info("Đồng bộ quy trình BPMN processKey={} vào engine, definition={} version={}",
                draft.getProcessKey(), definition == null ? null : definition.getId(),
                definition == null ? null : definition.getVersion());
        return definition;
    }
}
