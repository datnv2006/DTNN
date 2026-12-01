package com.fis.configengine.service.impl;

import com.business.common.service.support.DocExecutionConfig;

import com.fis.common.util.ValidationUtils;
import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.entity.DocCrossRef;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocCrossRefRepository;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.datapermission.context.DataScopeContext;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import static com.fis.configengine.constants.AppConstants.ExecutionStatus.DECISION_LINK_TYPE;

/**
 * Văn bản cấp trên theo Số văn bản căn cứ (Tổng quan §4.3, QLVB §Ràng buộc 2): liên kết DECISION đã lưu; liên kết chưa
 * trỏ được chứng từ (văn bản ghi ngoài đường lưu, hoặc lưu trước khi có văn bản căn cứ) thì tìm theo số — chiều nhập.
 */
@Component
@RequiredArgsConstructor
public class DocBasisLinks {

    /**
     * Một cha cố định, không phụ thuộc thứ tự DB trả về: liên kết có SEQ_NO nhỏ nhất, hòa thì CROSS_REF_ID nhỏ nhất.
     */
    static final Comparator<DocCrossRef> PRIMARY_LINK_FIRST = Comparator
            .comparing(DocCrossRef::getSeqNo, Comparator.nullsLast(Comparator.<Integer>naturalOrder()))
            .thenComparing(DocCrossRef::getCrossRefId, Comparator.nullsLast(Comparator.<Long>naturalOrder()));

    /**
     * Ứng viên văn bản con theo Số văn bản căn cứ của NHIỀU văn bản cấp trên một lần ({@code :numbers} = danh sách số,
     * Spring tự nở thành các dấu {@code ?} — câu SQL là hằng, không ghép động). {@code FIELD_KEY IN (khoá vai DECISION)}
     * là điều kiện CẦN của {@code COALESCE(...) = DECISION} (khoá khai vai ở DOC_TYPE_FIELD đầu form hoặc ở DOC_FIELD_KEY)
     * ⇒ không đổi kết quả mà đi được index {@code IX_DOC_ATTR_KEY_STR (FIELD_KEY, VALUE)} thay vì quét cả DOC_ATTR
     * (P0 01/11: 40 → 8 ms).
     */
    private static final String CHILDREN_BY_NUMBERS_SQL = """
            SELECT DISTINCT a.VALUE, a.DOC_HEADER_ID
            FROM DOC_ATTR a
            JOIN DOC_HEADER h ON h.DOC_HEADER_ID = a.DOC_HEADER_ID
            WHERE a.FIELD_KEY IN (SELECT tf.FIELD_KEY FROM DOC_TYPE_FIELD tf
                                   WHERE tf.LINK_TYPE = :linkType AND tf.GRID_KEY IS NULL AND tf.STATUS = 1
                                  UNION SELECT kf.FIELD_KEY FROM DOC_FIELD_KEY kf WHERE kf.LINK_TYPE = :linkType)
              AND a.VALUE IN (:numbers) AND h.DIRECTION = :direction AND (h.STATUS IS NULL OR h.STATUS <> 0)
              AND COALESCE(
                    (SELECT MIN(f.LINK_TYPE) FROM DOC_TYPE_FIELD f JOIN DOC_TYPE t ON t.DOC_TYPE_ID = f.DOC_TYPE_ID
                      WHERE t.DOC_TYPE_CODE = h.DOC_TYPE_CODE AND f.FIELD_KEY = a.FIELD_KEY AND f.GRID_KEY IS NULL
                        AND f.STATUS = 1 AND f.LINK_TYPE IS NOT NULL),
                    (SELECT k.LINK_TYPE FROM DOC_FIELD_KEY k WHERE k.FIELD_KEY = a.FIELD_KEY)) = :linkType
              AND NOT EXISTS (SELECT 1 FROM DOC_CROSS_REF c
                              JOIN DOC_HEADER p ON p.DOC_HEADER_ID = c.LINK_DOC_HEADER_ID
                              WHERE c.DOC_HEADER_ID = h.DOC_HEADER_ID AND c.LINK_TYPE = :linkType
                                AND (p.STATUS IS NULL OR p.STATUS <> 0))
            """;
    /** Chặn chuỗi Quyết định bất thường khi nạp trước cây con (Nhà nước → … → Chi cục → nhập kho ≤ 10 tầng). */
    private static final int MAX_DEPTH = 12;

