package com.fis.configengine.service.impl;

import com.fis.configengine.dto.DocFieldOptionDto;
import com.fis.configengine.entity.DocFieldKey;
import com.fis.configengine.entity.DocType;
import com.fis.configengine.entity.DocTypeField;
import com.fis.configengine.repository.DocFieldKeyRepository;
import com.fis.configengine.repository.DocTypeFieldRepository;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.configengine.service.DocFieldOptionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@code OPTION_LABEL}: in nhãn của ô chọn thay vì mã/ID lưu ở DOC_ATTR. Hỏng thì in giá trị gốc, không làm hỏng văn bản.
 */
@ExtendWith(MockitoExtension.class)
class DocOptionLabelResolverTest {

    private static final String DOC_TYPE = "BBBGK";

    @Mock private DocTypeRepository docTypeRepository;
    @Mock private DocTypeFieldRepository docTypeFieldRepository;
    @Mock private DocFieldKeyRepository docFieldKeyRepository;
    @Mock private DocFieldOptionService docFieldOptionService;

    private DocOptionLabelResolver resolver;

    @BeforeEach
    void setUp() {
        resolver = spy(new DocOptionLabelResolver(docTypeRepository, docTypeFieldRepository, docFieldKeyRepository,
                docFieldOptionService));
        // lenient: các ca translate/giá trị trống không chạm tới loại chứng từ.
        lenient().when(docTypeRepository.findByCodeIgnoreCase(DOC_TYPE))
                .thenReturn(Optional.of(DocType.builder().docTypeId(7L).code(DOC_TYPE).build()));
    }

    private void formFields(DocTypeField... fields) {
        when(docTypeFieldRepository.findByDocTypeId(7L)).thenReturn(List.of(fields));
    }

    private void keyInfo(String fieldKey, String kind, String ref) {
        when(docFieldKeyRepository.findByFieldKeyIn(Set.of(fieldKey)))
                .thenReturn(List.of(DocFieldKey.builder().fieldKey(fieldKey).sourceKind(kind).sourceRef(ref).build()));
    }

    private static DocFieldOptionDto option(String value, String label) {
        return DocFieldOptionDto.builder().value(value).label(label).build();
    }

    // ── translate ────────────────────────────────────────────────────────────────

    @Test
    void translate_khopNguyenChuoi() {
        assertThat(DocOptionLabelResolver.translate("1", Map.of("1", "Kho Hà Nội"))).isEqualTo("Kho Hà Nội");
    }

    @Test
    void translate_nhieuGiaTri_noiNhanBangDauPhay() {
        Map<String, String> lookup = Map.of("168", "Ngăn A", "86", "Ngăn B");
        assertThat(DocOptionLabelResolver.translate("168,86", lookup)).isEqualTo("Ngăn A, Ngăn B");
        assertThat(DocOptionLabelResolver.translate(" 168 , 86 ", lookup)).isEqualTo("Ngăn A, Ngăn B");
    }

    @Test
    void translate_phanKhongCoNhan_giuNguyen_khongPhanNaoCoNhan_traChuoiGoc() {
        assertThat(DocOptionLabelResolver.translate("168,999", Map.of("168", "Ngăn A"))).isEqualTo("Ngăn A, 999");
        assertThat(DocOptionLabelResolver.translate("998,999", Map.of("168", "Ngăn A"))).isEqualTo("998,999");
        assertThat(DocOptionLabelResolver.translate("999", Map.of("168", "Ngăn A"))).isEqualTo("999");
    }

    // ── Session.label ────────────────────────────────────────────────────────────

    @Test
    void apDomain_traTenTheoMaTrongNhom() {
        formFields();
        keyInfo("RESULT", "AP_DOMAIN", "INDICATOR_RESULT");
        doReturn(Map.of("0", "Đạt", "1", "Không đạt")).when(resolver).loadApDomain("INDICATOR_RESULT");

        assertThat(resolver.open(DOC_TYPE).label("RESULT", null, "1", Map.of())).isEqualTo("Không đạt");
    }

