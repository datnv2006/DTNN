package com.fis.configengine.service.impl;

import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.core.helper.MessageHelper;
import com.fis.datapermission.context.DataScopeContext;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Mã nhánh lưu riêng {@code DOC_HEADER.BRANCH_KEY} (0-thiet-ke-tong-quan.md §4.3.2, BA chốt vòng 8 Q3, vòng 9 Q1):
 * {@code <id QĐ sinh nhánh>:<id Chi cục>} — trùng khoá Bắt đầu / Kết thúc theo Chi cục ghi trên QĐ sinh nhánh. Chỉ chiều
 * NHẬP; BE gán, không nhận từ client; đã có giá trị thì không tính lại.
 *
 * <p>Thứ tự gán: (1) văn bản thay thế chép mã của bản bị thay (kể cả khi căn cứ QĐ Cục mới); (2) chứng từ / QĐ con chép
 * mã của Quyết định nó căn cứ (DECISION) đã có mã; (3) còn lại suy theo cây tiến trình hiện có
 * ({@link DocDecisionTreeService#branchKeyOf}). Không suy được thì để trống — cây vẫn suy lúc đọc như cũ.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocBranchKeyService {

    private final DocHeaderRepository docHeaderRepository;
    private final DocReplacementResolver replacement;
    private final DocBasisLinks basisLinks;
    private final DocDecisionTreeService decisionTree;
    private final DocBranchKinds branchKinds;
    private final DocBranchScope branchScope;
    private final MessageHelper messageHelper;

    /**
     * Gán mã nhánh cho {@code doc} vừa lưu / vừa duyệt khi chưa có; caller không cần lưu lại entity. Không suy được (dữ liệu
     * lạ làm dựng cây lỗi) thì bỏ qua — mã nhánh không được chặn việc lưu / duyệt, cây vẫn suy lúc đọc.
     */
    public void assign(DocHeader doc) {
        if (!applies(doc) || doc.getBranchKey() != null) {
            return;
        }
        Optional<String> computed;
        try {
            computed = compute(doc);
        } catch (RuntimeException e) {
            log.warn("Không suy được mã nhánh cho chứng từ id={}: {}", doc.getDocHeaderId(), e.getMessage());
            return;
        }
        computed.ifPresent(key -> {
            doc.setBranchKey(key);
            docHeaderRepository.save(doc);
            log.info("Gán mã nhánh {} cho chứng từ id={} ({})", key, doc.getDocHeaderId(), doc.getDocNo());
        });
    }

    /** Kết quả một lượt gán mã nhánh dữ liệu cũ: số bản đã quét / đã gán, id cuối (truyền làm {@code afterId} lượt sau). */
    public record BackfillResult(int scanned, int assigned, Long lastId) {
    }

    /**
     * Gán mã nhánh cho chứng từ nhập cũ (còn hiệu lực, chưa có mã), id tăng dần sau {@code afterId}. Không mở giao dịch
     * chung: mỗi bản lưu riêng, một bản không suy được không làm hỏng cả lượt.
     */
    public BackfillResult backfill(Long afterId, int limit) {
        List<DocHeader> batch = DataScopeContext.runUnscoped(() -> docHeaderRepository
                .findByDirectionAndStatusAndBranchKeyIsNullAndDocHeaderIdGreaterThanOrderByDocHeaderIdAsc(
                        AppConstants.Direction.IMPORT, AppConstants.Status.ACTIVE_CODE, afterId == null ? 0L : afterId,
                        org.springframework.data.domain.PageRequest.of(0, limit)));
        int assigned = 0;
        Long last = afterId;
        for (DocHeader h : batch) {
            last = h.getDocHeaderId();
            DataScopeContext.runUnscoped(() -> assign(h));
            if (h.getBranchKey() != null) {
                assigned++;
            }
        }
        log.info("Gán mã nhánh dữ liệu cũ: quét {}, gán {}, id cuối {}", batch.size(), assigned, last);
        return new BackfillResult(batch.size(), assigned, last);
    }

    /**
     * Chứng từ đã có mã nhánh (vòng 8 Q3 — {@code BRANCH_KEY_LOCK}): sau khi sửa, Quyết định nó căn cứ phải còn thuộc đúng
     * nhánh đó. Gọi sau khi đã ghi liên kết mới (trong cùng giao dịch — ném lỗi là hoàn tác cả lần sửa).
     */
    public void requireSameBranch(DocHeader doc) {
        if (!applies(doc) || doc.getBranchKey() == null || !branchKinds.on(DocBranchKinds.Rule.BRANCH_KEY_LOCK)) {
            return;
        }
        compute(doc).filter(key -> !key.equals(doc.getBranchKey())).ifPresent(key -> {
            if (rekeyableDraft(doc)) {
                // QDNH chưa ban hành, chưa có chứng từ con: đổi căn cứ ⇒ ghép lại nhánh theo căn cứ mới thay vì chặn
                log.info("QĐ chưa ban hành id={} đổi căn cứ: mã nhánh {} -> {}", doc.getDocHeaderId(), doc.getBranchKey(), key);
                doc.setBranchKey(key);
                docHeaderRepository.save(doc);
                return;
            }
            throw new ValidationException(messageHelper.getMessage("businessMinutes.validation.branchKey.changed",
                    Objects.toString(doc.getDocNo(), "#" + doc.getDocHeaderId())));
        });
    }

    /**
     * QDNH chưa ban hành chưa có chứng từ / QĐ con nào gắn THẲNG vào ⇒ mã nhánh chưa ai dùng, tính lại được. Không xét con
     * của bản bị thay (vd 8624 đổi sang thay G1-GNV đã có LNK/PNK): đó là nhánh bản thay thế sẽ nối vào, không phải con của nó.
     */
    private boolean rekeyableDraft(DocHeader doc) {
        return DocExecutionStatusService.unissuedImportDecision(doc)
                && replacement.directChildren(doc.getDocHeaderId()).isEmpty();
    }

    /**
     * Mã nhánh tính từ dữ liệu đã lưu, bỏ qua mã đang có của chính chứng từ. Rỗng = không thuộc nhánh nào (QĐ cấp trên,
     * chứng từ xuất) hoặc chưa suy được.
     */
    public Optional<String> compute(DocHeader doc) {
        if (!applies(doc)) {
            return Optional.empty();
        }
        return DataScopeContext.runUnscoped(() -> {
            Optional<String> replaced = firstKey(replacement.replacedIdsOf(doc.getDocHeaderId()), false);
            if (replaced.isPresent()) {
                return replaced;
            }
            Optional<String> parent = firstKey(basisLinks.parentIds(doc.getDocHeaderId()), true);
            if (parent.isPresent()) {
                return parent;
            }
            return decisionTree.branchKeyOf(doc);
        });
    }

    /**
     * Mã nhánh đầu tiên trong {@code ids} (theo thứ tự liên kết). {@code decisionsOnly}: chỉ chép từ Quyết định (chứng từ
     * không làm cha của nhánh).
     */
    private Optional<String> firstKey(List<Long> ids, boolean decisionsOnly) {
        for (Long id : ids) {
            Optional<DocHeader> found = docHeaderRepository.findActiveById(id)
                    .filter(h -> h.getBranchKey() != null && !h.getBranchKey().isBlank());
            if (found.isPresent() && (!decisionsOnly || decisionTree.isDecision(found.get()))) {
                return Optional.of(found.get().getBranchKey().trim());
            }
        }
        return Optional.empty();
    }

    /**
     * Vòng 9 Q12 (AP_DOMAIN {@code IMPORT_ONE_PER_BRANCH_DOC_TYPE}, vd Báo cáo kết quả — quy-uoc-ql-nk.md:269): một nhánh
     * chỉ một bản còn hiệu lực của loại này — bản Từ chối / Đã hủy / Hết hiệu lực không tính. Gọi sau khi lưu + gán mã nhánh
     * (trong cùng giao dịch). Chưa có mã nhánh thì so theo Quyết định căn cứ + Chi cục của chứng từ.
     */
    public void requireOnePerBranch(DocHeader doc) {
        if (!applies(doc) || !branchKinds.onePerBranch(doc.getDocTypeCode())) {
            return;
        }
        List<DocHeader> others = DataScopeContext.runUnscoped(() -> sameBranchDocs(doc));
        others.stream()
                .filter(o -> !o.getDocHeaderId().equals(doc.getDocHeaderId()))
                .filter(o -> holdsBranchSlot(o.getApprovalStatus()))
                .findFirst()
                .ifPresent(o -> {
                    throw new ValidationException(messageHelper.getMessage("businessMinutes.validation.onePerBranch",
                            Objects.toString(o.getDocNo(), "#" + o.getDocHeaderId())));
                });
    }

    /** Vòng 9 Q12: loại một bản / nhánh chỉ Nhân bản từ bản Từ chối / Đã hủy. */
    public void requireCloneAllowed(DocHeader source) {
        if (cloneLocked(source)) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.clone.onePerBranch",
                    Objects.toString(source.getDocNo(), "#" + source.getDocHeaderId())));
        }
    }

    /** Cờ cho FE ẩn Nhân bản — cùng luật {@link #requireCloneAllowed}. */
    public boolean cloneLocked(DocHeader source) {
        if (!applies(source) || !branchKinds.onePerBranch(source.getDocTypeCode())) {
            return false;
        }
        String status = source.getApprovalStatus();
        return !AppConstants.ApprovalStatus.REJECTED.equals(status) && !AppConstants.ApprovalStatus.CANCELLED.equals(status);
    }

    /** Bản còn chiếm chỗ của nhánh: không Từ chối, không Đã hủy, không Hết hiệu lực. */
    private boolean holdsBranchSlot(String approvalStatus) {
        return !AppConstants.ApprovalStatus.REJECTED.equals(approvalStatus)
                && !AppConstants.ApprovalStatus.CANCELLED.equals(approvalStatus)
                && !replacement.catalog().isExpired(approvalStatus);
    }

    /** Chứng từ cùng loại cùng nhánh: theo mã nhánh; chưa có mã thì cùng Quyết định căn cứ và cùng Chi cục. */
    private List<DocHeader> sameBranchDocs(DocHeader doc) {
        if (doc.getBranchKey() != null && !doc.getBranchKey().isBlank()) {
            return docHeaderRepository.findByDocTypeCodeAndBranchKeyAndStatus(doc.getDocTypeCode(),
                    doc.getBranchKey().trim(), AppConstants.Status.ACTIVE_CODE);
        }
        java.util.Set<Long> own = branchScope.branchesOf(doc);
        java.util.Map<Long, DocHeader> found = new java.util.LinkedHashMap<>();
        for (Long parentId : basisLinks.parentIds(doc.getDocHeaderId())) {
            replacement.decisionChildren(parentId).stream()
                    .filter(c -> doc.getDocTypeCode().equalsIgnoreCase(Objects.toString(c.getDocTypeCode(), "")))
                    .filter(c -> AppConstants.Direction.IMPORT.equals(c.getDirection()))
                    .filter(c -> own.isEmpty() || branchScope.branchesOf(c).stream().anyMatch(own::contains))
                    .forEach(c -> found.putIfAbsent(c.getDocHeaderId(), c));
        }
        return List.copyOf(found.values());
    }

    private static boolean applies(DocHeader doc) {
        return doc != null && doc.getDocHeaderId() != null && AppConstants.Direction.IMPORT.equals(doc.getDirection());
    }
}
