package com.fis.inventory.service.impl;

import com.fis.common.model.response.FieldErrorDetail;
import com.fis.inventory.dto.MinistryOptionDto;
import com.fis.inventory.dto.QualityOptionDto;
import com.fis.inventory.entity.StockMovement;
import com.fis.inventory.model.response.MinistryValidationException;
import com.fis.inventory.service.MinistryCatalogService;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Luật kiểm tra dùng chung của Nhập và Xuất hàng Bộ/Ngành (md Bo_nganh/1, 2). */
class MinistryRecordValidatorTest {

    private static final DateTimeFormatter DMY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private MinistryRecordValidator validator;

    @BeforeEach
    void setUp() {
        MinistryCatalogService catalog = mock(MinistryCatalogService.class);
        when(catalog.getMinistries()).thenReturn(List.of(MinistryOptionDto.builder().code("BQP").build()));
        when(catalog.getMethods("IMPORT")).thenReturn(List.of(MinistryOptionDto.builder().code("NHAP_MUA").build()));
        when(catalog.getMethods("EXPORT")).thenReturn(List.of(MinistryOptionDto.builder().code("XUAT_BAN").build()));
        when(catalog.getCategories("BQP")).thenReturn(List.of(MinistryOptionDto.builder().id(1L).build()));
        when(catalog.getGoods(1L)).thenReturn(List.of(MinistryOptionDto.builder().id(10L).build()));
        when(catalog.getWarehouses("BQP")).thenReturn(List.of(QualityOptionDto.builder().value(100L).build()));
        when(catalog.getParams()).thenReturn(Map.of("validDays", 7, "lockDays", 7));
        validator = new MinistryRecordValidator(catalog, TestMessages.vi());
    }

    private static MinistryRecord valid(String method) {
        return new MinistryRecord("BQP", MinistryDates.today(), method, 1L, 10L, BigDecimal.TEN, BigDecimal.ONE, 100L, null);
    }

    private List<FieldErrorDetail> check(MinistryRecord r, MinistryDirection d) {
        return validator.check(r, validator.context(d), Set.of());
    }

    private static MinistryRecord with(MinistryRecord r, LocalDate date, BigDecimal qty, BigDecimal price, Long categoryId,
                                       Long goodsId, Long warehouseId, String note) {
        return new MinistryRecord(r.ministryCode(), date, r.method(), categoryId, goodsId, qty, price, warehouseId, note);
    }

    @Test
    void validRecordHasNoErrorsForBothDirections() {
        assertTrue(check(valid("NHAP_MUA"), MinistryDirection.IMPORT).isEmpty());
        assertTrue(check(valid("XUAT_BAN"), MinistryDirection.EXPORT).isEmpty());
    }

    @Test
    void dateOlderThanNDaysUsesExactImportMessage() {
        MinistryRecord base = valid("NHAP_MUA");
        LocalDate old = MinistryDates.today().minusDays(8);
        List<FieldErrorDetail> issues = check(with(base, old, base.qty(), base.unitPrice(), 1L, 10L, 100L, null),
                MinistryDirection.IMPORT);
        assertEquals(1, issues.size());
        assertEquals("importDate", issues.get(0).getField());
        assertEquals("Ngày nhập chỉ được phép từ " + MinistryDates.today().minusDays(7).format(DMY) + " đến "
                + MinistryDates.today().format(DMY) + " (không quá 7 ngày so với hiện tại).", issues.get(0).getMessage());
    }

    @Test
    void futureDateUsesExportWordingAndExportFieldName() {
        MinistryRecord base = valid("XUAT_BAN");
        LocalDate tomorrow = MinistryDates.today().plusDays(1);
        List<FieldErrorDetail> issues = check(with(base, tomorrow, base.qty(), base.unitPrice(), 1L, 10L, 100L, null),
                MinistryDirection.EXPORT);
        assertEquals(1, issues.size());
        assertEquals("movementDate", issues.get(0).getField());
        assertEquals("Ngày xuất không được lớn hơn ngày hiện tại (" + MinistryDates.today().format(DMY) + ").",
                issues.get(0).getMessage());
    }

    @Test
    void quantityAndPriceMustBePositiveIntegersUpToEightDigits() {
        MinistryRecord base = valid("NHAP_MUA");
        List<FieldErrorDetail> issues = check(with(base, base.date(), BigDecimal.ZERO, new BigDecimal("1.5"), 1L, 10L,
                100L, null), MinistryDirection.IMPORT);
        assertEquals(List.of("Số lượng phải lớn hơn 0.", "Đơn giá phải là số nguyên."),
                issues.stream().map(FieldErrorDetail::getMessage).toList());

        List<FieldErrorDetail> tooBig = check(with(base, base.date(), new BigDecimal("100000000"), BigDecimal.ONE, 1L,
                10L, 100L, null), MinistryDirection.IMPORT);
        assertEquals("Số lượng không được vượt quá 8 chữ số.", tooBig.get(0).getMessage());
        assertTrue(check(with(base, base.date(), new BigDecimal("99999999"), new BigDecimal("2.0"), 1L, 10L, 100L, null),
                MinistryDirection.IMPORT).isEmpty());
    }

