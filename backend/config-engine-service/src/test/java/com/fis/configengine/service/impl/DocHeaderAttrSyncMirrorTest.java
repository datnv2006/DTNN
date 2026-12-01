package com.fis.configengine.service.impl;

import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocFieldKeyRepository;
import com.fis.core.helper.MessageHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Ngày lập ở DOC_ATTR (STORAGE=ATTR) được chép sang cột DOC_HEADER.DOC_DATE, mọi loại chứng từ. */
class DocHeaderAttrSyncMirrorTest {

    private DocHeaderAttrSync sync;

    @BeforeEach
    void setUp() {
        MessageHelper messages = mock(MessageHelper.class);
        when(messages.getMessage(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.<Object[]>any()))
                .thenReturn("invalid");
        sync = new DocHeaderAttrSync(mock(DocFieldKeyRepository.class), messages);
    }

    private static Map<String, String> attrs(String key, String value) {
        Map<String, String> m = new HashMap<>();
        m.put(key, value);
        return m;
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"'2026-10-30', 2026-10-30", "' 2026-10-30T08:00:00 ', 2026-10-30", "'29/10/2026', 2026-10-29"})
    void docDateAttrIsCopiedToColumnInAnyAcceptedFormat(String raw, LocalDate expected) {
        DocHeader header = new DocHeader();
        sync.mirrorAttrsToColumns(attrs("DOC_DATE", raw), header);
        assertThat(header.getDocDate()).isEqualTo(expected);
    }

    @Test
    void absentKeyKeepsColumnAndBlankKeyClearsIt() {
        DocHeader header = new DocHeader();
        header.setDocDate(LocalDate.of(2026, 1, 2));
        sync.mirrorAttrsToColumns(attrs("OTHER", "x"), header);
        assertThat(header.getDocDate()).isEqualTo(LocalDate.of(2026, 1, 2));
        sync.mirrorAttrsToColumns(null, header);
        assertThat(header.getDocDate()).isEqualTo(LocalDate.of(2026, 1, 2));
        sync.mirrorAttrsToColumns(attrs("DOC_DATE", "  "), header);
        assertThat(header.getDocDate()).isNull();
    }

    @Test
    void invalidDatesNeverBlockSavingAndKeepTheColumn() {
        DocHeader header = new DocHeader();
        header.setDocDate(LocalDate.of(2026, 1, 2));
        for (String bad : new String[]{"31/02/2026", "2026-02-31", "30-10-2026", "abc"}) {
            sync.mirrorAttrsToColumns(attrs("DOC_DATE", bad), header);
            assertThat(header.getDocDate()).as(bad).isEqualTo(LocalDate.of(2026, 1, 2));
        }
    }
}
