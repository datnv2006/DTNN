package com.fis.configengine.service.impl;

import com.business.common.service.support.DocExecutionConfig;

import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.entity.DocCrossRef;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocCrossRefRepository;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.datapermission.context.DataScopeContext;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import static com.fis.configengine.constants.AppConstants.ExecutionStatus.DECISION_LINK_TYPE;
import static com.fis.configengine.constants.AppConstants.ExecutionStatus.REPLACED_LINK_TYPE;

/**
 * Văn bản thay thế (DOC_CROSS_REF REPLACED_DOC, bản mới → bản cũ) và trạng thái Hết hiệu lực đọc từ AP_DOMAIN.
 *
 * <p>Bản cũ rời vai "đang hiệu lực" theo một trong hai cách: (1) chuyển <i>Hết hiệu lực</i> (Quyết định nhập —
 * {@link DocReplacementGuard}); (2) loại khai ở {@code DOC_EXECUTION_CONFIG.replacement.keep-approved-doc-types} (Quyết định
 * xuất — quyet-dinh-xuat-giao-nhiem-vu.md §6.4, BR9c): bản cũ GIỮ <i>Đã duyệt</i>, chỉ "đã bị thay thế" khi có bản thay
 * thế Đã duyệt ({@link #isSuperseded}). Cả hai cách {@link #effective} đều đi tới bản mới nhất — cây, trạng thái thực hiện
 * và hạn hiệu lực theo bản đó.</p>
 */
@Service
@RequiredArgsConstructor
public class DocReplacementResolver {

    /** Chặn chuỗi thay thế bất thường (vòng lặp). */
    private static final int MAX_VERSIONS = 20;
    static final String KEEP_APPROVED_KEY = "replacement.keep-approved-doc-types";
    private final DocCrossRefRepository docCrossRefRepository;
    private final DocHeaderRepository docHeaderRepository;
    private final DocBranchScope branchScope;
    private final DocWorkflowSupport workflow;
    private final DocApprovalStatusCatalog statuses;
    private final DocBasisLinks basisLinks;

    /** Cấu hình luồng thực hiện; null khi dựng tay trong test = không loại nào giữ Đã duyệt khi bị thay thế. */
    private DocExecutionConfig exec;

    @Autowired(required = false)
    void setExec(DocExecutionConfig exec) {
        this.exec = exec;
    }

    /** Đệm đọc theo lượt (cây tiến trình, Trạng thái thực hiện); null khi dựng tay trong test = đọc thẳng như cũ. */
    private DocReadCache readCache;

    @Autowired(required = false)
    void setReadCache(DocReadCache readCache) {
        this.readCache = readCache;
    }

    private Optional<DocHeader> activeById(Long id) {
        return readCache == null ? docHeaderRepository.findActiveById(id)
                : readCache.findActiveById(id, () -> docHeaderRepository.findActiveById(id));
    }

    private List<DocCrossRef> refsFrom(Long id, String linkType) {
        return readCache == null ? docCrossRefRepository.findByDocHeaderIdAndLinkType(id, linkType)
                : readCache.refsFrom(id, linkType, () -> docCrossRefRepository.findByDocHeaderIdAndLinkType(id, linkType));
    }

    private List<DocCrossRef> refsTo(Long id, String linkType) {
        return readCache == null ? docCrossRefRepository.findByLinkDocHeaderIdAndLinkType(id, linkType)
                : readCache.refsTo(id, linkType, () -> docCrossRefRepository.findByLinkDocHeaderIdAndLinkType(id, linkType));
    }

    public DocApprovalStatusCatalog.Catalog catalog() {
        return statuses.get();
    }

    public boolean isExpired(DocHeader h) {
        return h != null && catalog().isExpired(h.getApprovalStatus());
    }

    /** Loại chứng từ mà bản bị thay thế giữ Đã duyệt ({@code replacement.keep-approved-doc-types}). */
    public boolean keepsApproved(DocHeader h) {
        if (h == null || h.getDocTypeCode() == null || exec == null) {
            return false;
        }
        String code = h.getDocTypeCode().trim().toUpperCase(Locale.ROOT);
        return exec.list(KEEP_APPROVED_KEY).stream().anyMatch(c -> c.toUpperCase(Locale.ROOT).equals(code));
    }

