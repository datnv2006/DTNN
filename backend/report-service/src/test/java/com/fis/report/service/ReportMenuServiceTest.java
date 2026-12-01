package com.fis.report.service;

import com.fis.report.dto.ReportMenuNodeDto;
import com.fis.report.entity.ReportConfig;
import com.fis.report.entity.ReportGroup;
import com.fis.report.repository.ReportConfigRepository;
import com.fis.report.repository.ReportGroupRepository;
import com.fis.report.service.impl.ReportMenuServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Cây menu báo cáo: lồng nhóm, lá ở gốc, cắt nhóm rỗng, và các dạng {@code PARENT_ID} hỏng
 * (mồ côi / vòng) — những thứ không có gì trong pipeline bắt được ngoài test này.
 */
class ReportMenuServiceTest {

    private ReportGroupRepository groupRepo;
    private ReportConfigRepository configRepo;
    private ReportMenuServiceImpl service;

    @BeforeEach
    void setUp() {
        groupRepo = mock(ReportGroupRepository.class);
        configRepo = mock(ReportConfigRepository.class);
        service = new ReportMenuServiceImpl(groupRepo, configRepo);
    }

    private void givenGroups(ReportGroup... groups) {
        when(groupRepo.findByStatusOrderByNameAsc(anyInt())).thenReturn(new ArrayList<>(List.of(groups)));
    }

    private void givenReports(ReportConfig... reports) {
        when(configRepo.findByStatusOrderByNameAsc(anyInt())).thenReturn(new ArrayList<>(List.of(reports)));
    }

    private static ReportGroup group(long id, String code, Long parentId) {
        ReportGroup g = new ReportGroup();
        g.setReportGroupId(id);
        g.setCode(code);
        g.setName("Nhóm " + code);
        g.setParentId(parentId);
        g.setStatus(1);
        return g;
    }

    private static ReportConfig report(String code, Long groupId) {
        ReportConfig r = new ReportConfig();
        r.setCode(code);
        r.setName("Báo cáo " + code);
        r.setReportGroupId(groupId);
        r.setStatus(1);
        return r;
    }

    /** Tìm node theo mã ở MỘT cấp (không đệ quy) — đủ cho các phép khẳng định dưới đây. */
    private static ReportMenuNodeDto child(List<ReportMenuNodeDto> nodes, String code) {
        return nodes.stream().filter(n -> code.equals(n.getCode())).findFirst().orElse(null);
    }

    @Test
    void nhomLongHaiTang_dungDungCay() {
        givenGroups(group(1L, "G1", null), group(2L, "G2", 1L));
        givenReports(report("BC_CON", 2L));

        List<ReportMenuNodeDto> tree = service.build();

        assertThat(tree).hasSize(1);
        ReportMenuNodeDto g1 = tree.get(0);
        assertThat(g1.getType()).isEqualTo("GROUP");
        assertThat(g1.getCode()).isEqualTo("G1");
        assertThat(g1.getChildren()).hasSize(1);
        ReportMenuNodeDto g2 = g1.getChildren().get(0);
        assertThat(g2.getCode()).isEqualTo("G2");
        assertThat(g2.getChildren()).hasSize(1);
        assertThat(g2.getChildren().get(0).getType()).isEqualTo("REPORT");
        assertThat(g2.getChildren().get(0).getCode()).isEqualTo("BC_CON");
    }

    /** hanx chốt 2026-09-16: báo cáo không gán nhóm nằm THẲNG dưới "Báo cáo", ngang hàng các nhóm. */
    @Test
    void baoCaoKhongGanNhom_laLaOGoc() {
        givenGroups(group(1L, "G1", null));
        givenReports(report("BC_TRONG_NHOM", 1L), report("BC_LE", null));

        List<ReportMenuNodeDto> tree = service.build();

        assertThat(tree).hasSize(2);
        ReportMenuNodeDto le = child(tree, "BC_LE");
        assertThat(le).isNotNull();
        assertThat(le.getType()).isEqualTo("REPORT");
        assertThat(le.getChildren()).isNull();
        // Nhóm đứng trước lá lẻ.
        assertThat(tree.get(0).getType()).isEqualTo("GROUP");
        assertThat(tree.get(1).getType()).isEqualTo("REPORT");
    }

