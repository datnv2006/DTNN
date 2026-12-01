package com.fis.category.repository;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/** Loại hàng thiết bị: danh sách mã rỗng ⇒ rỗng và KHÔNG chạy truy vấn (IN rỗng không hợp lệ ở Oracle). */
class GoodsCategoryRepositoryEquipmentTest {

    private final GoodsCategoryRepository repository = mock(GoodsCategoryRepository.class, CALLS_REAL_METHODS);

    @Test
    void emptyCodeListSkipsTheQuery() {
        assertThat(repository.findActiveByUpperCodesOrEmpty(Set.of())).isEmpty();
        assertThat(repository.findActiveByUpperCodesOrEmpty(null)).isEmpty();
        verify(repository, never()).findActiveByUpperCodes(any());
    }

    @Test
    void nonEmptyCodeListIsPassedAsBindParameter() {
        doReturn(List.of()).when(repository).findActiveByUpperCodes(any());
        repository.findActiveByUpperCodesOrEmpty(List.of("VT", "VT-CHCN"));
        verify(repository).findActiveByUpperCodes(List.of("VT", "VT-CHCN"));
    }
}
