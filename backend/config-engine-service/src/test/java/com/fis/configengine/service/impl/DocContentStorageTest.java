package com.fis.configengine.service.impl;

import com.fis.configengine.entity.DocAttr;
import com.fis.configengine.entity.DocContent;
import com.fis.configengine.entity.DocFieldKey;
import com.fis.configengine.repository.DocAttrRepository;
import com.fis.configengine.repository.DocContentRepository;
import com.fis.configengine.repository.DocFieldKeyRepository;
import com.fis.configengine.service.DocContentService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Khoá {@code STORAGE=CONTENT} (vùng soạn thảo HTML của Báo cáo kết quả — {@code REPORT_CONTENT}) đi trong
 * {@code attrs} như trường thường nhưng phải lưu ở DOC_CONTENT (CLOB), không rơi vào DOC_ATTR (2000 ký tự),
 * và đọc ra vẫn nằm trong {@code attrs}. HTML được lọc trước khi lưu.
 */
class DocContentStorageTest {

    private static final long DOC_ID = 7L;

    private final DocAttrRepository attrRepo = mock(DocAttrRepository.class);
    private final DocContentRepository contentRepo = mock(DocContentRepository.class);
    private final DocFieldKeyRepository keyRepo = mock(DocFieldKeyRepository.class);
    private final DocContentService contentService = new DocContentServiceImpl(contentRepo, keyRepo);
    private final DocAttrServiceImpl attrService = new DocAttrServiceImpl(attrRepo, contentService);

    private static DocFieldKey key(String fieldKey, String storage) {
        DocFieldKey k = new DocFieldKey();
        k.setFieldKey(fieldKey);
        k.setStorage(storage);
        return k;
    }

    @Test
    void upsertAttrs_khoaContent_ghiDocContent_khongGhiDocAttr() {
        when(keyRepo.findByFieldKeyIn(anyCollection()))
                .thenReturn(List.of(key("REPORT_CONTENT", "CONTENT"), key("ABSTRACT", "ATTR")));
        Map<String, String> attrs = new LinkedHashMap<>();
        attrs.put("REPORT_CONTENT", "<p>Báo cáo</p>".repeat(500));   // > 2000 ký tự
        attrs.put("ABSTRACT", "Trích yếu");

        attrService.upsertAttrs(DOC_ID, attrs);

        ArgumentCaptor<DocContent> content = ArgumentCaptor.forClass(DocContent.class);
        verify(contentRepo).save(content.capture());
        assertEquals("REPORT_CONTENT", content.getValue().getFieldKey());
        assertEquals(DOC_ID, content.getValue().getDocHeaderId());
        assertEquals("HTML", content.getValue().getContentFormat());
        assertTrue(content.getValue().getContent().length() > 2000);

        ArgumentCaptor<DocAttr> attr = ArgumentCaptor.forClass(DocAttr.class);
        verify(attrRepo).save(attr.capture());
        assertEquals("ABSTRACT", attr.getValue().getFieldKey());
        verify(attrRepo, never()).findByDocHeaderIdAndFieldKey(DOC_ID, "REPORT_CONTENT");
    }

    @Test
    void upsertAttrs_khongCoKhoaContent_thiKhongDungDocContent() {
        when(keyRepo.findByFieldKeyIn(anyCollection())).thenReturn(List.of(key("ABSTRACT", "ATTR")));

        attrService.upsertAttrs(DOC_ID, Map.of("ABSTRACT", "x"));

        verify(contentRepo, never()).save(any());
        verify(attrRepo).save(any(DocAttr.class));
    }

    @Test
    void upsertAttrs_daCo_thiCapNhatTaiCho() {
        when(keyRepo.findByFieldKeyIn(anyCollection())).thenReturn(List.of(key("REPORT_CONTENT", "CONTENT")));
        DocContent existing = DocContent.builder().docContentId(1L).docHeaderId(DOC_ID)
                .fieldKey("REPORT_CONTENT").content("<p>cũ</p>").contentFormat("HTML").build();
        when(contentRepo.findByDocHeaderIdAndFieldKey(DOC_ID, "REPORT_CONTENT")).thenReturn(existing);

        attrService.upsertAttrs(DOC_ID, Map.of("REPORT_CONTENT", "<p>mới</p>"));

        verify(contentRepo).save(existing);
        assertEquals("<p>mới</p>", existing.getContent());
    }

    @Test
    void getAttrs_gopNoiDungDocContentVaoAttrs() {
        when(attrRepo.findByDocHeaderId(DOC_ID)).thenReturn(List.of(
                DocAttr.builder().docHeaderId(DOC_ID).fieldKey("ABSTRACT").value("Trích yếu").build()));
        when(contentRepo.findByDocHeaderId(DOC_ID)).thenReturn(List.of(
                DocContent.builder().docHeaderId(DOC_ID).fieldKey("REPORT_CONTENT").content("<p>x</p>").build()));
        when(keyRepo.findByFieldKeyIn(anyCollection())).thenReturn(List.of(key("REPORT_CONTENT", "CONTENT")));

        Map<String, String> attrs = attrService.getAttrs(DOC_ID);

        assertEquals("Trích yếu", attrs.get("ABSTRACT"));
        assertEquals("<p>x</p>", attrs.get("REPORT_CONTENT"));
    }

