package com.fis.configengine.service.impl;

import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * Bộ lọc Quý / Mốc của màn Kiểm tra chất lượng: Quý Lương thực/Muối 1..4, Mốc định kỳ Vật tư 0..2 (AP_DOMAIN PERIODIC_MILESTONE theo
 * sheet Danh mục dùng chung 01/11). Mốc 0 từng bị mẫu kiểm 1..12 từ chối ⇒ danh sách Mốc 0 trống mà không báo gì (E2E 01/11).
 */
class DocHeaderInspectionPeriodFilterTest {

    @Mock private MessageHelper messageHelper;
    @InjectMocks private DocHeaderListFilter service;
    private AutoCloseable mocks;

    @BeforeEach
    void setUp() {
        mocks = MockitoAnnotations.openMocks(this);
        when(messageHelper.getMessage(anyString(), any())).thenAnswer(call -> call.getArgument(0));
    }

    @AfterEach
    void close() throws Exception {
        mocks.close();
    }

    private String filter(String raw) {
        return ReflectionTestUtils.invokeMethod(service, "requireInspectionPeriodNo", raw);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "1", "2", "4", "12", " 0 "})
    void acceptsMilestoneZeroAndQuarters(String raw) {
        assertThat(filter(raw)).isEqualTo(raw.trim());
    }

    @ParameterizedTest
    @ValueSource(strings = {"13", "-1", "00", "Q1", "1.5"})
    void rejectsMalformedValues(String raw) {
        assertThatThrownBy(() -> filter(raw)).isInstanceOf(ValidationException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  "})
    void blankMeansNoFilter(String raw) {
        assertThat(filter(raw)).isNull();
    }
}
