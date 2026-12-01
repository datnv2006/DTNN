package com.fis.report.service;

import com.fis.core.helper.MessageHelper;
import com.fis.report.dto.ReportApiDto;
import com.fis.report.dto.ReportConnectionDto;
import com.fis.report.dto.ReportGroupDto;
import com.fis.report.entity.ReportApi;
import com.fis.report.entity.ReportConnection;
import com.fis.report.entity.ReportGroup;
import com.fis.report.model.mapper.ReportApiMapper;
import com.fis.report.model.mapper.ReportConnectionMapper;
import com.fis.report.model.mapper.ReportGroupMapper;
import com.fis.report.repository.ReportApiParamRepository;
import com.fis.report.repository.ReportApiRepository;
import com.fis.report.repository.ReportConfigRepository;
import com.fis.report.repository.ReportConnectionRepository;
import com.fis.report.repository.ReportGroupRepository;
import com.fis.report.repository.ReportParameterRepository;
import com.fis.report.service.execution.DynamicDataSourceManager;
import com.fis.report.service.impl.ReportApiServiceImpl;
import com.fis.report.service.impl.ReportConnectionServiceImpl;
import com.fis.report.service.impl.ReportGroupServiceImpl;
import com.fis.report.utils.PasswordEncrypter;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReportConfigurationDeactivationTest {

    @Test
    void update_groupInUse_rejectsDeactivation() {
        ReportGroupRepository repository = mock(ReportGroupRepository.class);
        ReportConfigRepository configRepository = mock(ReportConfigRepository.class);
        ReportGroupServiceImpl service = new ReportGroupServiceImpl(
                mock(ReportGroupMapper.class), configRepository, mock(MessageHelper.class));
        ReflectionTestUtils.setField(service, "repo", repository);

        ReportGroup group = new ReportGroup();
        group.setReportGroupId(1L);
        group.setStatus(1);
        when(repository.findById(1L)).thenReturn(Optional.of(group));
        when(configRepository.countByReportGroupIdAndStatus(1L, 1)).thenReturn(1L);

        ReportGroupDto dto = new ReportGroupDto();
        dto.setReportGroupId(1L);
        dto.setCode("GROUP");
        dto.setName("Group");
        dto.setStatus(0);

        assertThatThrownBy(() -> service.update(dto)).isInstanceOf(ValidationException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void update_connectionInUse_rejectsDeactivation() {
        ReportConnectionRepository repository = mock(ReportConnectionRepository.class);
        ReportConfigRepository configRepository = mock(ReportConfigRepository.class);
        ReportConnectionServiceImpl service = new ReportConnectionServiceImpl(
                mock(ReportConnectionMapper.class),
                mock(PasswordEncrypter.class),
                configRepository,
                mock(ReportApiRepository.class),
                mock(DynamicDataSourceManager.class),
                mock(MessageHelper.class));
        ReflectionTestUtils.setField(service, "repo", repository);

        ReportConnection connection = new ReportConnection();
        connection.setReportConnectionId(2L);
        connection.setStatus(1);
        when(repository.findById(2L)).thenReturn(Optional.of(connection));
        when(configRepository.countByReportConnectionIdAndStatus(2L, 1)).thenReturn(1L);

        ReportConnectionDto dto = new ReportConnectionDto();
        dto.setReportConnectionId(2L);
        dto.setCode("CONN");
        dto.setName("Connection");
        dto.setUrl("jdbc:test");
        dto.setDriver("driver");
        dto.setUsername("user");
        dto.setStatus(0);

        assertThatThrownBy(() -> service.update(dto)).isInstanceOf(ValidationException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void update_apiInUse_rejectsDeactivation() {
        ReportApiRepository repository = mock(ReportApiRepository.class);
        ReportParameterRepository parameterRepository = mock(ReportParameterRepository.class);
        ReportApiServiceImpl service = new ReportApiServiceImpl(
                mock(ReportApiMapper.class),
                mock(ReportApiParamRepository.class),
                parameterRepository,
                mock(MessageHelper.class));
        ReflectionTestUtils.setField(service, "repo", repository);

        ReportApi api = new ReportApi();
        api.setReportApiId(3L);
        api.setStatus(1);
        when(repository.findById(3L)).thenReturn(Optional.of(api));
        when(parameterRepository.countByReportApiIdAndStatus(3L, 1)).thenReturn(1L);

        ReportApiDto dto = new ReportApiDto();
        dto.setReportApiId(3L);
        dto.setCode("API");
        dto.setName("API source");
        dto.setType(ReportApiServiceImpl.TYPE_JSON);
        dto.setStatus(0);

        assertThatThrownBy(() -> service.update(dto)).isInstanceOf(ValidationException.class);
        verify(repository, never()).save(any());
    }
}