    private final JdbcTemplate jdbc;
    private final DocExecutionConfig exec;
    private final DocCrossRefRepository docCrossRefRepository;
    private final DocHeaderRepository docHeaderRepository;
    private final DocWorkflowSupport workflow;
    private final DocFieldLinkSync fieldLinkSync;
    private final DocApprovalStatusCatalog statuses;

    /** Đệm đọc theo lượt; null khi dựng tay trong test = đọc thẳng như cũ. */
    private DocReadCache readCache;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setReadCache(DocReadCache readCache) {
        this.readCache = readCache;
    }

    /** Ngày ban hành văn bản căn cứ trên văn bản con — phân biệt khi trùng số. */
    private String basisDateField() {
        return exec.text("basis-date-field");
    }

    /** Cấp văn bản căn cứ trên văn bản con — phân biệt khi trùng số. */
    private String basisLevelField() {
        return exec.text("basis-level-field");
    }

    /** Ngày ban hành trên văn bản cấp trên, đối chiếu với {@link #basisDateField()}. */
    private String issueDateField() {
        return exec.text("issue-date-field");
    }

    /** Cấp thực hiện trên văn bản cấp trên, đối chiếu với {@link #basisLevelField()}. */
    private String issueLevelField() {
        return exec.text("issue-level-field");
    }

    /**
     * Id văn bản cấp trên theo thứ tự {@link #PRIMARY_LINK_FIRST}; liên kết chưa có id hoặc trỏ văn bản đã xoá thì tìm
     * theo số — Số văn bản căn cứ là nguồn đúng, liên kết đi theo nó ({@link DocFieldLinkSync}).
     */
    public List<Long> parentIds(Long docHeaderId) {
        return readCache == null ? computeParentIds(docHeaderId)
                : readCache.parentIds(docHeaderId, () -> computeParentIds(docHeaderId));
    }

    private List<Long> computeParentIds(Long docHeaderId) {
        List<DocCrossRef> refs = refsFrom(docHeaderId).stream().sorted(PRIMARY_LINK_FIRST).toList();
        if (!refs.isEmpty() && refs.stream().allMatch(r -> isActive(r.getLinkDocHeaderId()))) {
            return refs.stream().map(DocCrossRef::getLinkDocHeaderId).distinct().toList();
        }
        Optional<DocHeader> self = DataScopeContext.runUnscoped(() -> activeById(docHeaderId));
        if (self.isEmpty()) {
            return refs.stream().map(DocCrossRef::getLinkDocHeaderId).filter(Objects::nonNull).distinct().toList();
        }
        DocHeader h = self.get();
        Set<Long> ids = new LinkedHashSet<>();
        if (refs.isEmpty()) {
            for (String no : basisNumbers(h)) {
                findBasis(h, no).ifPresent(ids::add);
            }
        }
        for (DocCrossRef r : refs) {
            if (isActive(r.getLinkDocHeaderId())) {
                ids.add(r.getLinkDocHeaderId());
            } else if (!ValidationUtils.isBlank(r.getLinkDocNo())) {
                findBasis(h, r.getLinkDocNo()).ifPresent(ids::add);
            }
        }
        return new ArrayList<>(ids);
    }

    private boolean isActive(Long id) {
        return id != null && DataScopeContext.runUnscoped(() -> readCache == null
                ? docHeaderRepository.existsActiveById(id)
                : readCache.existsActive(id, () -> docHeaderRepository.existsActiveById(id)));
    }

    private Optional<DocHeader> activeById(Long id) {
        return readCache == null ? docHeaderRepository.findActiveById(id)
                : readCache.findActiveById(id, () -> docHeaderRepository.findActiveById(id));
    }

    private List<DocCrossRef> refsFrom(Long docHeaderId) {
        return refsFrom(docHeaderId, DECISION_LINK_TYPE);
    }

    private List<DocCrossRef> refsFrom(Long docHeaderId, String linkType) {
        return readCache == null ? docCrossRefRepository.findByDocHeaderIdAndLinkType(docHeaderId, linkType)
                : readCache.refsFrom(docHeaderId, linkType,
                () -> docCrossRefRepository.findByDocHeaderIdAndLinkType(docHeaderId, linkType));
    }

    private List<DocCrossRef> refsTo(Long linkDocHeaderId, String linkType) {
        return readCache == null ? docCrossRefRepository.findByLinkDocHeaderIdAndLinkType(linkDocHeaderId, linkType)
                : readCache.refsTo(linkDocHeaderId, linkType,
                () -> docCrossRefRepository.findByLinkDocHeaderIdAndLinkType(linkDocHeaderId, linkType));
    }

