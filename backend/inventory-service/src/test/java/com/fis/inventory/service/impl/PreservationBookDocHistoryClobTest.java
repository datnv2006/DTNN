package com.fis.inventory.service.impl;

import com.fis.inventory.dto.PreservationDocHistoryDto;
import com.fis.inventory.repository.PreservationBookRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import javax.sql.rowset.serial.SerialClob;
import java.sql.Timestamp;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.when;

/** doc-history: cột CLOB (ABSTRACT/NOTE/CONCLUSION) phải ra chuỗi, không phải {@code oracle.sql.CLOB@…}. */
@ExtendWith(MockitoExtension.class)
class PreservationBookDocHistoryClobTest {

    @Mock
    PreservationBookRepository bookRepository;
    @Mock
    PreservationDocConfig docConfig;
    @InjectMocks
    PreservationBookServiceImpl service;

    @Test
    void clobColumnsAreReadAsText() throws Exception {
        Object[] row = {1L, 10L, "BBKTKT", "DOC-1", null, Timestamp.valueOf("2026-10-01 08:00:00"), "u", "DaDuyet",
                new SerialClob("Trích yếu".toCharArray()), null, new SerialClob("Đạt".toCharArray()), "Tên loại",
                "1", "HD-1"};
        when(bookRepository.findDocHeadersByBookIds(anyCollection())).thenReturn(Collections.singletonList(row));

        List<PreservationDocHistoryDto> result = service.getDocHistory(1L);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getResult()).isEqualTo("Đạt");
        assertThat(result.get(0).getContent()).isEqualTo("Trích yếu");
    }
}
