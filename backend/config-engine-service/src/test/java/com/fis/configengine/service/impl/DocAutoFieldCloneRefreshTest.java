package com.fis.configengine.service.impl;

import com.fis.configengine.dto.DocFieldOptionDto;
import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.entity.DocType;
import com.fis.configengine.entity.DocTypeField;
import com.fis.configengine.repository.DocFieldKeyRepository;
import com.fis.configengine.repository.DocTypeFieldRepository;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.configengine.service.DocFieldOptionService;
import com.fis.configengine.service.DocTypeConfigService;
import com.fis.core.helper.MessageHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * T-107 C-G13: nhân bản tính lại ô tự động theo nguồn (như FE mở form) thay vì chép giá trị cũ rồi tự chặn "không khớp".
 */
class DocAutoFieldCloneRefreshTest {

    private final DocTypeRepository types = mock(DocTypeRepository.class);
    private final DocTypeFieldRepository fields = mock(DocTypeFieldRepository.class);
    private final DocFieldKeyRepository keys = mock(DocFieldKeyRepository.class);
    private final DocFieldOptionService options = mock(DocFieldOptionService.class);
    private final DocTypeConfigService configs = mock(DocTypeConfigService.class);
    private final DocAutoFieldVerifier verifier =
            new DocAutoFieldVerifier(types, fields, keys, options, configs, mock(MessageHelper.class));
    private final Map<String, String> ctx = DocAutoFieldVerifier.context("IMPORT", "NHAP_KHAC", null, null, false);

    @BeforeEach
    void setUp() {
        when(types.findByCodeIgnoreCase("PNK")).thenReturn(Optional.of(DocType.builder().docTypeId(1L).build()));
        when(configs.fetch("PNK")).thenReturn(new DocTypeConfigDto());
        when(fields.findByDocTypeId(1L)).thenReturn(List.of(
                // thứ tự khai lộn xộn: ô con trước ô cha — xử lý theo SORT_ORDER
                field("WH_REMAINING_CAPACITY", null, "LABEL", "WAREHOUSE_ID", 20),
                field("WAREHOUSE_ID", null, "TREESELECT", "DECISION_NO", 10),
                field("UOM", "GOODS", "LABEL", "GOODS_ID", 5),
                field("GOODS_NAME", "GOODS", "LABEL", "GOODS_ID", 6),
                field("NOTE", null, "TEXT", null, 30)));
    }

    private static DocTypeField field(String key, String grid, String widget, String dependsOn, int sort) {
        return DocTypeField.builder().fieldKey(key).gridKey(grid).widget(widget).sourceKind("SQL").dependsOn(dependsOn)
                .sortOrder(sort).status(1).build();
    }

    private void options(String fieldKey, String grid, String... values) {
        var list = java.util.Arrays.stream(values).map(v -> DocFieldOptionDto.builder().value(v).build()).toList();
        if (grid == null) {
            when(options.getOptions(eq("PNK"), eq(fieldKey), isNull(), anyMap())).thenReturn(list);
        } else {
            when(options.getOptions(eq("PNK"), eq(fieldKey), eq(grid), anyMap())).thenReturn(list);
        }
    }

    private DocHeaderDto copy() {
        DocHeaderDto d = new DocHeaderDto();
        d.setAttrs(new HashMap<>(Map.of("DECISION_NO", "QD-1", "WAREHOUSE_ID", "16", "WH_REMAINING_CAPACITY", "45",
                "NOTE", "giữ nguyên")));
        d.setGridAttrs(Map.of("GOODS", List.of(Map.of("GOODS_ID", "26", "UOM", "KG", "GOODS_NAME", "Nhà bạt"))));
        return d;
    }

    @Test
    void giaTriCuKhongConTrongNguon_layLuaChonDuyNhat_conKhopThiGiu() {
        options("WAREHOUSE_ID", null, "16", "17");
        options("WH_REMAINING_CAPACITY", null, "52.46");
        options("UOM", "GOODS", "5");
        options("GOODS_NAME", "GOODS", "Nhà bạt", "Nhà bạt khác");
        DocHeaderDto d = copy();
        verifier.refreshForClone("PNK", ctx, d);
        assertEquals("16", d.getAttrs().get("WAREHOUSE_ID"));
        assertEquals("52.46", d.getAttrs().get("WH_REMAINING_CAPACITY"));
        assertEquals("giữ nguyên", d.getAttrs().get("NOTE"));
        assertEquals("5", d.getGridAttrs().get("GOODS").get(0).get("UOM"));
        assertEquals("Nhà bạt", d.getGridAttrs().get("GOODS").get(0).get("GOODS_NAME"));
        // Sau khi làm mới, bộ kiểm lúc lưu không còn chặn
        assertDoesNotThrow(() -> verifier.verify("PNK", ctx, d.getAttrs(), d.getGridAttrs()));
    }

    @Test
    void khongConKhopVaNhieuLuaChon_deTrongChoNguoiDungChon_oConTheoChaTrong() {
        options("WAREHOUSE_ID", null, "17", "18");
        options("WH_REMAINING_CAPACITY", null, "52.46");
        options("UOM", "GOODS", "5", "11");
        options("GOODS_NAME", "GOODS", "Nhà bạt");
        DocHeaderDto d = copy();
        verifier.refreshForClone("PNK", ctx, d);
        assertEquals("", d.getAttrs().get("WAREHOUSE_ID"));
        // ô cha vừa bị xoá ⇒ ô con theo ô cha cũng xoá (FE xoá ô con khi ô cha trống)
        assertEquals("", d.getAttrs().get("WH_REMAINING_CAPACITY"));
        assertEquals("", d.getGridAttrs().get("GOODS").get(0).get("UOM"));
    }
}