    /** PARENT_ID trỏ nhóm không còn hiệu lực ⇒ treo gốc. Bỏ cả nhánh là mất báo cáo không báo gì. */
    @Test
    void parentIdMoCoi_treoGoc_khongMatNhanh() {
        givenGroups(group(2L, "G2", 99L));
        givenReports(report("BC", 2L));

        List<ReportMenuNodeDto> tree = service.build();

        assertThat(tree).hasSize(1);
        assertThat(tree.get(0).getCode()).isEqualTo("G2");
        assertThat(tree.get(0).getChildren()).extracting(ReportMenuNodeDto::getCode).containsExactly("BC");
    }

    /** Báo cáo gán vào nhóm đã ngừng hiệu lực ⇒ rơi xuống lá gốc, không biến mất. */
    @Test
    void baoCaoGanNhomDaNgung_roiXuongLaGoc() {
        givenGroups(group(1L, "G1", null));
        givenReports(report("BC_MO_COI", 77L));

        List<ReportMenuNodeDto> tree = service.build();

        assertThat(tree).hasSize(1);
        assertThat(tree.get(0).getType()).isEqualTo("REPORT");
        assertThat(tree.get(0).getCode()).isEqualTo("BC_MO_COI");
    }

    @Test
    void parentIdTaoVong_khongTreo_coiNhuGoc() {
        givenGroups(group(1L, "G1", 2L), group(2L, "G2", 1L));
        givenReports(report("BC1", 1L), report("BC2", 2L));

        List<ReportMenuNodeDto> tree = service.build();

        assertThat(tree).hasSize(2)
                .allSatisfy(node -> assertThat(node.getType()).isEqualTo("GROUP"));
        assertThat(child(tree, "G1").getChildren()).extracting(ReportMenuNodeDto::getCode).containsExactly("BC1");
        assertThat(child(tree, "G2").getChildren()).extracting(ReportMenuNodeDto::getCode).containsExactly("BC2");
    }

    /**
     * Đăng nhập là đủ quyền (hanx 28/10): dù JWT có claim {@code report_functions} hay không, menu vẫn đủ
     * mọi báo cáo; nhóm chỉ bị cắt khi RỖNG thật (không có báo cáo nào bên dưới), không phải vì thiếu quyền.
     */
    @Test
    void khongLocTheoQuyen_nhomRongThatVanBiCat() {
        givenGroups(group(1L, "G_CO", null), group(2L, "G_RONG", null), group(3L, "G_CHA_RONG", null),
                group(4L, "G_CON_RONG", 3L));
        givenReports(report("BC_A", 1L), report("BC_B", 1L));

        List<ReportMenuNodeDto> tree = service.build();

        assertThat(tree).extracting(ReportMenuNodeDto::getCode).containsExactly("G_CO");
        assertThat(tree.get(0).getChildren()).extracting(ReportMenuNodeDto::getCode).containsExactly("BC_A", "BC_B");
    }

    @Test
    void dayDuCay_keCaBaoCaoLe() {
        givenGroups(group(1L, "G1", null));
        givenReports(report("BC1", 1L), report("BC_LE", null));

        List<ReportMenuNodeDto> tree = service.build();

        assertThat(tree).extracting(ReportMenuNodeDto::getCode).containsExactly("G1", "BC_LE");
    }

    /** {@code buildAll()} cho category-service: cùng kết quả với {@code build()}. */
    @Test
    void buildAll_giongBuild() {
        givenGroups(group(1L, "G1", null), group(2L, "G_RONG", null));
        givenReports(report("BC1", 1L), report("BC_LE", null));

        List<ReportMenuNodeDto> tree = service.buildAll();

        assertThat(tree).usingRecursiveComparison().isEqualTo(service.build());
        assertThat(tree).extracting(ReportMenuNodeDto::getCode).containsExactly("G1", "BC_LE");
        assertThat(tree.get(0).getChildren()).extracting(ReportMenuNodeDto::getCode).containsExactly("BC1");
    }
}
