package com.fis.inventory.service.impl;

import com.fis.inventory.dto.StockLotDecisionDto;
import com.fis.inventory.entity.DocAttr;
import com.fis.inventory.repository.DocAttrRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Pageable;

import java.util.Collection;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Số quyết định gợi ý cho Biên bản lấy mẫu theo Biên bản nhập đầy kho mới nhất của Lô: bản mới nhất có số lượng hợp lệ,
 * không lùi về bản cũ khi bản đó không ghi số quyết định, lô chưa có biên bản ⇒ rỗng để FE giữ nguyên ô.
 */
class StockLotDecisionLookupServiceImplTest {

    private static final StockLotDecisionDto NONE = StockLotDecisionDto.builder().build();

    private DocAttrRepository repository;
    private StockLotDecisionLookupServiceImpl service;

    @BeforeEach
    void setUp() {
        repository = mock(DocAttrRepository.class);
        service = new StockLotDecisionLookupServiceImpl(repository, TestCatalogs.execConfig());
    }

    private static DocAttr attr(long header, String key, String value) {
        return DocAttr.builder().docHeaderId(header).fieldKey(key).value(value).build();
    }

    private void receipts(Long... ids) {
        when(repository.findLatestDocIdsByLot(any(), any(), any(), any())).thenReturn(List.of(ids));
    }

    private void attrs(DocAttr... attrs) {
        when(repository.findByDocHeaderIdInAndFieldKeyIn(any(), any())).thenReturn(List.of(attrs));
    }

    @Test
    @DisplayName("Lô không hợp lệ hoặc trống: trả rỗng, không truy vấn")
    void invalidLotIsNotLookedUp() {
        for (String lot : new String[]{null, "", "  ", "abc", "12a", "1,2", "-5", "1234567890123456789"}) {
            assertThat(service.importDecision(lot)).isEqualTo(NONE);
        }
        verify(repository, never()).findLatestDocIdsByLot(any(), any(), any(), any());
    }

    @Test
    @DisplayName("Lấy số quyết định của biên bản nhập đầy kho mới nhất, truy vấn đúng loại chứng từ, lô chuẩn hoá và loại Từ chối / Đã hủy")
    void returnsDecisionOfLatestReceipt() {
        receipts(1994L, 1565L);
        attrs(attr(1994L, "ACTUAL_QTY", "11111"), attr(1994L, "DECISION_NO", " LNK-TEST261021-01 "),
                attr(1565L, "ACTUAL_QTY", "10"), attr(1565L, "DECISION_NO", "LNK-TEST261021-15"));

        assertThat(service.importDecision(" 0219 ").getDecisionNo()).isEqualTo("LNK-TEST261021-01");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<String>> excluded = ArgumentCaptor.forClass(Collection.class);
        ArgumentCaptor<Pageable> page = ArgumentCaptor.forClass(Pageable.class);
        verify(repository).findLatestDocIdsByLot(eq(List.of("BBNDK_CL")), eq("219"), excluded.capture(), page.capture());
        assertThat(excluded.getValue()).containsExactlyInAnyOrder("TuChoi", "DaHuy");
        assertThat(page.getValue().getPageSize()).isEqualTo(50);
    }

    @Test
    @DisplayName("Bản mới nhất thiếu số lượng nhập hợp lệ thì bỏ qua, lấy bản kế tiếp có số lượng hợp lệ")
    void skipsReceiptsWithoutValidQuantity() {
        receipts(30L, 20L, 10L);
        attrs(attr(30L, "DECISION_NO", "QD-30"),
                attr(20L, "ACTUAL_QTY", "abc"), attr(20L, "DECISION_NO", "QD-20"),
                attr(10L, "ACTUAL_QTY", "1500.5"), attr(10L, "DECISION_NO", "QD-10"));

        assertThat(service.importDecision("7").getDecisionNo()).isEqualTo("QD-10");
    }

    @Test
    @DisplayName("Bản chuẩn không ghi số quyết định: không gợi ý, không lùi về bản cũ hơn")
    void doesNotFallBackToOlderReceiptWhenDecisionIsBlank() {
        receipts(40L, 30L);
        attrs(attr(40L, "ACTUAL_QTY", "100"), attr(40L, "DECISION_NO", "   "),
                attr(30L, "ACTUAL_QTY", "100"), attr(30L, "DECISION_NO", "QD-30"));

        assertThat(service.importDecision("7")).isEqualTo(NONE);
    }

    @Test
    @DisplayName("Bản chuẩn không có dòng DECISION_NO: không gợi ý")
    void missingDecisionAttributeGivesNothing() {
        receipts(40L);
        attrs(attr(40L, "ACTUAL_QTY", "100"));

        assertThat(service.importDecision("7")).isEqualTo(NONE);
    }

    @Test
    @DisplayName("Lô chưa có biên bản nhập đầy kho, hoặc không biên bản nào có số lượng hợp lệ: trả rỗng")
    void emptyWhenThereIsNoUsableReceipt() {
        receipts();
        assertThat(service.importDecision("7")).isEqualTo(NONE);
        verify(repository, never()).findByDocHeaderIdInAndFieldKeyIn(any(), any());

        receipts(50L, 60L);
        attrs(attr(50L, "DECISION_NO", "QD-50"), attr(60L, "ACTUAL_QTY", "-3"), attr(60L, "DECISION_NO", "QD-60"));
        assertThat(service.importDecision("7")).isEqualTo(NONE);
    }
}
