package com.fis.configengine.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.dto.DocSignatureDto;
import com.fis.configengine.entity.DocSignature;
import com.fis.configengine.model.mapper.DocSignatureMapperImpl;
import com.fis.configengine.repository.DocSignatureRepository;
import com.fis.core.util.CoreUtils;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Khối chữ ký client gửi khi lưu chứng từ chỉ là họ tên / chức vụ nhập tay: không đặt được kết quả ký, không sửa hay xoá
 * dòng máy chủ đã ký (review 02/11 H1 — trước đây gửi signResult=SIGNED là hiện "Đã ký số").
 */
class DocSignatureReplaceGuardTest {

    private final DocSignatureRepository repo = mock(DocSignatureRepository.class);
    private final DocSignatureServiceImpl service = new DocSignatureServiceImpl(new DocSignatureMapperImpl());
    private MockedStatic<CoreUtils> core;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "repo", repo);
        core = mockStatic(CoreUtils.class);
        core.when(CoreUtils::getUsername).thenReturn("nguoi.lap");
    }

    @AfterEach
    void tearDown() {
        core.close();
    }

    private void stored(DocSignature... rows) {
        when(repo.findByOwnerTableAndOwnerIdOrderBySignOrderAscIdAsc(AppConstants.DocOwnerTable.DOC_HEADER, 9L))
                .thenReturn(new ArrayList<>(List.of(rows)));
    }

    private static DocSignature signed(String role) {
        DocSignature s = new DocSignature();
        s.setId(1L);
        s.setSignRole(role);
        s.setSignResult("SIGNED");
        s.setSignerName("Trưởng điểm kho A");
        s.setSignedAt(LocalDateTime.of(2026, 11, 2, 9, 0));
        return s;
    }

    private static DocSignatureDto forged(String role) {
        DocSignatureDto d = new DocSignatureDto();
        d.setSignRole(role);
        d.setSignerName("Ai đó");
        d.setSignResult("SIGNED");
        d.setSignedAt(LocalDateTime.of(2099, 1, 1, 0, 0));
        d.setSignMode("PDF");
        d.setRejectReason("x");
        return d;
    }

    @Test
    void dongMoi_boKetQuaKyClientGui_giuHoTen() {
        stored();

        service.replaceSignatures(9L, List.of(forged("tdk")));

        ArgumentCaptor<DocSignature> saved = ArgumentCaptor.forClass(DocSignature.class);
        verify(repo).save(saved.capture());
        assertThat(saved.getValue().getSignerName()).isEqualTo("Ai đó");
        assertThat(saved.getValue().getSignResult()).isNull();
        assertThat(saved.getValue().getSignedAt()).isNull();
        assertThat(saved.getValue().getSignMode()).isNull();
        assertThat(saved.getValue().getRejectReason()).isNull();
    }

    @Test
    void dongMayChuDaKy_clientKhongSuaDuoc() {
        DocSignature real = signed("tdk");
        stored(real);

        service.replaceSignatures(9L, List.of(forged("tdk")));

        verify(repo, never()).save(any());
        assertThat(real.getSignerName()).isEqualTo("Trưởng điểm kho A");
        assertThat(real.getSignedAt()).isEqualTo(LocalDateTime.of(2026, 11, 2, 9, 0));
    }

    @Test
    void dongMayChuDaKy_clientKhongGuiLen_khongBiXoa_dongNhapTayThiXoa() {
        DocSignature real = signed("tdk");
        DocSignature manual = new DocSignature();
        manual.setId(2L);
        manual.setSignRole("thuKho");
        stored(real, manual);

        service.replaceSignatures(9L, List.of());

        verify(repo).deleteAll(List.of(manual));
    }

    @Test
    void dongNhapTay_suaHoTen_vanCapNhat_khongNhanKetQuaKy() {
        DocSignature manual = new DocSignature();
        manual.setId(2L);
        manual.setSignRole("thuKho");
        manual.setSignerName("Cũ");
        stored(manual);

        service.replaceSignatures(9L, List.of(forged("thuKho")));

        verify(repo).save(manual);
        assertThat(manual.getSignerName()).isEqualTo("Ai đó");
        assertThat(manual.getSignResult()).isNull();
        assertThat(manual.getSignMode()).isNull();
    }
}
