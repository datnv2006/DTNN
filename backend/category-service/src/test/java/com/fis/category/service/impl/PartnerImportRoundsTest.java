package com.fis.category.service.impl;

import com.fis.category.repository.partner.PartnerStockRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Hợp đồng API Liên danh: {@code batchNo} là SỐ của đợt, không đổi khi ô Đợt nhập của QĐ nhập hàng chuyển từ chữ "Đợt n"
 * sang mã danh mục IMP_BATCH_PARAM ("1".."5", 01/11/2026).
 */
class PartnerImportRoundsTest {

    @ParameterizedTest(name = "[{index}] \"{0}\" -> {1}")
    @CsvSource({"Đợt 2,2", "2,2", "' 5 ',5", "Đợt 10,10"})
    @DisplayName("Số đợt lấy từ nhãn cũ lẫn mã mới như nhau")
    void parseLabelAndCodeGiveSameNumber(String stored, int expected) {
        assertThat(PartnerImportRounds.parse(stored)).isEqualTo(expected);
    }

    @Test
    @DisplayName("Rỗng / không có số thì không có đợt")
    void parseWithoutNumber() {
        assertThat(PartnerImportRounds.parse(null)).isNull();
        assertThat(PartnerImportRounds.parse("")).isNull();
        assertThat(PartnerImportRounds.parse("Đợt")).isNull();
    }

    @ParameterizedTest(name = "QĐ lưu \"{0}\"")
    @CsvSource({"Đợt 3", "3"})
    @DisplayName("Phiếu nhập kho ra cùng số đợt dù QĐ lưu chữ hay mã")
    void voucherRoundSameForLabelAndCode(String stored) {
        PartnerStockRepository repo = mock(PartnerStockRepository.class);
        when(repo.voucherDecisions(anyCollection())).thenReturn(rows(new Object[] {100L, null, "QD-1"}));
        when(repo.importDecisions(anyCollection(), anyCollection())).thenReturn(rows(new Object[] {"QD-1", stored, null}));

        Map<Long, Integer> result = PartnerImportRounds.of(repo, List.of("QDNH"), Set.of(100L));

        assertThat(result).containsExactlyEntriesOf(Map.of(100L, 3));
    }

    private static List<Object[]> rows(Object[]... r) {
        return List.of(r);
    }
}
