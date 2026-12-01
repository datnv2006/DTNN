package com.fis.report.service;

import com.fis.core.helper.MessageHelper;
import com.fis.report.dto.ReportParameterDto;
import com.fis.report.entity.ReportParameter;
import com.fis.report.model.mapper.ReportParameterMapper;
import com.fis.report.repository.ReportParameterConfigRepository;
import com.fis.report.repository.ReportParameterRepository;
import com.fis.report.service.impl.ReportParameterServiceImpl;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Trùng tên biến khi thêm tham số: xóa tham số là xóa MỀM (STATUS=0) ⇒ chỉ tham số còn hiệu lực mới chặn trùng.
 * Trước 22/10 bản đã xóa vẫn chặn ⇒ xóa xong không thêm lại được tham số cùng tên biến (400).
 */
class ReportParameterHiddenNameDuplicateTest {

    private static final long REPORT_ID = 52L;

    private ReportParameterRepository repository;
    private ReportParameterServiceImpl service;

    @BeforeEach
    void setUp() {
        repository = mock(ReportParameterRepository.class);
        ReportParameterConfigRepository configRepository = mock(ReportParameterConfigRepository.class);
        ReportParameterMapper mapper = mock(ReportParameterMapper.class);
        MessageHelper messageHelper = mock(MessageHelper.class);
        service = new ReportParameterServiceImpl(repository, configRepository, mapper, messageHelper);

        when(messageHelper.getMessage(anyString())).thenAnswer(invocation -> invocation.getArgument(0));
        when(messageHelper.getMessage(anyString(), any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(mapper.toDto(any())).thenReturn(new ReportParameterDto());
        when(configRepository.findByReportParameterIdAndStatus(anyLong(), any())).thenReturn(List.of());
        when(repository.findByReportConfigIdAndStatus(REPORT_ID, 1)).thenReturn(List.of());
        when(repository.save(any())).thenAnswer(invocation -> {
            ReportParameter parameter = invocation.getArgument(0);
            parameter.setReportParameterId(700L);
            return parameter;
        });
        when(repository.findById(700L)).thenAnswer(invocation -> Optional.of(new ReportParameter()));
    }

    @Test
    void create_sameNameAsSoftDeletedParameter_isAllowed() {
        // Bản cùng tên chỉ còn ở dạng đã xóa: truy vấn KHÔNG lọc STATUS thấy nó, truy vấn theo STATUS=1 thì không.
        when(repository.existsByReportConfigIdAndHiddenNameIgnoreCase(REPORT_ID, "p_DON_VI")).thenReturn(true);
        when(repository.existsByReportConfigIdAndHiddenNameIgnoreCaseAndStatus(REPORT_ID, "p_DON_VI", 1)).thenReturn(false);

        service.create(dto(" p_DON_VI "));

        verify(repository).existsByReportConfigIdAndHiddenNameIgnoreCaseAndStatus(REPORT_ID, "p_DON_VI", 1);
        verify(repository).save(any(ReportParameter.class));
    }

    @Test
    void create_sameNameAsActiveParameter_isRejected() {
        when(repository.existsByReportConfigIdAndHiddenNameIgnoreCaseAndStatus(REPORT_ID, "p_DON_VI", 1)).thenReturn(true);

        var duplicate = dto("p_DON_VI");

        assertThatThrownBy(() -> service.create(duplicate))
                .isInstanceOf(ValidationException.class)
                .hasMessage("reportParameter.validation.hiddenName.duplicate");
        verify(repository, never()).save(any());
    }

    @Test
    void create_newName_checksOnlyActiveParametersOfSameReport() {
        service.create(dto("p_MOI"));

        verify(repository).existsByReportConfigIdAndHiddenNameIgnoreCaseAndStatus(REPORT_ID, "p_MOI", 1);
        verify(repository, never()).existsByReportConfigIdAndHiddenNameIgnoreCase(anyLong(), anyString());
    }

    private static ReportParameterDto dto(String hiddenName) {
        ReportParameterDto dto = new ReportParameterDto();
        dto.setReportConfigId(REPORT_ID);
        dto.setName("Đơn vị");
        dto.setHiddenName(hiddenName);
        dto.setType("String");
        dto.setElementType("Textbox");
        dto.setStatus(1);
        dto.setPositionX(3);
        dto.setPositionY(1);
        return dto;
    }
}
