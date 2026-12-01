package com.fis.configengine.service.impl;

import com.fis.configengine.entity.DocContent;
import com.fis.configengine.entity.DocFieldKey;
import com.fis.configengine.repository.DocContentRepository;
import com.fis.configengine.repository.DocFieldKeyRepository;
import com.fis.configengine.service.DocContentService;
import com.fis.core.util.CoreUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.parser.Parser;
import org.jsoup.safety.Safelist;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class DocContentServiceImpl implements DocContentService {

    static final String FORMAT_HTML = "HTML";
    private static final String CLASS_ATTR = "class";

    /**
     * Thẻ/thuộc tính được giữ khi lưu. Nền {@link Safelist#relaxed()} (đoạn văn, danh sách, bảng, ảnh http(s),
     * liên kết) + {@code class} để giữ căn lề/thụt lề của Quill — sau đó {@link #keepQuillClasses} chỉ để lại lớp
     * {@code ql-*}: lớp tuỳ ý (vd Tailwind {@code fixed inset-0 z-50}) sẽ phủ giao diện khi xem. KHÔNG giữ
     * {@code style} (url(...) là đường SSRF cho bộ dựng PDF sau này). {@code <script>}, {@code on*},
     * {@code javascript:} và ảnh {@code data:} bị bỏ.
     */
    private static final Safelist SAFELIST = Safelist.relaxed()
            .addTags("span", "s", "hr")
            .addAttributes(":all", CLASS_ATTR)
            .addAttributes("td", "colspan", "rowspan")
            .addAttributes("th", "colspan", "rowspan")
            .addAttributes("li", "data-list");

    private static final Pattern QUILL_CLASS = Pattern.compile("ql-[a-z0-9-]+");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    /** Quill 2 đổi MỌI dấu cách thành &nbsp; — trả lại dấu cách thường giữa 2 ký tự để đoạn văn xuống dòng được. */
    private static final Pattern NBSP_BETWEEN_WORDS = Pattern.compile("(?<=\\S)(?:&nbsp;|\u00A0)(?=\\S)");
    private static final String NEWLINE_MARK = "@@NL@@";
    private static final String TAB_MARK = "@@TAB@@";

    private static final Document.OutputSettings OUTPUT = new Document.OutputSettings().prettyPrint(false);

    private final DocContentRepository repo;
    private final DocFieldKeyRepository fieldKeyRepository;

    @Override
    @Transactional(readOnly = true)
    public Set<String> contentKeys(Collection<String> fieldKeys) {
        return findContentKeys(fieldKeys);
    }

    private Set<String> findContentKeys(Collection<String> fieldKeys) {
        if (fieldKeys == null || fieldKeys.isEmpty()) {
            return Set.of();
        }
        return fieldKeyRepository.findByFieldKeyIn(fieldKeys).stream()
                .filter(k -> STORAGE_CONTENT.equalsIgnoreCase(k.getStorage()))
                .map(DocFieldKey::getFieldKey)
                .collect(Collectors.toSet());
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, String> getContents(Long docHeaderId) {
        return loadContents(docHeaderId);
    }

    private Map<String, String> loadContents(Long docHeaderId) {
        Map<String, String> result = new LinkedHashMap<>();
        List<DocContent> rows = repo.findByDocHeaderId(docHeaderId);
        if (rows.isEmpty()) {
            return result;
        }
        Set<String> active = findContentKeys(rows.stream().map(DocContent::getFieldKey).toList());
        for (DocContent c : rows) {
            if (active.contains(c.getFieldKey())) {
                result.put(c.getFieldKey(), c.getContent());
            }
        }
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, String> getContentsAsText(Long docHeaderId) {
        Map<String, String> result = new LinkedHashMap<>();
        loadContents(docHeaderId).forEach((k, v) -> result.put(k, toText(v)));
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, String> contentsToText(Map<String, String> attrs) {
        Map<String, String> result = new LinkedHashMap<>();
        if (attrs == null || attrs.isEmpty()) {
            return result;
        }
        findContentKeys(attrs.keySet()).forEach(k -> result.put(k, toText(sanitize(attrs.get(k)))));
        return result;
    }

    @Override
    public void upsertContents(Long docHeaderId, Map<String, String> contents) {
        if (contents == null || contents.isEmpty()) {
            return;
        }
        log.info("Upsert DOC_CONTENT: docHeaderId={}, số field={}", docHeaderId, contents.size());
        String username = CoreUtils.getUsername();
        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());
        for (Map.Entry<String, String> entry : contents.entrySet()) {
            String content = sanitize(entry.getValue());
            DocContent existing = repo.findByDocHeaderIdAndFieldKey(docHeaderId, entry.getKey());
            if (existing == null) {
                repo.save(DocContent.builder()
                        .docHeaderId(docHeaderId)
                        .fieldKey(entry.getKey())
                        .content(content)
                        .contentFormat(FORMAT_HTML)
                        .createdBy(username)
                        .createdAt(now)
                        .build());
            } else if (!StoredValues.same(content, existing.getContent())) {
                // Nội dung không đổi thì không ghi, để UPDATED_* chỉ phản ánh lần sửa thật
                existing.setContent(content);
                existing.setUpdatedBy(username);
                existing.setUpdatedAt(now);
                repo.save(existing);
            }
        }
    }

    @Override
    public void touchByDocHeaderId(Long docHeaderId, String updatedBy, LocalDateTime updatedAt) {
        repo.touchByDocHeaderId(docHeaderId, updatedBy, updatedAt);
    }

    /**
     * Lọc HTML theo {@link #SAFELIST}, chỉ giữ lớp {@code ql-*}, liên kết mở tab mới. Không còn chữ hay ảnh nào
     * (vd editor rỗng gửi {@code <p></p>}) ⇒ {@code null} để luật bắt buộc nhập bắt được.
     */
    static String sanitize(String html) {
        if (html == null || html.isBlank()) {
            return null;
        }
        Document doc = Jsoup.parseBodyFragment(Jsoup.clean(html, "", SAFELIST, OUTPUT));
        doc.outputSettings(OUTPUT);
        keepQuillClasses(doc);
        for (Element a : doc.select("a[href]")) {
            a.attr("target", "_blank").attr("rel", "noopener noreferrer");
        }
        if (doc.body().text().isBlank() && doc.select("img[src]").isEmpty()) {
            return null;
        }
        return NBSP_BETWEEN_WORDS.matcher(doc.body().html()).replaceAll(" ");
    }

    private static void keepQuillClasses(Document doc) {
        for (Element e : doc.select("[class]")) {
            String kept = Arrays.stream(WHITESPACE.split(e.className().trim()))
                    .filter(c -> QUILL_CLASS.matcher(c).matches())
                    .collect(Collectors.joining(" "));
            if (kept.isEmpty()) {
                e.removeAttr(CLASS_ATTR);
            } else {
                e.attr(CLASS_ATTR, kept);
            }
        }
    }

    /** HTML → văn bản thuần cho mẫu in: mỗi đoạn/dòng bảng một dòng, ô bảng cách nhau bằng TAB. */
    static String toText(String html) {
        if (html == null || html.isBlank()) {
            return html;
        }
        Document doc = Jsoup.parseBodyFragment(html);
        doc.outputSettings(OUTPUT);
        doc.select("br").after(NEWLINE_MARK);
        doc.select("p, div, li, tr, h1, h2, h3, h4, h5, h6").after(NEWLINE_MARK);
        doc.select("td, th").after(TAB_MARK);
        String text = Parser.unescapeEntities(Jsoup.clean(doc.body().html(), "", Safelist.none(), OUTPUT), false);
        return Arrays.stream(text.replace(TAB_MARK, "\t").split(Pattern.quote(NEWLINE_MARK)))
                .map(line -> line.replace('\u00A0', ' ').strip())
                .collect(Collectors.joining("\n"))
                .strip();
    }
}
