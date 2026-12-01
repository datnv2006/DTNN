package com.fis.inventory.repository;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;

/** IN của Thẻ lô hàng: tách khúc ≤ 512 và đệm lũy thừa của 2 để câu SQL chỉ có vài dạng (đỡ phân tích lại trên Oracle). */
class LotCardRepositoryInTest {

    @Test
    void padsEachChunkToPowerOfTwoWithLastValue() {
        assertThat(LotCardRepository.padded(List.of(1L, 2L, 3L))).containsExactly(1L, 2L, 3L, 3L);
        assertThat(LotCardRepository.padded(List.of(1L, 2L, 3L, 4L))).containsExactly(1L, 2L, 3L, 4L);
        assertThat(LotCardRepository.padded(List.of(7L))).containsExactly(7L);
        assertThat(LotCardRepository.padded(LongStream.rangeClosed(1, 330).boxed().toList())).hasSize(512);
    }

    @Test
    void splitsLargeSetsBelowOracleLimitAndEmptyMatchesNothing() {
        Map<String, Object> params = new LinkedHashMap<>();
        String sql = LotCardRepository.in("m.WAREHOUSE_ID", LongStream.rangeClosed(1, 600).boxed().toList(), "w", params);
        assertThat(sql).isEqualTo("(m.WAREHOUSE_ID IN (:w0) OR m.WAREHOUSE_ID IN (:w512))");
        assertThat((List<?>) params.get("w0")).hasSize(512);
        assertThat((List<?>) params.get("w512")).hasSize(128);
        assertThat(LotCardRepository.in("x", List.of(), "e", params)).isEqualTo("1 = 0");
    }
}