    @Test
    void noteLongerThan1000IsRejected() {
        MinistryRecord base = valid("NHAP_MUA");
        List<FieldErrorDetail> issues = check(with(base, base.date(), base.qty(), base.unitPrice(), 1L, 10L, 100L,
                "x".repeat(1001)), MinistryDirection.IMPORT);
        assertEquals("note", issues.get(0).getField());
        assertEquals("Ghi chú không được vượt quá 1000 ký tự.", issues.get(0).getMessage());
    }

    @Test
    void categoryGoodsAndWarehouseMembershipAreChecked() {
        MinistryRecord base = valid("NHAP_MUA");
        List<FieldErrorDetail> category = check(with(base, base.date(), base.qty(), base.unitPrice(), 2L, 10L, 100L, null),
                MinistryDirection.IMPORT);
        assertEquals("Danh mục hàng DTQG không thuộc Bộ/Ngành đã chọn.", category.get(0).getMessage());

        List<FieldErrorDetail> goodsAndWarehouse = check(with(base, base.date(), base.qty(), base.unitPrice(), 1L, 11L,
                999L, null), MinistryDirection.IMPORT);
        assertEquals(List.of("goodsId", "warehouseId"), goodsAndWarehouse.stream().map(FieldErrorDetail::getField).toList());
        assertEquals("Tên hàng không thuộc Danh mục hàng DTQG đã chọn.", goodsAndWarehouse.get(0).getMessage());
    }

    @Test
    void missingRequiredFieldsAreAllReported() {
        List<FieldErrorDetail> issues = check(new MinistryRecord(null, null, null, null, null, null, null, null, null),
                MinistryDirection.IMPORT);
        assertEquals(8, issues.stream().filter(e -> "REQUIRED".equals(e.getCode())).count());
        assertEquals("Vui lòng nhập: Bộ/Ngành", issues.get(0).getMessage());
        assertEquals("Vui lòng nhập: Loại nhập", issues.get(2).getMessage());
    }

    @Test
    void exportValidatorCollectsAllErrorsInsteadOfStoppingAtTheFirst() {
        MinistryRecord base = valid("XUAT_BAN");
        MinistryRecord bad = new MinistryRecord("BQP", MinistryDates.today().plusDays(2), "XUAT_KHAC", 2L, 10L,
                BigDecimal.ZERO, new BigDecimal("0.5"), 999L, "x".repeat(1001));
        List<FieldErrorDetail> issues = check(bad, MinistryDirection.EXPORT);
        assertEquals(List.of("movementDate", "qty", "unitPrice", "description", "method", "goodsCategoryId", "warehouseId"),
                issues.stream().map(FieldErrorDetail::getField).toList());
        assertTrue(check(base, MinistryDirection.EXPORT).isEmpty());
    }

    @Test
    void validateThrowsOneExceptionCarryingEveryFieldError() {
        MinistryRecord bad = new MinistryRecord("BQP", null, "NHAP_MUA", 1L, 10L, BigDecimal.ZERO, BigDecimal.ONE, 100L, null);
        MinistryValidationException e = assertThrows(MinistryValidationException.class,
                () -> validator.validate(bad, MinistryDirection.IMPORT));
        assertEquals(2, e.getErrors().size());
        assertEquals("Vui lòng nhập: Ngày nhập; Số lượng phải lớn hơn 0.", e.getMessage());
        assertDoesNotThrow(() -> validator.validate(valid("NHAP_MUA"), MinistryDirection.IMPORT));
    }

    @Test
    void skippedFieldsAreNotReportedAsMissing() {
        MinistryRecord noDate = new MinistryRecord("BQP", null, "NHAP_MUA", 1L, 10L, BigDecimal.TEN, BigDecimal.ONE, 100L, null);
        assertTrue(validator.check(noDate, validator.context(MinistryDirection.IMPORT), Set.of("importDate")).isEmpty());
    }

    @Test
    void lockMessagesUseExactBaTextPerDirection() {
        StockMovement old = StockMovement.builder().createdAt(MinistryDates.today().minusDays(8).atStartOfDay()).build();
        assertEquals("Bản ghi có ngày nhập quá 7 ngày so với ngày hiện tại, không được phép chỉnh sửa.",
                assertThrows(ValidationException.class,
                        () -> validator.assertEditable(old, MinistryDirection.IMPORT, false)).getMessage());
        assertEquals("Bản ghi có ngày nhập quá 7 ngày so với ngày hiện tại, không được phép chỉnh sửa hoặc xóa.",
                assertThrows(ValidationException.class,
                        () -> validator.assertEditable(old, MinistryDirection.IMPORT, true)).getMessage());
        assertEquals("Bản ghi có ngày xuất quá 7 ngày so với ngày hiện tại, không được phép chỉnh sửa hoặc xóa.",
                assertThrows(ValidationException.class,
                        () -> validator.assertEditable(old, MinistryDirection.EXPORT, true)).getMessage());

        StockMovement recent = StockMovement.builder().createdAt(MinistryDates.today().minusDays(7).atStartOfDay()).build();
        assertDoesNotThrow(() -> validator.assertEditable(recent, MinistryDirection.EXPORT, false));
    }
}
