package com.fis.configengine.service.impl;

import org.junit.jupiter.api.Test;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import static org.assertj.core.api.Assertions.*;

class DocxTemplateBlocksTest {
    static byte[] docx(String body) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("word/document.xml"));
            zip.write(("<w:document xmlns:w=\"" + DocxTemplateBlocks.W + "\"><w:body>" + body + "</w:body></w:document>").getBytes(StandardCharsets.UTF_8));zip.closeEntry();
            zip.putNextEntry(new ZipEntry("word/styles.xml"));zip.write("preserve-this-part".getBytes(StandardCharsets.UTF_8));zip.closeEntry();
        }
        return bytes.toByteArray();
    }
    static String part(byte[] bytes, String name) throws Exception {
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry entry;while ((entry = zip.getNextEntry()) != null) if (entry.getName().equals(name)) return new String(zip.readAllBytes(),StandardCharsets.UTF_8);
        }
        throw new AssertionError("Missing part: " + name);
    }
    static String block(String expression,String content) {
        return "<w:sdt><w:sdtPr><w:tag w:val=\"if:" + expression + "\"/></w:sdtPr><w:sdtContent><w:p><w:r><w:t>" + content + "</w:t></w:r></w:p></w:sdtContent></w:sdt>";
    }
    @Test void reportUsesOnlyItsDirectionAndRetainsOtherPackageParts() throws Exception {
        byte[] template = docx(block("DIRECTION='IMPORT'","Nội dung nhập") + block("DIRECTION='EXPORT'","Nội dung xuất"));
        byte[] selected = DocxTemplateBlocks.select(template, Map.of("DIRECTION","IMPORT"));
        assertThat(part(selected,"word/document.xml")).contains("Nội dung nhập").doesNotContain("Nội dung xuất","w:sdt");
        assertThat(part(selected,"word/styles.xml")).isEqualTo("preserve-this-part");
        assertThat(part(DocxTemplateBlocks.select(template,Map.of("DIRECTION","EXPORT")),"word/document.xml"))
                .contains("Nội dung xuất").doesNotContain("Nội dung nhập");
    }
    @Test void weighingCheckboxesCanPrintEitherOrBothBlocks() throws Exception {
        byte[] template = docx(block("METHOD!='NHAP_DTHAU' OR WEIGH_METHOD_EXPERT IN ('true','1','TRUE')","Cân giám định")
                +block("WEIGH_METHOD_NO_SCALE IN ('true','1','TRUE')","Không qua cân"));
        assertThat(part(DocxTemplateBlocks.select(template,Map.of("METHOD","NHAP_DTHAU","WEIGH_METHOD_NO_SCALE","1")),"word/document.xml"))
                .contains("Không qua cân").doesNotContain("Cân giám định");
        assertThat(part(DocxTemplateBlocks.select(template,Map.of("METHOD","NHAP_DTHAU","WEIGH_METHOD_EXPERT","true","WEIGH_METHOD_NO_SCALE","1")),"word/document.xml"))
                .contains("Cân giám định","Không qua cân");
    }
    @Test void editorParagraphListTableAndEscapedTextRemainEditableWordElements() throws Exception {
        byte[] result = DocxRichTextBlocks.insert(docx("<w:p><w:r><w:t>RICH_TOKEN</w:t></w:r></w:p>"),Map.of("RICH_TOKEN",
                "<p class='ql-align-center'><strong>Báo cáo &amp; kết quả</strong></p><ul><li>Một</li><li>Hai</li></ul>"
                +"<table><tr><th>Hàng</th><th>Số lượng</th></tr><tr><td>Gạo ${DOC_NO}</td><td>12.5</td></tr></table>"));
        String xml = part(result,"word/document.xml");
        assertThat(xml).contains("w:tbl","w:tr","w:tc","w:b","center","Báo cáo &amp; kết quả","Gạo ${DOC_NO}","12.5","• ")
                .doesNotContain("RICH_TOKEN","&lt;table");
        assertThat(part(result,"word/styles.xml")).isEqualTo("preserve-this-part");
        DocxTemplateBlocks.parse(xml.getBytes(StandardCharsets.UTF_8));
    }
    @Test void emptyEditorKeepsAValidWordParagraph() throws Exception {
        byte[] result = DocxRichTextBlocks.insert(docx("<w:p><w:r><w:t>RICH_TOKEN</w:t></w:r></w:p>"),Map.of("RICH_TOKEN","<p><br></p>"));
        String xml = part(result,"word/document.xml");
        assertThat(xml).doesNotContain("RICH_TOKEN");
        assertThat(DocxTemplateBlocks.elements(DocxTemplateBlocks.parse(xml.getBytes(StandardCharsets.UTF_8)),"p")).hasSize(1);
    }
    @Test void inlineHtmlMappingFailsInsteadOfDiscardingSurroundingTemplateText() throws Exception {
        byte[] template = docx("<w:p><w:r><w:t>Prefix RICH_TOKEN suffix</w:t></w:r></w:p>");
        var values = Map.of("RICH_TOKEN","<p>Content</p>");
        assertThatThrownBy(() -> DocxRichTextBlocks.insert(template,values))
                .isInstanceOf(IllegalArgumentException.class);
    }
    @Test void mergedTableCellsAndQuillBulletListSurvivePrint() throws Exception {
        byte[] result = DocxRichTextBlocks.insert(docx("<w:p><w:r><w:t>RICH_TOKEN</w:t></w:r></w:p>"),Map.of("RICH_TOKEN",
                "<ol><li data-list='bullet'>Một</li></ol><table><tr><td rowspan='2'>Gạo</td><td colspan='2'>Số lượng</td></tr>"
                +"<tr><td>10</td><td>20</td></tr></table>"));
        String xml = part(result,"word/document.xml");
        assertThat(xml).contains("w:vMerge", "restart", "w:gridSpan", "w:tblGrid", "• ", "Gạo", "10", "20");
        assertThat(DocxTemplateBlocks.elements(DocxTemplateBlocks.parse(xml.getBytes(StandardCharsets.UTF_8)),"tr")).hasSize(2);
    }
}
