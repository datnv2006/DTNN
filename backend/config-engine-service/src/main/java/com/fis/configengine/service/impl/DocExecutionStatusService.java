package com.fis.configengine.service.impl;

import com.business.common.service.support.DocExecutionConfig;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.common.constants.ZoneIdConstants;
import com.fis.common.util.ValidationUtils;
import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.entity.DocAttr;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.model.request.DocFieldFilter;
import com.fis.configengine.model.request.DocHeaderFilterRequest;
import com.fis.configengine.repository.DocAttrRepository;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.configengine.service.DocAttrService;
import com.fis.core.helper.MessageHelper;
import com.fis.datapermission.context.DataScopeContext;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

import static com.fis.configengine.constants.AppConstants.ExecutionStatus.COMPLETED;
import static com.fis.configengine.constants.AppConstants.ExecutionStatus.DOCS_OPENED_ATTR;
import static com.fis.configengine.constants.AppConstants.ExecutionStatus.FINISHED_AT_ATTR;
import static com.fis.configengine.constants.AppConstants.ExecutionStatus.FINISHED_BRANCHES_ATTR;
import static com.fis.configengine.constants.AppConstants.ExecutionStatus.IN_PROGRESS;
import static com.fis.configengine.constants.AppConstants.ExecutionStatus.NOT_STARTED;
import static com.fis.configengine.constants.AppConstants.ExecutionStatus.SHORTFALL_REASON_ATTR;
import static com.fis.configengine.constants.AppConstants.ExecutionStatus.STARTED_BRANCHES_ATTR;