    @Test
    void sql_khoaChiCoTrongMauIn_dungNguonCuaDocFieldKey_vaBindThamSoTuChungTu() {
        formFields();                       // form của loại chứng từ không có ORG_UNIT_ID
        keyInfo("ORG_UNIT_ID", "SQL", "SELECT ... WHERE w = :WAREHOUSE_ID");
        Map<String, String> params = Map.of("WAREHOUSE_ID", "1");
        when(docFieldOptionService.getOptionsForLabel(eq(null), any(DocFieldKey.class), eq("ORG_UNIT_ID"), eq(params)))
                .thenReturn(List.of(option("1", "Cục DTNN khu vực Hà Nội"), option("2", "Cục DTNN khu vực Hà Nam Ninh")));

        assertThat(resolver.open(DOC_TYPE).label("ORG_UNIT_ID", null, "1", params)).isEqualTo("Cục DTNN khu vực Hà Nội");
    }

    @Test
    void sql_nguonDaTraMotLan_dungLaiChoCungThamSo() {
        formFields();
        keyInfo("WAREHOUSE_ID", "SQL", "SELECT ...");
        when(docFieldOptionService.getOptionsForLabel(any(), any(), eq("WAREHOUSE_ID"), any()))
                .thenReturn(List.of(option("1", "Kho 1"), option("2", "Kho 2")));
        DocOptionLabelResolver.Session session = resolver.open(DOC_TYPE);

        assertThat(session.label("WAREHOUSE_ID", null, "1", Map.of("A", "x"))).isEqualTo("Kho 1");
        assertThat(session.label("WAREHOUSE_ID", null, "2", Map.of("A", "x"))).isEqualTo("Kho 2");

        verify(docFieldOptionService, times(1)).getOptionsForLabel(any(), any(), eq("WAREHOUSE_ID"), any());
    }

    @Test
    void nguonLoi_inGiaTriGoc_khongNemLoi() {
        formFields();
        keyInfo("WAREHOUSE_ID", "SQL", "SELECT ...");
        when(docFieldOptionService.getOptionsForLabel(any(), any(), any(), any()))
                .thenThrow(new IllegalStateException("ORA-00942"));

        assertThat(resolver.open(DOC_TYPE).label("WAREHOUSE_ID", null, "1", Map.of())).isEqualTo("1");
    }

    @Test
    void khoaKhongCoNguonChon_inGiaTriGoc_khongHoiNguon() {
        formFields();
        keyInfo("GOODS_NAME", null, null);

        assertThat(resolver.open(DOC_TYPE).label("GOODS_NAME", null, "Gạo tẻ", Map.of())).isEqualTo("Gạo tẻ");
        verify(docFieldOptionService, never()).getOptionsForLabel(any(), any(), any(), any());
    }

    @Test
    void giaTriTrong_traNguyen_khongTraNhan() {
        assertThat(resolver.open(DOC_TYPE).label("WAREHOUSE_ID", null, null, Map.of())).isNull();
        assertThat(resolver.open(DOC_TYPE).label("WAREHOUSE_ID", null, "  ", Map.of())).isEqualTo("  ");
        verify(docTypeRepository, never()).findByCodeIgnoreCase(any());
    }

    @Test
    void khongCoNhanKhop_inGiaTriGoc() {
        formFields();
        keyInfo("WAREHOUSE_ID", "SQL", "SELECT ...");
        when(docFieldOptionService.getOptionsForLabel(any(), any(), any(), any()))
                .thenReturn(List.of(option("1", "Kho 1")));

        assertThat(resolver.open(DOC_TYPE).label("WAREHOUSE_ID", null, "999", Map.of())).isEqualTo("999");
    }

