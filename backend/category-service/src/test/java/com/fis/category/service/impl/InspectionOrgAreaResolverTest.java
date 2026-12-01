package com.fis.category.service.impl;

import com.business.common.entity.SyncArea;
import com.business.common.repository.SyncAreaRepository;
import com.fis.category.dto.InspectionOrgDto;
import com.fis.category.dto.SyncAreaOptionDto;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Tỉnh/Phường-Xã của Tổ chức đánh giá sự phù hợp tra theo SYNC_AREA (MessageHelper trả về chính khoá thông báo). */
@ExtendWith(MockitoExtension.class)
class InspectionOrgAreaResolverTest {

    @Mock
    private SyncAreaRepository repo;

    private InspectionOrgAreaResolver resolver;

    private static final SyncArea HA_NOI = area(1L, "01", "Hà Nội", null, "TINH");
    private static final SyncArea HCM = area(5L, "79", "TP. Hồ Chí Minh", null, "TINH");
    private static final SyncArea BA_DINH = area(42L, "00004", "Phường Ba Đình", 1L, "XA");
    private static final SyncArea DONG_ANH = area(80L, "00454", "Xã Đông Anh", 1L, "XA");
    private static final SyncArea BEN_THANH = area(2669L, "26740", "Phường Bến Thành", 5L, "XA");

    @BeforeEach
    void setUp() {
        MessageHelper messageHelper = mock(MessageHelper.class,
                inv -> inv.getArguments().length > 0 && inv.getArgument(0) instanceof String ? inv.getArgument(0) : null);
        resolver = new InspectionOrgAreaResolver(new SyncAreaLookup(repo, messageHelper), messageHelper);
        lenient().when(repo.findByAreaLevelAndStatusOrderBySortOrderAscCodeAsc("TINH", 1)).thenReturn(List.of(HA_NOI, HCM));
        lenient().when(repo.findByParentId(1L)).thenReturn(List.of(BA_DINH, DONG_ANH));
        lenient().when(repo.findByParentId(5L)).thenReturn(List.of(BEN_THANH));
    }

    private static SyncArea area(Long id, String code, String name, Long parentId, String level) {
        return SyncArea.builder().areaId(id).code(code).name(name).parentId(parentId).areaLevel(level).status(1).build();
    }

    private static InspectionOrgDto dto(Long provinceId, String province, Long wardId, String ward) {
        return InspectionOrgDto.builder().provinceId(provinceId).province(province).wardId(wardId).ward(ward).build();
    }

    @Test
    void listAreas_mapsIdCodeNameParent_andRejectsUnknownLevel() {
        when(repo.findByAreaLevelAndStatusOrderBySortOrderAscCodeAsc("XA", 1)).thenReturn(List.of(BA_DINH));

        List<SyncAreaOptionDto> wards = resolver.listAreas(" xa ");

        assertEquals(List.of(new SyncAreaOptionDto(42L, "00004", "Phường Ba Đình", 1L)), wards);
        ValidationException ex = assertThrows(ValidationException.class, () -> resolver.listAreas("HUYEN"));
        assertEquals("syncArea.validation.level.invalid", ex.getMessage());
    }

    @Test
    void resolve_byIds_overwritesNamesFromCatalog() {
        InspectionOrgDto d = dto(1L, "tên cũ", 80L, "tên cũ");

        assertTrue(resolver.resolve(d).isEmpty());

        assertEquals(1L, d.getProvinceId());
        assertEquals("Hà Nội", d.getProvince());
        assertEquals(80L, d.getWardId());
        assertEquals("Xã Đông Anh", d.getWard());
    }

    @Test
    void resolve_byNamesOnly_looseProvinceNameAndExactWard() {
        InspectionOrgDto d = dto(null, "TP Hồ Chí Minh", null, "Phường Bến Thành");

        assertTrue(resolver.resolve(d).isEmpty());

        assertEquals(5L, d.getProvinceId());
        assertEquals("TP. Hồ Chí Minh", d.getProvince());
        assertEquals(2669L, d.getWardId());
    }

    @Test
    void resolve_byOfficialCode() {
        InspectionOrgDto d = dto(null, "01", null, "00004");

        assertTrue(resolver.resolve(d).isEmpty());

        assertEquals("Hà Nội", d.getProvince());
        assertEquals("Phường Ba Đình", d.getWard());
    }

    @Test
    void resolve_wardOfAnotherProvince_isErrorAndClearsWardId() {
        InspectionOrgDto d = dto(1L, null, 2669L, "Phường Bến Thành");

        assertEquals(List.of("inspectionOrg.validation.ward.unknown"), resolver.resolve(d));
        assertNull(d.getWardId());
        assertEquals(1L, d.getProvinceId());
    }

    @Test
    void resolve_unknownProvince_isErrorAndClearsIds() {
        InspectionOrgDto d = dto(null, "Tỉnh Lạ", 42L, "Phường Ba Đình");

        assertEquals(List.of("inspectionOrg.validation.province.unknown"), resolver.resolve(d));
        assertNull(d.getProvinceId());
        assertNull(d.getWardId());
    }

    @Test
    void resolve_emptyProvince_leavesRequiredCheckToService() {
        InspectionOrgDto d = dto(null, null, 42L, null);

        assertTrue(resolver.resolve(d).isEmpty());
        assertNull(d.getWardId());
        verifyNoInteractions(repo);
    }

    @Test
    void resolve_catalogNotSynced_keepsTextAsIs() {
        when(repo.findByAreaLevelAndStatusOrderBySortOrderAscCodeAsc("TINH", 1)).thenReturn(List.of());
        InspectionOrgDto d = dto(null, "Hải Phòng", null, "Phường Ngô Quyền");

        assertTrue(resolver.resolve(d).isEmpty());
        assertEquals("Hải Phòng", d.getProvince());
        assertNull(d.getProvinceId());
    }

    @Test
    void resolve_ambiguousLooseMatch_isNotGuessed() {
        when(repo.findByParentId(1L)).thenReturn(List.of(
                area(90L, "00090", "Xã An Hòa", 1L, "XA"), area(91L, "00091", "Xã An Hóa", 1L, "XA")));
        InspectionOrgDto d = dto(1L, null, null, "Xa An Hoa");

        assertEquals(List.of("inspectionOrg.validation.ward.unknown"), resolver.resolve(d));
    }
}
