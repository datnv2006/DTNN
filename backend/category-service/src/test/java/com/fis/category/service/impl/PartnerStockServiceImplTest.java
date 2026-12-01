package com.fis.category.service.impl;

import com.business.common.service.support.DocExecutionConfig;
import com.fis.category.dto.partner.PartnerStockLotDto;
import com.fis.category.repository.partner.PartnerCatalogRepository;
import com.fis.category.repository.partner.PartnerStockRepository;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Luật dựng DTO của API I.1 (tồn theo lô): nhánh kho, chọn giá, tính hạn lưu kho còn lại, năm sản xuất.
 *
 * @since 22/10/2026
 */
@ExtendWith(MockitoExtension.class)
class PartnerStockServiceImplTest {

    private static final LocalDate AS_OF = LocalDate.of(2026, 10, 15);

    @Mock
    private PartnerStockRepository stockRepository;
    @Mock
    private PartnerCatalogRepository catalogRepository;
    @Mock
    private MessageHelper messageHelper;
    @Mock
    private DocExecutionConfig executionConfig;
    @InjectMocks
    private PartnerStockServiceImpl service;

    @Test
    void warehouseCodeExpandsToWholeBranch() {
        when(catalogRepository.warehouseByCode("DK1")).thenReturn(List.<Object[]>of(new Object[]{bd(2), "DK1"}));
        when(catalogRepository.warehouseLinks()).thenReturn(List.of(
                new Object[]{bd(1), null}, new Object[]{bd(2), bd(1)}, new Object[]{bd(3), bd(2)},
                new Object[]{bd(4), bd(1)}, new Object[]{bd(6), bd(3)}));
        when(stockRepository.lots(anyCollection(), eq("0101"), eq(AS_OF))).thenReturn(List.of());

        service.stockLots(" DK1 ", " 0101 ", AS_OF.toString());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<Long>> branch = ArgumentCaptor.forClass(Collection.class);
        verify(stockRepository).lots(branch.capture(), eq("0101"), eq(AS_OF));
        assertThat(branch.getValue()).containsExactlyInAnyOrder(2L, 3L, 6L);
    }

