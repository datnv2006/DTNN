package com.fis.inventory.service.impl;

import com.business.common.dto.DocNumberingRequest;
import com.business.common.service.DocNumberingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link DocNoGenerator} của inventory chỉ còn dựng yêu cầu cho bộ cấp số dùng chung ở {@code common}
 * — logic dựng số + bộ đếm test ở {@code DocNumberingServiceImplTest} / {@code DocNumberFormatTest}.
 */
class DocNoGeneratorTest {

    private static final Long BRANCH_ID = 2L;
    private static final String BRANCH_CODE = "CC-HN";

    private DocNumberingService numberingService;
    private DocNoGenerator generator;

    @BeforeEach
    void setUp() {
        numberingService = mock(DocNumberingService.class);
        generator = new DocNoGenerator(numberingService);
        when(numberingService.next(any(DocNumberingRequest.class))).thenReturn("STD-0001-2026-CC-HN-QLHDT");
    }

    @Test
    @DisplayName("Đếm theo Chi cục của vị trí kho (branchId) và {ChiCuc} = mã Chi cục đó; Phòng để bộ chung lấy theo người lập")
    void next_delegatesWithBranchContext() {
        assertThat(generator.next("STD", BRANCH_ID, BRANCH_CODE)).isEqualTo("STD-0001-2026-CC-HN-QLHDT");

        ArgumentCaptor<DocNumberingRequest> request = ArgumentCaptor.forClass(DocNumberingRequest.class);
        verify(numberingService).next(request.capture());
        assertThat(request.getValue().getDocTypeCode()).isEqualTo("STD");
        assertThat(request.getValue().getCounterUnitId()).isEqualTo(BRANCH_ID);
        assertThat(request.getValue().getTokens()).containsEntry("ChiCuc", BRANCH_CODE).doesNotContainKey("Phong");
    }

    @Test
    @DisplayName("Mã phòng truyền tay thì ghi đè Phòng của người lập")
    void next_passesDepartmentOverride() {
        generator.next("BBKTKHO", BRANCH_ID, BRANCH_CODE, "QLCL");

        ArgumentCaptor<DocNumberingRequest> request = ArgumentCaptor.forClass(DocNumberingRequest.class);
        verify(numberingService).next(request.capture());
        assertThat(request.getValue().getTokens()).containsEntry("Phong", "QLCL");
    }

    @Test
    @DisplayName("Thiếu mã loại chứng từ hoặc Chi cục: trả null, không gọi bộ cấp số (giữ hành vi cũ)")
    void next_missingInputReturnsNull() {
        assertThat(generator.next(null, BRANCH_ID, BRANCH_CODE)).isNull();
        assertThat(generator.next(" ", BRANCH_ID, BRANCH_CODE)).isNull();
        assertThat(generator.next("STD", null, BRANCH_CODE)).isNull();
        verify(numberingService, never()).next(any(DocNumberingRequest.class));
    }
}