    /** Văn bản chưa có liên kết DECISION trỏ được chứng từ còn hiệu lực mà Số văn bản căn cứ tìm ra đúng {@code parent}. */
    public List<Long> childIdsByNumber(DocHeader parent) {
        if (!hasBasisNumber(parent)) {
            return List.of();
        }
        List<Long> cached = readCache == null ? null : readCache.byNumber(parent.getDocHeaderId());
        if (cached != null) {
            return cached;
        }
        return childIdsByNumber(List.of(parent)).getOrDefault(parent.getDocHeaderId(), List.of());
    }

    /**
     * {@link #childIdsByNumber(DocHeader)} của nhiều văn bản cấp trên trong MỘT câu SQL (số → ứng viên), rồi giữ ứng viên
     * mà {@link #parentIds} trỏ đúng văn bản đó. Trong lượt đệm thì ghi kết quả vào đệm.
     */
    public Map<Long, List<Long>> childIdsByNumber(Collection<DocHeader> parents) {
        Map<Long, List<Long>> result = new LinkedHashMap<>();
        Map<String, List<DocHeader>> byNumber = new LinkedHashMap<>();
        for (DocHeader p : parents) {
            if (hasBasisNumber(p)) {
                byNumber.computeIfAbsent(p.getDocNo().trim(), k -> new ArrayList<>()).add(p);
                result.put(p.getDocHeaderId(), List.of());
            }
        }
        if (byNumber.isEmpty()) {
            return result;
        }
        Map<String, List<Long>> candidates = new LinkedHashMap<>();
        NamedParameterJdbcTemplate named = new NamedParameterJdbcTemplate(jdbc);
        for (List<String> chunk : DocReadCache.chunks(byNumber.keySet())) {
            Map<String, Object> params = Map.of("linkType", DECISION_LINK_TYPE, "numbers", chunk,
                    "direction", AppConstants.Direction.IMPORT);
            named.query(CHILDREN_BY_NUMBERS_SQL, params, (RowCallbackHandler) rs -> {
                long id = rs.getLong(2);
                if (!rs.wasNull()) {
                    candidates.computeIfAbsent(rs.getString(1), k -> new ArrayList<>()).add(id);
                }
            });
        }
        if (readCache != null) {
            // parentIds của mọi ứng viên đọc liên kết của chính nó: nạp một lần cho cả lô
            readCache.preloadRefs(candidates.values().stream().flatMap(List::stream).distinct().toList());
        }
        byNumber.forEach((number, owners) -> {
            for (DocHeader parent : owners) {
                List<Long> children = candidates.getOrDefault(number, List.of()).stream()
                        .filter(id -> !id.equals(parent.getDocHeaderId()))
                        .distinct()
                        .filter(id -> parentIds(id).contains(parent.getDocHeaderId()))
                        .toList();
                result.put(parent.getDocHeaderId(), children);
                if (readCache != null) {
                    readCache.putByNumber(parent.getDocHeaderId(), children);
                }
            }
        });
        return result;
    }

    /** Chỉ văn bản chiều nhập có số mới có văn bản con theo số (như trước). */
    private static boolean hasBasisNumber(DocHeader parent) {
        return parent != null && AppConstants.Direction.IMPORT.equals(parent.getDirection())
                && !ValidationUtils.isBlank(parent.getDocNo());
    }

