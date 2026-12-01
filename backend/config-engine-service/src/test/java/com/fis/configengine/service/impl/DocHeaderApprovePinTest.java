package com.fis.configengine.service.impl;

import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.service.DocTypePolicyService;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * Phê duyệt không cần mã PIN ký số: chỉ Báo cáo kết quả chiều XUẤT (bao-cao-ket-qua.md §5, checklist xuất hàng 8.3). Chứng từ
 * khác và BCKQ chiều nhập vẫn bắt buộc PIN. Chứng từ đặt chính sách chỉ-đọc nên sau khi qua bước PIN thì dừng ở "readOnly" —
 * thông báo đó chứng minh bước PIN đã được bỏ qua mà không cần dựng cả luồng ký.
 */
class DocHeaderApprovePinTest {
    private static final String PIN_REQUIRED = "businessMinutes.approve.pin.required";
    private static final String PAST_PIN = "businessMinutes.policy.readOnly";

    @Mock private DocTypePolicyService policy;
    @Mock private DocHeaderRepository repository;
    @Mock private MessageHelper messageHelper;
    @InjectMocks private DocHeaderServiceImpl service;
    private AutoCloseable mocks;

    @BeforeEach
    void setUp() {
        mocks = MockitoAnnotations.openMocks(this);
        ReflectionTestUtils.setField(service, "repo", repository);
        when(messageHelper.getMessage(anyString())).thenAnswer(call -> call.getArgument(0));
    }

    @AfterEach
    void close() throws Exception {
        mocks.close();
    }

    private void header(String docType, String direction) {
        var header = DocHeader.builder().docHeaderId(1L).docTypeCode(docType).direction(direction)
                .approvalStatus("ChoDuyet").status(1).build();
        when(repository.findById(1L)).thenReturn(Optional.of(header));
        when(repository.findByIdForUpdate(1L)).thenReturn(Optional.of(header));
        when(repository.findActiveById(1L)).thenReturn(Optional.of(header));
        when(policy.readOnlyRecord(docType)).thenReturn(true);
        // luật ACTION_POLICY pinExempt của Báo cáo kết quả khai applyWhen DIRECTION = 'EXPORT' (seed bo-hard-code 30/10)
        when(policy.pinExempt(header)).thenReturn("BCKQ".equals(docType) && "EXPORT".equals(direction));
    }

    @Test
    void exportResultReportApprovesWithoutPin() {
        header("BCKQ", "EXPORT");

        assertThatThrownBy(() -> service.approve(1L, null)).isInstanceOf(ValidationException.class).hasMessage(PAST_PIN);
        assertThatThrownBy(() -> service.approve(1L, "  ")).isInstanceOf(ValidationException.class).hasMessage(PAST_PIN);
    }

    @Test
    void importResultReportStillNeedsPin() {
        header("BCKQ", "IMPORT");

        assertThatThrownBy(() -> service.approve(1L, null)).isInstanceOf(ValidationException.class).hasMessage(PIN_REQUIRED);
    }

    @Test
    void otherExportDocumentsStillNeedPin() {
        header("PXK", "EXPORT");

        assertThatThrownBy(() -> service.approve(1L, "")).isInstanceOf(ValidationException.class).hasMessage(PIN_REQUIRED);
    }

    @Test
    void withAPinTheNormalPathIsUnchanged() {
        header("PXK", "EXPORT");

        assertThatThrownBy(() -> service.approve(1L, "123456")).isInstanceOf(ValidationException.class).hasMessage(PAST_PIN);
    }

    @Test
    void noPinExemptRuleExemptsNothing() {
        header("BCKQ", "EXPORT");
        when(policy.pinExempt(org.mockito.ArgumentMatchers.any())).thenReturn(false);

        assertThatThrownBy(() -> service.approve(1L, null)).isInstanceOf(ValidationException.class).hasMessage(PIN_REQUIRED);
    }
}
