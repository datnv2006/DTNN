package com.fis.configengine.service.impl;

import com.fis.configengine.dto.DocFieldRuleConfigDto;
import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.dto.DocTypeFieldConfigDto;
import com.fis.configengine.dto.DocTypeGridConfigDto;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.service.DocConfiguredAccessService;
import com.fis.configengine.service.DocTypeConfigService;
import com.fis.configengine.service.DocTypePolicyService;
import com.fis.configengine.service.approval.DocExtSignService;
import com.fis.configengine.service.validation.DocFieldPolicyService;
import com.fis.configengine.service.validation.DocFieldValidationService;
import com.fis.configengine.service.validation.DocSourceMembershipValidator;
import com.fis.configengine.service.validation.DocUniqueValueChecker;
import com.fis.configengine.service.StockPostingService;
import com.fis.configengine.service.validation.StockKeyRequirementValidator;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Luật {@code APPLY_WHEN ... STEP = 'SUBMIT'} đi đúng đường của {@link DocHeaderServiceImpl}: Lưu / Lưu và gửi duyệt
 * (bước lưu) dùng {@code validate}; {@code submit} dùng {@code validateForSubmit}. Dùng DocFieldValidationService thật.
 */
class DocHeaderSubmitStepRulesTest {

    private static final String MSG_KEY = "businessMinutes.validation.pkncl.submit.standardResultRequired";
    private static final String MSG = "Vui lòng nhập đầy đủ Kết quả thực tế cho tất cả chỉ tiêu trước khi gửi duyệt.";
    private static final String SIGN_MODE_REQUIRED = "businessMinutes.submit.signSubmitMode.required";

    private final MessageHelper messages = mock(MessageHelper.class,
            invocation -> MSG_KEY.equals(invocation.getArgument(0)) ? MSG : invocation.getArgument(0));
    private final DocFieldValidationService validation =
            spy(new DocFieldValidationService(messages, mock(DocUniqueValueChecker.class)));
    private final DocWorkflowSupport workflow = mock(DocWorkflowSupport.class);
    private final DocTypeConfigService configService = mock(DocTypeConfigService.class);
    private final DocHeaderServiceImpl service = mock(DocHeaderServiceImpl.class, CALLS_REAL_METHODS);

    private static DocTypeConfigDto config() {
        var rule = new DocFieldRuleConfigDto();
        rule.setRuleKind("REQUIRED");
        rule.setFieldKey("CRITERIA_VALUE");
        rule.setGridKey("CRITERIA");
        rule.setApplyWhen("STEP = 'SUBMIT' AND CRITERIA_BASIS = 'STANDARD'");
        rule.setMsgKey(MSG_KEY);
        rule.setSeverity("ERROR");
        var basis = new DocTypeFieldConfigDto();
        basis.setFieldKey("CRITERIA_BASIS");
        var grid = new DocTypeGridConfigDto();
        grid.setGridKey("CRITERIA");
        grid.setCols(List.of("CRITERIA_VALUE"));
        var config = new DocTypeConfigDto();
        config.setCode("PKNCL");
        config.setFields(List.of(basis));
        config.setGrids(List.of(grid));
        config.setRules(List.of(rule));
        return config;
    }

    private static Map<String, List<Map<String, String>>> rows(String value) {
        Map<String, String> row = new LinkedHashMap<>();
        row.put("QUALITY_CRITERIA_ID", "1");
        row.put("CRITERIA_VALUE", value);
        return Map.of("CRITERIA", List.of(row));
    }

    private final StockKeyRequirementValidator stockKeys = mock(StockKeyRequirementValidator.class);
    private final StockPostingService stockPosting = mock(StockPostingService.class);

