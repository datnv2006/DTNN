package com.fis.approval.sim;

import static org.assertj.core.api.Assertions.assertThat;

import com.fis.approval.model.ApprovalTarget;
import org.junit.jupiter.api.Test;

/** Tên tệp hiện trên điện thoại: ASCII, bỏ dấu, dấu gạch ngang đầu/cuối bị cắt, tối đa 84 ký tự. */
class SimSignSourceTest {

    private static String fileName(String displayCode) {
        ApprovalTarget target = ApprovalTarget.builder().ownerTable("DOC_HEADER").ownerId(7L)
                .displayCode(displayCode).build();
        return SimSignSource.fileName(new SimSignContext(target, "k", "Ký"));
    }

    @Test
    void boDauVaCatGachNgangDauCuoi() {
        assertThat(fileName("  --Đề nghị: số 12/QĐ--  ")).isEqualTo("De-nghi-so-12-QD.pdf");
    }

    @Test
    void toanKyTuLa_roiVeTenTheoChuSoHuu() {
        assertThat(fileName("###")).isEqualTo("DOC_HEADER-7.pdf");
        assertThat(fileName(null)).isEqualTo("DOC_HEADER-7.pdf");
    }

    @Test
    void catTai84KyTuKemDuoiPdf() {
        String name = fileName("a".repeat(200));
        assertThat(name).hasSize(84).endsWith(".pdf");
    }
}
