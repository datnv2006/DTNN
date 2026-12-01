package com.fis.configengine.service.impl;

import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.model.request.DocSubmitRequestDto;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.service.DocConfiguredAccessService;
import com.fis.configengine.service.DocTypeConfigService;
import com.fis.configengine.service.DocTypePolicyService;
import com.fis.configengine.service.StockPostingService;
import com.fis.configengine.service.approval.DocExtSignService;
import com.fis.configengine.service.validation.DocFieldPolicyService;
import com.fis.configengine.service.validation.DocFieldValidationService;
import com.fis.configengine.service.validation.DocSourceMembershipValidator;
import com.fis.configengine.service.validation.DocUniqueValueChecker;
import com.fis.configengine.service.validation.StockKeyRequirementValidator;
import com.fis.core.helper.MessageHelper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Gửi duyệt loại chứng từ ký qua QLVB: văn bản PHẢI được dựng khi chứng từ còn Dự thảo. 14/10 đặt Chờ duyệt (để giữ hàng)
 * trước lúc dựng ⇒ {@code renderAndStore} báo "đã chốt", mọi lần gửi QLVB lỗi tới 28/10.
 */
class DocHeaderSubmitQlvbOrderTest {

    private final DocHeaderServiceImpl service = mock(DocHeaderServiceImpl.class, CALLS_REAL_METHODS);
    private final DocExtSignService extSign = mock(DocExtSignService.class);
    private final StockPostingService stockPosting = mock(StockPostingService.class);

    @Test
    @DisplayName("Gửi QLVB: dựng văn bản khi còn Dự thảo, rồi mới Chờ duyệt + giữ hàng, cuối cùng gửi đúng file đã dựng")
    void rendersWhileDraftThenHoldsStockThenSends() {
        MessageHelper messages = mock(MessageHelper.class, invocation -> invocation.getArgument(0));
        DocTypeConfigService configService = mock(DocTypeConfigService.class);
        DocTypeConfigDto config = new DocTypeConfigDto();
        config.setCode("VB_QD");
        config.setFields(List.of());
        config.setGrids(List.of());
        config.setRules(List.of());
        when(configService.fetch("VB_QD")).thenReturn(config);
        DocWorkflowSupport workflow = mock(DocWorkflowSupport.class);
        DocHeaderRepository repo = mock(DocHeaderRepository.class);
        DocHeader header = new DocHeader();
        header.setDocHeaderId(7L);
        header.setDocTypeCode("VB_QD");
        header.setApprovalStatus("DuThao");
        when(repo.findByIdForUpdate(7L)).thenReturn(Optional.of(header));
        when(workflow.getAttrs(header)).thenReturn(Map.of());
        when(workflow.getGridAttrs(7L)).thenReturn(Map.of());

        ReflectionTestUtils.setField(service, "repo", repo);
        ReflectionTestUtils.setField(service, "messageHelper", messages);
        ReflectionTestUtils.setField(service, "workflow", workflow);
        ReflectionTestUtils.setField(service, "guards", new DocHeaderGuards(workflow, null, null, null, null, null));
        ReflectionTestUtils.setField(service, "executionFlow", new DocHeaderExecutionFlow(null, workflow, mock(DocConfiguredAccessService.class), null, null, null, null, null, null));
        ReflectionTestUtils.setField(service, "access", mock(DocConfiguredAccessService.class));
        ReflectionTestUtils.setField(service, "docTypePolicyService", mock(DocTypePolicyService.class));
        ReflectionTestUtils.setField(service, "docTypeConfigService", configService);
        ReflectionTestUtils.setField(service, "docFieldValidationService",
                new DocFieldValidationService(messages, mock(DocUniqueValueChecker.class)));
        ReflectionTestUtils.setField(service, "sourceMembershipValidator", mock(DocSourceMembershipValidator.class));
        ReflectionTestUtils.setField(service, "docFieldPolicyService", mock(DocFieldPolicyService.class));
        ReflectionTestUtils.setField(service, "headerAttrSync", mock(DocHeaderAttrSync.class));
        ReflectionTestUtils.setField(service, "stockKeyRequirementValidator", mock(StockKeyRequirementValidator.class));
        ReflectionTestUtils.setField(service, "extSignService", extSign);
        ReflectionTestUtils.setField(service, "stockPostingService", stockPosting);

        when(extSign.endpointOf(header)).thenReturn("QLVB_SEND");
        AtomicReference<String> statusWhenRendering = new AtomicReference<>();
        doAnswer(inv -> {
            statusWhenRendering.set(((DocHeader) inv.getArgument(0)).getApprovalStatus());
            return "doc/7/van-ban.pdf";
        }).when(extSign).prepare(header);
        AtomicReference<String> statusWhenHolding = new AtomicReference<>();
        doAnswer(inv -> {
            statusWhenHolding.set(((DocHeader) inv.getArgument(0)).getApprovalStatus());
            return null;
        }).when(stockPosting).sync(header);
        // Dừng ngay sau khi gửi — phần lưu/trả DTO không thuộc phạm vi test này
        doThrow(new IllegalStateException("da gui")).when(extSign).send(any(), any());

        DocSubmitRequestDto request = new DocSubmitRequestDto();
        request.setSignSubmitMode("INTERNAL");
        assertThatThrownBy(() -> service.submit(7L, request)).hasMessage("da gui");

        assertThat(statusWhenRendering.get()).isEqualTo("DuThao");
        InOrder order = inOrder(extSign, stockPosting);
        order.verify(extSign).prepare(header);
        order.verify(stockPosting).sync(header);
        order.verify(extSign).send(header, "doc/7/van-ban.pdf");
        // Giữ hàng chạy khi đã Chờ duyệt (ý định 14/10: thiếu hàng thì chặn TRƯỚC khi gửi đi)
        assertThat(statusWhenHolding.get()).isEqualTo(com.fis.configengine.constants.AppConstants.ApprovalStatus.PENDING);
    }
}
