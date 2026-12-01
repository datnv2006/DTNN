package com.fis.configengine.service.impl;

import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.service.DocAttrService;
import com.fis.configengine.service.DocExtraService;
import com.fis.configengine.service.DocGridAttrService;
import com.fis.configengine.service.DocSignatureService;
import com.fis.configengine.service.DocGridAttrEnricher;
import com.fis.core.helper.MessageHelper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Loại kiểm tra (FIELD_KEY {@code INSPECTION_KIND}, STORAGE=HEADER) đi trong {@code attrs} nhưng phải
 * lưu ở cột DOC_HEADER — không rơi vào DOC_ATTR, và đọc ra vẫn có trong {@code attrs} để luật
 * APPLY_WHEN ("INSPECTION_KIND = '2'") tính được.
 */
class DocWorkflowSupportHeaderAttrsTest {

    private final DocAttrService docAttrService = mock(DocAttrService.class);
    private final DocWorkflowSupport support = new DocWorkflowSupport(mock(MessageHelper.class),
            mock(DocSignatureService.class), mock(DocExtraService.class), docAttrService,
            mock(DocGridAttrService.class), mock(DocGridAttrEnricher.class),
            mock(com.fis.configengine.repository.DocSignatureRepository.class));

    @Test
    void applyHeaderAttrs_ghiVaoCot_vaVangMatThiGiuNguyen() {
        DocHeader entity = new DocHeader();
        DocWorkflowSupport.applyHeaderAttrs(entity, Map.of("INSPECTION_KIND", " 2 "));
        assertEquals("2", entity.getInspectionKind());

        DocWorkflowSupport.applyHeaderAttrs(entity, Map.of("NOTE", "x"));
        assertEquals("2", entity.getInspectionKind(), "khoá vắng mặt = giữ nguyên");

        DocWorkflowSupport.applyHeaderAttrs(entity, null);
        assertEquals("2", entity.getInspectionKind());
    }

    @Test
    void applyHeaderAttrs_coMatMaRong_thiXoa() {
        DocHeader entity = new DocHeader();
        entity.setInspectionKind("0");
        Map<String, String> attrs = new LinkedHashMap<>();
        attrs.put("INSPECTION_KIND", "");
        DocWorkflowSupport.applyHeaderAttrs(entity, attrs);
        assertNull(entity.getInspectionKind());
    }

    @Test
    @SuppressWarnings("unchecked")
    void saveDynamicFields_khongGhiInspectionKindVaoDocAttr() {
        Map<String, String> attrs = new LinkedHashMap<>();
        attrs.put("INSPECTION_KIND", "1");
        attrs.put("SAMPLE_QTY", "5");

        support.saveDynamicFields("BIEN_BAN_NHAP_HANG", 7L, attrs, null);

        ArgumentCaptor<Map<String, String>> captor = ArgumentCaptor.forClass(Map.class);
        verify(docAttrService).upsertAttrs(eq(7L), captor.capture());
        assertEquals(Map.of("SAMPLE_QTY", "5"), captor.getValue());
        assertEquals("1", attrs.get("INSPECTION_KIND"), "không sửa map của bên gọi");
    }

    @Test
    void saveDynamicFields_attrsNull_vanLaNull() {
        support.saveDynamicFields("BIEN_BAN_NHAP_HANG", 7L, null, null);
        verify(docAttrService).upsertAttrs(7L, null);
    }

    @Test
    void getAttrs_gopGiaTriCot_cotThangBanGhiDocAttrCu() {
        DocHeader entity = new DocHeader();
        entity.setDocHeaderId(9L);
        entity.setInspectionKind("3");
        when(docAttrService.getAttrs(9L)).thenReturn(Map.of("INSPECTION_KIND", "0", "SAMPLE_QTY", "5"));

        Map<String, String> attrs = support.getAttrs(entity);

        assertEquals("3", attrs.get("INSPECTION_KIND"));
        assertEquals("5", attrs.get("SAMPLE_QTY"));
    }

    @Test
    void getAttrs_cotRong_boBanDocAttrCu() {
        // Chứng từ lập trước 06/10: giá trị nằm ở DOC_ATTR. Người dùng xoá Loại kiểm tra ⇒ cột NULL;
        // đọc lại KHÔNG được hiện số cũ, và luật APPLY_WHEN không được tính theo số cũ.
        DocHeader entity = new DocHeader();
        entity.setDocHeaderId(9L);
        when(docAttrService.getAttrs(9L)).thenReturn(Map.of("INSPECTION_KIND", "2", "SAMPLE_QTY", "5"));

        Map<String, String> attrs = support.getAttrs(entity);

        assertFalse(attrs.containsKey("INSPECTION_KIND"));
        assertEquals("5", attrs.get("SAMPLE_QTY"));
    }

    @Test
    void dto_khongNhanInspectionKindTuJson() throws Exception {
        // Ghi phải đi qua attrs (READONLY_WHEN + kiểm rule); field cấp trên chỉ để đọc ra.
        com.fasterxml.jackson.databind.ObjectMapper om = new com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules();
        com.fis.configengine.dto.DocHeaderDto dto = om.readValue("{\"inspectionKind\":\"3\"}",
                com.fis.configengine.dto.DocHeaderDto.class);
        assertNull(dto.getInspectionKind());

        dto.setInspectionKind("1");
        assertEquals("1", om.readTree(om.writeValueAsString(dto)).get("inspectionKind").asText());
    }

    @Test
    void withHeaderAttrs_cotNull_traNguyenMap() {
        Map<String, String> attrs = Map.of("SAMPLE_QTY", "5");
        assertSame(attrs, DocWorkflowSupport.withHeaderAttrs(attrs, null));
        assertFalse(DocWorkflowSupport.withHeaderAttrs(Map.of(), null).containsKey("INSPECTION_KIND"));
    }
}
