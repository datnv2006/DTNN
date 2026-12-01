package com.fis.category.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fis.category.dto.partner.PartnerCodeNameDto;
import com.fis.category.dto.partner.PartnerExportDecisionLineDto;
import com.fis.category.dto.partner.PartnerGoodsCategoryDto;
import com.fis.category.dto.partner.PartnerGoodsDto;
import com.fis.category.dto.partner.PartnerStockLotDto;
import com.fis.category.dto.partner.PartnerUomDto;
import com.fis.category.dto.partner.PartnerWarehouseDto;
import com.fis.category.service.PartnerCatalogService;
import com.fis.category.service.PartnerExportDecisionService;
import com.fis.category.service.PartnerStockService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Khoá hợp đồng tên gửi Liên danh (hanx chốt 22/10): tham số + trường trong {@code data} là tiếng Việt không dấu camelCase.
 * Đổi tên là đổi hợp đồng với đối tác — test này phải đỏ.
 *
 * @since 22/10/2026
 */
class PartnerControllerNamingTest {

    private final ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());

    @Test
    void responseFieldNamesAreVietnameseWithoutDiacritics() throws Exception {
        BigDecimal one = BigDecimal.ONE;
        assertThat(keys(new PartnerStockLotDto("K", "Kho", "H", one, one, one, 2026, 1, "HD", "2025", 10L))).containsExactlyInAnyOrder(
                "maKho", "tenKho", "maHang", "soLuong", "donGia", "giaTri", "namThucHien", "dot", "soHopDong", "namSanXuat",
                "soNgayLuuKhoConLai");
        assertThat(keys(new PartnerGoodsDto("H", "Hang", "TAN", "Tan", "LT", "Luong thuc"))).containsExactlyInAnyOrder(
                "maHang", "tenHang", "maDonViTinh", "tenDonViTinh", "maLoaiHang", "tenLoaiHang");
        assertThat(keys(new PartnerGoodsCategoryDto("LT", "Luong thuc", List.of()))).containsExactlyInAnyOrder(
                "maLoaiHang", "tenLoaiHang", "boNganh");
        assertThat(keys(new PartnerCodeNameDto("BTC", "Bo Tai chinh"))).containsExactlyInAnyOrder("ma", "ten");
        assertThat(keys(new PartnerWarehouseDto("K", "Kho", "C", "Cap tren"))).containsExactlyInAnyOrder(
                "maKho", "tenKho", "maDonViCapTren", "tenDonViCapTren");
        assertThat(keys(new PartnerUomDto(1L, "UNIT", "11", "Tan", "11", "mo ta"))).containsExactlyInAnyOrder(
                "id", "nhom", "ma", "ten", "giaTri", "moTa");
        assertThat(keys(new PartnerExportDecisionLineDto("K", "Kho", "H", one, one, "Tan", one, LocalDate.of(2026, 12, 31),
                "CC", "Chi cuc", "Nhan"))).containsExactlyInAnyOrder("maKho", "tenKho", "maHang", "soLuong", "donGia",
                "donViTinh", "giaTri", "ngayKetThuc", "maDonViXuat", "tenDonViXuat", "donViNhan");
    }

    @Test
    void requestParameterNamesAreVietnameseWithoutDiacritics() throws Exception {
        PartnerStockService stock = mock(PartnerStockService.class);
        PartnerCatalogService catalog = mock(PartnerCatalogService.class);
        PartnerExportDecisionService export = mock(PartnerExportDecisionService.class);
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new PartnerController(stock, catalog, export)).build();

        mvc.perform(get("/partner/stock-lots").param("maDiemKho", "DK1").param("maHang", "0101").param("ngay", "2026-10-22"))
                .andExpect(status().isOk());
        verify(stock).stockLots("DK1", "0101", "2026-10-22");
        mvc.perform(get("/partner/goods").param("maLoaiHang", "LT")).andExpect(status().isOk());
        verify(catalog).goods("LT");
        mvc.perform(get("/partner/warehouses").param("capKho", "SITE")).andExpect(status().isOk());
        verify(catalog).warehouses("SITE");
        mvc.perform(get("/partner/export-decisions").param("soQuyetDinh", "QD-1").param("namBanHanh", "2026"))
                .andExpect(status().isOk());
        verify(export).exportDecisionLines("QD-1", "2026");
    }

    private Set<String> keys(Object dto) throws Exception {
        Set<String> names = new TreeSet<>();
        Iterator<String> it = mapper.valueToTree(dto).fieldNames();
        it.forEachRemaining(names::add);
        return names;
    }
}
