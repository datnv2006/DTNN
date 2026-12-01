package com.fis.configengine.service;

import com.fis.configengine.dto.DocRefLinkDto;
import com.fis.configengine.entity.DocCrossRef;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.model.request.DocRefLinkRequest;
import com.fis.configengine.repository.DocCrossRefRepository;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Đích của cột REF_DOC: tra liên kết chứng từ theo vai cho cả trang trong một lần. */
@ExtendWith(MockitoExtension.class)
class DocRefLinkServiceTest {

    @Mock
    private DocCrossRefRepository crossRefRepository;
    @Mock
    private DocHeaderRepository docHeaderRepository;
    @Mock
    private MessageHelper messageHelper;
    @InjectMocks
    private DocRefLinkService service;

    @BeforeEach
    void setUp() {
        lenient().when(messageHelper.getMessage(anyString())).thenAnswer(inv -> inv.getArgument(0));
    }

    private static DocCrossRef ref(long id, long docId, String type, int seq, Long linkDocId, String linkDocNo) {
        return DocCrossRef.builder().crossRefId(id).docHeaderId(docId).linkType(type).seqNo(seq)
                .linkDocHeaderId(linkDocId).linkDocNo(linkDocNo).build();
    }

    private static DocHeader header(long id, String typeCode, String docNo) {
        return DocHeader.builder().docHeaderId(id).docTypeCode(typeCode).docNo(docNo).build();
    }

    private static DocRefLinkRequest request(List<Long> docIds, List<String> types) {
        return DocRefLinkRequest.builder().docHeaderIds(docIds).linkTypes(types).build();
    }

    @Test
    void khongCoDongHoacVai_traRongVaKhongTruyVan() {
        assertThat(service.resolve(null)).isEmpty();
        assertThat(service.resolve(request(List.of(), List.of("ORDER")))).isEmpty();
        assertThat(service.resolve(request(List.of(1L), List.of()))).isEmpty();
        verifyNoInteractions(crossRefRepository, docHeaderRepository);
    }

    @Test
    void dichTrongHeThong_traIdVaMaLoaiChungTuCuaDich() {
        when(crossRefRepository.findByDocHeaderIdInAndLinkTypeIn(any(), any()))
                .thenReturn(List.of(ref(1, 10, "ORDER", 1, 99L, "LXK-ngoai")));
        when(docHeaderRepository.findAllById(any())).thenReturn(List.of(header(99, "LXK", "LXK-0001-2026")));

        List<DocRefLinkDto> result = service.resolve(request(List.of(10L), List.of("ORDER")));

        assertThat(result).singleElement().satisfies(dto -> {
            assertThat(dto.getDocHeaderId()).isEqualTo(10L);
            assertThat(dto.getLinkType()).isEqualTo("ORDER");
            assertThat(dto.getLinkDocHeaderId()).isEqualTo(99L);
            assertThat(dto.getLinkDocTypeCode()).isEqualTo("LXK");
            assertThat(dto.getLinkDocNo()).isEqualTo("LXK-0001-2026"); // số của chứng từ đích, không phải LINK_DOC_NO
        });
    }

    @Test
    void dichNgoaiHeThong_chiCoSoChungTu_khongCoIdDeMo() {
        when(crossRefRepository.findByDocHeaderIdInAndLinkTypeIn(any(), any()))
                .thenReturn(List.of(ref(1, 10, "DECISION", 1, null, "QD-123/BTC")));

        List<DocRefLinkDto> result = service.resolve(request(List.of(10L), List.of("DECISION")));

        assertThat(result).singleElement().satisfies(dto -> {
            assertThat(dto.getLinkDocHeaderId()).isNull();
            assertThat(dto.getLinkDocTypeCode()).isNull();
            assertThat(dto.getLinkDocNo()).isEqualTo("QD-123/BTC");
        });
        verifyNoInteractions(docHeaderRepository);
    }

    @Test
    void dichTrongHeThongNhungKhongDocDuoc_chiConSoChungTu() {
        when(crossRefRepository.findByDocHeaderIdInAndLinkTypeIn(any(), any()))
                .thenReturn(List.of(ref(1, 10, "SAMPLING", 1, 55L, "BBLM-0009")));
        when(docHeaderRepository.findAllById(any())).thenReturn(List.of()); // đã xoá hoặc ngoài phạm vi dữ liệu

        List<DocRefLinkDto> result = service.resolve(request(List.of(10L), List.of("SAMPLING")));

        assertThat(result).singleElement().satisfies(dto -> {
            assertThat(dto.getLinkDocHeaderId()).isNull();
            assertThat(dto.getLinkDocNo()).isEqualTo("BBLM-0009");
        });
    }

    @Test
    void motVaiNhieuLienKet_layLienKetDauTheoSeqNo() {
        when(crossRefRepository.findByDocHeaderIdInAndLinkTypeIn(any(), any())).thenReturn(List.of(
                ref(3, 10, "SAMPLING", 2, 22L, null),
                ref(2, 10, "SAMPLING", 1, 21L, null),
                ref(4, 11, "SAMPLING", 1, 31L, null)));
        when(docHeaderRepository.findAllById(any())).thenReturn(List.of(
                header(21, "BBLM", "BBLM-0001"), header(31, "BBLM", "BBLM-0002")));

        List<DocRefLinkDto> result = service.resolve(request(List.of(10L, 11L), List.of("SAMPLING")));

        assertThat(result).extracting(DocRefLinkDto::getDocHeaderId, DocRefLinkDto::getLinkDocHeaderId)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(10L, 21L), org.assertj.core.groups.Tuple.tuple(11L, 31L));
    }

    @Test
    void quaNhieuDongHoacMaVaiSai_baoLoi() {
        List<Long> tooMany = LongStream.rangeClosed(1, DocRefLinkService.MAX_DOCS + 1L).boxed().toList();
        DocRefLinkRequest tooManyDocs = request(tooMany, List.of("ORDER"));
        DocRefLinkRequest badLinkType = request(List.of(1L), List.of("OR DER;--"));

        assertThatThrownBy(() -> service.resolve(tooManyDocs))
                .isInstanceOf(ValidationException.class).hasMessage("docRefLink.invalidRequest");
        assertThatThrownBy(() -> service.resolve(badLinkType))
                .isInstanceOf(ValidationException.class).hasMessage("docRefLink.invalidRequest");
        verifyNoInteractions(crossRefRepository);
    }
}
