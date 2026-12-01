package com.fis.inventory.service.impl;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Chọn thủ kho của thẻ (the-lo-hang.md §Nguồn từng cột; vòng 11 Q2 — vai ký trên sync_position). */
class LotCardKeeperResolverTest {

    @Test
    void singleRoleHolderWinsOverRecord() {
        assertThat(LotCardKeeperResolver.pick(List.of("Nguyễn Văn Ba"), "Người cũ")).isEqualTo("Nguyễn Văn Ba");
    }

    @Test
    void manyHoldersTakeThePersonOnTheRecord() {
        assertThat(LotCardKeeperResolver.pick(List.of("A", "B"), " Phạm Văn Thủ ")).isEqualTo("Phạm Văn Thủ");
    }

    @Test
    void noRoleHolderFallsBackToRecordThenToNothing() {
        assertThat(LotCardKeeperResolver.pick(List.of(), "Phạm Văn Thủ")).isEqualTo("Phạm Văn Thủ");
        assertThat(LotCardKeeperResolver.pick(List.of(), null)).isNull();
    }

    @Test
    void manyHoldersWithoutRecordAreListed() {
        assertThat(LotCardKeeperResolver.pick(List.of("A", "B"), null)).isEqualTo("A, B");
    }

    @Test
    void lotCellMayHoldSeveralIdsAndIgnoresGarbage() {
        assertThat(LotCardKeeperResolver.lots("6, 12,x,,9999999999999999999")).containsExactly(6L, 12L);
        assertThat(LotCardKeeperResolver.lots(null)).isEmpty();
    }
}