    /**
     * Bản Đã duyệt của loại {@link #keepsApproved} đã có bản thay thế Đã duyệt (trực tiếp hoặc gián tiếp): vẫn Đã duyệt,
     * nhưng không còn là node / hạn / trạng thái của nhánh.
     */
    public boolean isSuperseded(DocHeader h) {
        return h != null && h.getDocHeaderId() != null && keepsApproved(h)
                && AppConstants.ApprovalStatus.APPROVED.equals(h.getApprovalStatus())
                && approvedSuccessor(h).isPresent()
                && !isImportPeerRoot(h);
    }

    /**
     * Cờ "đã bị thay thế" của danh sách Quản lý văn bản (quan-ly-van-ban.md:30, 212, 232): bản Đã duyệt của loại
     * {@link #keepsApproved} đã có bản thay thế Đã duyệt — kể cả QĐ nhập sinh nhánh (gốc ngang cấp vẫn "đã bị thay", md §236),
     * khác {@link #isSuperseded} (cờ của cây).
     */
    public boolean isMarkedReplaced(DocHeader h) {
        return h != null && h.getDocHeaderId() != null && keepsApproved(h)
                && AppConstants.ApprovalStatus.APPROVED.equals(h.getApprovalStatus())
                && approvedSuccessor(h).isPresent();
    }

    /**
     * Bản không còn hiệu lực trong chuỗi thay thế: Hết hiệu lực (dữ liệu cũ) hoặc {@link #isSuperseded} (giữ Đã duyệt, đánh
     * dấu đã bị thay thế — quan-ly-van-ban.md §Điều chỉnh văn bản ĐÃ DUYỆT, 30/10/2026). Cây vẽ node chỉ đọc, không mở nhánh
     * / Bắt đầu / Kết thúc trên nó.
     */
    public boolean isRetired(DocHeader h) {
        return isExpired(h) || isSuperseded(h);
    }

    /**
     * QĐ nhập sinh nhánh (có lưới Chi cục — QĐ cấp Cục gốc cây): bản cũ là gốc NGANG CẤP với bản mới, Chi cục có ở cả hai
     * tiếp tục nhập trên nhánh cũ (0-thiet-ke-tong-quan.md §4.3.2, BA chốt vòng 6–7) ⇒ không tính là đã bị thay thế.
     */
    private boolean isImportPeerRoot(DocHeader h) {
        return AppConstants.Direction.IMPORT.equals(h.getDirection())
                && !branchScope.branchGridIds(workflow.getGridAttrs(h.getDocHeaderId())).isEmpty();
    }

    /** Bản thay thế Đã duyệt mới nhất của {@code old}; bản Dự thảo / Chờ duyệt chưa thay ai. */
    private Optional<DocHeader> approvedSuccessor(DocHeader old) {
        List<DocHeader> newer = successors(old.getDocHeaderId());
        for (int i = newer.size() - 1; i >= 0; i--) {
            if (AppConstants.ApprovalStatus.APPROVED.equals(newer.get(i).getApprovalStatus())) {
                return Optional.of(newer.get(i));
            }
        }
        return Optional.empty();
    }

    /** Các bản mà {@code id} thay thế (trực tiếp và gián tiếp), bản cũ nhất trước. */
    public List<DocHeader> predecessors(Long id) {
        return DataScopeContext.runUnscoped(() -> {
            List<DocHeader> found = new ArrayList<>();
            Set<Long> visited = new HashSet<>(Set.of(id));
            Deque<Long> queue = new ArrayDeque<>(List.of(id));
            while (!queue.isEmpty() && found.size() < MAX_VERSIONS) {
                for (Long oldId : replacedIds(queue.poll())) {
                    if (visited.add(oldId)) {
                        activeById(oldId).ifPresent(old -> {
                            found.add(old);
                            queue.add(oldId);
                        });
                    }
                }
            }
            found.sort(Comparator.comparing(DocHeader::getDocHeaderId));
            return found;
        });
    }

