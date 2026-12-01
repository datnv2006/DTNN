package com.fis.configengine.service.impl;

import com.fis.configengine.service.DocContentService;
import com.fis.configengine.dto.DocTemplateFieldConfigDto;
import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.entity.DocAttr;
import com.fis.configengine.entity.DocGridAttr;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocAttrRepository;
import com.fis.configengine.repository.DocGridAttrRepository;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.repository.DocSignatureRepository;
import com.fis.file.document.model.DocxFillData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Nối {@code OPTION_LABEL} vào việc điền mẫu: ô đầu form và ô lưới được đổi mã → nhãn trước các biến đổi còn lại,
 * ô không khai {@code OPTION_LABEL} thì không đụng tới nguồn tra.
 */
@ExtendWith(MockitoExtension.class)
class DocTemplateRenderServiceOptionLabelTest {

    private static final long DOC_ID = 11L;

    @Mock private DocHeaderRepository docHeaderRepository;
    @Mock private DocAttrRepository docAttrRepository;
    @Mock private DocGridAttrRepository docGridAttrRepository;
    @Mock private DocSignatureRepository docSignatureRepository;
    @Mock private DocOptionLabelResolver optionLabelResolver;
    @Mock private DocOptionLabelResolver.Session labels;
    /** Khoá STORAGE=CONTENT — mock rỗng: không có vùng soạn thảo nào trong các ca này. */
    @Mock private DocContentService docContentService;

    @InjectMocks private DocTemplateRenderServiceImpl service;

    @BeforeEach
    void setUp() {
        when(docHeaderRepository.findActiveById(DOC_ID)).thenReturn(Optional.of(DocHeader.builder().docHeaderId(DOC_ID).build()));
        when(docAttrRepository.findByDocHeaderId(DOC_ID)).thenReturn(List.of(
                DocAttr.builder().fieldKey("WAREHOUSE_ID").value("1").build(),
                DocAttr.builder().fieldKey("GOODS_NAME").value("Gạo tẻ").build()));
        when(docGridAttrRepository.findByDocHeaderIdOrderByGridKeyAscRowNoAsc(DOC_ID)).thenReturn(List.of(
                DocGridAttr.builder().gridKey("LINES").rowNo(1).fieldKey("UOM").value("KG").build(),
                DocGridAttr.builder().gridKey("LINES").rowNo(1).fieldKey("COMPARTMENT_ID").value("3").build()));
        when(docSignatureRepository.findByOwnerTableAndOwnerIdOrderBySignOrderAscIdAsc(any(), eq(DOC_ID))).thenReturn(List.of());
        when(optionLabelResolver.open("BBBGK")).thenReturn(labels);
    }

    private static DocTemplateFieldConfigDto field(String placeholder, String fieldKey, String gridKey, String transform) {
        DocTemplateFieldConfigDto f = new DocTemplateFieldConfigDto();
        f.setPlaceholder(placeholder);
        f.setSourceKind("ATTR");
        f.setFieldKey(fieldKey);
        f.setGridKey(gridKey);
        f.setTransform(transform);
        return f;
    }

    private DocxFillData build(DocTemplateFieldConfigDto... fields) {
        DocTypeConfigDto config = new DocTypeConfigDto();
        config.setCode("BBBGK");
        config.setTemplateFields(List.of(fields));
        return service.buildFillData(DOC_ID, config);
    }

    @Test
    void importOrderPrintKeepsSiteAndBuildingOnSeparateLines() {
        when(labels.label(eq("SITE_LOOKUP"), isNull(), eq("1"), any())).thenReturn("Điểm kho A");
        when(labels.label(eq("BUILDING_LOOKUP"), isNull(), eq("1"), any())).thenReturn("Nhà kho 01");
        DocxFillData data = build(
                field("${YEU_CAU}", "WAREHOUSE_ID", null, "OPTION_LABEL(SITE_LOOKUP)"),
                field("${NHAP_TAI_KHO}", "WAREHOUSE_ID", null, "OPTION_LABEL(BUILDING_LOOKUP)"));
        assertThat(data.getPlaceholders())
                .containsEntry("${YEU_CAU}", "Điểm kho A")
                .containsEntry("${NHAP_TAI_KHO}", "Nhà kho 01");
        verify(labels).label(eq("SITE_LOOKUP"), isNull(), eq("1"),
                org.mockito.ArgumentMatchers.argThat(p -> "1".equals(p.get("OPTION_VALUE"))));
    }

    @Test
    void oDauForm_optionLabel_inNhanThayChoMa() {
        when(labels.label(eq("WAREHOUSE_ID"), isNull(), eq("1"), any())).thenReturn("Kho Hà Nội");

        DocxFillData data = build(field("${WAREHOUSE_ID}", "WAREHOUSE_ID", null, "OPTION_LABEL"));

        assertThat(data.getPlaceholders()).containsEntry("${WAREHOUSE_ID}", "Kho Hà Nội");
    }

    @Test
    void ghepOptionLabelCongUpper_traNhanRoiVietHoa() {
        when(labels.label(eq("WAREHOUSE_ID"), isNull(), eq("1"), any())).thenReturn("Kho Hà Nội");

        DocxFillData data = build(field("${KHO}", "WAREHOUSE_ID", null, "OPTION_LABEL+UPPER"));

        assertThat(data.getPlaceholders()).containsEntry("${KHO}", "KHO HÀ NỘI");
    }

    @Test
    void khongKhaiOptionLabel_inGiaTriGoc_vaKhongHoiNguonTra() {
        DocxFillData data = build(
                field("${WAREHOUSE_ID}", "WAREHOUSE_ID", null, null),
                field("${GOODS_NAME}", "GOODS_NAME", null, "UPPER"));

        assertThat(data.getPlaceholders())
                .containsEntry("${WAREHOUSE_ID}", "1")
                .containsEntry("${GOODS_NAME}", "GẠO TẺ");
        verify(labels, never()).label(any(), any(), any(), any());
    }

    @Test
    void oTrongLuoi_thamSoLaTruongChungTuCongDongLuoi_dongDeLenChung() {
        when(labels.label(eq("COMPARTMENT_ID"), eq("LINES"), eq("3"), any())).thenReturn("Ngăn C");

        DocxFillData data = build(field("${LINES_COMPARTMENT}", "COMPARTMENT_ID", "LINES", "OPTION_LABEL"));

        assertThat(data.getRows()).hasSize(1);
        assertThat(data.getRows().get(0)).containsEntry("${LINES_COMPARTMENT}", "Ngăn C");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, String>> params = ArgumentCaptor.forClass(Map.class);
        verify(labels).label(eq("COMPARTMENT_ID"), eq("LINES"), eq("3"), params.capture());
        assertThat(params.getValue())
                .containsEntry("WAREHOUSE_ID", "1")        // trường đầu form: để nguồn SQL phụ thuộc bind được
                .containsEntry("UOM", "KG")                // ô khác của chính dòng đó
                .containsEntry("COMPARTMENT_ID", "3");
    }
}