    @Test
    void oTrongLuoi_ghiDeNguonCuaFormTheoGridKey() {
        DocTypeField gridCol = DocTypeField.builder().docTypeId(7L).fieldKey("UOM").gridKey("GOODS_LINES")
                .sourceKind("AP_DOMAIN").sourceRef("UNIT").build();
        formFields(gridCol);
        keyInfo("UOM", "SQL", "SELECT should-not-be-used");
        doReturn(Map.of("5", "Kilôgam")).when(resolver).loadApDomain("UNIT");

        assertThat(resolver.open(DOC_TYPE).label("UOM", "GOODS_LINES", "5", Map.of())).isEqualTo("Kilôgam");
        verify(docFieldOptionService, never()).getOptionsForLabel(any(), any(), any(), any());
    }

    @Test
    void label_nguonSql_khoaDemChiGomThamSoCauDung_xuatExcelNhieuDongChayNguonMotLan() {
        formFields(headerField("STOREHOUSE_ID", "SELECT", "WAREHOUSE_ID"));
        when(docFieldOptionService.getOptionsForLabel(any(), any(), eq("STOREHOUSE_ID"), eq(Map.of("WAREHOUSE_ID", "5"))))
                .thenReturn(List.of(option("51", "Nhà kho A1"), option("52", "Nhà kho A2")));
        var session = resolver.open(DOC_TYPE);
        // Xuất Excel truyền CẢ thuộc tính của dòng: các dòng chỉ khác ô câu nguồn không dùng ⇒ chung một lần tra
        session.prefetchLabels(List.of("STOREHOUSE_ID"), List.of(
                Map.of("WAREHOUSE_ID", "5", "STOREHOUSE_ID", "51", "DOC_NO", "A"),
                Map.of("WAREHOUSE_ID", "5", "STOREHOUSE_ID", "52", "DOC_NO", "B")));
        assertThat(session.label("STOREHOUSE_ID", null, "51", Map.of("WAREHOUSE_ID", "5", "DOC_NO", "A"))).isEqualTo("Nhà kho A1");
        assertThat(session.label("STOREHOUSE_ID", null, "52", Map.of("WAREHOUSE_ID", "5", "DOC_NO", "B"))).isEqualTo("Nhà kho A2");
        verify(docFieldOptionService, times(1)).getOptionsForLabel(any(), any(), eq("STOREHOUSE_ID"), any());
    }

    @Test
    void prefetchLabels_nhieuBoThamSoCungNguon_traTheoLoMotLan_khongTraRieng() {
        formFields(headerField("STOREHOUSE_ID", "SELECT", "WAREHOUSE_ID"));
        Map<String, String> p5 = Map.of("WAREHOUSE_ID", "5");
        Map<String, String> p6 = Map.of("WAREHOUSE_ID", "6");
        when(docFieldOptionService.getOptionsForLabelBatch(any(), any(), eq("STOREHOUSE_ID"), any()))
                .thenAnswer(i -> {
                    List<Map<String, String>> params = i.getArgument(3);
                    assertThat(params).containsExactlyInAnyOrder(p5, p6);
                    return Map.of(p5, List.of(option("51", "Nhà kho A1")), p6, List.of(option("61", "Nhà kho B1")));
                });
        var session = resolver.open(DOC_TYPE);
        session.prefetchLabels(List.of("STOREHOUSE_ID"), List.of(
                Map.of("WAREHOUSE_ID", "5", "STOREHOUSE_ID", "51"),
                Map.of("WAREHOUSE_ID", "6", "STOREHOUSE_ID", "61")));

        assertThat(session.label("STOREHOUSE_ID", null, "51", Map.of("WAREHOUSE_ID", "5"))).isEqualTo("Nhà kho A1");
        assertThat(session.label("STOREHOUSE_ID", null, "61", Map.of("WAREHOUSE_ID", "6"))).isEqualTo("Nhà kho B1");
        verify(docFieldOptionService, times(1)).getOptionsForLabelBatch(any(), any(), eq("STOREHOUSE_ID"), any());
        verify(docFieldOptionService, never()).getOptionsForLabel(any(), any(), any(), any());
    }

