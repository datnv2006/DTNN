package com.fis.category.service;

import com.fis.bpm.client.dto.ProcessDefinitionViewDto;
import com.fis.category.model.request.WfDraftDeployRequest;

/**
 * Đồng bộ bản thiết kế quy trình ({@code WF_DRAFT}) vào engine Flowable qua bpm-client.
 *
 * <p>Tách khỏi {@link WfDraftService} vì phụ thuộc engine: {@code WfDraftService} chỉ lưu/đọc bản
 * thiết kế, không biết engine có tồn tại hay không.
 *
 * @author hanx4
 * @since 2026-10-02
 */
public interface WfDraftDeployService {

    /**
     * Nạp XML đã lưu của {@code processKey} vào engine rồi đặt {@code DRAFT_STATUS = PUBLISHED}.
     * Engine từ chối thì ném lỗi, trạng thái giữ nguyên.
     */
    ProcessDefinitionViewDto deploy(WfDraftDeployRequest request);
}