    @BeforeEach
    void wire() {
        ReflectionTestUtils.setField(service, "repo", mock(DocHeaderRepository.class));
        ReflectionTestUtils.setField(service, "messageHelper", messages);
        ReflectionTestUtils.setField(service, "workflow", workflow);
        ReflectionTestUtils.setField(service, "guards", new DocHeaderGuards(workflow, null, null, null, null, null));
        ReflectionTestUtils.setField(service, "executionFlow", new DocHeaderExecutionFlow(null, workflow, mock(DocConfiguredAccessService.class), null, null, null, null, null, null));
        ReflectionTestUtils.setField(service, "access", mock(DocConfiguredAccessService.class));
        ReflectionTestUtils.setField(service, "docTypePolicyService", mock(DocTypePolicyService.class));
        ReflectionTestUtils.setField(service, "docTypeConfigService", configService);
        ReflectionTestUtils.setField(service, "docFieldValidationService", validation);
        ReflectionTestUtils.setField(service, "sourceMembershipValidator", mock(DocSourceMembershipValidator.class));
        ReflectionTestUtils.setField(service, "docFieldPolicyService", mock(DocFieldPolicyService.class));
        ReflectionTestUtils.setField(service, "headerAttrSync", mock(DocHeaderAttrSync.class));
        ReflectionTestUtils.setField(service, "stockKeyRequirementValidator", stockKeys);
        ReflectionTestUtils.setField(service, "stockPostingService", stockPosting);
        ReflectionTestUtils.setField(service, "extSignService", mock(DocExtSignService.class));
        when(configService.fetch("PKNCL")).thenReturn(config());
    }

    private void storedDraft(String basis, String resultValue) {
        var header = new DocHeader();
        header.setDocHeaderId(1L);
        header.setDocTypeCode("PKNCL");
        header.setDirection("IMPORT");
        header.setApprovalStatus("DuThao");
        var repo = (DocHeaderRepository) ReflectionTestUtils.getField(service, "repo");
        when(repo.findByIdForUpdate(1L)).thenReturn(Optional.of(header));
        when(workflow.getAttrs(header)).thenReturn(Map.of("CRITERIA_BASIS", basis));
        when(workflow.getGridAttrs(1L)).thenReturn(rows(resultValue));
    }

    private static DocHeaderDto draftToSave(String resultValue) {
        return DocHeaderDto.builder().docTypeCode("PKNCL").direction("IMPORT")
                .attrs(new LinkedHashMap<>(Map.of("CRITERIA_BASIS", "STANDARD"))).gridAttrs(rows(resultValue)).build();
    }

    @Test
    @DisplayName("Lưu nháp (tạo mới) với Kết quả thực tế trống: không bị luật submit-only chặn")
    void savingDraftIsNotBlocked() {
        assertThatCode(() -> ReflectionTestUtils.invokeMethod(service, "validateDynamicFields", draftToSave(""), null))
                .doesNotThrowAnyException();

        verify(validation).validate(any(), any());
        verify(validation, never()).validateForSubmit(any(), any());
    }

    @Test
    @DisplayName("Gửi duyệt bản đã lưu còn Kết quả thực tế trống: chặn đúng chữ MD, dùng validateForSubmit")
    void submittingIncompleteDraftIsBlocked() {
        storedDraft("STANDARD", "");

        assertThatThrownBy(() -> service.submit(1L, null)).isInstanceOf(ValidationException.class).hasMessage(MSG);

        verify(validation).validateForSubmit(any(), any());
        verify(validation, never()).validate(any(), any());
    }

    @Test
    @DisplayName("Gửi duyệt bản đã nhập đủ Kết quả thực tế: qua bước kiểm luật (dừng ở bước chưa chọn hình thức ký)")
    void submittingCompleteDraftPassesRules() {
        storedDraft("STANDARD", "12");

        assertThatThrownBy(() -> service.submit(1L, null)).isInstanceOf(ValidationException.class)
                .hasMessage(SIGN_MODE_REQUIRED);

        verify(validation).validateForSubmit(any(), any());
    }

    @Test
    @DisplayName("XG-01: chứng từ chốt serial cho phiếu xuất (VOUCHER_NO) không bị đòi khoá hệ thống trong lưới của nó")
    void documentPostingThroughVoucherSkipsStockKeyCheck() {
        storedDraft("STANDARD", "12");
        when(stockPosting.postsThroughVoucher(any())).thenReturn(true);

        assertThatThrownBy(() -> service.submit(1L, null)).hasMessage(SIGN_MODE_REQUIRED);

        verify(stockKeys, never()).validate(any());
    }

    @Test
    @DisplayName("Chứng từ tự ghi dòng hàng của nó vẫn bị kiểm khoá hệ thống lúc gửi duyệt")
    void documentPostingOwnLinesStillChecksStockKeys() {
        storedDraft("STANDARD", "12");

        assertThatThrownBy(() -> service.submit(1L, null)).hasMessage(SIGN_MODE_REQUIRED);

        verify(stockKeys).validate(any());
    }
}