    @Test
    void prefetchLabels_boLoi_traLaiRiengNhuCu() {
        formFields(headerField("STOREHOUSE_ID", "SELECT", "WAREHOUSE_ID"));
        // Lô không trả bộ của kho 6 (chạy lỗi) ⇒ label() tra riêng bộ đó như trước
        when(docFieldOptionService.getOptionsForLabelBatch(any(), any(), eq("STOREHOUSE_ID"), any()))
                .thenReturn(Map.of(Map.of("WAREHOUSE_ID", "5"), List.of(option("51", "Nhà kho A1"))));
        when(docFieldOptionService.getOptionsForLabel(any(), any(), eq("STOREHOUSE_ID"), eq(Map.of("WAREHOUSE_ID", "6"))))
                .thenReturn(List.of(option("61", "Nhà kho B1")));
        var session = resolver.open(DOC_TYPE);
        session.prefetchLabels(List.of("STOREHOUSE_ID"), List.of(
                Map.of("WAREHOUSE_ID", "5", "STOREHOUSE_ID", "51"),
                Map.of("WAREHOUSE_ID", "6", "STOREHOUSE_ID", "61")));

        assertThat(session.label("STOREHOUSE_ID", null, "51", Map.of("WAREHOUSE_ID", "5"))).isEqualTo("Nhà kho A1");
        assertThat(session.label("STOREHOUSE_ID", null, "61", Map.of("WAREHOUSE_ID", "6"))).isEqualTo("Nhà kho B1");
        verify(docFieldOptionService, times(1)).getOptionsForLabel(any(), any(), eq("STOREHOUSE_ID"), any());
    }

    // ── listLabel: cột của màn danh sách ─────────────────────────────────────────

    private static DocTypeField headerField(String key, String widget, String dependsOn) {
        // Câu nguồn dùng đúng các ô cha làm tham số :ten (nhãn chỉ bind tham số có trong câu)
        StringBuilder sql = new StringBuilder("SELECT ... WHERE 1 = 1");
        for (String dep : (dependsOn == null ? "" : dependsOn).split(",")) {
            if (!dep.isBlank()) {
                sql.append(" AND x = :").append(dep.trim().replace("?", ""));
            }
        }
        return DocTypeField.builder().docTypeId(7L).fieldKey(key).widget(widget).dependsOn(dependsOn)
                .sourceKind("SQL").sourceRef(sql.toString()).status(1).build();
    }

    @Test
    void listLabel_oChon_traTen_thamSoChiGomOCha() {
        formFields(headerField("STOREHOUSE_ID", "SELECT", "WAREHOUSE_ID,FORM_MODE?"));
        Map<String, String> attrs = Map.of("WAREHOUSE_ID", "5", "STOREHOUSE_ID", "51", "DOC_NO", "LXK-01", "NOTE", "x");
        when(docFieldOptionService.getOptionsForLabel(any(), any(), eq("STOREHOUSE_ID"), eq(Map.of("WAREHOUSE_ID", "5"))))
                .thenReturn(List.of(option("51", "Nhà kho A1"), option("52", "Nhà kho A2")));

        assertThat(resolver.open(DOC_TYPE).listLabel("STOREHOUSE_ID", "51", attrs)).isEqualTo("Nhà kho A1");
    }

    @Test
    void listLabel_cotChuSoNgay_khongChayNguon_traNguyenGiaTri() {
        formFields(headerField("GOODS_NAME", "LABEL", "CONTRACT_NO"), headerField("DOC_DATE", "DATE", null));
        DocOptionLabelResolver.Session session = resolver.open(DOC_TYPE);

        assertThat(session.listLabel("GOODS_NAME", "Gạo tẻ", Map.of("CONTRACT_NO", "HD-1"))).isEqualTo("Gạo tẻ");
        assertThat(session.listLabel("DOC_DATE", "2026-10-27", Map.of())).isEqualTo("2026-10-27");
        verify(docFieldOptionService, never()).getOptionsForLabel(any(), any(), any(), any());
    }