    /** Các bản thay thế {@code id} (trực tiếp và gián tiếp), mọi trạng thái duyệt, theo thứ tự lập. */
    public List<DocHeader> successors(Long id) {
        return DataScopeContext.runUnscoped(() -> {
            List<DocHeader> found = new ArrayList<>();
            Set<Long> visited = new HashSet<>(Set.of(id));
            Deque<Long> queue = new ArrayDeque<>(List.of(id));
            while (!queue.isEmpty() && found.size() < MAX_VERSIONS) {
                for (Long newId : replacingIds(queue.poll())) {
                    if (visited.add(newId)) {
                        activeById(newId).ifPresent(next -> {
                            found.add(next);
                            queue.add(newId);
                        });
                    }
                }
            }
            found.sort(Comparator.comparing(DocHeader::getDocHeaderId));
            return found;
        });
    }

    /**
     * QĐ sinh nhánh: bản CŨ nhất (trước {@code id}) còn Đã duyệt có Chi cục {@code branchId} trong lưới — Chi cục đó tiếp
     * tục nhập trên nhánh của bản cũ, dưới {@code id} chỉ đọc (0-thiet-ke-tong-quan.md §4.3.2, BA chốt vòng 7). Bản cũ đã
     * Hết hiệu lực (dữ liệu trước chốt vòng 6) không giữ nhánh — Chi cục làm tiếp trên bản thay thế. Rỗng = không có.
     */
    public Optional<DocHeader> olderVersionWithBranch(Long id, Long branchId) {
        if (branchId == null) {
            return Optional.empty();
        }
        return predecessors(id).stream()
                .filter(old -> AppConstants.ApprovalStatus.APPROVED.equals(old.getApprovalStatus()))
                .filter(old -> branchScope.branchGridIds(workflow.getGridAttrs(old.getDocHeaderId())).contains(branchId))
                .findFirst();
    }

    /**
     * QĐ sinh nhánh: bản MỚI nhất (kể cả {@code h}) Đã duyệt có Chi cục {@code branchId} trong lưới — chỉ tiêu đối chiếu khi
     * Kết thúc lấy theo QĐ Cục mới (BA chốt vòng 7). Không có bản mới hơn thì {@code h}.
     */
    public DocHeader newestVersionWithBranch(DocHeader h, Long branchId) {
        List<DocHeader> newer = successors(h.getDocHeaderId());
        return newer.reversed().stream()
                .filter(n -> AppConstants.ApprovalStatus.APPROVED.equals(n.getApprovalStatus()))
                .filter(n -> branchId != null
                        && branchScope.branchGridIds(workflow.getGridAttrs(n.getDocHeaderId())).contains(branchId))
                .findFirst()
                .orElse(h);
    }

    /** Bản của chuỗi thay thế còn được dùng: Đã duyệt hoặc Hết hiệu lực (dự thảo / chờ duyệt / hủy chưa thay ai). */
    public boolean isLiveVersion(DocHeader h) {
        return h != null && (AppConstants.ApprovalStatus.APPROVED.equals(h.getApprovalStatus())
                || catalog().isExpired(h.getApprovalStatus()));
    }

    /**
     * Bản đang hiệu lực thay cho {@code h}: {@code h} Hết hiệu lực thì đi theo bản thay thế tới bản mới nhất; loại
     * {@link #keepsApproved} thì đi thẳng tới bản thay thế Đã duyệt mới nhất.
     */
    public DocHeader effective(DocHeader h) {
        DocApprovalStatusCatalog.Catalog current = catalog();
        return DataScopeContext.runUnscoped(() -> {
            if (keepsApproved(h)) {
                return AppConstants.ApprovalStatus.APPROVED.equals(h.getApprovalStatus())
                        ? approvedSuccessor(h).orElse(h) : h;
            }
            DocHeader result = h;
            Set<Long> visited = new HashSet<>();
            while (current.isExpired(result.getApprovalStatus()) && visited.add(result.getDocHeaderId())
                    && visited.size() <= MAX_VERSIONS) {
                Optional<DocHeader> next = successor(result);
                if (next.isEmpty()) {
                    break;
                }
                result = next.get();
            }
            return result;
        });
    }

    /** Id của bản đang hiệu lực thay cho {@code id}; không tìm thấy thì trả lại {@code id}. */
    public Long effectiveId(Long id) {
        if (id == null) {
            return null;
        }
        return DataScopeContext.runUnscoped(() -> activeById(id))
                .map(h -> effective(h).getDocHeaderId())
                .orElse(id);
    }

