package com.fis.configengine.service;

import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Quét các placeholder {@code ${...}} trong tệp mẫu Word {@code .docx} (cau-hinh-chung-tu.md §4.8 "Quét
 * placeholder"). Chỉ ĐỌC, không sửa mẫu.
 *
 * <p>Word hay tách một placeholder thành nhiều "run" ({@code <w:t>${</w:t><w:t>SO_CHUNG_TU</w:t><w:t>}</w:t>})
 * nên không thể tìm trên XML thô: ghép toàn bộ chữ của MỖI đoạn văn ({@code <w:p>}) lại rồi mới tìm. Quét thân
 * văn bản, đầu trang, chân trang và chú thích; kết quả giữ thứ tự xuất hiện, bỏ trùng.
 *
 * @author system
 * @since 2026-10-05
 */
@Component
public class DocTemplatePlaceholderScanner {

    private static final Pattern PARAGRAPH = Pattern.compile("<w:p[\\s>].*?</w:p>", Pattern.DOTALL);
    private static final Pattern TEXT_RUN = Pattern.compile("<w:t(?:\\s[^>]*)?>(.*?)</w:t>", Pattern.DOTALL);
    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{([^{}]+)}");

    /** Các phần của tệp .docx có chữ người dùng nhìn thấy. */
    private static boolean isTextPart(String entryName) {
        return "word/document.xml".equals(entryName)
                || "word/footnotes.xml".equals(entryName)
                || "word/endnotes.xml".equals(entryName)
                || (entryName.startsWith("word/header") && entryName.endsWith(".xml"))
                || (entryName.startsWith("word/footer") && entryName.endsWith(".xml"));
    }

    /**
     * @param docx nội dung tệp .docx
     * @return danh sách placeholder dạng đầy đủ, vd {@code ${SO_CHUNG_TU}}, theo thứ tự xuất hiện
     * @throws IllegalArgumentException nếu nội dung không phải tệp .docx đọc được
     */
    public List<String> scan(byte[] docx) {
        if (docx == null || docx.length == 0) {
            throw new IllegalArgumentException("Empty docx");
        }
        Set<String> found = new LinkedHashSet<>();
        boolean hasDocument = false;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(docx), StandardCharsets.UTF_8)) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                String name = entry.getName();
                if (!isTextPart(name)) {
                    continue;
                }
                hasDocument |= "word/document.xml".equals(name);
                collect(new String(zip.readAllBytes(), StandardCharsets.UTF_8), found);
            }
        } catch (IOException e) {
            throw new IllegalArgumentException("Not a readable docx", e);
        }
        if (!hasDocument) {
            throw new IllegalArgumentException("Not a docx: word/document.xml is missing");
        }
        return new ArrayList<>(found);
    }

    private static void collect(String xml, Set<String> found) {
        Matcher paragraphs = PARAGRAPH.matcher(xml);
        while (paragraphs.find()) {
            StringBuilder text = new StringBuilder();
            Matcher runs = TEXT_RUN.matcher(paragraphs.group());
            while (runs.find()) {
                text.append(unescape(runs.group(1)));
            }
            Matcher placeholders = PLACEHOLDER.matcher(text);
            while (placeholders.find()) {
                String name = placeholders.group(1).trim();
                if (!name.isEmpty()) {
                    found.add("${" + name + "}");
                }
            }
        }
    }

    private static String unescape(String text) {
        return text.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
                .replace("&apos;", "'").replace("&amp;", "&");
    }
}
