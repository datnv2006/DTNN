package com.fis.configengine.service.impl;

import com.business.common.service.support.DocExecutionConfig;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.datapermission.context.DataScopeContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Năm kế hoạch của Quyết định / Công văn nhập hàng do BE suy ra, không nhận từ client (D-11, BA chốt vòng 13 —
 * 0-thiet-ke-tong-quan.md "Năm kế hoạch", qd-nhap-hang.md §Lọc nâng cao): = năm <i>Ngày ban hành</i> của <b>văn bản cấp Cục
 * gốc cây</b> (đi ngược Số văn bản căn cứ tới văn bản xa nhất có cấp thực hiện thuộc {@value #ROOT_LEVELS_KEY}); không có văn
 * bản cấp Cục thì năm của chính nó.
 *
 * <p>Động theo cấu hình DOC_EXECUTION_CONFIG: loại áp dụng {@value #DOC_TYPES_KEY}, cấp gốc {@value #ROOT_LEVELS_KEY};
 * ô cấp / ngày ban hành dùng chung {@code issue-level-field} / {@code issue-date-field}. Không mã chứng từ / cấp nào viết
 * cứng. Đọc văn bản cấp trên ngoài phạm vi kho (như {@link DocBasisLinks}) chỉ để lấy năm — không trả dữ liệu nào khác.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DocPlanYearResolver {

    static final String DOC_TYPES_KEY = "plan-year.doc-types";
    static final String ROOT_LEVELS_KEY = "plan-year.root-levels";
    /** Như {@link DocBasisLinks}: Nhà nước → … → Chi cục → nhập kho ≤ 10 tầng. */
    private static final int MAX_DEPTH = 12;
    private static final Pattern ISO_DATE = Pattern.compile("^[1-9]\\d{3}-.*");

    private final DocExecutionConfig exec;
    private final DocBasisLinks basisLinks;
    private final DocHeaderRepository docHeaderRepository;
    private final DocWorkflowSupport workflow;

    public boolean appliesTo(String docTypeCode) {
        return docTypeCode != null && exec.list(DOC_TYPES_KEY).stream().anyMatch(c -> c.equalsIgnoreCase(docTypeCode.trim()));
    }

    /**
     * Ghi năm suy ra vào {@code doc} (chứng từ ĐÃ lưu, liên kết Quyết định đã ghi). Loại không áp dụng / không suy được năm ⇒
     * giữ nguyên. Trả {@code true} khi giá trị đổi (người gọi lưu lại).
     *
     * @param ownAttrs DOC_ATTR vừa ghi của {@code doc}; null ⇒ đọc lại
     */
    public boolean apply(DocHeader doc, Map<String, String> ownAttrs) {
        if (doc == null || doc.getDocHeaderId() == null || !appliesTo(doc.getDocTypeCode())) {
            return false;
        }
        Optional<Integer> year = resolve(doc, ownAttrs == null ? workflow.getAttrs(doc) : ownAttrs);
        if (year.isEmpty() || year.get().equals(doc.getPlanYear())) {
            return false;
        }
        log.info("Năm kế hoạch chứng từ id={} {}: {} → {}", doc.getDocHeaderId(), doc.getDocTypeCode(), doc.getPlanYear(),
                year.get());
        doc.setPlanYear(year.get());
        return true;
    }

    /** Năm của văn bản cấp gốc xa nhất trên chuỗi căn cứ (kể cả chính nó); không có thì năm của chính nó. */
    Optional<Integer> resolve(DocHeader doc, Map<String, String> ownAttrs) {
        Set<String> rootLevels = new HashSet<>(exec.list(ROOT_LEVELS_KEY));
        String levelField = exec.text("issue-level-field");
        Integer rootYear = null;
        Set<Long> seen = new HashSet<>();
        DocHeader current = doc;
        Map<String, String> attrs = ownAttrs == null ? Map.of() : ownAttrs;
        for (int depth = 0; current != null && depth < MAX_DEPTH && seen.add(current.getDocHeaderId()); depth++) {
            String level = attrs.get(levelField);
            Integer year = yearOf(current, attrs);
            if (level != null && rootLevels.contains(level.trim()) && year != null) {
                rootYear = year;
            }
            current = parentOf(current);
            attrs = current == null ? Map.of() : Objects.requireNonNullElse(workflow.getAttrs(current), Map.of());
        }
        return Optional.ofNullable(rootYear != null ? rootYear : yearOf(doc, ownAttrs == null ? Map.of() : ownAttrs));
    }

    /** Văn bản căn cứ chính ({@link DocBasisLinks#parentIds} thứ tự cố định) còn hiệu lực; không có ⇒ null. */
    private DocHeader parentOf(DocHeader doc) {
        List<Long> parents = basisLinks.parentIds(doc.getDocHeaderId());
        if (parents.isEmpty() || parents.get(0) == null) {
            return null;
        }
        Long id = parents.get(0);
        return DataScopeContext.runUnscoped(() -> docHeaderRepository.findActiveById(id)).orElse(null);
    }

    /** Năm Ngày ban hành: ô {@code issue-date-field} (yyyy-MM-dd…), không có thì cột DOC_DATE. */
    private Integer yearOf(DocHeader doc, Map<String, String> attrs) {
        String value = attrs.get(exec.text("issue-date-field"));
        if (value != null && ISO_DATE.matcher(value.trim()).matches()) {
            return Integer.valueOf(value.trim().substring(0, 4));
        }
        return doc.getDocDate() == null ? null : doc.getDocDate().getYear();
    }
}
