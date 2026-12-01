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
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * PARAM_USAGE + IS_ORG_UNIT (08/10): tham số thuộc form nào trên màn Xem/Xuất và tham số Đơn vị của bản báo cáo.
 * Hàm lưu chép TỪNG trường (load-then-copy) nên trường mới quên chép là lưu xong vẫn null mà không lỗi gì.
 */
class ReportParameterUsageTest {

    private ReportParameterRepository repository;
    private ReportParameterServiceImpl service;

    @BeforeEach
    void setUp() {
        repository = mock(ReportParameterRepository.class);
        ReportParameterConfigRepository configRepository = mock(ReportParameterConfigRepository.class);
        ReportParameterMapper mapper = mock(ReportParameterMapper.class);
        MessageHelper messageHelper = mock(MessageHelper.class);
        service = new ReportParameterServiceImpl(repository, configRepository, mapper, messageHelper);
        when(messageHelper.getMessage(anyString(), any())).thenAnswer(inv -> inv.getArgument(0));
        when(messageHelper.getMessage(anyString())).thenAnswer(inv -> inv.getArgument(0));
        when(mapper.toDto(any())).thenReturn(new ReportParameterDto());
        when(configRepository.findByReportParameterIdAndStatus(anyLong(), any())).thenReturn(List.of());
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private static ReportParameter param(long id, String name, Integer isOrgUnit) {
        ReportParameter p = new ReportParameter();
        p.setReportParameterId(id);
        p.setReportConfigId(39L);
        p.setName(name);
        p.setHiddenName(name);
        p.setIsOrgUnit(isOrgUnit);
        p.setStatus(1);
        return p;
    }

    private static ReportParameterDto dto(long id, String usage, Integer isOrgUnit) {
        ReportParameterDto d = new ReportParameterDto();
        d.setReportParameterId(id);
        d.setName("Đơn vị");
        d.setHiddenName("P_DON_VI");
        d.setType("Long");
        d.setElementType("Selectbox");
        d.setParamUsage(usage);
        d.setIsOrgUnit(isOrgUnit);
        return d;
    }

    @Test
    void update_luuDuPhamViVaCoDonVi() {
        ReportParameter self = param(398L, "P_DON_VI", null);
        when(repository.findById(398L)).thenReturn(Optional.of(self));
        when(repository.findByReportConfigIdAndStatus(39L, 1)).thenReturn(List.of(self, param(400L, "NAM", 0)));

        service.update(dto(398L, " SEARCH ", 1));

        ArgumentCaptor<ReportParameter> saved = ArgumentCaptor.forClass(ReportParameter.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getParamUsage()).isEqualTo("SEARCH");
        assertThat(saved.getValue().getIsOrgUnit()).isEqualTo(1);
    }

    @Test
    void update_phamViRong_luuNull_tucBOTH() {
        ReportParameter self = param(400L, "NAM", null);
        when(repository.findById(400L)).thenReturn(Optional.of(self));

        service.update(dto(400L, "  ", null));

        assertThat(self.getParamUsage()).isNull();
    }

    @Test
    void update_phamViSai_baoLoi() {
        when(repository.findById(400L)).thenReturn(Optional.of(param(400L, "NAM", null)));
        ReportParameterDto invalidUsage = dto(400L, "ALL", null);

        assertThatThrownBy(() -> service.update(invalidUsage))
                .isInstanceOf(ValidationException.class)
                .hasMessage("reportParameter.validation.usage.invalid");
        verify(repository, never()).save(any());
    }

    @Test
    void update_daCoThamSoDonViKhac_baoLoi() {
        when(repository.findById(410L)).thenReturn(Optional.of(param(410L, "P_DONG_DAU", null)));
        when(repository.findByReportConfigIdAndStatus(39L, 1))
                .thenReturn(List.of(param(398L, "P_DON_VI", 1), param(410L, "P_DONG_DAU", null)));
        ReportParameterDto secondOrgUnit = dto(410L, null, 1);

        assertThatThrownBy(() -> service.update(secondOrgUnit))
                .isInstanceOf(ValidationException.class)
                .hasMessage("reportParameter.validation.orgUnit.duplicate");
        verify(repository, never()).save(any());
    }

    @Test
    void update_chinhThamSoDonViHienTai_khongBaoTrungVoiChinhNo() {
        ReportParameter self = param(398L, "P_DON_VI", 1);
        when(repository.findById(398L)).thenReturn(Optional.of(self));
        when(repository.findByReportConfigIdAndStatus(39L, 1)).thenReturn(List.of(self));

        service.update(dto(398L, "BOTH", 1));

        assertThat(self.getParamUsage()).isEqualTo("BOTH");
    }
}