    /**
     * Trong lượt đệm ({@link DocReadCache}): nạp trước cây con của {@code roots} theo TẦNG — liên kết hai chiều, DOC_HEADER,
     * văn bản con theo số, các bản thay thế — vài câu mỗi tầng thay vì vài câu mỗi nút. Chỉ đi tiếp qua Quyết định (loại có
     * Trạng thái thực hiện); chứng từ thường chỉ nạp DOC_HEADER (thuộc tính / lưới nạp theo nhóm anh em khi cần). Ngoài lượt
     * không làm gì. Không đổi kết quả: chỉ đọc trước dữ liệu mà các hàm đọc theo id sẽ hỏi.
     */
    public void prefetchSubtrees(Collection<Long> roots) {
        if (readCache == null || !readCache.active() || roots == null) {
            return;
        }
        List<Long> level = roots.stream().filter(Objects::nonNull).filter(readCache::markExpanded).toList();
        for (int depth = 0; depth < MAX_DEPTH && !level.isEmpty(); depth++) {
            List<Long> current = level;
            if (!readCache.preloadRefs(current)) {
                return;
            }
            List<DocHeader> heads = readCache.preloadHeaders(current);
            // Cùng trạng thái phạm vi quyền với người gọi (parentIds đệm theo trạng thái đó)
            Map<Long, List<Long>> numbered = childIdsByNumber(heads.stream()
                    .filter(h -> readCache.byNumber(h.getDocHeaderId()) == null).toList());
            Set<Long> next = new LinkedHashSet<>();
            for (Long id : current) {
                List<Long> children = new ArrayList<>();
                refsTo(id, DECISION_LINK_TYPE).forEach(r -> children.add(r.getDocHeaderId()));
                List<Long> byNo = numbered.containsKey(id) ? numbered.get(id) : readCache.byNumber(id);
                if (byNo != null) {
                    children.addAll(byNo);
                }
                // Bản thay thế / bị thay của Quyết định: cây và trạng thái gộp con của các bản
                refsTo(id, AppConstants.ExecutionStatus.REPLACED_LINK_TYPE)
                        .forEach(r -> next.add(r.getDocHeaderId()));
                refsFrom(id, AppConstants.ExecutionStatus.REPLACED_LINK_TYPE)
                        .forEach(r -> next.add(r.getLinkDocHeaderId()));
                children.removeIf(Objects::isNull);
                readCache.group(children);
                next.addAll(children);
            }
            next.removeIf(Objects::isNull);
            level = readCache.preloadHeaders(next).stream()
                    .filter(h -> readCache.isDecisionType(h.getDocTypeCode()))
                    .map(DocHeader::getDocHeaderId)
                    .filter(readCache::markExpanded)
                    .toList();
        }
    }

    /** Giá trị các ô vai DECISION (Số văn bản căn cứ) theo cấu hình loại chứng từ. */
    private List<String> basisNumbers(DocHeader h) {
        if (!AppConstants.Direction.IMPORT.equals(h.getDirection())) {
            return List.of();
        }
        return List.copyOf(fieldLinkSync.linkValues(h.getDocTypeCode(), h.getDirection(), workflow.getAttrs(h),
                DECISION_LINK_TYPE).values());
    }

    /**
     * Văn bản căn cứ: cùng chiều nhập, cùng số, Đã duyệt hoặc Hết hiệu lực (QĐ con lập trước khi bản cũ bị thay vẫn
     * giữ số cũ). Trùng số thì lọc theo ngày ban hành rồi cấp văn bản căn cứ; vẫn nhiều hơn một thì không nối.
     */
    private Optional<Long> findBasis(DocHeader child, String number) {
        if (!AppConstants.Direction.IMPORT.equals(child.getDirection())) {
            return Optional.empty();
        }
        DocApprovalStatusCatalog.Catalog catalog = statuses.get();
        List<DocHeader> found = DataScopeContext.runUnscoped(() -> docHeaderRepository
                        .findByDirectionAndDocNoOrderByDocHeaderIdDesc(child.getDirection(), number.trim()))
                .stream()
                .filter(d -> AppConstants.Status.isActive(d.getStatus()) && !d.getDocHeaderId().equals(child.getDocHeaderId()))
                .filter(d -> AppConstants.ApprovalStatus.APPROVED.equals(d.getApprovalStatus())
                        || catalog.isExpired(d.getApprovalStatus()))
                .toList();
        if (found.size() > 1) {
            Map<String, String> attrs = workflow.getAttrs(child);
            found = narrow(found, attrs.get(basisDateField()), issueDateField());
            found = narrow(found, attrs.get(basisLevelField()), issueLevelField());
        }
        return found.size() == 1 ? Optional.of(found.get(0).getDocHeaderId()) : Optional.empty();
    }

    /** Giữ văn bản có {@code targetField} khớp {@code expected}; không khớp bản nào thì giữ nguyên. */
    private List<DocHeader> narrow(List<DocHeader> found, String expected, String targetField) {
        if (found.size() < 2 || ValidationUtils.isBlank(expected)) {
            return found;
        }
        String want = expected.trim();
        List<DocHeader> kept = found.stream()
                .filter(d -> {
                    String value = workflow.getAttrs(d).get(targetField);
                    return value != null && want.equals(value.trim());
                })
                .toList();
        return kept.isEmpty() ? found : kept;
    }
}
