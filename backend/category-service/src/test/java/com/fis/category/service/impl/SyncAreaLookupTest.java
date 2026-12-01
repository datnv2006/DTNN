package com.fis.category.service.impl;

import com.business.common.entity.SyncArea;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Tra địa bàn SYNC_AREA theo mã/tên — dùng chung Tổ chức ĐGSPH và import Danh mục kho. */
class SyncAreaLookupTest {

    private static final SyncArea HA_NOI = area(1L, "01", "Hà Nội");
    private static final SyncArea HCM = area(5L, "79", "TP. Hồ Chí Minh");
    private static final List<SyncArea> PROVINCES = List.of(HA_NOI, HCM);

    private static SyncArea area(Long id, String code, String name) {
        return SyncArea.builder().areaId(id).code(code).name(name).areaLevel("TINH").status(1).build();
    }

    @Test
    void pick_byOfficialCode_withOrWithoutLeadingZero() {
        assertEquals(HA_NOI, SyncAreaLookup.pick(PROVINCES, null, "01"));
        assertEquals(HA_NOI, SyncAreaLookup.pick(PROVINCES, null, "1"));
        assertEquals(HCM, SyncAreaLookup.pick(PROVINCES, null, " 79 "));
    }

    @Test
    void pick_byExactOrLooseName() {
        assertEquals(HA_NOI, SyncAreaLookup.pick(PROVINCES, null, "Hà Nội"));
        assertEquals(HCM, SyncAreaLookup.pick(PROVINCES, null, "TP Hồ Chí Minh"));
        assertEquals(HCM, SyncAreaLookup.pick(PROVINCES, null, "Thành phố Hồ Chí Minh"));
    }

    @Test
    void pick_unknownOrBlank_returnsNull() {
        assertNull(SyncAreaLookup.pick(PROVINCES, null, "99"));
        assertNull(SyncAreaLookup.pick(PROVINCES, null, "Hà Tây"));
        assertNull(SyncAreaLookup.pick(PROVINCES, null, "  "));
        assertNull(SyncAreaLookup.pick(PROVINCES, 404L, "Hà Nội"));
    }
}
