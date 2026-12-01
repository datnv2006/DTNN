package com.fis.configengine.service.approval;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.entity.Warehouse;
import com.fis.configengine.service.impl.DocWorkflowSupport;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Đơn vị tra người ký = kho trên form (12/10: chính kho đó, không leo lên SITE), không phải đơn vị công tác của người lập. 09/10 trên DEV: user demo có
 * claim orgUnitId=6 (đơn vị trung tính) ⇒ "nobody holds role KEEPER at level SITE for unit 6" dù form chọn kho 9.
 */
class DocApprovalEngineAdapterSignerUnitTest {

    private DocWorkflowSupport workflow;
    private DocFormWarehouse formWarehouse;
    private DocApprovalEngineAdapter adapter;
    private com.fis.configengine.repository.DocCrossRefRepository crossRefs;
    private com.fis.configengine.repository.DocHeaderRepository headers;

    @BeforeEach
    void setUp() {
        workflow = mock(DocWorkflowSupport.class);
        formWarehouse = mock(DocFormWarehouse.class);
        crossRefs = mock(com.fis.configengine.repository.DocCrossRefRepository.class);
        headers = mock(com.fis.configengine.repository.DocHeaderRepository.class);
        adapter = new DocApprovalEngineAdapter(null, workflow, formWarehouse, null, null, crossRefs, headers, null, null);
    }

    private static DocHeader doc(Long orgUnitId) {
        DocHeader h = new DocHeader();
        h.setDocHeaderId(535L);
        h.setOrgUnitId(orgUnitId);
        return h;
    }

    @Test
    void uuTienKhoTrenForm_khongDungOrgUnitId() {
        DocHeader h = doc(6L);
        Map<String, String> attrs = Map.of("WAREHOUSE_ID", "9", "STOREHOUSE_ID", "16");
        Warehouse site = new Warehouse();
        site.setId(9L);
        when(workflow.getAttrs(h)).thenReturn(attrs);
        when(formWarehouse.fromAttrs(attrs)).thenReturn(site);

        assertEquals(9L, adapter.signerUnitId(h));
    }

    @Test
    void formKhongCoKho_roiVeOrgUnitId() {
        DocHeader h = doc(42L);
        when(workflow.getAttrs(h)).thenReturn(Map.of());
        when(formWarehouse.fromAttrs(Map.of())).thenReturn(null);

        assertEquals(42L, adapter.signerUnitId(h));
    }

    @Test
    void target_ghiSignModeKhiCoFile_vaChiDocNguoiChonKhiCoCheDo() {
        com.fis.approval.sign.DocumentSignerRegistry registry = mock(com.fis.approval.sign.DocumentSignerRegistry.class);
        DocChosenSigners chosen = mock(DocChosenSigners.class);
        DocApprovalEngineAdapter full = new DocApprovalEngineAdapter(null, workflow, formWarehouse, registry, chosen, crossRefs, headers,
                mock(com.fis.configengine.repository.MenuItemProcessRepository.class), null);
        when(registry.defaultMode()).thenReturn(com.fis.approval.sign.SignMode.PDF);
        DocHeader h = doc(6L);
        when(workflow.getAttrs(h)).thenReturn(Map.of());
        when(chosen.of(h, DocChosenSigners.Mode.STRICT)).thenReturn(Map.of("KEEPER", "demo.thukho.hn01"));

        assertEquals(null, full.target(h, "NHAP_LTM_DTHAU").getSignMode());
        h.setCurrentFileKey("import/x.pdf");
        var submit = full.target(h, "NHAP_LTM_DTHAU", DocChosenSigners.Mode.STRICT);
        assertEquals("PDF", submit.getSignMode());
        assertEquals("demo.thukho.hn01", submit.chosenSigner("KEEPER"));
        verify(chosen, never()).of(h, DocChosenSigners.Mode.LENIENT);
        assertEquals(null, full.target(h, "NHAP_LTM_DTHAU").chosenSigner("KEEPER"));
    }

    @Test
    void khongKhoKhongLienKet_layKhoCuaChungTuCungHopDong_vdBbLapDungVanHanh() {
        DocHeader bbldvh = doc(null);
        bbldvh.setDocHeaderId(1012L);
        Map<String, String> attrs = Map.of("CONTRACT_NO", " E2E261013-VT/HĐMB ", "INSPECTION_KIND", "0");
        Warehouse site = new Warehouse();
        site.setId(9L);
        when(workflow.getAttrs(bbldvh)).thenReturn(attrs);
        when(formWarehouse.fromAttrs(attrs)).thenReturn(null);
        when(crossRefs.findByDocHeaderIdOrderByCrossRefIdAsc(1012L)).thenReturn(java.util.List.of());
        // id 77 đã xoá khỏi danh mục kho ⇒ bỏ qua, lấy id kế tiếp
        when(headers.findWarehouseIdsOfSameContract("E2E261013-VT/HĐMB", 1012L)).thenReturn(java.util.List.of(77L, 9L));
        when(formWarehouse.fromAttrs(Map.of("WAREHOUSE_ID", "77"))).thenReturn(null);
        when(formWarehouse.fromAttrs(Map.of("WAREHOUSE_ID", "9"))).thenReturn(site);

        assertEquals(9L, adapter.signerUnitId(bbldvh));
    }

    @Test
    void khongKhoKhongLienKetKhongHopDong_roiVeOrgUnitId_khongTraCuuTheoHopDong() {
        DocHeader h = doc(42L);
        Map<String, String> attrs = Map.of("CONTRACT_NO", "  ");
        when(workflow.getAttrs(h)).thenReturn(attrs);
        when(formWarehouse.fromAttrs(attrs)).thenReturn(null);

        assertEquals(42L, adapter.signerUnitId(h));
        verify(headers, never()).findWarehouseIdsOfSameContract(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyLong());
    }

    @Test
    void formKhongCoKho_layKhoCuaChungTuLienKet_vdBbBanGiaoMauTheoBbLayMau() {
        DocHeader bbbgm = doc(null);
        bbbgm.setDocHeaderId(579L);
        DocHeader bblm = doc(null);
        bblm.setDocHeaderId(568L);
        Map<String, String> bblmAttrs = Map.of("WAREHOUSE_ID", "9", "STOREHOUSE_ID", "16");
        Warehouse site = new Warehouse();
        site.setId(9L);
        when(workflow.getAttrs(bbbgm)).thenReturn(Map.of("SAMPLING_MINUTES_NO", "BBLM-0007-2026-CC-HN"));
        when(formWarehouse.fromAttrs(Map.of("SAMPLING_MINUTES_NO", "BBLM-0007-2026-CC-HN"))).thenReturn(null);
        when(crossRefs.findByDocHeaderIdOrderByCrossRefIdAsc(579L)).thenReturn(java.util.List.of(
                com.fis.configengine.entity.DocCrossRef.builder().docHeaderId(579L).linkDocNo("ngoai-he-thong").build(),
                com.fis.configengine.entity.DocCrossRef.builder().docHeaderId(579L).linkDocHeaderId(568L).linkType("SAMPLING").build()));
        when(headers.findActiveById(568L)).thenReturn(java.util.Optional.of(bblm));
        when(workflow.getAttrs(bblm)).thenReturn(bblmAttrs);
        when(formWarehouse.fromAttrs(bblmAttrs)).thenReturn(site);

        assertEquals(9L, adapter.signerUnitId(bbbgm));
    }
}