    /**
     * Chứng từ còn hiệu lực trỏ DECISION (hoặc Số văn bản căn cứ, {@link DocBasisLinks}) tới {@code id} hoặc tới các bản
     * {@code id} thay thế. Bản thay thế có lưới Chi
     * cục (QĐ sinh nhánh) chỉ nhận chứng từ của Chi cục còn trong lưới mới; Chi cục bị bỏ ở lại bản cũ (chốt BA 1.3).
     */
    public List<DocHeader> decisionChildren(Long id) {
        List<DocHeader> older = predecessors(id);
        Map<Long, DocHeader> result = new LinkedHashMap<>();
        directChildren(id).forEach(c -> result.putIfAbsent(c.getDocHeaderId(), c));
        if (older.isEmpty()) {
            return new ArrayList<>(result.values());
        }
        Set<Long> grid = branchScope.branchGridIds(workflow.getGridAttrs(id));
        for (DocHeader old : older) {
            directChildren(old.getDocHeaderId()).stream()
                    .filter(c -> movesWith(branchScope.branchesOf(c), grid))
                    .forEach(c -> result.putIfAbsent(c.getDocHeaderId(), c));
        }
        return result.values().stream().sorted(Comparator.comparing(DocHeader::getDocHeaderId)).toList();
    }

    /** Chứng từ của bản cũ đi theo bản thay thế khi Chi cục của nó còn trong lưới mới; không biết Chi cục thì đi theo. */
    public static boolean movesWith(Set<Long> childBranches, Set<Long> newGrid) {
        return newGrid.isEmpty() || childBranches.isEmpty() || childBranches.stream().anyMatch(newGrid::contains);
    }

    /** Bản thay thế của {@code old}: ưu tiên bản Đã duyệt, cùng loại thì bản lập sau cùng. */
    private Optional<DocHeader> successor(DocHeader old) {
        return refsTo(old.getDocHeaderId(), REPLACED_LINK_TYPE).stream()
                .map(DocCrossRef::getDocHeaderId)
                .filter(Objects::nonNull)
                .distinct()
                .map(this::activeById)
                .flatMap(Optional::stream)
                .max(Comparator.comparing((DocHeader h) -> AppConstants.ApprovalStatus.APPROVED.equals(h.getApprovalStatus()))
                        .thenComparing(DocHeader::getDocHeaderId));
    }

    /** Id các bản {@code newId} thay thế TRỰC TIẾP (DOC_CROSS_REF REPLACED_DOC), ngoài phân quyền dữ liệu. */
    public List<Long> replacedIdsOf(Long newId) {
        return DataScopeContext.runUnscoped(() -> replacedIds(newId));
    }

    private List<Long> replacedIds(Long newId) {
        return refsFrom(newId, REPLACED_LINK_TYPE).stream()
                .map(DocCrossRef::getLinkDocHeaderId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
    }

    private List<Long> replacingIds(Long oldId) {
        return refsTo(oldId, REPLACED_LINK_TYPE).stream()
                .map(DocCrossRef::getDocHeaderId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
    }

    /** Chứng từ / QĐ con gắn THẲNG vào {@code id} (liên kết DECISION hoặc Số văn bản căn cứ) — không gộp con của bản bị thay. */
    List<DocHeader> directChildren(Long id) {
        // Trong lượt đệm: nạp trước cả cây con theo tầng (vài câu mỗi tầng thay vì vài câu mỗi nút)
        basisLinks.prefetchSubtrees(List.of(id));
        List<Long> byNumber = DataScopeContext.runUnscoped(() -> activeById(id))
                .map(basisLinks::childIdsByNumber)
                .orElse(List.of());
        List<Long> childIds = Stream.concat(
                        refsTo(id, DECISION_LINK_TYPE).stream()
                                .map(DocCrossRef::getDocHeaderId),
                        byNumber.stream())
                .filter(Objects::nonNull)
                .filter(childId -> !childId.equals(id))
                .distinct()
                .toList();
        if (childIds.isEmpty()) {
            return List.of();
        }
        List<DocHeader> found = readCache == null ? docHeaderRepository.findAllById(childIds)
                : readCache.findAllById(childIds, () -> docHeaderRepository.findAllById(childIds));
        return found.stream()
                .filter(h -> AppConstants.Status.isActive(h.getStatus()))
                .sorted(Comparator.comparing(DocHeader::getDocHeaderId))
                .toList();
    }
}
