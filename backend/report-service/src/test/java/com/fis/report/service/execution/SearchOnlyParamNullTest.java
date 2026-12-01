package com.fis.report.service.execution;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.Map;

import com.fis.report.entity.ReportParameter;
import org.junit.jupiter.api.Test;

/** Lập báo cáo gửi null cho tham số chỉ của bộ lọc Tìm kiếm — không được lấp bằng DEFAULT_VALUE. */
class SearchOnlyParamNullTest {

    private static ReportParameter param(String name, String usage) {
        ReportParameter p = new ReportParameter();
        p.setHiddenName(name);
        p.setParamUsage(usage);
        p.setDefaultValue("0");
        return p;
    }

    @Test
    void thamSoChiTimKiemGuiNullTuongMinhThiGiuNull() {
        Map<String, Object> raw = new HashMap<>();
        raw.put("p_NguonDL", null);

        assertThat(ReportExecutionService.isExplicitSearchOnlyNull(param("p_NguonDL", "SEARCH"), raw)).isTrue();
    }

    @Test
    void thieuKhoaHoacThamSoDungChungThiVanLayMacDinh() {
        Map<String, Object> raw = new HashMap<>();
        raw.put("p_TIME", null);

        assertThat(ReportExecutionService.isExplicitSearchOnlyNull(param("p_NguonDL", "SEARCH"), raw)).isFalse();
        assertThat(ReportExecutionService.isExplicitSearchOnlyNull(param("p_TIME", null), raw)).isFalse();
        assertThat(ReportExecutionService.isExplicitSearchOnlyNull(param("p_TIME", "BOTH"), raw)).isFalse();
    }

    @Test
    void coGiaTriThiKhongPhaiLapBaoCao() {
        Map<String, Object> raw = new HashMap<>();
        raw.put("p_NguonDL", 1);

        assertThat(ReportExecutionService.isExplicitSearchOnlyNull(param("p_NguonDL", "SEARCH"), raw)).isFalse();
    }
}
