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

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReportParameterPositionTest {

    private ReportParameterRepository repository;
    private ReportParameterServiceImpl service;
    private ReportParameter[] createdParameter;

    @BeforeEach
    void setUp() {
        repository = mock(ReportParameterRepository.class);
        ReportParameterConfigRepository configRepository = mock(ReportParameterConfigRepository.class);
        ReportParameterMapper mapper = mock(ReportParameterMapper.class);
        MessageHelper messageHelper = mock(MessageHelper.class);
        service = new ReportParameterServiceImpl(repository, configRepository, mapper, messageHelper);
        createdParameter = new ReportParameter[1];

        when(messageHelper.getMessage(anyString())).thenAnswer(invocation -> invocation.getArgument(0));
        when(messageHelper.getMessage(anyString(), any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(mapper.toDto(any())).thenReturn(new ReportParameterDto());
        when(configRepository.findByReportParameterIdAndStatus(anyLong(), any())).thenReturn(List.of());
        when(repository.existsByReportConfigIdAndHiddenNameIgnoreCase(anyLong(), anyString())).thenReturn(false);
        when(repository.save(any())).thenAnswer(invocation -> {
            ReportParameter parameter = invocation.getArgument(0);
            if (parameter.getReportParameterId() == null) {
                parameter.setReportParameterId(100L);
                createdParameter[0] = parameter;
            }
            return parameter;
        });
        when(repository.findById(100L)).thenAnswer(invocation -> Optional.of(createdParameter[0]));
    }

    @Test
    void create_collisionBeforeRow20_movesExistingParameterToNextRowColumnOne() {
        ReportParameter conflict = parameter(1L, 2, 2);
        ReportParameter existingLastRow = parameter(2L, 5, 3);
        when(repository.findByReportConfigIdAndStatus(39L, 1))
                .thenReturn(List.of(conflict, existingLastRow));

        service.create(dto(2, 2));

        assertThat(conflict.getPositionX()).isEqualTo(6);
        assertThat(conflict.getPositionY()).isEqualTo(1);
        verify(repository).save(conflict);
        assertThat(createdParameter[0].getPositionX()).isEqualTo(2);
        assertThat(createdParameter[0].getPositionY()).isEqualTo(2);
    }

    @Test
    void create_collisionAtRow20_movesExistingParameterToFirstFreeCellInRowMajorOrder() {
        ReportParameter conflict = parameter(1L, 20, 4);
        ReportParameter firstCell = parameter(2L, 1, 1);
        when(repository.findByReportConfigIdAndStatus(39L, 1))
                .thenReturn(List.of(conflict, firstCell));

        service.create(dto(20, 4));

        assertThat(conflict.getPositionX()).isEqualTo(1);
        assertThat(conflict.getPositionY()).isEqualTo(2);
        verify(repository).save(conflict);
    }

    @Test
    void create_collisionInFullGrid_failsWithoutSaving() {
        List<ReportParameter> fullGrid = new ArrayList<>();
        long id = 1;
        for (int row = 1; row <= 20; row++) {
            for (int column = 1; column <= 4; column++) {
                fullGrid.add(parameter(id++, row, column));
            }
        }
        when(repository.findByReportConfigIdAndStatus(39L, 1)).thenReturn(fullGrid);

        assertThatThrownBy(() -> service.create(dto(1, 1)))
                .isInstanceOf(ValidationException.class)
                .hasMessage("reportParameter.validation.position.gridFull");

        verify(repository, never()).save(any());
    }

    @Test
    void create_positionOutsideGrid_failsWithoutSaving() {
        assertThatThrownBy(() -> service.create(dto(21, 1)))
                .isInstanceOf(ValidationException.class)
                .hasMessage("reportParameter.validation.position.outOfRange");

        verify(repository, never()).save(any());
    }

    @Test
    void create_withOnlyOneCoordinate_failsWithoutSaving() {
        ReportParameterDto dto = dto(1, null);

        assertThatThrownBy(() -> service.create(dto))
                .isInstanceOf(ValidationException.class)
                .hasMessage("reportParameter.validation.position.requiredTogether");

        verify(repository, never()).save(any());
    }

    @Test
    void update_positionOutsideGrid_failsWithoutSaving() {
        ReportParameter existing = parameter(1L, 1, 1);
        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        ReportParameterDto update = dto(1, 5);
        update.setReportParameterId(1L);

        assertThatThrownBy(() -> service.update(update))
                .isInstanceOf(ValidationException.class)
                .hasMessage("reportParameter.validation.position.outOfRange");

        verify(repository, never()).save(any());
    }

    @Test
    void update_collisionWhenCurrentParameterHadNoPosition_movesConflictToNextRow() {
        ReportParameter current = parameter(10L, null, null);
        ReportParameter conflict = parameter(11L, 2, 3);
        when(repository.findById(10L)).thenReturn(Optional.of(current));
        when(repository.findByReportConfigIdAndStatus(39L, 1))
                .thenReturn(List.of(current, conflict));

        ReportParameterDto update = dto(2, 3);
        update.setReportParameterId(10L);

        service.update(update);

        assertThat(conflict.getPositionX()).isEqualTo(3);
        assertThat(conflict.getPositionY()).isEqualTo(1);
        assertThat(current.getPositionX()).isEqualTo(2);
        assertThat(current.getPositionY()).isEqualTo(3);
        verify(repository).save(conflict);
        verify(repository).save(current);
    }

    @Test
    void update_collisionWhenGridIsFullAndCurrentParameterHadNoPosition_failsWithoutMovingConflict() {
        ReportParameter current = parameter(100L, null, null);
        List<ReportParameter> fullGrid = new ArrayList<>();
        fullGrid.add(current);
        long id = 1;
        for (int row = 1; row <= 20; row++) {
            for (int column = 1; column <= 4; column++) {
                fullGrid.add(parameter(id++, row, column));
            }
        }
        ReportParameter conflict = fullGrid.get(1);
        doReturn(Optional.of(current)).when(repository).findById(100L);
        when(repository.findByReportConfigIdAndStatus(39L, 1)).thenReturn(fullGrid);

        ReportParameterDto update = dto(conflict.getPositionX(), conflict.getPositionY());
        update.setReportParameterId(100L);

        assertThatThrownBy(() -> service.update(update))
                .isInstanceOf(ValidationException.class)
                .hasMessage("reportParameter.validation.position.gridFull");

        assertThat(conflict.getPositionX()).isEqualTo(1);
        assertThat(conflict.getPositionY()).isEqualTo(1);
        assertThat(current.getPositionX()).isNull();
        assertThat(current.getPositionY()).isNull();
        verify(repository, never()).save(any());
    }

    private static ReportParameterDto dto(Integer row, Integer column) {
        ReportParameterDto dto = new ReportParameterDto();
        dto.setReportConfigId(39L);
        dto.setName("Test parameter");
        dto.setHiddenName("PARAM");
        dto.setType("String");
        dto.setElementType("Textbox");
        dto.setStatus(1);
        dto.setPositionX(row);
        dto.setPositionY(column);
        return dto;
    }

    private static ReportParameter parameter(long id, Integer row, Integer column) {
        ReportParameter parameter = new ReportParameter();
        parameter.setReportParameterId(id);
        parameter.setReportConfigId(39L);
        parameter.setPositionX(row);
        parameter.setPositionY(column);
        parameter.setStatus(1);
        return parameter;
    }
}
