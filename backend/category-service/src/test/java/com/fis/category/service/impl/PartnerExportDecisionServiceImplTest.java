package com.fis.category.service.impl;

import com.business.common.service.support.DocExecutionConfig;
import com.fis.category.dto.partner.PartnerExportDecisionLineDto;
import com.fis.category.repository.partner.PartnerCatalogRepository;
import com.fis.category.repository.partner.PartnerExportDecisionRepository;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Luật dựng DTO của API I.6 (dữ liệu xuất cấp — BA chốt 22/10: theo phiếu xuất kho đã duyệt của quyết định).
 *
 * @since 22/10/2026
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PartnerExportDecisionServiceImplTest {

    @Mock
    private PartnerExportDecisionRepository repository;
    @Mock
    private PartnerCatalogRepository catalogRepository;
    @Mock
    private MessageHelper messageHelper;
    @Mock
    private DocExecutionConfig executionConfig;
    @InjectMocks
    private PartnerExportDecisionServiceImpl service;

    @BeforeEach
    void seed() {
        when(executionConfig.list("partner-export-decision-doc-types")).thenReturn(List.of("QDXH"));
        when(executionConfig.list("export-issue-doc-types")).thenReturn(List.of("PXK"));
        when(repository.decisions(List.of("QDXH"), "QD-1")).thenReturn(List.<Object[]>of(
                new Object[]{bd(200), "QD-1", "QD-1", Timestamp.valueOf("2026-10-09 00:00:00")}));
        when(repository.vouchers(List.of("PXK"), "QD-1")).thenReturn(List.<Object[]>of(
                new Object[]{bd(300), "PXK-1", Timestamp.valueOf("2026-10-15 00:00:00")}));
        when(repository.attrs(anyCollection(), anyCollection())).thenReturn(List.of(
                new Object[]{bd(200), "ISSUING_ORG_NAME", "Chi cục Hà Nội"},
                new Object[]{bd(200), "INSPECTION_TO_DATE", "2026-12-31"},
                new Object[]{bd(200), "LY_DO_XUAT", "Xuất cấp"},
                new Object[]{bd(300), "ISSUE_DATE", "2026-10-16"},
                new Object[]{bd(300), "BRANCH_UNIT_ID", "6"}, new Object[]{bd(300), "WAREHOUSE_ID", "10"},
                new Object[]{bd(300), "STOREHOUSE_ID", "17"}, new Object[]{bd(300), "LOT_ID", "161"},
                new Object[]{bd(300), "RECEIVER_ORG", "BCH PCTT tỉnh Quảng Bình"}));
        when(repository.gridCells(anyCollection())).thenReturn(List.of(
                cell(1, "GOODS_ID", "27"), cell(1, "UOM", "2"), cell(1, "DOC_QTY", "6"), cell(1, "ACTUAL_QTY", "5"),
                cell(1, "UNIT_PRICE", "2000000"), cell(1, "RECEIVE_PROVINCE", "01"), cell(1, "RECEIVE_COMMUNE", ""),
                cell(2, "GOODS_CODE", "0101"), cell(2, "GOODS_NAME", "Gạo tẻ"), cell(2, "UOM", "77"),
                cell(2, "DOC_QTY", "1,5"), cell(2, "AMOUNT", "99")));
        when(catalogRepository.warehousesById(anyCollection())).thenReturn(List.of(
                new Object[]{bd(6), "CC-HN", "Chi cục Hà Nội"}, new Object[]{bd(10), "DK-DA", "Điểm kho Đông Anh"},
                new Object[]{bd(17), "NK-B1", "Nhà kho B1"}, new Object[]{bd(161), "LO-1", "Lô 1"}));
        when(catalogRepository.goodsById(anyCollection())).thenReturn(List.<Object[]>of(
                new Object[]{bd(27), "0301", "Xuồng cứu hộ"}));
        when(catalogRepository.domainNames(eq("UNIT"), anyCollection()))
                .thenReturn(List.<Object[]>of(new Object[]{"2", "Cái"}));
        when(catalogRepository.domainNames(eq("VN_PROVINCE"), anyCollection()))
                .thenReturn(List.<Object[]>of(new Object[]{"01", "Thành phố Hà Nội"}));
    }

    @Test
    void voucherRowsBecomeLinesWithExcelFields() {
        List<PartnerExportDecisionLineDto> lines = service.exportDecisionLines(" QD-1 ", "2026");

        assertThat(lines).hasSize(2);
        PartnerExportDecisionLineDto first = lines.get(0);
        assertThat(first.getWarehouseCode()).isEqualTo("NK-B1");
        assertThat(first.getWarehouseName()).isEqualTo("Nhà kho B1");
        assertThat(first.getGoodsCode()).isEqualTo("0301");
        assertThat(first.getQuantity()).as("thực xuất").isEqualByComparingTo("5");
        assertThat(first.getUnitPrice()).isEqualByComparingTo("2000000");
        assertThat(first.getUom()).isEqualTo("Cái");
        assertThat(first.getAmount()).isEqualByComparingTo("10000000");
        assertThat(first.getEndDate()).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(first.getExportUnitCode()).isEqualTo("CC-HN");
        assertThat(first.getExportUnitName()).isEqualTo("Chi cục Hà Nội");
        assertThat(first.getReceiverOrgName()).isEqualTo("BCH PCTT tỉnh Quảng Bình");

        PartnerExportDecisionLineDto second = lines.get(1);
        assertThat(second.getGoodsCode()).as("không có GOODS_ID ⇒ mã ghi trên dòng").isEqualTo("0101");
        assertThat(second.getUom()).as("ĐVT chưa khai ⇒ giữ mã").isEqualTo("77");
        assertThat(second.getQuantity()).as("không có thực xuất ⇒ SL chứng từ").isEqualByComparingTo("15");
        assertThat(second.getAmount()).as("Thành tiền ghi trên phiếu").isEqualByComparingTo("99");
    }

    @Test
    void issueYearComparesDecisionDate() {
        assertThat(service.exportDecisionLines("QD-1", "2025")).isEmpty();
    }

    @Test
    void withoutDecisionRecordYearFallsBackToExportDate() {
        when(repository.decisions(List.of("QDXH"), "QD-1")).thenReturn(List.of());

        List<PartnerExportDecisionLineDto> lines = service.exportDecisionLines("QD-1", "2026");

        assertThat(lines).hasSize(2);
        assertThat(lines.get(0).getEndDate()).as("không có quyết định ⇒ không có ngày kết thúc").isNull();
    }

    @Test
    void noApprovedVoucherReturnsEmptyWithoutLookups() {
        when(repository.vouchers(List.of("PXK"), "QD-X")).thenReturn(List.of());

        assertThat(service.exportDecisionLines("QD-X", null)).isEmpty();
        verify(repository, never()).gridCells(any());
        verify(catalogRepository, never()).warehousesById(any());
    }

    @Test
    void invalidYearIsRejected() {
        when(messageHelper.getMessage("partner.year.invalid", "abc")).thenReturn("Năm không hợp lệ");
        when(messageHelper.getMessage("partner.year.invalid", "10000")).thenReturn("Năm không hợp lệ");

        assertThatThrownBy(() -> service.exportDecisionLines("QD-1", "abc")).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> service.exportDecisionLines("QD-1", "10000")).isInstanceOf(ValidationException.class);
    }

    @Test
    void decisionNoIsRequired() {
        when(messageHelper.getMessage("partner.exportDecision.decisionNo.required")).thenReturn("Số quyết định là bắt buộc");

        assertThatThrownBy(() -> service.exportDecisionLines("  ", null))
                .isInstanceOf(ValidationException.class).hasMessage("Số quyết định là bắt buộc");
    }

    private static Object[] cell(int row, String key, String value) {
        return new Object[]{bd(300), bd(row), key, value};
    }

    private static BigDecimal bd(long v) {
        return BigDecimal.valueOf(v);
    }
}
