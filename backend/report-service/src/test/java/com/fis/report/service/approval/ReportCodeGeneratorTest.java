package com.fis.report.service.approval;

import com.fis.report.entity.ReportConfig;
import com.fis.report.entity.ReportInstance;
import com.fis.report.repository.ReportInstanceRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReportCodeGeneratorTest {

    @Test
    void rendersCodeUsingStoredReportPeriod() {
        ReportCodeGenerator generator = new ReportCodeGenerator(mock(ReportInstanceRepository.class));
        ReportConfig config = ReportConfig.builder()
                .codePattern("005.H{yyyy}{MM}-{NN}")
                .build();
        ReportInstance instance = ReportInstance.builder()
                .periodType("T")
                .time(LocalDate.of(2026, 9, 1))
                .codeSeq(1)
                .build();

        assertEquals("005.H202609-01", generator.render(config, instance, Map.of()));
    }
    @Test
    void kyHieuTuDoTraTheoTenCotKhongCoThiRong() {
        ReportCodeGenerator generator = new ReportCodeGenerator(mock(ReportInstanceRepository.class));
        ReportConfig config = ReportConfig.builder()
                .codePattern("CLGXK/{NNN}/{yyyy}/{orgCode}-{department}{khongCo}")
                .build();
        ReportInstance instance = ReportInstance.builder()
                .time(LocalDate.of(2026, 1, 1))
                .codeSeq(7)
                .build();
        Map<String, String> context = Map.of(
                ReportCodeGenerator.normalizeKey("ORG_CODE"), "CCKVI",
                ReportCodeGenerator.normalizeKey("DEPARTMENT"), "KTBQ");

        assertEquals("CLGXK/007/2026/CCKVI-KTBQ", generator.render(config, instance, Map.of(), context));
        assertEquals("CLGXK/007/2026/-", generator.render(config, instance, Map.of()));
    }

    // ---- CODE_SEQ_SCOPE = MATCH:department (spec 002 FR-056: STT theo Mã đơn vị + năm của kỳ, chung Chi cục và Điểm kho)

    private static final ReportConfig CLBQG = ReportConfig.builder().reportConfigId(57L).code("CLBQG")
            .codePattern("CLBQG/{NNN}/{yyyy}/{orgCode}-{department}").codeSeqScope("MATCH:department").build();

    private static Map<String, String> unit(String orgCode, String department) {
        return Map.of(ReportCodeGenerator.normalizeKey("ORG_CODE"), orgCode,
                ReportCodeGenerator.normalizeKey("DEPARTMENT"), department);
    }

    private static ReportInstance quarter(int year, int month) {
        return ReportInstance.builder().reportConfigId(57L).orgId(9L).periodType("Q")
                .time(LocalDate.of(year, month, 1)).build();
    }

    @Test
    void matchDemTheoNamCuaKyVaMaDonViChungChoChiCucVaDiemKho() {
        ReportInstanceRepository repo = mock(ReportInstanceRepository.class);
        when(repo.findCodeSeqsLike(57L, "CLBQG/%/2025/CCKVI-%")).thenReturn(List.of(
                new Object[] {"CLBQG/001/2025/CCKVI-KTBQ", 1},
                new Object[] {"CLBQG/002/2025/CCKVI-ĐK1.KV1", 2}));
        ReportCodeGenerator generator = new ReportCodeGenerator(repo);

        assertEquals(3, generator.nextSeq(CLBQG, quarter(2025, 10), Map.of(), unit("CCKVI", "ĐK16.KV1")));
        assertEquals(1, generator.nextSeq(CLBQG, quarter(2026, 1), Map.of(), unit("CCKVI", "KTBQ")));
        verify(repo).findCodeSeqsLike(57L, "CLBQG/%/2026/CCKVI-%");
    }

    /**
     * BA: đuôi mã của Điểm kho là TÊN Điểm kho, có thể chứa "-" (người dùng chốt 26/10/2026) ⇒ đoạn đại diện chỉ chặn
     * "/" và phải đếm được bản có tên chứa "-". Không còn tách được đơn vị có mã là tiền tố "<mã>-" của mã khác.
     */
    @Test
    void matchDemDuocDuoiMaLaTenDiemKhoCoDauGach() {
        ReportInstanceRepository repo = mock(ReportInstanceRepository.class);
        when(repo.findCodeSeqsLike(57L, "CLBQG/%/2025/CCST-%")).thenReturn(List.<Object[]>of(
                new Object[] {"CLBQG/003/2025/CCST-Điểm kho Phụng Thượng - Chi cục DTNN Sơn Tây", 3},
                new Object[] {"CLBQG/001/2025/CCST-KTBQ", 1},
                new Object[] {"CLBQG/009/2025/CCST/lạ-KTBQ", 9}));
        ReportCodeGenerator generator = new ReportCodeGenerator(repo);

        assertEquals(4, generator.nextSeq(CLBQG, quarter(2025, 10), Map.of(), unit("CCST", "KTBQ")));
    }

    @Test
    void matchEscapeKyTuDacBietCuaLike() {
        ReportInstanceRepository repo = mock(ReportInstanceRepository.class);
        when(repo.findCodeSeqsLike(any(), any())).thenReturn(List.of());
        ReportCodeGenerator generator = new ReportCodeGenerator(repo);

        assertEquals(1, generator.nextSeq(CLBQG, quarter(2025, 10), Map.of(), unit("CC_1%", "KTBQ")));
        verify(repo).findCodeSeqsLike(57L, "CLBQG/%/2025/CC\\_1\\%-%");
    }

    @Test
    void phamViCuKhongDoiCachDem() {
        ReportInstanceRepository repo = mock(ReportInstanceRepository.class);
        when(repo.maxCodeSeq(57L, 9L, "Q", LocalDate.of(2025, 10, 1))).thenReturn(4);
        ReportConfig orgPeriod = ReportConfig.builder().reportConfigId(57L).codeSeqScope("ORG_PERIOD").build();
        ReportCodeGenerator generator = new ReportCodeGenerator(repo);

        assertEquals(5, generator.nextSeq(orgPeriod, quarter(2025, 10), Map.of(), unit("CCKVI", "KTBQ")));
        assertEquals(5, generator.nextSeq(orgPeriod, quarter(2025, 10)));
        verify(repo, never()).findCodeSeqsLike(any(), any());
    }
}