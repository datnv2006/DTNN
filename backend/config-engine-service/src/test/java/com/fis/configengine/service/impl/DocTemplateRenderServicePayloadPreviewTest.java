package com.fis.configengine.service.impl;

import com.fis.configengine.service.DocContentService;
import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.dto.DocRenderedFileDto;
import com.fis.configengine.dto.DocSignatureDto;
import com.fis.configengine.dto.DocTemplateFieldConfigDto;
import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.entity.DocSignature;
import com.fis.configengine.model.mapper.DocHeaderMapper;
import com.fis.configengine.model.mapper.DocSignatureMapper;
import com.fis.configengine.repository.DocAttrRepository;
import com.fis.configengine.repository.DocGridAttrRepository;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.repository.DocSignatureRepository;
import com.fis.configengine.service.DocTypeConfigService;
import com.fis.core.helper.MessageHelper;
import com.fis.file.document.DocumentGenerator;
import com.fis.file.document.model.DocxFillData;
import com.fis.file.service.FileStorageManager;
import com.fis.file.service.FileStorageService;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Xem trước văn bản từ dữ liệu ĐANG NHẬP trên form (chưa lưu / đang sửa chưa lưu): điền mẫu bằng payload, không đọc và
 * không ghi dữ liệu chứng từ trong CSDL.
 */
@ExtendWith(MockitoExtension.class)
class DocTemplateRenderServicePayloadPreviewTest {

    @Mock private DocTypeConfigService docTypeConfigService;
    @Mock private FileStorageManager fileStorageManager;
    @Mock private FileStorageService storage;
    @Mock private DocumentGenerator documentGenerator;
    @Mock private com.fis.file.document.pdf.PdfConverter pdfConverter;
    @Mock private MessageHelper messageHelper;
    @Mock private DocHeaderMapper docHeaderMapper;
    @Mock private DocSignatureMapper docSignatureMapper;
    @Mock private DocHeaderAttrSync headerAttrSync;
    @Mock private DocOptionLabelResolver optionLabelResolver;
    @Mock private DocOptionLabelResolver.Session labels;
    @Mock private DocHeaderRepository docHeaderRepository;
    @Mock private DocAttrRepository docAttrRepository;
    @Mock private DocGridAttrRepository docGridAttrRepository;
    @Mock private DocSignatureRepository docSignatureRepository;
    /** Khoá STORAGE=CONTENT — mock rỗng: không có vùng soạn thảo nào trong các ca này. */
    @Mock private DocContentService docContentService;

    @Mock private com.fis.configengine.service.DocTypePolicyService docTypePolicyService;
    @InjectMocks private DocTemplateRenderServiceImpl service;

