package com.fis.configengine.service;

import com.fis.configengine.entity.DocGridAttr;
import com.fis.configengine.repository.DocGridAttrRepository;
import com.fis.configengine.repository.DocHeaderRepository;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class DocHandoverDossierServiceTest {

    private final DocHeaderRepository headers = mock(DocHeaderRepository.class);
    private final DocGridAttrRepository cells = mock(DocGridAttrRepository.class);
    private final com.fis.configengine.service.quality.QualityDocumentService quality =
            mock(com.fis.configengine.service.quality.QualityDocumentService.class);
    private final DocHandoverDossierService service = new DocHandoverDossierService(headers, cells, quality);

    private static DocGridAttr cell(String grid, int row, String key, String value) {
        DocGridAttr c = new DocGridAttr();
        c.setGridKey(grid);
        c.setRowNo(row);
        c.setFieldKey(key);
        c.setValue(value);
        return c;
    }

    @Test
    void chuaLoaiNaoKhaiQualityPolicyHandoverThiRongVaKhongTruyVanBienBan() {
        when(quality.handoverDocTypes()).thenReturn(List.of());
        assertThat(service.loadRows("BB-1")).isEmpty();
        verifyNoInteractions(headers, cells);
    }

    @Test
    void soBienBanTrongKhongTruyVan() {
        assertThat(service.loadRows(" ")).isEmpty();
        assertThat(service.loadRows(null)).isEmpty();
        verifyNoInteractions(headers, cells);
    }

    @Test
    void khongCoBienBanDaDuyetThiRong() {
        when(quality.handoverDocTypes()).thenReturn(List.of("BBBGHSO"));
        when(headers.findApprovedHandoverIdsByDocNo(List.of("BBBGHSO"), "X")).thenReturn(List.of());
        assertThat(service.loadRows("X")).isEmpty();
    }

    @Test
    void chiLayLuoiAttachDocVaDoiKhoaToChucGiamDinh() {
        when(quality.handoverDocTypes()).thenReturn(List.of("BBBGHSO"));
        when(headers.findApprovedHandoverIdsByDocNo(List.of("BBBGHSO"), "BB-1")).thenReturn(List.of(7L));
        when(cells.findByDocHeaderIdOrderByGridKeyAscRowNoAsc(7L)).thenReturn(List.of(
                cell("ATTACH_DOC", 1, "ATTACH_DOC_TYPE", "CHUNG_THU_GD"),
                cell("ATTACH_DOC", 1, "ATTACH_DOC_NO", "CT-001"),
                cell("ATTACH_DOC", 1, "INSPECTION_ORG", "Vinacontrol"),
                cell("ATTACH_DOC", 2, "ATTACH_DOC_NO", "CT-002"),
                cell("ATTACH_DOC", 3, "ATTACH_NOTE", " "),
                cell("RECEIVER_REPS", 1, "MEMBER_NAME", "A")));

        List<Map<String, String>> rows = service.loadRows(" BB-1 ");

        assertThat(rows).containsExactly(
                Map.of("ATTACH_DOC_TYPE", "CHUNG_THU_GD", "ATTACH_DOC_NO", "CT-001", "ATTACH_DOC_ISSUER", "Vinacontrol"),
                Map.of("ATTACH_DOC_NO", "CT-002"));
    }
}