/**
 * Trạng thái thực hiện của Quyết định — suy ra lúc đọc, không lưu (xem {@link AppConstants.ExecutionStatus}):
 *
 * Mọi truy vấn bỏ phạm vi quyền dữ liệu: trạng thái là toàn vẹn dữ liệu, người xem không thấy nhánh con thì
 * trạng thái vẫn phải đúng.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocExecutionStatusService {

    /** Chặn chuỗi liên kết bất thường (vòng lặp, cây quá sâu) — chuỗi thật tối đa Nhà nước → Bộ → Cục → Chi cục → nhập kho. */
    private static final int MAX_NODES = 200;
    /** Chuỗi QĐ cấp trên tối đa (Nhà nước → Bộ → Cục → Chi cục → QĐ nhập kho); chặn liên kết vòng. */
    private static final int MAX_DEPTH = 10;
    /** Khoá hệ thống trong DOC_ATTR — client không ghi được qua API lưu chứng từ. */
    private static final List<String> SYSTEM_ATTRS = List.of(FINISHED_AT_ATTR, SHORTFALL_REASON_ATTR, STARTED_BRANCHES_ATTR,
            FINISHED_BRANCHES_ATTR, DOCS_OPENED_ATTR, AppConstants.ExecutionStatus.EXT_APPROVED_BY_ATTR);
    private static final TypeReference<Map<String, BranchFinish>> FINISHED_BRANCHES_TYPE = new TypeReference<>() {
    };
    /** Id Chi cục là số dương, tối đa 18 chữ số (vừa {@code Long}). */
    private static final int MAX_ID_DIGITS = 18;
    private static final String MSG_NOT_TRACKED = "businessMinutes.execution.notTracked";
    private static final String MSG_FINISH_INVALID = "businessMinutes.execution.finish.invalid";

    private final DocHeaderRepository docHeaderRepository;
    private final DocExecutionConfig exec;
    private final DocAttrRepository docAttrRepository;
    private final DocAttrService docAttrService;
    private final MessageHelper messageHelper;
    private final DocWorkflowSupport workflow;
    private final DocBranchScope branchScope;
    private final ObjectMapper objectMapper;
    private final DocReplacementResolver replacement;
    private final DocBasisLinks basisLinks;
    private final DocBranchKinds branchKinds;
    private final DocStocktakeRules stocktakeRules;

    /** Trạng thái node theo serial (luật Kết thúc khi còn Đang nhập); null khi dựng tay trong test. */
    private DocSerialProgress serialProgress;

    @Autowired(required = false)
    void setSerialProgress(DocSerialProgress serialProgress) {
        this.serialProgress = serialProgress;
    }

    /** Cờ REQUIRE_APPROVAL của loại chứng từ (loại không trình ký không tính Dự thảo); null khi dựng tay trong test. */
    private DocTypeRepository docTypeRepository;

    /** Điều kiện Kết thúc theo Bảng kê phiếu nhập kho (luật FINISH_REQUIRE_APPROVED_DOC_TYPE); null khi dựng tay trong test. */
    private DocVoucherSummaryGuard voucherSummaryGuard;

    @Autowired(required = false)
    void setVoucherSummaryGuard(DocVoucherSummaryGuard voucherSummaryGuard) {
        this.voucherSummaryGuard = voucherSummaryGuard;
    }

    @Autowired(required = false)
    void setDocTypeRepository(DocTypeRepository docTypeRepository) {
        this.docTypeRepository = docTypeRepository;
    }

    /** Đệm đọc theo lượt (cây tiến trình, danh sách, xuất); null khi dựng tay trong test = đọc thẳng như cũ. */
    private DocReadCache readCache;

    @Autowired(required = false)
    void setReadCache(DocReadCache readCache) {
        this.readCache = readCache;
    }

    /** Giá trị DOC_ATTR của một khoá (đệm theo lượt nếu có); null khi không có dòng / giá trị NULL. */
    private String attrValue(Long id, String key) {
        return (readCache == null ? attrValueFromDb(id, key)
                : readCache.attrValue(id, key, () -> attrValueFromDb(id, key))).orElse(null);
    }

    private Optional<String> attrValueFromDb(Long id, String key) {
        DocAttr attr = docAttrRepository.findByDocHeaderIdAndFieldKey(id, key);
        return Optional.ofNullable(attr).map(DocAttr::getValue);
    }

    private Optional<DocHeader> headerById(Long id) {
        return readCache == null ? docHeaderRepository.findById(id)
                : readCache.findById(id, () -> docHeaderRepository.findById(id));
    }

    private boolean existsActive(Long id) {
        return readCache == null ? docHeaderRepository.existsActiveById(id)
                : readCache.existsActive(id, () -> docHeaderRepository.existsActiveById(id));
    }

    /** Chạy trong một lượt đệm đọc (nếu có đệm). */
    private <T> T inPass(java.util.function.Supplier<T> action) {
        return readCache == null ? action.get() : readCache.within(action);
    }

    /** Lần Kết thúc nhập hàng của một Chi cục ghi trên QĐ sinh nhánh. */
    public record BranchFinish(String at, String reason) {
    }

    /** Dấu của nhánh mà QĐ Chi cục thuộc về, ghi trên QĐ sinh nhánh cấp trên. */
    private enum BranchMark { NONE, STARTED, FINISHED }

    /** Mã loại chứng từ có Trạng thái thực hiện, cách nhau dấu phẩy. */
    private String docTypeCodes() {
        return exec.text("doc-type-codes");
    }

    /**
     * Mốc dữ liệu cũ (ISO yyyy-MM-ddTHH:mm:ss): chứng từ của nhánh lập TRƯỚC mốc này coi như nhánh đã "Bắt đầu thực hiện"
     * (lập trước khi bỏ suy luận Bắt đầu từ dữ liệu có sẵn — 28/10/2026). Chứng từ lập sau mốc không tự bắt đầu nhánh.
     * Để trống = mọi chứng từ đều tính (hành vi cũ).
     */
    private String legacyStartBefore() {
        return exec.text("legacy-start-before");
    }

    /**
     * QĐ xuất KHÔNG ở cấp mở nhánh ({@code DOC_EXECUTION_CONFIG.branch-level-field/values}, vd Nhà nước · Bộ · Cục) — chỉ
     * khi đã khai mô hình "QĐ cấp Chi cục là một nhánh".
     */
    private boolean isUpperExportDecision(DocHeader header) {
        String field = exec.text("branch-level-field");
        String values = exec.text("branch-level-values");
        return AppConstants.Direction.EXPORT.equals(header.getDirection())
                && !ValidationUtils.isBlank(field) && !ValidationUtils.isBlank(values)
                && !isBranchLevel(header.getDirection(), workflow.getAttrs(header), field, values);
    }

    /**
     * QĐ xuất ở cấp mở nhánh: giá trị trường cấp ({@code field}) thuộc {@code values} (cách nhau dấu phẩy, không phân biệt
     * hoa thường). Chiều nhập luôn {@code false} — nhánh nhập sinh từ lưới. Dùng chung với cây tiến trình.
     */
    static boolean isBranchLevel(String direction, Map<String, String> attrs, String field, String values) {
        if (!AppConstants.Direction.EXPORT.equals(direction) || attrs == null || ValidationUtils.isBlank(field)
                || ValidationUtils.isBlank(values)) {
            return false;
        }
        String level = attrs.get(field.trim());
        return !ValidationUtils.isBlank(level) && Arrays.stream(values.split(","))
                .map(String::trim)
                .anyMatch(v -> v.equalsIgnoreCase(level.trim()));
    }

    public boolean appliesTo(String docTypeCode) {
        return docTypeCode != null && Arrays.stream(docTypeCodes().split(","))
                .map(String::trim)
                .anyMatch(code -> code.equalsIgnoreCase(docTypeCode.trim()));
    }

    /** {@code null} khi loại chứng từ không theo dõi Trạng thái thực hiện. */
    public String statusOf(DocHeader header) {
        if (header == null || header.getDocHeaderId() == null || !appliesTo(header.getDocTypeCode())) {
            return null;
        }
        return inPass(() -> DataScopeContext.runUnscoped(() -> computeTop(header)));
    }

    /**
     * Trạng thái của QĐ đã tính trong CÙNG lượt đọc ({@link DocReadCache}) — cây tiến trình hỏi {@link #statusOf} cho từng
     * node, lọc / xuất hỏi cho cả lô, mỗi lần trước đây tính lại cả cây con. Chỉ ghi kết quả của lần tính KHÔNG gặp liên kết
     * vòng (không đọc giá trị tạm) và không chạm trần {@link #MAX_NODES} ⇒ giá trị là của riêng chứng từ đó, không phụ thuộc
     * điểm vào; kèm tập QĐ đã duyệt để lần dùng lại vẫn tính đúng trần như tính mới. Tắt:
     * {@code config-engine.execution-status.shared-memo=false} (về tính riêng từng lần như cũ).
     */
    @org.springframework.beans.factory.annotation.Value("${config-engine.execution-status.shared-memo:true}")
    private boolean sharedMemo = true;

    void setSharedMemo(boolean sharedMemo) {
        this.sharedMemo = sharedMemo;
    }

    /** Kết quả dùng chung trong lượt: trạng thái + mọi QĐ mà lần tính mới sẽ duyệt qua. */
    private record SharedStatus(String status, Set<Long> reach) {
    }

    /** Lần tính dùng chung vượt trần — tính lại riêng như cũ. */
    private static final class ReachLimit extends RuntimeException {
        ReachLimit() {
            super(null, null, false, false);
        }
    }

    /** Một lần gọi khi dùng chung đệm lượt: memo như cũ + dấu vết để quyết định có được ghi vào đệm lượt không. */
    private static final class Run {
        final Map<Long, String> memo = new HashMap<>();
        final Map<Long, SharedStatus> shared;
        final Set<Long> onStack = new HashSet<>();
        final Set<Long> visited = new HashSet<>();
        final Deque<Set<Long>> reachStack = new ArrayDeque<>();
        final Map<Long, Set<Long>> reach = new HashMap<>();
        boolean unsafe;

        Run(Map<Long, SharedStatus> shared) {
            this.shared = shared;
        }
    }

    /** Đệm dùng chung giữa các request (P6) — null khi dựng tay trong test = chỉ dùng chung trong lượt như P5. */
    private DocExecutionStatusStore crossRequest;

    @Autowired(required = false)
    void setCrossRequest(DocExecutionStatusStore crossRequest) {
        this.crossRequest = crossRequest;
    }

    /** Đệm của lượt: bản dùng chung giữa các request nếu dùng được (cùng dấu thay đổi DB), không thì bản riêng của lượt. */
    private Map<Long, SharedStatus> sharedAcrossRequests() {
        return crossRequest == null ? new HashMap<>()
                : crossRequest.<SharedStatus>shared().orElseGet(HashMap::new);
    }

    /** Lần tính hiện tại của luồng khi dùng chung đệm lượt; null = tính riêng như cũ. */
    private static final ThreadLocal<Run> RUN = new ThreadLocal<>();

    private String computeTop(DocHeader header) {
        Map<Long, SharedStatus> shared = !sharedMemo || readCache == null || !readCache.active() ? null
                : readCache.memo("execStatus|shared", this::sharedAcrossRequests);
        if (shared == null) {
            return compute(header, new HashMap<>());
        }
        SharedStatus known = shared.get(header.getDocHeaderId());
        if (known != null) {
            return known.status();
        }
        Run run = new Run(shared);
        Run previous = RUN.get();
        RUN.set(run);
        String status;
        try {
            run.reachStack.push(new HashSet<>());
            status = compute(header, run.memo);
        } catch (ReachLimit e) {
            RUN.remove();
            return compute(header, new HashMap<>());
        } finally {
            if (previous == null) {
                RUN.remove();
            } else {
                RUN.set(previous);
            }
        }
        if (!run.unsafe) {
            run.reach.forEach((id, ids) -> shared.put(id, new SharedStatus(run.memo.get(id), Set.copyOf(ids))));
        }
        return status;
    }

    /**
     * {@link #statusOf} của nhiều chứng từ (một trang danh sách / một lô xuất) trong CÙNG một lượt đệm: dữ liệu cây của
     * mọi Quyết định trong lô nạp theo tầng một lần. Mỗi chứng từ vẫn tính riêng như {@link #statusOf} (memo riêng) ⇒ kết
     * quả không đổi. Khoá = id chứng từ; loại không theo dõi ⇒ không có khoá.
     */
    public Map<Long, String> statusesOf(java.util.Collection<DocHeader> headers) {
        Map<Long, String> result = new HashMap<>();
        if (headers == null || headers.isEmpty()) {
            return result;
        }
        return inPass(() -> {
            List<DocHeader> tracked = headers.stream().filter(Objects::nonNull)
                    .filter(h -> h.getDocHeaderId() != null && appliesTo(h.getDocTypeCode())).toList();
            // QĐ đã có trong đệm dùng chung (cùng dấu thay đổi DB) không cần nạp cây con
            Map<Long, SharedStatus> known = !sharedMemo || readCache == null || !readCache.active() ? null
                    : DataScopeContext.runUnscoped(() -> readCache.memo("execStatus|shared", this::sharedAcrossRequests));
            List<Long> todo = tracked.stream().map(DocHeader::getDocHeaderId)
                    .filter(id -> known == null || !known.containsKey(id)).toList();
            if (!todo.isEmpty()) {
                DataScopeContext.runUnscoped(() -> basisLinks.prefetchSubtrees(todo));
            }
            tracked.forEach(h -> result.put(h.getDocHeaderId(), statusOf(h)));
            return result;
        });
    }

    /**
     * Chứng từ (không phải Quyết định) thuộc dữ liệu cũ — lập trước {@code DOC_EXECUTION_CONFIG.legacy-start-before} — nên làm
     * nhánh của nó coi như đã Bắt đầu. Không biết ngày lập thì coi là cũ.
     */
    public boolean legacyStarted(DocHeader doc) {
        if (doc == null || appliesTo(doc.getDocTypeCode())) {
            return false;
        }
        if (ValidationUtils.isBlank(legacyStartBefore()) || doc.getCreatedAt() == null) {
            return true;
        }
        return doc.getCreatedAt().isBefore(LocalDateTime.parse(legacyStartBefore().trim()));
    }

    public String label(String status) {
        return status == null ? "" : messageHelper.getMessage("executionStatus." + status);
    }

    /** Áp lên tập ứng viên đã giới hạn quyền và các bộ lọc khác, trước phân trang/xuất. */
    public Specification<DocHeader> filterList(Specification<DocHeader> scope, DocHeaderFilterRequest request) {
        List<DocFieldFilter> filters = request.getFieldFilters() == null ? List.of() : request.getFieldFilters().stream()
                .filter(f -> "EXECUTION_STATUS".equals(f.getFieldKey())).toList();
        if (filters.isEmpty()) {
            return scope;
        }
        DocFieldFilter filter = filters.getFirst();
        String wanted = filter.getValue() == null ? "" : filter.getValue().trim();
        if (filters.size() != 1 || !appliesTo(request.getDocTypeCode())
                || !Set.of(NOT_STARTED, IN_PROGRESS, COMPLETED).contains(wanted)
                || filter.getFrom() != null || filter.getTo() != null || filter.getValues() != null) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.search.execution.invalid"));
        }
        List<DocHeader> candidates = docHeaderRepository.findAll(scope);
        // MAX_NODES giới hạn từng cây, không phải tổng số bản ghi của cả danh sách. Trạng thái tính theo lô (một lượt đệm)
        Map<Long, String> statuses = statusesOf(candidates);
        List<Long> ids = candidates.stream()
                .filter(h -> wanted.equals(statuses.get(h.getDocHeaderId())))
                .map(DocHeader::getDocHeaderId).toList();
        return scope.and((header, query, cb) -> {
            List<jakarta.persistence.criteria.Predicate> chunks = new ArrayList<>();
            for (int start = 0; start < ids.size(); start += 900) {
                chunks.add(header.get("docHeaderId").in(ids.subList(start, Math.min(start + 900, ids.size()))));
            }
            return chunks.isEmpty() ? cb.disjunction() : cb.or(chunks.toArray(jakarta.persistence.criteria.Predicate[]::new));
        });
    }

    /** Trạng thái chưa ban hành của QĐ nhập hàng (chưa có hiệu lực). */
    private static final Set<String> UNISSUED_STATUSES = Set.of(AppConstants.ApprovalStatus.DRAFT,
            AppConstants.ApprovalStatus.PENDING, AppConstants.ApprovalStatus.REJECTED, AppConstants.ApprovalStatus.CANCELLED);

    /**
     * Trạng thái thực hiện của CHÍNH bản ghi (form chi tiết, luật Sửa): QDNH chưa ban hành (Dự thảo / Chờ duyệt / Từ chối /
     * Hủy) là Chưa thực hiện — kể cả bản thay thế đã ghép vào nhánh đang chạy (quan-ly-van-ban.md § Cột hiển thị). Cây tiến
     * trình và các luật theo nhánh vẫn dùng {@link #statusOf}.
     */
    public String recordStatusOf(DocHeader header) {
        String status = statusOf(header);
        return status != null && unissuedImportDecision(header) ? NOT_STARTED : status;
    }

    static boolean unissuedImportDecision(DocHeader header) {
        return com.fis.configengine.constants.DocumentManagementConstants.DOC_TYPE_NHAP.equals(header.getDocTypeCode())
                && UNISSUED_STATUSES.contains(header.getApprovalStatus());
    }

    /** Luật sửa của Quyết định: chỉ khi Chưa thực hiện. */
    public void requireNotStarted(DocHeader header) {
        String status = recordStatusOf(header);
        if (status != null && !NOT_STARTED.equals(status)) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.execution.editLocked", label(status)));
        }
    }

    /**
     * Kết thúc nhập hàng của một Quyết định (thường là nhánh Chi cục) — chỉ khi Đang thực hiện.
     * Ghi khoá {@code EXEC_FINISHED_AT} và đặt {@code completedAt} trên entity; caller chịu trách nhiệm lưu entity.
     */
    public void finish(DocHeader header) {
        requireFinishable(header);
        LocalDateTime now = LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
        String at = now.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        docAttrService.upsertAttrs(header.getDocHeaderId(), Map.of(FINISHED_AT_ATTR, at));
        // Cột DOC_HEADER.COMPLETED_AT cùng mốc với khoá EXEC_FINISHED_AT — báo cáo tiến độ đọc cột; caller lưu entity
        header.setCompletedAt(now);
        log.info("Kết thúc nhập hàng: docHeaderId={}, lúc={}", header.getDocHeaderId(), at);
    }

    /** Các kiểm tra của {@link #finish} (không ghi) — dùng cả cho đối chiếu trước khi Kết thúc. */
    public void requireFinishable(DocHeader header) {
        if (!appliesTo(header.getDocTypeCode())) {
            throw new ValidationException(messageHelper.getMessage(MSG_NOT_TRACKED,
                    header.getDocTypeCode()));
        }
        requireNotExpired(header);
        String status = statusOf(header);
        // Xuất hàng: nhánh chưa có chứng từ báo theo tài liệu QĐ xuất mục 6.3; chiều nhập giữ thông báo cũ
        if (AppConstants.Direction.EXPORT.equals(header.getDirection()) && NOT_STARTED.equals(status)) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.execution.finish.exportEmpty"));
        }
        if (!IN_PROGRESS.equals(status)) {
            throw new ValidationException(messageHelper.getMessage(MSG_FINISH_INVALID,
                    label(status)));
        }
        requireNoPendingDocs(header);
        requireNoOpenDocs(header, null);
        requireStocktakeResolved(header, null);
        requireVoucherSummaries(header, null);
    }

    /**
     * Mở lại hồ sơ đã Kết thúc xuất hàng (BR8): gỡ mốc Kết thúc và lý do giải trình chênh lệch, quyết định về Đang thực
     * hiện, nhánh hết đóng băng. Chỉ QĐ có mốc Kết thúc của chính nó — Hoàn thành do các QĐ con cộng dồn thì mở lại ở QĐ con.
     * Caller chịu trách nhiệm lưu entity.
     */
    public void reopen(DocHeader header) {
        if (!appliesTo(header.getDocTypeCode())) {
            throw new ValidationException(messageHelper.getMessage(MSG_NOT_TRACKED, header.getDocTypeCode()));
        }
        requireNotExpired(header);
        DocAttr finished = docAttrRepository.findByDocHeaderIdAndFieldKey(header.getDocHeaderId(), FINISHED_AT_ATTR);
        if (finished == null || ValidationUtils.isBlank(finished.getValue())) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.execution.reopen.notFinished",
                    label(statusOf(header))));
        }
        docAttrRepository.delete(finished);
        for (String key : List.of(SHORTFALL_REASON_ATTR, DocExportFinishService.DIFF_REASON_ATTR)) {
            DocAttr reason = docAttrRepository.findByDocHeaderIdAndFieldKey(header.getDocHeaderId(), key);
            if (reason != null) {
                docAttrRepository.delete(reason);
            }
        }
        header.setCompletedAt(null);
        log.info("Mở lại hồ sơ: docHeaderId={}", header.getDocHeaderId());
    }

    /**
     * Còn chứng từ Chờ duyệt trong nhánh thì chưa Kết thúc nhập/xuất hàng được — kết thúc rồi nhánh đóng băng,
     * không ai duyệt tiếp được nữa. Áp cả 2 chiều (chiều nhập chốt 19/10).
     */
    private void requireNoPendingDocs(DocHeader header) {
        List<String> pending = DataScopeContext.runUnscoped(() -> pendingDocNos(header.getDocHeaderId(), null));
        if (!pending.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.execution.finish.pendingDocs",
                    String.valueOf(pending.size()), String.join(", ", pending)));
        }
    }

    /**
     * Số chứng từ Chờ duyệt (trừ loại miễn) nằm dưới {@code rootId}: liên kết thẳng hoặc qua các Quyết định con.
     * {@code branchId} khác null: chỉ tính chứng từ / QĐ con thuộc Chi cục đó (QĐ sinh nhánh chung nhiều Chi cục).
     */
    private List<String> pendingDocNos(Long rootId, Long branchId) {
        return branchDocuments(rootId, branchId).stream()
                .filter(d -> isPendingApproval(d.getApprovalStatus()) && !isFinishExempt(d.getDocTypeCode()))
                .map(d -> d.getDocNo() != null ? d.getDocNo() : "#" + d.getDocHeaderId())
                .toList();
    }

    /**
     * Luật Kết thúc nhập hàng vòng 8–9 (0-thiet-ke-tong-quan.md §4.3.2 Kết thúc), bật theo AP_DOMAIN
     * {@code IMPORT_BRANCH_RULE}: còn chứng từ Dự thảo ({@code FINISH_BLOCK_DRAFT} — trừ loại không trình ký và loại lập sau
     * mốc Kết thúc) hoặc chứng từ theo serial Đang nhập ({@code FINISH_BLOCK_SERIAL_IN_PROGRESS}) thì chưa Kết thúc được.
     * Chiều xuất không áp.
     */
    private void requireNoOpenDocs(DocHeader decision, Long branchId) {
        if (!AppConstants.Direction.IMPORT.equals(decision.getDirection())) {
            return;
        }
        boolean drafts = branchKinds.on(DocBranchKinds.Rule.FINISH_BLOCK_DRAFT);
        boolean serials = serialProgress != null && branchKinds.on(DocBranchKinds.Rule.FINISH_BLOCK_SERIAL_IN_PROGRESS);
        if (!drafts && !serials) {
            return;
        }
        List<DocHeader> docs = DataScopeContext.runUnscoped(() -> branchDocuments(decision.getDocHeaderId(), branchId));
        if (drafts) {
            List<String> found = docNos(docs.stream()
                    .filter(d -> AppConstants.ApprovalStatus.DRAFT.equals(d.getApprovalStatus()))
                    .filter(d -> !isFinishExempt(d.getDocTypeCode()) && requiresApproval(d.getDocTypeCode()))
                    .filter(d -> serialProgress == null || !serialProgress.appliesTo(d.getDocTypeCode()))
                    .toList());
            if (!found.isEmpty()) {
                throw new ValidationException(messageHelper.getMessage("businessMinutes.execution.finish.draftDocs",
                        String.valueOf(found.size()), String.join(", ", found)));
            }
        }
        if (serials) {
            List<String> found = docNos(docs.stream()
                    .filter(d -> serialProgress.appliesTo(d.getDocTypeCode()))
                    .filter(d -> DocSerialProgress.IN_PROGRESS.equals(serialProgress.statusOf(d)))
                    .toList());
            if (!found.isEmpty()) {
                throw new ValidationException(messageHelper.getMessage(
                        "businessMinutes.execution.finish.serialInProgress", String.valueOf(found.size()),
                        String.join(", ", found)));
            }
        }
    }

    /** Loại chứng từ có luồng trình ký (DOC_TYPE.REQUIRE_APPROVAL khác 0); không tra được thì coi là có. */
    private boolean requiresApproval(String docTypeCode) {
        if (docTypeRepository == null || docTypeCode == null) {
            return true;
        }
        return docTypeRepository.findByCodeIgnoreCase(docTypeCode.trim())
                .map(t -> !Integer.valueOf(0).equals(t.getRequireApproval()))
                .orElse(true);
    }

    private static List<String> docNos(List<DocHeader> docs) {
        return docs.stream().map(d -> d.getDocNo() != null ? d.getDocNo() : "#" + d.getDocHeaderId()).toList();
    }

    /** Chứng từ (không phải Quyết định) dưới {@code rootId} và các QĐ con của nó; {@code branchId} khác null thì đúng Chi cục. */
    private List<DocHeader> branchDocuments(Long rootId, Long branchId) {
        List<DocHeader> docs = new ArrayList<>();
        Set<Long> visited = new HashSet<>();
        Deque<Long> queue = new ArrayDeque<>(List.of(rootId));
        while (!queue.isEmpty() && visited.size() < MAX_NODES) {
            Long current = queue.poll();
            if (!visited.add(current)) {
                continue;
            }
            for (DocHeader child : childrenOfBranch(current, branchId)) {
                if (appliesTo(child.getDocTypeCode())) {
                    queue.add(child.getDocHeaderId());
                } else {
                    docs.add(child);
                }
            }
        }
        return docs;
    }

    /**
     * Nhánh kiểm kê có chênh lệch (BB kiểm kê Đã duyệt có dòng thực tế khác sổ sách) phải có QĐ xử lý chênh lệch Đã
     * duyệt mới Kết thúc được (0-thiet-ke-tong-quan.md §4.3.2) — FE ẩn node Kết thúc theo BPMN, BE chặn khi gọi thẳng.
     */
    private void requireStocktakeResolved(DocHeader decision, Long branchId) {
        if (!AppConstants.Direction.IMPORT.equals(decision.getDirection())) {
            return;
        }
        List<Long> inspections = DataScopeContext.runUnscoped(() -> inspectionRoots(decision));
        if (inspections.isEmpty()) {
            return;
        }
        List<DocHeader> minutes = DataScopeContext.runUnscoped(() -> branchDocuments(decision.getDocHeaderId(), branchId))
                .stream()
                .filter(d -> stocktakeRules.isStocktake(d.getDocTypeCode()))
                .toList();
        // Chỉ kết luận có / không chênh lệch khi MỌI biên bản kiểm kê của nhánh đã Đã duyệt (§3.5.2) — Đã hủy không tính
        List<String> notApproved = minutes.stream()
                .filter(d -> !AppConstants.ApprovalStatus.APPROVED.equals(d.getApprovalStatus())
                        && !AppConstants.ApprovalStatus.CANCELLED.equals(d.getApprovalStatus())
                        && !replacement.isExpired(d))
                .map(d -> d.getDocNo() != null ? d.getDocNo() : "#" + d.getDocHeaderId())
                .toList();
        if (!notApproved.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.stocktakeReport.minutesNotApproved",
                    String.valueOf(notApproved.size()), String.join(", ", notApproved)));
        }
        List<Long> stocktakes = minutes.stream()
                .filter(d -> stocktakeRules.isApprovedStocktake(d.getDocTypeCode(), d.getApprovalStatus()))
                .map(DocHeader::getDocHeaderId)
                .toList();
        requireStocktakeReports(decision, branchId, minutes);
        if (stocktakes.isEmpty() || !stocktakeRules.diffOf(stocktakes).difference()) {
            return;
        }
        boolean resolved = DataScopeContext.runUnscoped(() -> inspections.stream()
                .flatMap(id -> activeChildren(id).stream())
                .anyMatch(c -> stocktakeRules.isResolution(c, workflow.getAttrs(c), branchId)));
        if (!resolved) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.execution.finish.stocktakeUnresolved"));
        }
    }

    /**
     * Vòng 9 Q8 ({@code FINISH_REQUIRE_STOCKTAKE_REPORT}): mọi nhà kho đã có BB kiểm kê Đã duyệt phải có Báo cáo kiểm kê
     * (đề xuất xử lý hoặc không chênh lệch — loại {@code DOC_EXECUTION_CONFIG.stocktake-report-doc-types}) Đã duyệt của chính nhà
     * kho đó trong nhánh thì mới Kết thúc. Nhà kho đọc ô Nhà kho của chứng từ (không có thì ô kho).
     */
    private void requireStocktakeReports(DocHeader decision, Long branchId, List<DocHeader> minutes) {
        if (!branchKinds.on(DocBranchKinds.Rule.FINISH_REQUIRE_STOCKTAKE_REPORT)) {
            return;
        }
        Set<String> storehouses = new LinkedHashSet<>();
        for (DocHeader m : minutes) {
            if (AppConstants.ApprovalStatus.APPROVED.equals(m.getApprovalStatus())) {
                String storehouse = DocStocktakeReportGuard.storehouseOf(workflow.getAttrs(m));
                if (storehouse != null) {
                    storehouses.add(storehouse);
                }
            }
        }
        if (storehouses.isEmpty()) {
            return;
        }
        Set<String> reported = new HashSet<>();
        DataScopeContext.runUnscoped(() -> branchDocuments(decision.getDocHeaderId(), branchId)).stream()
                .filter(d -> stocktakeRules.isReport(d.getDocTypeCode()))
                .filter(d -> AppConstants.ApprovalStatus.APPROVED.equals(d.getApprovalStatus()))
                .map(d -> DocStocktakeReportGuard.storehouseOf(workflow.getAttrs(d)))
                .filter(Objects::nonNull)
                .forEach(reported::add);
        List<String> missing = storehouses.stream()
                .filter(storehouse -> !reported.contains(storehouse))
                .map(this::storehouseLabel)
                .toList();
        if (!missing.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage(
                    "businessMinutes.execution.finish.stocktakeReportMissing", String.join(", ", missing)));
        }
    }

    /**
     * {@code FINISH_REQUIRE_APPROVED_DOC_TYPE} (bang-ke-phieu-nhap-kho.md, qd-nhap-hang.md §Kết thúc): mọi cặp (hợp đồng × điểm
     * kho) có Phiếu nhập kho Đã duyệt phải có Bảng kê phiếu nhập kho Đã duyệt chứa các phiếu đó. Chỉ chiều nhập; luật chưa bật thì
     * bỏ qua. Cùng nhánh {@code branchId} như các kiểm tra Kết thúc khác (null = cả QĐ).
     */
    private void requireVoucherSummaries(DocHeader decision, Long branchId) {
        if (voucherSummaryGuard == null || !AppConstants.Direction.IMPORT.equals(decision.getDirection())
                || !branchKinds.on(DocBranchKinds.Rule.FINISH_REQUIRE_APPROVED_DOC_TYPE)) {
            return;
        }
        List<DocHeader> docs = DataScopeContext.runUnscoped(() -> branchDocuments(decision.getDocHeaderId(), branchId));
        voucherSummaryGuard.require(docs);
    }

    /** Tên nhà kho khi ô lưu id; không tra được thì giữ nguyên giá trị. */
    private String storehouseLabel(String value) {
        if (value.length() <= MAX_ID_DIGITS && value.chars().allMatch(Character::isDigit)) {
            String name = branchScope.warehouseName(Long.valueOf(value));
            return name != null ? name : value;
        }
        return value;
    }

    /**
     * QĐ kiểm kê của nhánh: chính {@code decision} hoặc QĐ cấp trên của nó — QĐ xử lý chênh lệch là con của QĐ này.
     * Rỗng = không phải nhánh kiểm kê (BB kiểm kê lẫn vào luồng khác không chặn Kết thúc).
     */
    private List<Long> inspectionRoots(DocHeader decision) {
        List<Long> roots = new ArrayList<>(List.of(decision.getDocHeaderId()));
        basisLinks.parentIds(decision.getDocHeaderId()).stream().map(replacement::effectiveId).forEach(roots::add);
        // Loại quyết định nằm trong DOC_ATTR của chính QĐ — attrsOf chỉ gồm khoá Bắt đầu / Kết thúc
        return roots.stream()
                .filter(id -> headerById(id).map(workflow::getAttrs)
                        .map(stocktakeRules::isInspectionDecision).orElse(false))
                .toList();
    }

    /**
     * Nhánh của {@code decision} đã Kết thúc nhập hàng: QĐ (bản đang hiệu lực) Hoàn thành, hoặc một Chi cục trong
     * {@code branches} đã Kết thúc trên QĐ sinh nhánh — điều kiện lập chứng từ lập sau mốc Kết thúc (Báo cáo kết quả).
     */
    public boolean finishedFor(DocHeader decision, Set<Long> branches) {
        return finishMark(decision).covers(branches);
    }

    /**
     * Mốc Kết thúc của {@code decision} (bản đang hiệu lực) — đọc một lần rồi so với Chi cục của nhiều chứng từ (cờ khoá Hủy
     * của cả trang danh sách). Hoàn thành ⇒ phủ mọi Chi cục.
     */
    public FinishMark finishMark(DocHeader decision) {
        DocHeader current = replacement.effective(decision);
        if (COMPLETED.equals(statusOf(current))) {
            return FinishMark.ALL;
        }
        return new FinishMark(false, Set.copyOf(finishedBranches(branchAttrs(current)).keySet()));
    }

    /** QĐ Hoàn thành ({@code completed}) hoặc tập id Chi cục (chuỗi) đã Kết thúc trên QĐ. */
    public record FinishMark(boolean completed, Set<String> branches) {
        static final FinishMark ALL = new FinishMark(true, Set.of());

        /** Không có mốc nào ⇒ khỏi tra Chi cục của chứng từ. */
        public boolean none() {
            return !completed && branches.isEmpty();
        }

        public boolean covers(Set<Long> own) {
            return completed || own.stream().anyMatch(b -> branches.contains(String.valueOf(b)));
        }
    }

    /** Chứng từ con còn hiệu lực của {@code id}; {@code branchId} khác null thì chỉ giữ chứng từ thuộc Chi cục đó. */
    private List<DocHeader> childrenOfBranch(Long id, Long branchId) {
        List<DocHeader> children = activeChildren(id);
        return branchId == null ? children
                : children.stream().filter(c -> branchScope.branchesOf(c).contains(branchId)).toList();
    }

    /** Chờ duyệt kể cả mã nhiều cấp (ChoDuyetKTV…) — khớp cách FE quy mã trạng thái ({@code normalizeDocStatus}). */
    private static boolean isPendingApproval(String approvalStatus) {
        return approvalStatus != null && approvalStatus.startsWith(AppConstants.ApprovalStatus.PENDING);
    }

    /** Mã loại chứng từ lập sau mốc Kết thúc, theo thứ tự cấu hình. */
    public List<String> finishExemptDocTypes() {
        return exec.list("finish-exempt-doc-types");
    }

    /** Loại chứng từ lập sau mốc Kết thúc — còn Chờ duyệt vẫn không chặn kết thúc; cây gửi cờ này cho FE. */
    public boolean isFinishExempt(String docTypeCode) {
        return docTypeCode != null && exec.list("finish-exempt-doc-types").stream()
                .map(String::trim)
                .anyMatch(code -> code.equalsIgnoreCase(docTypeCode.trim()));
    }

    /**
     * Bỏ khoá hệ thống khỏi attrs client gửi — mốc Kết thúc, Lý do nhập thiếu và Chi cục đã bắt đầu chỉ ghi qua API Kết
     * thúc / Bắt đầu thực hiện nhập hàng.
     */
    public Map<String, String> stripSystemAttrs(Map<String, String> attrs) {
        if (attrs == null || SYSTEM_ATTRS.stream().noneMatch(attrs::containsKey)) {
            return attrs;
        }
        Map<String, String> result = new LinkedHashMap<>(attrs);
        SYSTEM_ATTRS.forEach(result::remove);
        return result;
    }

    /**
     * Lý do chưa Bắt đầu được nhánh {@code branchUnitId} (0-thiet-ke-tong-quan.md §4.3.2): quy trình bắt buộc văn bản mở
     * nhánh mà Chi cục chưa có bản Đã duyệt đủ ba khoá (đúng Loại văn bản, căn cứ QĐ sinh nhánh, Đơn vị ban hành là Chi
     * cục). null = Bắt đầu được (chiều xuất, quy trình chưa khai hoặc miễn — kiểm kê, điều chuyển nội bộ).
     */
    public String startBlockedReason(DocHeader anchor, Long branchUnitId) {
        if (!AppConstants.Direction.IMPORT.equals(anchor.getDirection()) || branchUnitId == null) {
            return null;
        }
        String continued = continuedOnOlderReason(anchor, branchUnitId);
        if (continued != null || branchKinds.openingOptional(anchor.getProcessKey())) {
            return continued;
        }
        Set<String> kinds = branchKinds.opening(anchor.getProcessKey());
        if (kinds.isEmpty()) {
            return null;
        }
        String branchName = branchScope.warehouseName(branchUnitId);
        boolean opened = DataScopeContext.runUnscoped(() -> replacement.decisionChildren(anchor.getDocHeaderId())).stream()
                .filter(c -> AppConstants.ApprovalStatus.APPROVED.equals(c.getApprovalStatus()))
                .map(workflow::getAttrs)
                .anyMatch(a -> DocBranchKinds.hasKind(a, kinds) && branchKinds.issuedBy(a, branchUnitId, branchName));
        if (opened) {
            return null;
        }
        String branchLabel = branchName != null ? branchName : String.valueOf(branchUnitId);
        return messageHelper.getMessage("businessMinutes.execution.start.openingMissing", branchLabel,
                String.join(" / ", new TreeSet<>(kinds)));
    }

    /**
     * "Bắt đầu thực hiện nhập hàng" cho Chi cục {@code branchUnitId} trên QĐ sinh nhánh (0-thiet-ke-tong-quan.md:308):
     * ghi Chi cục vào khoá {@code EXEC_STARTED_BRANCHES}. Bấm lại Chi cục đã bắt đầu thì bỏ qua.
     *
     * @param branchIds Chi cục trong lưới của QĐ sinh nhánh — chỉ bắt đầu được Chi cục được giao
     */
    public void startBranch(DocHeader anchor, Long branchUnitId, Set<Long> branchIds) {
        if (!appliesTo(anchor.getDocTypeCode()) || !AppConstants.Direction.IMPORT.equals(anchor.getDirection())) {
            throw new ValidationException(messageHelper.getMessage(MSG_NOT_TRACKED,
                    anchor.getDocTypeCode()));
        }
        requireNotExpired(anchor);
        // Dòng Đi của lưới điều chuyển không mở nhánh nhập (chốt BA 1.10); loại văn bản không dựng cây ở quy trình này
        // (IMPORT_BRANCH_ROOT_LIMITED_KIND — Công văn nhập hàng ngoài KH · MTT, vòng 13 Q1) thì không có nhánh để bắt đầu
        if (branchUnitId == null || !branchIds.contains(branchUnitId)
                || branchKinds.rootBlocked(anchor.getProcessKey(), workflow.getAttrs(anchor)) || !DataScopeContext.runUnscoped(
                () -> branchScope.branchGridIds(workflow.getGridAttrs(anchor.getDocHeaderId()))).contains(branchUnitId)) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.execution.start.invalidBranch"));
        }
        if (COMPLETED.equals(statusOf(anchor))) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.execution.start.completed"));
        }
        DocAttr current = docAttrRepository.findByDocHeaderIdAndFieldKey(anchor.getDocHeaderId(), STARTED_BRANCHES_ATTR);
        String stored = current == null ? null : current.getValue();
        Set<String> ids = new LinkedHashSet<>();
        if (stored != null && !stored.isBlank()) {
            Arrays.stream(stored.split(",")).map(String::trim).filter(s -> !s.isEmpty()).forEach(ids::add);
        }
        if (!ids.add(String.valueOf(branchUnitId))) {
            return;
        }
        String blocked = startBlockedReason(anchor, branchUnitId);
        if (blocked != null) {
            throw new ValidationException(blocked);
        }
        docAttrService.upsertAttrs(anchor.getDocHeaderId(), Map.of(STARTED_BRANCHES_ATTR, String.join(",", ids)));
        log.info("Bắt đầu thực hiện nhập hàng: QĐ sinh nhánh docHeaderId={}, Chi cục={}", anchor.getDocHeaderId(),
                branchUnitId);
    }

    /**
     * Thay QĐ Cục (BA chốt vòng 7): Chi cục có trong bảng phân bổ của bản CŨ thì không mở nhánh mới dưới bản thay thế —
     * tiếp tục nhập trên nhánh của bản cũ. null = không vướng.
     */
    public String continuedOnOlderReason(DocHeader anchor, Long branchUnitId) {
        return DataScopeContext.runUnscoped(() -> replacement.olderVersionWithBranch(anchor.getDocHeaderId(), branchUnitId))
                .map(old -> messageHelper.getMessage("businessMinutes.execution.start.continuesOnOlder",
                        Objects.toString(branchScope.warehouseName(branchUnitId), String.valueOf(branchUnitId)),
                        Objects.toString(old.getDocNo(), "#" + old.getDocHeaderId())))
                .orElse(null);
    }

    /**
     * ⊕ "Bắt đầu thực hiện nhập hàng" của QĐ Chi cục tự phát sinh đứng gốc (QĐ điều chuyển nội bộ Chi cục, QĐ kiểm kê
     * định kỳ/đột xuất — 0-thiet-ke-tong-quan.md §4.3.2): chính QĐ là văn bản mở nhánh nên phải Đã duyệt; ghi Chi cục
     * {@code branchUnitId} vào {@code EXEC_STARTED_BRANCHES} của chính nó. Bấm lại thì bỏ qua.
     *
     * @param ownBranch Chi cục của QĐ (suy từ lưới / kho); null = không suy được
     */
    public void startSelfBranch(DocHeader head, Long branchUnitId, Long ownBranch) {
        if (!appliesTo(head.getDocTypeCode()) || !AppConstants.Direction.IMPORT.equals(head.getDirection())) {
            throw new ValidationException(messageHelper.getMessage(MSG_NOT_TRACKED, head.getDocTypeCode()));
        }
        requireNotExpired(head);
        if (branchUnitId == null || !branchUnitId.equals(ownBranch)) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.execution.start.invalidBranch"));
        }
        if (COMPLETED.equals(statusOf(head))) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.execution.start.completed"));
        }
        String blocked = selfStartBlockedReason(head, branchUnitId);
        if (blocked != null) {
            throw new ValidationException(blocked);
        }
        Set<Long> started = startedBranchIds(ownAttrs(head.getDocHeaderId()));
        if (!started.add(branchUnitId)) {
            return;
        }
        docAttrService.upsertAttrs(head.getDocHeaderId(), Map.of(STARTED_BRANCHES_ATTR,
                String.join(",", started.stream().map(String::valueOf).toList())));
        log.info("Bắt đầu thực hiện nhập hàng: QĐ tự phát sinh docHeaderId={}, Chi cục={}", head.getDocHeaderId(),
                branchUnitId);
    }

    /** QĐ tự phát sinh chưa Đã duyệt thì chưa Bắt đầu được — nó chính là văn bản mở nhánh. null = Bắt đầu được. */
    public String selfStartBlockedReason(DocHeader head) {
        return selfStartBlockedReason(head, null);
    }

    /**
     * Như {@link #selfStartBlockedReason(DocHeader)}, thêm: quy trình khai văn bản mở nhánh KHÁC loại của QĐ gốc
     * (AP_DOMAIN {@code IMPORT_BRANCH_OPENING_KIND}, vd VT ĐCNB trong 1 Chi cục: QĐ giao nhiệm vụ căn cứ QĐ ĐCNB Chi cục —
     * BA chốt vòng 8 Q2, vòng 9 Q2) thì nhánh cần thêm văn bản mở nhánh Đã duyệt căn cứ QĐ gốc, Đơn vị ban hành là Chi cục
     * {@code branchUnitId} (null = không xét Đơn vị ban hành). Quy trình miễn văn bản mở nhánh thì không xét thêm.
     */
    public String selfStartBlockedReason(DocHeader head, Long branchUnitId) {
        if (!AppConstants.ApprovalStatus.APPROVED.equals(head.getApprovalStatus())) {
            return messageHelper.getMessage("businessMinutes.execution.start.selfNotApproved",
                    Objects.toString(head.getDocNo(), "#" + head.getDocHeaderId()));
        }
        Set<String> kinds = branchKinds.opening(head.getProcessKey());
        if (kinds.isEmpty() || branchKinds.openingOptional(head.getProcessKey())
                || DocBranchKinds.hasKind(workflow.getAttrs(head), kinds)) {
            return null;
        }
        String branchName = branchUnitId == null ? null : branchScope.warehouseName(branchUnitId);
        boolean opened = DataScopeContext.runUnscoped(() -> replacement.decisionChildren(head.getDocHeaderId())).stream()
                .filter(c -> AppConstants.ApprovalStatus.APPROVED.equals(c.getApprovalStatus()))
                .map(workflow::getAttrs)
                .anyMatch(a -> DocBranchKinds.hasKind(a, kinds)
                        && (branchUnitId == null || branchKinds.issuedBy(a, branchUnitId, branchName)));
        if (opened) {
            return null;
        }
        String branchLabel = branchName != null ? branchName
                : Objects.toString(head.getDocNo(), "#" + head.getDocHeaderId());
        return messageHelper.getMessage("businessMinutes.execution.start.openingMissing", branchLabel,
                String.join(" / ", new TreeSet<>(kinds)));
    }

    /** Vòng 8 Q1: Chi cục trong bảng phân bổ QĐ Cục (chỉ là căn cứ) chưa ra QĐ của Chi cục — chưa Bắt đầu được. */
    public String ownDecisionMissingReason(Long branchUnitId) {
        return messageHelper.getMessage("businessMinutes.execution.start.ownDecisionMissing",
                Objects.toString(branchScope.warehouseName(branchUnitId), String.valueOf(branchUnitId)));
    }

    /**
     * Xuất hàng: "+" ở QĐ cấp Chi cục mở bộ hồ sơ của nhánh (quyet-dinh-xuat-giao-nhiem-vu.md:71) — ghi khoá
     * {@code EXEC_DOCS_OPENED} trên chính QĐ đó. Không đổi Trạng thái thực hiện: phải lưu ít nhất một chứng từ trong
     * nhánh mới Đang thực hiện (§6.1). Bấm lại thì bỏ qua.
     */
    public void openExportBranch(DocHeader head) {
        if (!appliesTo(head.getDocTypeCode()) || !AppConstants.Direction.EXPORT.equals(head.getDirection())) {
            throw new ValidationException(messageHelper.getMessage(MSG_NOT_TRACKED, head.getDocTypeCode()));
        }
        if (COMPLETED.equals(statusOf(head))) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.execution.start.exportCompleted"));
        }
        DocAttr current = docAttrRepository.findByDocHeaderIdAndFieldKey(head.getDocHeaderId(), DOCS_OPENED_ATTR);
        if (current != null && !ValidationUtils.isBlank(current.getValue())) {
            return;
        }
        docAttrService.upsertAttrs(head.getDocHeaderId(), Map.of(DOCS_OPENED_ATTR, Boolean.TRUE.toString()));
        log.info("Mở bộ hồ sơ xuất hàng: QĐ Chi cục docHeaderId={}", head.getDocHeaderId());
    }

    /** QĐ xuất cấp Chi cục đã bấm "+" mở bộ hồ sơ (khoá {@code EXEC_DOCS_OPENED}). */
    public static boolean docsOpened(Map<String, String> attrs) {
        return attrs != null && !ValidationUtils.isBlank(attrs.get(DOCS_OPENED_ATTR));
    }

    private String compute(DocHeader header, Map<Long, String> memo) {
        Run run = RUN.get();
        if (run != null && run.memo != memo) {
            run = null;
        }
        Long id = header.getDocHeaderId();
        if (memo.containsKey(id)) {
            if (run != null) {
                if (run.onStack.contains(id)) {
                    // Đọc giá trị tạm (liên kết vòng): kết quả lần này phụ thuộc điểm vào — không ghi đệm lượt
                    run.unsafe = true;
                    run.reachStack.peek().add(id);
                } else {
                    run.reachStack.peek().addAll(run.reach.getOrDefault(id, Set.of(id)));
                }
            }
            return memo.get(id);
        }
        if (run != null) {
            SharedStatus known = run.shared.get(id);
            if (known != null) {
                // Dùng lại kết quả sạch của lượt: tính mới sẽ duyệt đúng tập reach — giữ trần MAX_NODES như tính mới
                run.visited.addAll(known.reach());
                if (run.visited.size() > MAX_NODES) {
                    throw new ReachLimit();
                }
                run.reachStack.peek().addAll(known.reach());
                return known.status();
            }
            run.onStack.add(id);
            run.visited.add(id);
            Set<Long> own = new HashSet<>();
            own.add(id);
            run.reachStack.push(own);
        }
        // Đặt tạm trước khi đệ quy: liên kết vòng A ↔ B không lặp vô hạn
        memo.put(id, NOT_STARTED);
        String status;
        DocHeader current = replacement.isSuperseded(header) ? replacement.effective(header) : header;
        if (current != header) {
            // Bản cũ giữ Đã duyệt khi bị thay thế (QĐ xuất, BR9c): trạng thái là của bản mới — cùng một nhánh
            status = compute(current, memo);
        } else if (run != null ? run.visited.size() > MAX_NODES : memo.size() > MAX_NODES) {
            if (run != null) {
                // Tính mới cũng chạm trần ở đây: kết quả phụ thuộc thứ tự duyệt — tính lại riêng như cũ
                throw new ReachLimit();
            }
            log.warn("Chuỗi liên kết Quyết định quá lớn tại docHeaderId={}, dừng tính trạng thái con", id);
            status = NOT_STARTED;
        } else if (finishedMark(header)) {
            status = COMPLETED;
        } else {
            status = computeOpen(header, memo);
        }
        memo.put(id, status);
        if (run != null) {
            run.onStack.remove(id);
            Set<Long> own = run.reachStack.pop();
            run.reach.put(id, own);
            run.reachStack.peek().addAll(own);
        }
        return status;
    }

    /**
     * QĐ chưa Kết thúc (0-thiet-ke-tong-quan.md §4.3.1): Hoàn thành khi mọi QĐ con / mọi Chi cục của lưới đã Kết thúc;
     * Đang thực hiện khi đã có chứng từ con, có Chi cục đã "Bắt đầu thực hiện", hoặc là QĐ Chi cục của nhánh đã bắt đầu.
     * Chiều xuất tính riêng — xem {@link #exportStarted}. QĐ con đã bị thay thế (giữ Đã duyệt) không tính — bản mới đại
     * diện nhánh. QĐ cấp trên chiều xuất chưa có QĐ Chi cục nào gắn vào (kể cả qua tầng giữa) ⇒ {@code null}: không có
     * trạng thái thực hiện (quyet-dinh-xuat-giao-nhiem-vu.md §6.2, 28/10/2026).
     */
    private String computeOpen(DocHeader header, Map<Long, String> memo) {
        Long id = header.getDocHeaderId();
        List<DocHeader> children = activeChildren(id).stream().filter(c -> !replacement.isSuperseded(c)).toList();
        List<DocHeader> childDecisions = children.stream()
                .filter(c -> appliesTo(c.getDocTypeCode()))
                .filter(c -> compute(c, memo) != null)
                .toList();
        if (childDecisions.isEmpty() && children.stream().allMatch(c -> appliesTo(c.getDocTypeCode()))
                && isUpperExportDecision(header)) {
            return null;
        }
        // Xuất: chỉ xét QĐ Chi cục ĐÃ GẮN — Chi cục có trong phụ lục mà không ra QĐ không tính (QĐ xuất §6.2, 28/10/2026)
        if (!childDecisions.isEmpty()
                && childDecisions.stream().allMatch(c -> COMPLETED.equals(compute(c, memo)))) {
            return COMPLETED;
        }
        Map<String, String> attrs = attrsOf(id);
        if (allBranchesFinished(id, attrs, childDecisions, memo)) {
            return COMPLETED;
        }
        BranchMark mark = branchMarkFromAncestors(id);
        if (mark == BranchMark.FINISHED) {
            return COMPLETED;
        }
        boolean started = AppConstants.Direction.EXPORT.equals(header.getDirection())
                ? exportStarted(children, memo)
                : importStarted(attrs, children, mark, memo);
        return started ? IN_PROGRESS : NOT_STARTED;
    }

    /**
     * Nhập (0-thiet-ke-tong-quan.md §4.3.1): Đang thực hiện chỉ khi có nhánh đã bấm ⊕ "Bắt đầu thực hiện" — Chi cục trong
     * {@code EXEC_STARTED_BRANCHES} của chính QĐ (QĐ sinh nhánh / QĐ tự phát sinh), nhánh của QĐ đã bắt đầu trên QĐ cấp
     * trên, hoặc một QĐ con đã Đang thực hiện / Hoàn thành (cuộn lên Bộ / Nhà nước). QĐ con chỉ mới lập (kể cả Dự thảo)
     * hay văn bản mở nhánh đã duyệt KHÔNG đủ. Dữ liệu cũ: chứng từ lập trước {@link #legacyStartBefore()}.
     */
    private boolean importStarted(Map<String, String> attrs, List<DocHeader> children, BranchMark mark,
                                  Map<Long, String> memo) {
        if (!startedBranchIds(attrs).isEmpty() || mark == BranchMark.STARTED) {
            return true;
        }
        return children.stream().anyMatch(c -> appliesTo(c.getDocTypeCode())
                ? !NOT_STARTED.equals(compute(c, memo)) : legacyStarted(c));
    }

    /**
     * Xuất hàng (quyet-dinh-xuat-giao-nhiem-vu.md §6.1–6.2) — xét theo nhánh của chính QĐ: đã lưu ít nhất một chứng từ
     * trong nhánh, hoặc có QĐ con đang chạy / đã xong. QĐ con chưa chạy và việc mở bộ hồ sơ ("+") không tính.
     */
    private boolean exportStarted(List<DocHeader> children, Map<Long, String> memo) {
        return children.stream().anyMatch(c -> {
            if (!appliesTo(c.getDocTypeCode())) {
                return true;
            }
            String status = compute(c, memo);
            return status != null && !NOT_STARTED.equals(status);
        });
    }

    /** QĐ sinh nhánh: mọi Chi cục trong lưới đã Kết thúc — ghi ở QĐ này (nhánh không có QĐ Chi cục) hoặc ở QĐ con. */
    private boolean allBranchesFinished(Long id, Map<String, String> attrs, List<DocHeader> childDecisions,
                                        Map<Long, String> memo) {
        Map<String, BranchFinish> finished = finishedBranches(attrs);
        if (finished.isEmpty()) {
            return false;
        }
        Set<Long> branchIds = branchScope.branchGridIds(workflow.getGridAttrs(id));
        return !branchIds.isEmpty() && branchIds.stream().allMatch(b -> finished.containsKey(String.valueOf(b))
                || childDecisions.stream().anyMatch(c -> branchScope.branchesOf(c).contains(b)
                && COMPLETED.equals(compute(c, memo))));
    }

    /**
     * QĐ Chi cục lập ở Quản lý văn bản rồi gắn dưới QĐ sinh nhánh (kể cả QĐ nhập kho dưới QĐ giao nhiệm vụ): trạng thái
     * theo nhánh của nó trên tầng QĐ cấp trên GẦN NHẤT có dấu Bắt đầu / Kết thúc — nhánh đã Bắt đầu ⇒ Đang thực hiện,
     * đã Kết thúc ⇒ Hoàn thành.
     */
    private BranchMark branchMarkFromAncestors(Long id) {
        Set<Long> visited = new HashSet<>(Set.of(id));
        List<Long> level = basisLinks.parentIds(id);
        OwnBranches own = new OwnBranches(id);
        for (int depth = 0; depth < MAX_DEPTH && !level.isEmpty(); depth++) {
            LevelMark scan = markOfLevel(level, visited, own);
            if (scan.marked()) {
                return scan.mark();
            }
            level = scan.next();
        }
        return BranchMark.NONE;
    }

    /** Dấu của một tầng QĐ cấp trên; {@code next} là tầng cha kế tiếp. */
    private record LevelMark(BranchMark mark, boolean marked, List<Long> next) {
    }

    /** Chi cục của chính chứng từ — chỉ đọc khi có QĐ cấp trên mang dấu. */
    private final class OwnBranches {
        private final Long id;
        private Set<Long> branches;

        private OwnBranches(Long id) {
            this.id = id;
        }

        private Set<Long> get() {
            if (branches == null) {
                branches = headerById(id).map(branchScope::branchesOf).orElse(Set.of());
            }
            return branches;
        }
    }

    private LevelMark markOfLevel(List<Long> level, Set<Long> visited, OwnBranches own) {
        BranchMark mark = BranchMark.NONE;
        boolean marked = false;
        List<Long> next = new ArrayList<>();
        for (Long parentId : level.stream().filter(visited::add).toList()) {
            next.addAll(basisLinks.parentIds(parentId));
            Optional<BranchMark> parentMark = markOfParent(parentId, own);
            if (parentMark.isPresent()) {
                marked = true;
                if (parentMark.get() == BranchMark.FINISHED) {
                    return new LevelMark(BranchMark.FINISHED, true, next);
                }
                if (parentMark.get() == BranchMark.STARTED) {
                    mark = BranchMark.STARTED;
                }
            }
        }
        return new LevelMark(mark, marked, next);
    }

    /** Dấu của nhánh chính chứng từ trên một QĐ cấp trên; rỗng nếu QĐ đó chưa có dấu Bắt đầu / Kết thúc nào. */
    private Optional<BranchMark> markOfParent(Long parentId, OwnBranches own) {
        // QĐ cấp trên đã bị thay thế: Bắt đầu / Kết thúc ghi trên bản thay thế (attrs gộp cả bản cũ)
        Map<String, String> parentAttrs = attrsOf(replacement.effectiveId(parentId));
        Set<Long> started = startedBranchIds(parentAttrs);
        Map<String, BranchFinish> finished = finishedBranches(parentAttrs);
        if (started.isEmpty() && finished.isEmpty()) {
            return Optional.empty();
        }
        Set<Long> mine = own.get();
        if (mine.stream().anyMatch(b -> finished.containsKey(String.valueOf(b)))) {
            return Optional.of(BranchMark.FINISHED);
        }
        return Optional.of(mine.stream().anyMatch(started::contains) ? BranchMark.STARTED : BranchMark.NONE);
    }

    /** Khoá Bắt đầu / Kết thúc theo Chi cục của QĐ sinh nhánh, gộp cả các bản nó thay thế — dùng chung cho cây và chỉ tiêu. */
    public Map<String, String> branchAttrs(DocHeader anchor) {
        return DataScopeContext.runUnscoped(() -> attrsOf(anchor.getDocHeaderId()));
    }

    /** Văn bản Hết hiệu lực (đã bị thay thế) không Bắt đầu / Kết thúc được — thao tác trên bản thay thế. */
    private void requireNotExpired(DocHeader header) {
        if (replacement.isRetired(header)) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.execution.expired",
                    Objects.toString(header.getDocNo(), "#" + header.getDocHeaderId())));
        }
    }

    /**
     * Kết thúc nhánh trên QĐ sinh nhánh Hết hiệu lực chỉ khi Chi cục đã bị bỏ khỏi lưới bản thay thế — Chi cục đó vẫn
     * thuộc bản cũ (chốt BA 1.3); Chi cục còn trong lưới mới thì Kết thúc trên bản thay thế.
     */
    private void requireBranchNotMoved(DocHeader anchor, Long branchUnitId) {
        if (!replacement.isExpired(anchor)) {
            return;
        }
        DocHeader successor = replacement.effective(anchor);
        Set<Long> grid = successor.getDocHeaderId().equals(anchor.getDocHeaderId()) ? Set.of()
                : branchScope.branchGridIds(workflow.getGridAttrs(successor.getDocHeaderId()));
        if (successor.getDocHeaderId().equals(anchor.getDocHeaderId()) || grid.contains(branchUnitId)) {
            requireNotExpired(anchor);
        }
    }

    /** Khoá của {@code id} gộp với các bản nó thay thế: Chi cục đã Bắt đầu (hợp) và đã Kết thúc (bản mới đè bản cũ). */
    private Map<String, String> attrsOf(Long id) {
        List<DocHeader> older = replacement.predecessors(id);
        if (older.isEmpty()) {
            return ownAttrs(id);
        }
        Set<Long> started = new LinkedHashSet<>();
        Map<String, BranchFinish> finished = new LinkedHashMap<>();
        for (Long versionId : versionIds(older, id)) {
            Map<String, String> own = ownAttrs(versionId);
            started.addAll(startedBranchIds(own));
            finished.putAll(finishedBranches(own));
        }
        Map<String, String> merged = new HashMap<>();
        if (!started.isEmpty()) {
            merged.put(STARTED_BRANCHES_ATTR, String.join(",", started.stream().map(String::valueOf).toList()));
        }
        if (!finished.isEmpty()) {
            try {
                merged.put(FINISHED_BRANCHES_ATTR, objectMapper.writeValueAsString(finished));
            } catch (JsonProcessingException e) {
                throw new IllegalStateException("Không gộp được Chi cục đã Kết thúc", e);
            }
        }
        return merged;
    }

    private static List<Long> versionIds(List<DocHeader> older, Long id) {
        List<Long> ids = new ArrayList<>(older.stream().map(DocHeader::getDocHeaderId).toList());
        ids.add(id);
        return ids;
    }

    private Map<String, String> ownAttrs(Long id) {
        Map<String, String> attrs = new HashMap<>();
        for (String key : List.of(STARTED_BRANCHES_ATTR, FINISHED_BRANCHES_ATTR)) {
            String value = attrValue(id, key);
            if (value != null) {
                attrs.put(key, value);
            }
        }
        return attrs;
    }

    /** Id Chi cục trong khoá {@code EXEC_STARTED_BRANCHES} (cách nhau dấu phẩy); giá trị lạ bỏ qua. */
    public static Set<Long> startedBranchIds(Map<String, String> attrs) {
        String value = attrs == null ? null : attrs.get(STARTED_BRANCHES_ATTR);
        Set<Long> ids = new LinkedHashSet<>();
        if (value == null || value.isBlank()) {
            return ids;
        }
        for (String part : value.split(",")) {
            String s = part.trim();
            if (!s.isEmpty() && s.length() <= MAX_ID_DIGITS && s.chars().allMatch(Character::isDigit)) {
                ids.add(Long.valueOf(s));
            }
        }
        return ids;
    }

    /** Chi cục đã Kết thúc trên QĐ sinh nhánh (khoá {@code EXEC_FINISHED_BRANCHES}); JSON hỏng thì coi như chưa có. */
    public Map<String, BranchFinish> finishedBranches(Map<String, String> attrs) {
        String value = attrs == null ? null : attrs.get(FINISHED_BRANCHES_ATTR);
        if (value == null || value.isBlank()) {
            return new LinkedHashMap<>();
        }
        try {
            Map<String, BranchFinish> parsed = objectMapper.readValue(value, FINISHED_BRANCHES_TYPE);
            return parsed == null ? new LinkedHashMap<>() : new LinkedHashMap<>(parsed);
        } catch (JsonProcessingException e) {
            log.warn("Khoá {} không đọc được, bỏ qua: {}", FINISHED_BRANCHES_ATTR, e.getOriginalMessage());
            return new LinkedHashMap<>();
        }
    }

    /**
     * Kết thúc nhập hàng của Chi cục {@code branchUnitId} trên QĐ sinh nhánh khi nhánh chưa có QĐ Chi cục (QĐ lập ở
     * Quản lý văn bản — có thể chưa có): nhánh phải đã Bắt đầu và không còn chứng từ Chờ duyệt.
     *
     * @param branchIds Chi cục trong lưới của QĐ sinh nhánh
     */
    public void requireBranchFinishable(DocHeader anchor, Long branchUnitId, Set<Long> branchIds) {
        if (!appliesTo(anchor.getDocTypeCode()) || !AppConstants.Direction.IMPORT.equals(anchor.getDirection())) {
            throw new ValidationException(messageHelper.getMessage(MSG_NOT_TRACKED,
                    anchor.getDocTypeCode()));
        }
        requireBranchNotMoved(anchor, branchUnitId);
        if (branchUnitId == null || !branchIds.contains(branchUnitId)) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.execution.start.invalidBranch"));
        }
        String continued = continuedOnOlderReason(anchor, branchUnitId);
        if (continued != null) {
            throw new ValidationException(continued);
        }
        Map<String, String> attrs = attrsOf(anchor.getDocHeaderId());
        if (finishedBranches(attrs).containsKey(String.valueOf(branchUnitId)) || COMPLETED.equals(statusOf(anchor))) {
            throw new ValidationException(messageHelper.getMessage(MSG_FINISH_INVALID,
                    label(COMPLETED)));
        }
        if (!startedBranchIds(attrs).contains(branchUnitId)) {
            throw new ValidationException(messageHelper.getMessage(MSG_FINISH_INVALID,
                    label(NOT_STARTED)));
        }
        List<String> pending = DataScopeContext.runUnscoped(
                () -> pendingDocNos(anchor.getDocHeaderId(), branchUnitId));
        if (!pending.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.execution.finish.pendingDocs",
                    String.valueOf(pending.size()), String.join(", ", pending)));
        }
        requireNoOpenDocs(anchor, branchUnitId);
        requireStocktakeResolved(anchor, branchUnitId);
        requireVoucherSummaries(anchor, branchUnitId);
    }

    /** Ghi Chi cục đã Kết thúc (kèm Lý do không nhập đủ, nếu có) vào QĐ sinh nhánh — gọi sau {@link #requireBranchFinishable}. */
    public void finishBranch(DocHeader anchor, Long branchUnitId, String shortfallReason) {
        Map<String, BranchFinish> finished = finishedBranches(attrsOf(anchor.getDocHeaderId()));
        String at = LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        finished.put(String.valueOf(branchUnitId), new BranchFinish(at, shortfallReason));
        try {
            docAttrService.upsertAttrs(anchor.getDocHeaderId(),
                    Map.of(FINISHED_BRANCHES_ATTR, objectMapper.writeValueAsString(finished)));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Không ghi được Chi cục đã Kết thúc", e);
        }
        log.info("Kết thúc nhập hàng của Chi cục: QĐ sinh nhánh docHeaderId={}, Chi cục={}", anchor.getDocHeaderId(),
                branchUnitId);
    }

    /**
     * Mốc Kết thúc của {@code header}. Xuất: chỉ mốc của chính nó — Kết thúc nằm ở nhánh Chi cục, QĐ con không thừa hưởng
     * mốc của QĐ cấp trên (quyet-dinh-xuat-giao-nhiem-vu.md §6.2). Nhập giữ cách cũ: kể cả mốc của QĐ cấp trên.
     */
    private boolean finishedMark(DocHeader header) {
        if (AppConstants.Direction.EXPORT.equals(header.getDirection())) {
            return !ValidationUtils.isBlank(attrValue(header.getDocHeaderId(), FINISHED_AT_ATTR));
        }
        return finishedSelfOrAncestor(header.getDocHeaderId());
    }

    /** Chính nó hoặc một Quyết định cấp trên (đi ngược liên kết DECISION / Số văn bản căn cứ) đã Kết thúc nhập hàng. */
    private boolean finishedSelfOrAncestor(Long id) {
        Set<Long> visited = new HashSet<>();
        Deque<Long> queue = new ArrayDeque<>(List.of(id));
        while (!queue.isEmpty() && visited.size() < MAX_NODES) {
            Long current = queue.poll();
            if (!visited.add(current)) {
                continue;
            }
            if (!ValidationUtils.isBlank(attrValue(current, FINISHED_AT_ATTR))) {
                return true;
            }
            for (Long parentId : basisLinks.parentIds(current)) {
                if (existsActive(parentId)) {
                    queue.add(parentId);
                    queue.add(replacement.effectiveId(parentId));
                }
            }
        }
        return false;
    }

    /** Chứng từ còn hiệu lực liên kết vai DECISION tới {@code id} hoặc tới các bản {@code id} thay thế. */
    private List<DocHeader> activeChildren(Long id) {
        return replacement.decisionChildren(id);
    }
}