    @BeforeEach
    void echoMessageKey() {
        lenient().when(messageHelper.getMessage(anyString(), any(Object[].class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(messageHelper.getMessage(anyString())).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(optionLabelResolver.open(anyString())).thenReturn(labels);
    }

    private static DocTemplateFieldConfigDto field(String placeholder, String kind, String fieldKey, String gridKey, String transform) {
        DocTemplateFieldConfigDto f = new DocTemplateFieldConfigDto();
        f.setPlaceholder(placeholder);
        f.setSourceKind(kind);
        f.setFieldKey(fieldKey);
        f.setGridKey(gridKey);
        f.setTransform(transform);
        return f;
    }

    private static DocTypeConfigDto config(String templatePath, DocTemplateFieldConfigDto... fields) {
        DocTypeConfigDto c = new DocTypeConfigDto();
        c.setCode("BBBGK");
        c.setTemplatePath(templatePath);
        c.setTemplateEngine("DOCX");
        c.setTemplateFields(List.of(fields));
        return c;
    }

    @Test
    void thieuMaLoaiChungTu_baoLoi() {
        DocHeaderDto dto = new DocHeaderDto();

        assertThatThrownBy(() -> service.previewFromPayload(dto))
                .isInstanceOf(ValidationException.class)
                .hasMessage("businessMinutes.validation.docTypeCode.required");
        verifyNoInteractions(documentGenerator);
    }

    @Test
    void loaiChungTuChuaGanMau_baoLoiNotConfigured() {
        when(docTypeConfigService.fetch("BBBGK")).thenReturn(config(" "));
        DocHeaderDto dto = DocHeaderDto.builder().docTypeCode("BBBGK").build();

        assertThatThrownBy(() -> service.previewFromPayload(dto))
                .isInstanceOf(ValidationException.class)
                .hasMessage("docRender.template.notConfigured");
    }

    @Test
    void dienMauBangDuLieuForm_khongDocKhongGhiCsdl() throws Exception {
        when(docTypeConfigService.fetch("BBBGK")).thenReturn(config("quality/a.docx",
                field("${WAREHOUSE}", "ATTR", "WAREHOUSE_NAME", null, null),
                field("${DOC_NO}", "HEADER", "DOC_NO", null, null),
                field("${SIGN_KEEPER}", "SIGNATURE", "KEEPER", null, null),
                field("${STT}", "ATTR", null, "LINES", "ROW_INDEX"),
                field("${GOODS}", "ATTR", "GOODS_NAME", "LINES", null)));
        when(fileStorageManager.getDefault()).thenReturn(storage);
        byte[] template = {1, 2, 3};
        when(storage.get(isNull(), eq("quality/a.docx"))).thenReturn(template);
        when(docHeaderMapper.toEntity(any(DocHeaderDto.class))).thenReturn(DocHeader.builder().docNo("BB-001").build());
        when(docSignatureMapper.toEntity(any(DocSignatureDto.class)))
                .thenReturn(DocSignature.builder().signRole("KEEPER").signerName("Nguyễn Văn A").build());
        byte[] pdf = {'%', 'P', 'D', 'F'};
        when(documentGenerator.fillToPdf(eq(template), any(DocxFillData.class), eq("BBBGK.pdf"))).thenReturn(pdf);

        Map<String, String> attrs = new LinkedHashMap<>();
        attrs.put("WAREHOUSE_NAME", "Kho Hà Nội");
        attrs.put("EMPTY", null);
        Map<String, List<Map<String, String>>> grids = Map.of("LINES", List.of(
                Map.of("GOODS_NAME", "Gạo tẻ"), Map.of("GOODS_NAME", "Gạo nếp")));
        DocHeaderDto dto = DocHeaderDto.builder().docTypeCode("BBBGK").attrs(attrs).gridAttrs(grids)
                .signatures(List.of(DocSignatureDto.builder().signRole("KEEPER").signerName("Nguyễn Văn A").build()))
                .build();

        DocRenderedFileDto file = service.previewFromPayload(dto);

        assertThat(file.getFileName()).isEqualTo("BBBGK.pdf");
        assertThat(file.getContent()).isEqualTo(pdf);

        ArgumentCaptor<DocxFillData> filled = ArgumentCaptor.forClass(DocxFillData.class);
        verify(documentGenerator).fillToPdf(eq(template), filled.capture(), eq("BBBGK.pdf"));
        assertThat(filled.getValue().getPlaceholders())
                .containsEntry("${WAREHOUSE}", "Kho Hà Nội")
                .containsEntry("${DOC_NO}", "BB-001")
                .containsEntry("${SIGN_KEEPER}", "Nguyễn Văn A");
        // Dòng lưới đánh số từ 1 như DOC_GRID_ATTR.ROW_NO khi lưu
        assertThat(filled.getValue().getRows()).hasSize(2);
        assertThat(filled.getValue().getRows().get(0)).containsEntry("${STT}", "1").containsEntry("${GOODS}", "Gạo tẻ");
        assertThat(filled.getValue().getRows().get(1)).containsEntry("${STT}", "2").containsEntry("${GOODS}", "Gạo nếp");

        // Không đụng tới dữ liệu chứng từ trong CSDL
        verifyNoInteractions(docHeaderRepository, docAttrRepository, docGridAttrRepository, docSignatureRepository);
    }
    @Test
    void reportHtmlReachesPdfConverterAsWordTableAndFormattedParagraphs() throws Exception {
        var pkg = org.docx4j.openpackaging.packages.WordprocessingMLPackage.createPackage();
        pkg.getMainDocumentPart().addParagraphOfText("${REPORT_CONTENT}");
        var bytes = new java.io.ByteArrayOutputStream();pkg.save(bytes);
        byte[] template = bytes.toByteArray();
        when(docTypeConfigService.fetch("BBBGK")).thenReturn(config("report.docx",
                field("${REPORT_CONTENT}", "ATTR", "REPORT_CONTENT", null, "HTML")));
        when(fileStorageManager.getDefault()).thenReturn(storage);
        when(storage.get(isNull(), eq("report.docx"))).thenReturn(template);
        when(docHeaderMapper.toEntity(any())).thenReturn(DocHeader.builder().docNo("BC-01").direction("IMPORT").build());
        when(docContentService.contentKeys(any())).thenReturn(java.util.Set.of("REPORT_CONTENT"));
        when(documentGenerator.fillDocx(any(), any())).thenAnswer(inv ->
                new com.fis.file.document.DocxTemplateFiller().fill(inv.getArgument(0), inv.getArgument(1)));
        when(pdfConverter.toPdf(any(), anyString())).thenReturn(new byte[]{'%', 'P', 'D', 'F'});
        service.previewFromPayload(DocHeaderDto.builder().docTypeCode("BBBGK").attrs(Map.of("REPORT_CONTENT",
                "<p><strong>Kết quả nhập hàng</strong></p><table><tr><td>Gạo</td><td>125.5</td></tr></table>" )).build());
        ArgumentCaptor<byte[]> generated = ArgumentCaptor.forClass(byte[].class);
        verify(pdfConverter).toPdf(generated.capture(), eq("BBBGK.pdf"));
        assertThat(DocxTemplateBlocksTest.part(generated.getValue(), "word/document.xml"))
                .contains("Kết quả nhập hàng", "w:tbl", "w:b", "125.5").doesNotContain("DOC_RICH_", "&lt;table");
        verifyNoInteractions(docHeaderRepository, docAttrRepository, docGridAttrRepository, docSignatureRepository);
    }

    @Test
    void quantitiesKeepDecimalsAndDoNotAddCurrency() {
        String result = org.springframework.test.util.ReflectionTestUtils.invokeMethod(service, "applyTransform",
                "125.50", field("${QTY_WORDS}", "ATTR", "QTY", null, "NUMBER_TO_TEXT"));
        assertThat(result).isEqualTo("Một trăm hai mươi lăm phẩy năm");
        String currency = org.springframework.test.util.ReflectionTestUtils.invokeMethod(service, "applyTransform",
                "125", field("${AMOUNT_WORDS}", "ATTR", "AMOUNT", null, "NUMBER_TO_WORDS"));
        assertThat(currency).isEqualTo("Một trăm hai mươi lăm đồng");
    }

    @Test
    void headerColumnUsesItsMappedPropertyName() {
        String value = org.springframework.test.util.ReflectionTestUtils.invokeMethod(service, "getHeaderFieldValue",
                DocHeader.builder().abstractText("Báo cáo kết quả nhập hàng").build(), "ABSTRACT");
        assertThat(value).isEqualTo("Báo cáo kết quả nhập hàng");
    }

    @Test
    void keepsDeployedMarkTransformForCheckboxTemplates() {
        var mapping = field("${MARK}", "ATTR", "METHOD", null, "MARK: DIRECT");
        String selected = org.springframework.test.util.ReflectionTestUtils.invokeMethod(service, "applyTransform", " direct ", mapping);
        String other = org.springframework.test.util.ReflectionTestUtils.invokeMethod(service, "applyTransform", "TENDER", mapping);
        assertThat(selected).isEqualTo("X");
        assertThat(other).isEmpty();
    }

    @Test
    void missingLookupValueUsesPrintFallbackWithoutQueryingAnEllipsisAsNumericId() throws Exception {
        var lookup = field("${WAREHOUSE}", "ATTR", "WAREHOUSE_ID", null, "OPTION_LABEL(NH_SITE_TEXT)");
        lookup.setDefaultText("…");
        when(docTypeConfigService.fetch("BBBGK")).thenReturn(config("empty.docx", lookup));
        when(fileStorageManager.getDefault()).thenReturn(storage);
        byte[] template = {1,2,3};
        when(storage.get(isNull(), eq("empty.docx"))).thenReturn(template);
        when(docHeaderMapper.toEntity(any())).thenReturn(DocHeader.builder().direction("IMPORT").build());
        when(documentGenerator.fillToPdf(any(),any(),anyString())).thenReturn(new byte[]{'%', 'P', 'D', 'F'});
        service.previewFromPayload(DocHeaderDto.builder().docTypeCode("BBBGK").build());
        ArgumentCaptor<DocxFillData> fill = ArgumentCaptor.forClass(DocxFillData.class);
        verify(documentGenerator).fillToPdf(any(),fill.capture(),anyString());
        assertThat(fill.getValue().getPlaceholders()).containsEntry("${WAREHOUSE}","…");
        verify(labels).label(eq("NH_SITE_TEXT"),isNull(),isNull(),any());
    }
}