    @Test
    void getAttrs_khoaDaChuyenVeAttr_thiBoQuaDongDocContentCu() {
        when(attrRepo.findByDocHeaderId(DOC_ID)).thenReturn(List.of(
                DocAttr.builder().docHeaderId(DOC_ID).fieldKey("REPORT_CONTENT").value("mới").build()));
        when(contentRepo.findByDocHeaderId(DOC_ID)).thenReturn(List.of(
                DocContent.builder().docHeaderId(DOC_ID).fieldKey("REPORT_CONTENT").content("<p>cũ</p>").build()));
        when(keyRepo.findByFieldKeyIn(anyCollection())).thenReturn(List.of(key("REPORT_CONTENT", "ATTR")));

        assertEquals("mới", attrService.getAttrs(DOC_ID).get("REPORT_CONTENT"));
    }

    @Test
    void touchByDocHeaderId_stampAuditCaDocContent() {
        LocalDateTime now = LocalDateTime.of(2026, 10, 16, 15, 0);
        attrService.touchByDocHeaderId(DOC_ID, "user1", now);
        verify(attrRepo).touchByDocHeaderId(DOC_ID, "user1", now);
        verify(contentRepo).touchByDocHeaderId(DOC_ID, "user1", now);
        verify(attrRepo, never()).deleteByDocHeaderId(DOC_ID);
        verify(contentRepo, never()).deleteByDocHeaderId(DOC_ID);
    }

    @Test
    void contentKeys_chiLayKhoaStorageContent() {
        when(keyRepo.findByFieldKeyIn(anyCollection()))
                .thenReturn(List.of(key("REPORT_CONTENT", "content"), key("DOC_NO", "HEADER")));
        assertEquals(Set.of("REPORT_CONTENT"), contentService.contentKeys(Set.of("REPORT_CONTENT", "DOC_NO")));
        assertEquals(Set.of(), contentService.contentKeys(Set.of()));
    }

    @Test
    void sanitize_boScriptVaOnHandler_giuBangVaCanLe() {
        String html = "<p class=\"ql-align-center fixed inset-0 z-50\" onclick=\"alert(1)\">Tiêu&nbsp;đề</p>"
                + "<script>alert(1)</script>"
                + "<table border=\"1\"><tr><td colspan=\"2\" style=\"background:url(http://evil/x)\">Ô</td></tr></table>"
                + "<a href=\"javascript:alert(1)\">x</a><a href=\"https://dtnn.gov.vn\">y</a>"
                + "<img src=\"data:image/png;base64,AAAA\">";

        String clean = DocContentServiceImpl.sanitize(html);

        assertFalse(clean.contains("<script"));
        assertFalse(clean.contains("onclick"));
        assertFalse(clean.contains("javascript:"));
        assertFalse(clean.contains("style="), "style bị bỏ");
        assertFalse(clean.contains("fixed"), "lớp không phải ql-* bị bỏ");
        assertFalse(clean.contains("data:image"), "ảnh base64 bị bỏ");
        assertTrue(clean.contains("class=\"ql-align-center\""));
        assertTrue(clean.contains("Tiêu đề"), "&nbsp; giữa 2 chữ thành dấu cách thường");
        assertTrue(clean.contains("colspan=\"2\""));
        assertTrue(clean.contains("<table"));
        assertTrue(clean.contains("target=\"_blank\"") && clean.contains("rel=\"noopener noreferrer\""));
    }

    @Test
    void sanitize_editorRong_thanhNull() {
        assertNull(DocContentServiceImpl.sanitize("<p></p>"));
        assertNull(DocContentServiceImpl.sanitize("<p><br></p><script>x</script>"));
    }

    @Test
    void toText_moiDoanMotDong_oBangCachTab() {
        String text = DocContentServiceImpl.toText(
                "<p>Kính gửi: Cục DTNN</p><p>Nội&nbsp;dung</p><table><tr><td>A</td><td>B</td></tr></table>");
        assertEquals("Kính gửi: Cục DTNN\nNội dung\nA\tB", text);
    }

    @Test
    void contentsToText_chiTraKhoaContent() {
        when(keyRepo.findByFieldKeyIn(anyCollection())).thenReturn(List.of(key("REPORT_CONTENT", "CONTENT")));
        Map<String, String> attrs = new LinkedHashMap<>();
        attrs.put("REPORT_CONTENT", "<p>a</p><p>b</p>");
        attrs.put("ABSTRACT", "x");

        assertEquals(Map.of("REPORT_CONTENT", "a\nb"), contentService.contentsToText(attrs));
    }

    @Test
    void sanitize_rong_thanhNull() {
        assertNull(DocContentServiceImpl.sanitize("  "));
        assertNull(DocContentServiceImpl.sanitize(null));
    }
}