    @Test
    void listLabel_oLabelLuuId_vanTraTen() {
        formFields(headerField("WAREHOUSE_ID", "LABEL", "DECISION_NO"));
        when(docFieldOptionService.getOptionsForLabel(any(), any(), eq("WAREHOUSE_ID"), eq(Map.of("DECISION_NO", "QD-1"))))
                .thenReturn(List.of(option("5", "Điểm kho Hà Đông")));

        assertThat(resolver.open(DOC_TYPE).listLabel("WAREHOUSE_ID", "5", Map.of("DECISION_NO", "QD-1")))
                .isEqualTo("Điểm kho Hà Đông");
    }

    @Test
    void listLabel_cacDongCungOCha_traMotLan() {
        formFields(headerField("STOREHOUSE_ID", "SELECT", "WAREHOUSE_ID"));
        when(docFieldOptionService.getOptionsForLabel(any(), any(), eq("STOREHOUSE_ID"), any()))
                .thenReturn(List.of(option("51", "Nhà kho A1"), option("52", "Nhà kho A2")));
        DocOptionLabelResolver.Session session = resolver.open(DOC_TYPE);

        assertThat(session.listLabel("STOREHOUSE_ID", "51", Map.of("WAREHOUSE_ID", "5", "DOC_NO", "LXK-01"))).isEqualTo("Nhà kho A1");
        assertThat(session.listLabel("STOREHOUSE_ID", "52", Map.of("WAREHOUSE_ID", "5", "DOC_NO", "LXK-02"))).isEqualTo("Nhà kho A2");

        verify(docFieldOptionService, times(1)).getOptionsForLabel(any(), any(), eq("STOREHOUSE_ID"), any());
    }

    @Test
    void listLabel_oLabelCoKhoaChungLaTraMaDonGian_traTen() {
        formFields(headerField("ISSUER_LEVEL", "LABEL", null));
        keyInfo("ISSUER_LEVEL", "SQL", "SELECT CODE AS VALUE, NAME AS LABEL FROM AP_DOMAIN WHERE TYPE = 'ORG_LEVEL'");
        when(docFieldOptionService.getOptionsForLabel(eq(null), any(DocFieldKey.class), eq("ISSUER_LEVEL"), eq(Map.of())))
                .thenReturn(List.of(option("3", "Cấp Cục"), option("4", "Cấp Chi Cục")));
        DocOptionLabelResolver.Session session = resolver.open(DOC_TYPE);

        assertThat(session.listLabel("ISSUER_LEVEL", "4", Map.of())).isEqualTo("Cấp Chi Cục");
        assertThat(session.listLabel("ISSUER_LEVEL", "3", Map.of())).isEqualTo("Cấp Cục");
        verify(docFieldOptionService, times(1)).getOptionsForLabel(any(), any(), eq("ISSUER_LEVEL"), any());
    }

    @Test
    void listLabel_oLabelCoKhoaChungAPDomain_traTen() {
        formFields(headerField("LEVEL", "LABEL", null));
        keyInfo("LEVEL", "AP_DOMAIN", "ORG_LEVEL");
        doReturn(Map.of("4", "Cấp Chi Cục")).when(resolver).loadApDomain("ORG_LEVEL");

        assertThat(resolver.open(DOC_TYPE).listLabel("LEVEL", "4", Map.of())).isEqualTo("Cấp Chi Cục");
    }

    @Test
    void listLabel_oLabelCoNguonCanThamSo_khongChayNguon_traNguyenGiaTri() {
        formFields(headerField("GOODS_NAME", "LABEL", "CONTRACT_NO"));
        keyInfo("GOODS_NAME", "SQL", "SELECT NAME AS VALUE, NAME AS LABEL FROM GOODS WHERE CONTRACT = :CONTRACT_NO");

        assertThat(resolver.open(DOC_TYPE).listLabel("GOODS_NAME", "Gạo tẻ", Map.of("CONTRACT_NO", "HD-1"))).isEqualTo("Gạo tẻ");
        verify(docFieldOptionService, never()).getOptionsForLabel(any(), any(), any(), any());
    }

