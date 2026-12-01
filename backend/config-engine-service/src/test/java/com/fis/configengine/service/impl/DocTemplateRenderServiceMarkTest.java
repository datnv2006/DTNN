package com.fis.configengine.service.impl;

import com.fis.configengine.dto.DocTemplateFieldConfigDto;
import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.entity.DocAttr;
import com.fis.configengine.entity.DocGridAttr;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocAttrRepository;
import com.fis.configengine.repository.DocGridAttrRepository;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.repository.DocSignatureRepository;
import com.fis.configengine.service.DocContentService;
import com.fis.file.document.model.DocxFillData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * {@code MARK:<giá trị>}: in "X" khi ô bằng giá trị đó, ngược lại để trống — bảng kết quả kiểm tra in 2 cột Có / Không có
 * (Đạt / Không đạt) đánh dấu "X" (md VTTB BBKTKT dòng 170, BBLDVH dòng 176).
 */
@ExtendWith(MockitoExtension.class)
class DocTemplateRenderServiceMarkTest {

    private static final long DOC_ID = 21L;

    @Mock private DocHeaderRepository docHeaderRepository;
    @Mock private DocAttrRepository docAttrRepository;
    @Mock private DocGridAttrRepository docGridAttrRepository;
    @Mock private DocSignatureRepository docSignatureRepository;
    @Mock private DocOptionLabelResolver optionLabelResolver;
    @Mock private DocOptionLabelResolver.Session labels;
    @Mock private DocContentService docContentService;

    @InjectMocks private DocTemplateRenderServiceImpl service;

    @BeforeEach
    void setUp() {
        when(docHeaderRepository.findActiveById(DOC_ID)).thenReturn(Optional.of(DocHeader.builder().docHeaderId(DOC_ID).build()));
        when(docAttrRepository.findByDocHeaderId(DOC_ID)).thenReturn(List.of(
                DocAttr.builder().fieldKey("CONCLUSION").value("Đạt").build()));
        when(docGridAttrRepository.findByDocHeaderIdOrderByGridKeyAscRowNoAsc(DOC_ID)).thenReturn(List.of(
                DocGridAttr.builder().gridKey("ATTACH_DOC").rowNo(1).fieldKey("ACTUAL_RESULT").value("Có").build(),
                DocGridAttr.builder().gridKey("ATTACH_DOC").rowNo(2).fieldKey("ACTUAL_RESULT").value("Không có").build(),
                DocGridAttr.builder().gridKey("ATTACH_DOC").rowNo(3).fieldKey("ATTACH_NOTE").value("Chưa chọn kết quả").build(),
                DocGridAttr.builder().gridKey("CRITERIA").rowNo(1).fieldKey("CRITERIA_RESULT").value("1").build()));
        when(docSignatureRepository.findByOwnerTableAndOwnerIdOrderBySignOrderAscIdAsc(any(), eq(DOC_ID))).thenReturn(List.of());
        lenient().when(optionLabelResolver.open("BBKTKT")).thenReturn(labels);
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
        config.setCode("BBKTKT");
        config.setTemplateFields(List.of(fields));
        return service.buildFillData(DOC_ID, config);
    }

    @Test
    void oLuoi_trungGiaTri_inX_khacGiaTri_deTrong() {
        DocxFillData data = build(
                field("${ATTACH_DOC_CO}", "ACTUAL_RESULT", "ATTACH_DOC", "MARK:Có"),
                field("${ATTACH_DOC_KHONG_CO}", "ACTUAL_RESULT", "ATTACH_DOC", "MARK:Không có"));

        assertThat(data.getRows()).hasSize(3);
        assertThat(data.getRows().get(0)).containsEntry("${ATTACH_DOC_CO}", "X").containsEntry("${ATTACH_DOC_KHONG_CO}", "");
        assertThat(data.getRows().get(1)).containsEntry("${ATTACH_DOC_CO}", "").containsEntry("${ATTACH_DOC_KHONG_CO}", "X");
    }

    @Test
    void oLuoi_chuaChonKetQua_caHaiCotDeTrong() {
        DocxFillData data = build(
                field("${ATTACH_DOC_CO}", "ACTUAL_RESULT", "ATTACH_DOC", "MARK:Có"),
                field("${ATTACH_DOC_KHONG_CO}", "ACTUAL_RESULT", "ATTACH_DOC", "MARK:Không có"));

        assertThat(data.getRows().get(2)).containsEntry("${ATTACH_DOC_CO}", "").containsEntry("${ATTACH_DOC_KHONG_CO}", "");
    }

    @Test
    void ghepOptionLabel_soSanhTheoNhanSauKhiDoiMa() {
        when(labels.label(eq("CRITERIA_RESULT"), eq("CRITERIA"), eq("1"), any())).thenReturn("Đạt");

        DocxFillData data = build(
                field("${CRITERIA_DAT}", "CRITERIA_RESULT", "CRITERIA", "OPTION_LABEL+MARK:Đạt"),
                field("${CRITERIA_KHONG_DAT}", "CRITERIA_RESULT", "CRITERIA", "OPTION_LABEL+MARK:Không đạt"));

        assertThat(data.getRows().get(0)).containsEntry("${CRITERIA_DAT}", "X").containsEntry("${CRITERIA_KHONG_DAT}", "");
    }

    @Test
    void oDauForm_khongPhanBietHoaThuong_vaBoKhoangTrangThua() {
        DocxFillData data = build(
                field("${KET_LUAN_DAT}", "CONCLUSION", null, " MARK: đạt "),
                field("${KET_LUAN_KHONG}", "CONCLUSION", null, "MARK:Không đạt"));

        assertThat(data.getPlaceholders()).containsEntry("${KET_LUAN_DAT}", "X").containsEntry("${KET_LUAN_KHONG}", "");
    }
}
