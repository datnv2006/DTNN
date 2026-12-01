package com.fis.configengine.service.approval;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fis.approval.resolve.SignerPlanService;
import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.service.impl.DocWorkflowSupport;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/**
 * Trạng thái được phép của popup người ký: ĐỌC kế hoạch ký được cả ở Chờ duyệt (popup Phê duyệt — Ký số cần chân ký
 * k/n), còn LƯU người ký chỉ trước Gửi duyệt (Dự thảo / Từ chối).
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DocSignerPlanServiceStatusTest {

    @Mock
    private DocHeaderRepository docHeaderRepository;
    @Mock
    private DocApprovalEngineAdapter approvalAdapter;
    @Mock
    private DocWorkflowSupport workflow;
    @Mock
    private SignerPlanService signerPlanService;

    @InjectMocks
    private DocSignerPlanService service;

    @BeforeEach
    void setUp() {
        DocHeader doc = new DocHeader();
        doc.setDocHeaderId(7L);
        doc.setApprovalStatus(AppConstants.ApprovalStatus.PENDING);
        doc.setProcessKey("QLCL_VT");
        when(docHeaderRepository.findActiveById(7L)).thenReturn(Optional.of(doc));
    }

    @Test
    void planReadableWhilePending() {
        service.plan(7L);
        verify(workflow).requireStatusIn("businessMinutes", AppConstants.ApprovalStatus.PENDING,
                AppConstants.ApprovalStatus.DRAFT, AppConstants.ApprovalStatus.REJECTED,
                AppConstants.ApprovalStatus.PENDING);
        verify(signerPlanService).plan(any(), any());
    }

    @Test
    void saveStillOnlyBeforeSubmit() {
        service.save(7L, Map.of("step1", "user1"));
        verify(workflow).requireStatusIn("businessMinutes", AppConstants.ApprovalStatus.PENDING,
                AppConstants.ApprovalStatus.DRAFT, AppConstants.ApprovalStatus.REJECTED);
        verify(signerPlanService).save(any(), any(), anyMap(), any());
    }
}