    @Test
    void sql_giaTriNgoaiLuaChonHienTai_duPhongTraDanhMucCuaKhoa() {
        formFields(DocTypeField.builder().fieldKey("ACCEPTANCE_CONCLUSION").sourceKind("SQL").sourceRef("SELECT ...").build());
        keyInfo("ACCEPTANCE_CONCLUSION", "AP_DOMAIN", "CONC_OF_DOC");
        when(docFieldOptionService.getOptionsForLabel(any(), any(), eq("ACCEPTANCE_CONCLUSION"), any()))
                .thenReturn(List.of(option("0", "Đủ điều kiện")));   // SQL chỉ đưa lựa chọn hợp lệ theo ngữ cảnh
        doReturn(Map.of("0", "Đủ điều kiện", "1", "Không đủ điều kiện")).when(resolver).loadApDomain("CONC_OF_DOC");
        DocOptionLabelResolver.Session session = resolver.open(DOC_TYPE);

        assertThat(session.label("ACCEPTANCE_CONCLUSION", null, "0", Map.of())).isEqualTo("Đủ điều kiện");
        assertThat(session.label("ACCEPTANCE_CONCLUSION", null, "1", Map.of())).isEqualTo("Không đủ điều kiện");
    }

    @Test
    void sql_giaTriKhongCoCaOHayKhoa_giuGiaTriGoc() {
        formFields(DocTypeField.builder().fieldKey("ACCEPTANCE_CONCLUSION").sourceKind("SQL").sourceRef("SELECT ...").build());
        keyInfo("ACCEPTANCE_CONCLUSION", "AP_DOMAIN", "CONC_OF_DOC");
        when(docFieldOptionService.getOptionsForLabel(any(), any(), eq("ACCEPTANCE_CONCLUSION"), any()))
                .thenReturn(List.of(option("0", "Đủ điều kiện")));
        doReturn(Map.of("0", "Đủ điều kiện")).when(resolver).loadApDomain("CONC_OF_DOC");

        assertThat(resolver.open(DOC_TYPE).label("ACCEPTANCE_CONCLUSION", null, "9", Map.of())).isEqualTo("9");
    }

    @Test
    void sql_khoaKhongKhaiApDomain_khongDuPhong() {
        formFields(DocTypeField.builder().fieldKey("WAREHOUSE_ID").sourceKind("SQL").sourceRef("SELECT ...").build());
        keyInfo("WAREHOUSE_ID", "SQL", "SELECT ...");
        when(docFieldOptionService.getOptionsForLabel(any(), any(), eq("WAREHOUSE_ID"), any()))
                .thenReturn(List.of(option("1", "Kho 1")));

        assertThat(resolver.open(DOC_TYPE).label("WAREHOUSE_ID", null, "2", Map.of())).isEqualTo("2");
        verify(resolver, never()).loadApDomain(any());
    }

    @Test
    void khoaKhongCoTrongDocFieldKey_chiTruyVanMotLan() {
        formFields(DocTypeField.builder().fieldKey("X_KEY").sourceKind("SQL").sourceRef("SELECT ...").build());
        when(docFieldKeyRepository.findByFieldKeyIn(Set.of("X_KEY"))).thenReturn(List.of());
        when(docFieldOptionService.getOptionsForLabel(any(), any(), eq("X_KEY"), any())).thenReturn(List.of(option("1", "Một")));
        DocOptionLabelResolver.Session session = resolver.open(DOC_TYPE);

        assertThat(session.label("X_KEY", null, "7", Map.of())).isEqualTo("7");
        assertThat(session.label("X_KEY", null, "8", Map.of())).isEqualTo("8");

        verify(docFieldKeyRepository, times(1)).findByFieldKeyIn(Set.of("X_KEY"));
    }
}
