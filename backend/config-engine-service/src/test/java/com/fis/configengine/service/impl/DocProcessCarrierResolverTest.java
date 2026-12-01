package com.fis.configengine.service.impl;

import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocHeaderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Biên bản QLCL lập từ tab màn QLCL không có menu: mượn quy trình của chứng từ nhập hàng mà nó tham chiếu
 * (anh Hà 07/10) — Số QĐ / Số Lệnh khớp DOC_NO, không có thì Số hợp đồng khớp CONTRACT_NO.
 */
class DocProcessCarrierResolverTest {

    private DocHeaderRepository repository;
    private DocProcessCarrierResolver resolver;

    @BeforeEach
    void setUp() {
        repository = mock(DocHeaderRepository.class);
        resolver = new DocProcessCarrierResolver(repository);
        when(repository.findByDocNoAndProcessKeyIsNotNullOrderByDocHeaderIdDesc(anyString())).thenReturn(List.of());
        when(repository.findByContractNoAndProcessKeyIsNotNullOrderByDocHeaderIdDesc(anyString())).thenReturn(List.of());
        when(repository.findActiveCarriersByContractNoInAttr(anyString(), anyString())).thenReturn(List.of());
    }

    private static DocHeader carrier(Long id, String processKey, String instanceId, Integer status) {
        DocHeader h = new DocHeader();
        h.setDocHeaderId(id);
        h.setProcessKey(processKey);
        h.setProcessInstanceId(instanceId);
        h.setStatus(status);
        return h;
    }

    private static DocHeaderDto dto(Map<String, String> attrs) {
        DocHeaderDto dto = new DocHeaderDto();
        dto.setAttrs(new HashMap<>(attrs));
        return dto;
    }

    @Test
    void soQuyetDinhKhopDocNo_layQuyTrinhVaInstance() {
        when(repository.findByDocNoAndProcessKeyIsNotNullOrderByDocHeaderIdDesc("350/QĐ-CDTKV1"))
                .thenReturn(List.of(carrier(9L, "NHAP_LTM_DTHAU", "inst-1", 1)));

        Optional<DocHeader> found = resolver.find(dto(Map.of("DECISION_NO", " 350/QĐ-CDTKV1 ", "CONTRACT_NO", "HD-01")));

        assertThat(found).get().extracting(DocHeader::getProcessKey, DocHeader::getProcessInstanceId)
                .containsExactly("NHAP_LTM_DTHAU", "inst-1");
        verify(repository, never()).findByContractNoAndProcessKeyIsNotNullOrderByDocHeaderIdDesc(anyString());
    }

    @Test
    void soLenhNhapKho_ORDER_NO_cungKhopDocNo() {
        when(repository.findByDocNoAndProcessKeyIsNotNullOrderByDocHeaderIdDesc("TEST-193938038"))
                .thenReturn(List.of(carrier(7L, "NHAP_LTM_DTHAU", null, 1)));

        assertThat(resolver.find(dto(Map.of("ORDER_NO", "TEST-193938038")))).get()
                .extracting(DocHeader::getDocHeaderId).isEqualTo(7L);
    }

    @Test
    void khongCoSoQuyetDinh_roiVeSoHopDong() {
        when(repository.findByContractNoAndProcessKeyIsNotNullOrderByDocHeaderIdDesc("03/2026/DTKV.I-HĐVC"))
                .thenReturn(List.of(carrier(5L, "NHAP_LTM_DTHAU", null, 1)));

        assertThat(resolver.find(dto(Map.of("CONTRACT_NO", "03/2026/DTKV.I-HĐVC")))).get()
                .extracting(DocHeader::getDocHeaderId).isEqualTo(5L);
    }

    @Test
    void soQuyetDinhKhongKhop_vanThuSoHopDong() {
        when(repository.findByContractNoAndProcessKeyIsNotNullOrderByDocHeaderIdDesc("HD-01"))
                .thenReturn(List.of(carrier(4L, "NHAP_LTM_DTHAU", null, 1)));

        assertThat(resolver.find(dto(Map.of("DECISION_NO", "KHONG-CO", "CONTRACT_NO", "HD-01")))).get()
                .extracting(DocHeader::getDocHeaderId).isEqualTo(4L);
    }

    @Test
    void boQuaChungTuDaXoaMem_layBanMoiNhatConHieuLuc() {
        when(repository.findByDocNoAndProcessKeyIsNotNullOrderByDocHeaderIdDesc("QD-1"))
                .thenReturn(List.of(carrier(12L, "P_XOA", null, 0), carrier(10L, "P_OK", null, null)));

        assertThat(resolver.find(dto(Map.of("DECISION_NO", "QD-1")))).get()
                .extracting(DocHeader::getProcessKey).isEqualTo("P_OK");
    }

    @Test
    void layTuTruongDtoKhiAttrsKhongCo() {
        when(repository.findByDocNoAndProcessKeyIsNotNullOrderByDocHeaderIdDesc("QD-2"))
                .thenReturn(List.of(carrier(3L, "P", null, 1)));
        DocHeaderDto dto = new DocHeaderDto();
        dto.setDecisionNo("QD-2");

        assertThat(resolver.find(dto)).isPresent();
    }

    @Test
    void khongKhopCot_roiXuongDocAttrCungChieuNhapMacDinh() {
        when(repository.findActiveCarriersByContractNoInAttr("HD-9", "IMPORT"))
                .thenReturn(List.of(carrier(8L, "NHAP_LTM_DTHAU", null, 1)));

        assertThat(resolver.find(dto(Map.of("CONTRACT_NO", "HD-9")))).get()
                .extracting(DocHeader::getDocHeaderId).isEqualTo(8L);
        verify(repository, never()).findActiveCarriersByContractNoInAttr(anyString(), org.mockito.ArgumentMatchers.eq("EXPORT"));
    }

    @Test
    void docAttrTheoChieuCuaChungTuDangLap() {
        when(repository.findActiveCarriersByContractNoInAttr("HD-9", "EXPORT"))
                .thenReturn(List.of(carrier(6L, "XUAT_X", null, 1)));
        DocHeaderDto dto = dto(Map.of("CONTRACT_NO", "HD-9"));
        dto.setDirection("EXPORT");

        assertThat(resolver.find(dto)).get().extracting(DocHeader::getDocHeaderId).isEqualTo(6L);
    }

    @Test
    void khopCotThiKhongTraDocAttr() {
        when(repository.findByContractNoAndProcessKeyIsNotNullOrderByDocHeaderIdDesc("HD-1"))
                .thenReturn(List.of(carrier(4L, "NHAP_LTM_DTHAU", null, 1)));

        assertThat(resolver.find(dto(Map.of("CONTRACT_NO", "HD-1")))).isPresent();
        verify(repository, never()).findActiveCarriersByContractNoInAttr(anyString(), anyString());
    }

    @Test
    void khongCoThamChieuNao_rong() {
        assertThat(resolver.find(dto(Map.of()))).isEmpty();
        assertThat(resolver.find(dto(Map.of("DECISION_NO", "  ")))).isEmpty();
        verify(repository, never()).findByDocNoAndProcessKeyIsNotNullOrderByDocHeaderIdDesc(anyString());
    }
}