    @Test
    void invalidDateIsRejectedWith400Message() {
        when(messageHelper.getMessage("partner.date.invalid", "2026-13-01")).thenReturn("Ngày không hợp lệ");
        when(messageHelper.getMessage("partner.date.invalid", "9999-12-31")).thenReturn("Ngày không hợp lệ");

        assertThatThrownBy(() -> service.stockLots(null, null, "2026-13-01")).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> service.stockLots(null, null, "9999-12-31")).isInstanceOf(ValidationException.class);
        verify(stockRepository, never()).lots(any(), any(), any());
    }

    @Test
    void unknownWarehouseCodeIsRejected() {
        when(catalogRepository.warehouseByCode("XX")).thenReturn(List.of());
        when(messageHelper.getMessage("partner.warehouse.notFound", "XX")).thenReturn("Không tìm thấy kho có mã XX");

        String asOf = AS_OF.toString();
        assertThatThrownBy(() -> service.stockLots("XX", null, asOf))
                .isInstanceOf(ValidationException.class).hasMessage("Không tìm thấy kho có mã XX");
        verify(stockRepository, never()).lots(any(), any(), any());
    }

    @Test
    void lotWithoutDetailPriceFallsBackToVoucherPriceAndDerivesDeadline() {
        when(stockRepository.lots(isNull(), isNull(), eq(AS_OF))).thenReturn(List.<Object[]>of(row(
                null, "12000", null, ts(2026, 10, 1), bd(24), bd(2026), null, "HD-1", null)));
        when(stockRepository.manufactureYears(anyCollection()))
                .thenReturn(List.<Object[]>of(new Object[]{"HD-1", bd(10), bd(2025)}));

        PartnerStockLotDto lot = service.stockLots(null, "", AS_OF.toString()).get(0);

        assertThat(lot.getUnitPrice()).isEqualByComparingTo("12000");
        assertThat(lot.getAmount()).isEqualByComparingTo("1200000");
        assertThat(lot.getRemainingStorageDays()).as("hạn = ngày nhập 01/10/2026 + 24 tháng").isEqualTo(717);
        assertThat(lot.getPlanYear()).isEqualTo(2026);
        assertThat(lot.getContractNo()).isEqualTo("HD-1");
        assertThat(lot.getManufactureYear()).isEqualTo("2025");
    }

    @Test
    void batchNoIsImportRoundOfNearestDecisionUpTheBasisChain() {
        Object[] lot = row(null, null, null, ts(2026, 10, 1), null, null, null, null, null);
        lot[19] = bd(100);
        when(stockRepository.lots(isNull(), isNull(), eq(AS_OF))).thenReturn(List.<Object[]>of(lot));
        when(stockRepository.voucherDecisions(anyCollection()))
                .thenReturn(List.<Object[]>of(new Object[]{bd(100), null, "QD-CHICUC"}));
        when(executionConfig.list("partner-import-decision-doc-types")).thenReturn(List.of("QDNH"));
        when(stockRepository.importDecisions(eq(List.of("QDNH")), anyCollection())).thenAnswer(inv -> {
            Collection<?> nos = inv.getArgument(1);
            if (nos.contains("QD-CHICUC")) {
                return List.<Object[]>of(new Object[]{"QD-CHICUC", null, "QD-CUC"});
            }
            return List.<Object[]>of(new Object[]{"QD-CUC", "Đợt 3", null});
        });

        assertThat(service.stockLots(null, null, AS_OF.toString()).get(0).getBatchNo()).isEqualTo(3);
    }

    @Test
    void importRoundTextParsesToNumber() {
        assertThat(PartnerImportRounds.parse("Đợt 5")).isEqualTo(5);
        assertThat(PartnerImportRounds.parse("Không có")).isNull();
        assertThat(PartnerImportRounds.parse(null)).isNull();
    }

    @Test
    void lotDeadlineAndDynamicFieldsWinWhenColumnsEmpty() {
        when(stockRepository.lots(isNull(), isNull(), eq(AS_OF))).thenReturn(List.<Object[]>of(row(
                bd(15000), "99", ts(2026, 10, 1), ts(2026, 10, 5), null, null, "2025", null, "HD-2")));
        when(stockRepository.manufactureYears(anyCollection())).thenReturn(List.of());

        PartnerStockLotDto lot = service.stockLots(null, null, AS_OF.toString()).get(0);

        assertThat(lot.getUnitPrice()).as("giá lô thắng giá trên phiếu").isEqualByComparingTo("15000");
        assertThat(lot.getRemainingStorageDays()).as("hạn ghi trên lô 01/10 đã quá ⇒ âm").isEqualTo(-14);
        assertThat(lot.getPlanYear()).isEqualTo(2025);
        assertThat(lot.getContractNo()).isEqualTo("HD-2");
        assertThat(lot.getManufactureYear()).isNull();
    }

    @Test
    void noPriceNoDeadlineGivesNulls() {
        when(stockRepository.lots(isNull(), isNull(), eq(AS_OF))).thenReturn(List.<Object[]>of(row(
                null, "abc", null, ts(2026, 10, 1), null, null, null, null, null)));

        PartnerStockLotDto lot = service.stockLots(null, null, AS_OF.toString()).get(0);

        assertThat(lot.getUnitPrice()).isNull();
        assertThat(lot.getAmount()).isNull();
        assertThat(lot.getRemainingStorageDays()).isNull();
        verify(stockRepository, never()).manufactureYears(any());
    }

    /** Dòng theo thứ tự cột của {@link PartnerStockRepository#lots}; SL = 100, hàng 10. */
    private static Object[] row(Object lotPrice, String gridPrice, Object deadline, Object lotDate, Object months,
                                Object planYear, String attrPlanYear, String contract, String attrContract) {
        return new Object[]{"IMPORT", bd(3), "NK1", "Nhà kho 1", bd(10), "0101", "Gạo tẻ", "Tấn", bd(100),
                lotPrice, gridPrice, deadline, lotDate, months, "PNK-1", planYear, attrPlanYear, contract, attrContract,
                null};
    }

    private static BigDecimal bd(long v) {
        return BigDecimal.valueOf(v);
    }

    private static Timestamp ts(int y, int m, int d) {
        return Timestamp.valueOf(LocalDate.of(y, m, d).atStartOfDay());
    }
}
