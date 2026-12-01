package com.fis.configengine.service.impl;

import com.business.common.service.support.DocExecutionConfig;

import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.dto.DocDecisionTreeDto;
import com.fis.configengine.entity.DocCrossRef;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocCrossRefRepository;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.repository.WarehouseRepository;
import com.fis.datapermission.context.DataScopeContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import static com.fis.configengine.constants.AppConstants.ExecutionStatus.COMPLETED;
import static com.fis.configengine.constants.AppConstants.ExecutionStatus.DECISION_LINK_TYPE;

/**
 * Dựng cây Quyết định của chế độ Tiến trình từ liên kết DOC_CROSS_REF vai DECISION:
 * chuỗi cấp trên (đi ngược cha) → Quyết định sinh nhánh (lưới có cột Chi cục) → các nhánh Chi cục.
 *
 * <p>Mô hình thứ hai (Quyết định xuất hàng, bật bằng {@code DOC_EXECUTION_CONFIG.branch-level-field/values}): <b>chính Quyết định
 * cấp Chi cục là một nhánh</b>, không cần lưới Chi cục; Quyết định cấp trên đứng một mình và chứng từ gắn thẳng vào
 * Quyết định Chi cục. Chỉ dùng khi có Quyết định trong chuỗi mang trường cấp; còn lại (chiều nhập) giữ mô hình lưới.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocDecisionTreeService {

    /**
     * Chuỗi thật tối đa Nhà nước → Bộ → Cục → Chi cục → nhập kho; chặn liên kết vòng.
     */
    private static final int MAX_DEPTH = 10;

    /**
     * Khoá "Loại quyết định" của QĐ nhập — so với {@code anchor-doc-kinds} / {@code self-branch-kinds}.
     */
    private static final String DECISION_KIND_FIELD = "DECISION_KIND";

    /** Số hợp đồng trên chứng từ của nhánh. */
    private static final String CONTRACT_NO = "CONTRACT_NO";

    /** Khoá điều kiện BPMN: có nhà kho (BB đã duyệt đủ) có chênh lệch — node BC kiểm kê đề xuất xử lý. */
    static final String STOREHOUSE_DIFF = "STOCKTAKE_STOREHOUSE_DIFFERENCE";
    /** Khoá điều kiện BPMN: có nhà kho (BB đã duyệt đủ) không chênh lệch — node BC kiểm kê không chênh lệch. */
    static final String STOREHOUSE_NO_DIFF = "STOCKTAKE_STOREHOUSE_NO_DIFFERENCE";


    private final DocHeaderRepository docHeaderRepository;
    private final DocExecutionConfig exec;
    private final DocCrossRefRepository docCrossRefRepository;
    private final WarehouseRepository warehouseRepository;
    private final DocWorkflowSupport workflow;
    private final DocExecutionStatusService executionStatus;
    private final DocBranchScope branchScope;
    private final DocReplacementResolver replacement;
    private final DocBasisLinks basisLinks;
    private final DocBranchKinds branchKinds;
    private final DocStocktakeRules stocktakeRules;
    private final DocSerialProgress serialProgress;

    /** Đệm đọc theo lượt; null khi dựng tay trong test = đọc thẳng như cũ. */
    private DocReadCache readCache;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setReadCache(DocReadCache readCache) {
        this.readCache = readCache;
    }

    /** Một lần dựng cây = một lượt đệm đọc (không ghi gì trong lượt) — xem {@link DocReadCache}. */
    private <T> T inPass(java.util.function.Supplier<T> action) {
        return readCache == null ? action.get() : readCache.within(action);
    }

    private Optional<DocHeader> activeById(Long id) {
        return readCache == null ? docHeaderRepository.findActiveById(id)
                : readCache.findActiveById(id, () -> docHeaderRepository.findActiveById(id));
    }

    private Optional<DocHeader> headerById(Long id) {
        return readCache == null ? docHeaderRepository.findById(id)
                : readCache.findById(id, () -> docHeaderRepository.findById(id));
    }

    /**
     * Khoá trường "Cấp thực hiện" của Quyết định xuất; trống = chưa bật mô hình Quyết định Chi cục tự sinh nhánh.
     */
    private String branchLevelField() {
        return exec.text("branch-level-field");
    }

    /**
     * Giá trị của {@link #branchLevelField()} là cấp Chi cục (cách nhau dấu phẩy, không phân biệt hoa thường).
     */
    private String branchLevelValues() {
        return exec.text("branch-level-values");
    }

    /**
     * Loại QĐ sinh nhánh (DECISION_KIND, chiều nhập) mà chứng từ gắn thẳng vào nó được xếp vào nhánh theo Chi cục của kho.
     */
    private String anchorDocKinds() {
        return exec.text("anchor-doc-kinds");
    }

    /**
     * Loại QĐ Chi cục tự phát sinh (DECISION_KIND, chiều nhập): đứng gốc thì chính nó là một nhánh.
     */
    private String selfBranchKinds() {
        return exec.text("self-branch-kinds");
    }

    /**
     * Loại QĐ cấp Cục chỉ là căn cứ cấp trên (vd QĐ kiểm kê từ Cục): KHÔNG sinh nhánh từ bảng Chi cục; nhánh = QĐ tự phát
     * sinh của Chi cục căn cứ vào nó (0-thiet-ke-tong-quan.md §3.2, §3.5.2 Nhánh 2, §4.3.2).
     */
    private String basisOnlyKinds() {
        return exec.text("basis-only-kinds");
    }

    /**
     * Thuộc tính và lưới của từng chứng từ, đọc đúng MỘT lần trong một lượt dựng cây — {@code levelOf}, {@code node},
     * {@code branchOf}… cùng cần chúng nhiều lần. Service là singleton nên bộ nhớ đệm gắn theo lượt, không theo bean.
     */
    private final class Reads {
        private final Map<Long, Map<String, String>> attrs = new HashMap<>();
        private final Map<Long, Map<String, List<Map<String, String>>>> grids = new HashMap<>();
        private final DocApprovalStatusCatalog.Catalog catalog = replacement.catalog();
        /** Chứng từ dữ liệu cũ (lập trước mốc {@code DOC_EXECUTION_CONFIG.legacy-start-before}) — làm nhánh coi như đã Bắt đầu. */
        private final Set<Long> legacyDocs = new HashSet<>();

        Map<String, String> attrsOf(DocHeader h) {
            if (!attrs.containsKey(h.getDocHeaderId())) {
                attrs.put(h.getDocHeaderId(), workflow.getAttrs(h));
            }
            return attrs.get(h.getDocHeaderId());
        }

        Map<String, List<Map<String, String>>> gridsOf(DocHeader h) {
            if (!grids.containsKey(h.getDocHeaderId())) {
                grids.put(h.getDocHeaderId(), workflow.getGridAttrs(h.getDocHeaderId()));
            }
            return grids.get(h.getDocHeaderId());
        }
    }

    /**
     * {@code opened} là Quyết định hoặc chứng từ của nhánh — cả hai đều đi ngược liên kết DECISION tới cùng một cây.
     */
    public DocDecisionTreeDto build(DocHeader opened) {
        return inPass(() -> buildInPass(opened));
    }

    private DocDecisionTreeDto buildInPass(DocHeader opened) {
        Reads reads = new Reads();
        // Chuỗi cấp trên đọc bỏ phạm vi quyền: Chi cục phải thấy Quyết định cấp trên mà mình thực hiện theo
        List<DocHeader> downward = new ArrayList<>(DataScopeContext.runUnscoped(() -> pathToRoot(opened)));
        Collections.reverse(downward);
        DocDecisionTreeDto built = buildDownward(downward, reads);
        built.setRootDocHeaderId(downward.get(0).getDocHeaderId());
        return built;
    }

    /** {@code <mô hình>:<id chứng từ>,…} — khoá đệm cây cho FE ({@link DocDecisionTreeDto#getTreeKey()}). */
    private static String treeKey(String model, List<DocHeader> docs) {
        return model + ":" + String.join(",", docs.stream().map(h -> String.valueOf(h.getDocHeaderId())).toList());
    }

    private DocDecisionTreeDto buildDownward(List<DocHeader> downward, Reads reads) {
        if (usesBranchLevelModel(downward, reads)) {
            return withBranchConditions(buildByBranchLevel(downward, reads), reads);
        }

        // Quyết định sinh nhánh = Quyết định cao nhất có cột Chi cục trong lưới (QĐ của nhánh cũng có thể mang Chi cục)
        int anchorIndex = -1;
        List<Long> branchIds = List.of();
        for (int i = 0; i < downward.size() && anchorIndex < 0; i++) {
            List<Long> ids = spawnsNoBranches(downward.get(i), reads) ? List.of() : branchIdsOf(downward.get(i), reads);
            if (!ids.isEmpty()) {
                anchorIndex = i;
                branchIds = ids;
            }
        }

        Optional<DocDecisionTreeDto> self = anchorIndex < 0 ? selfBranchTree(downward, reads) : Optional.empty();
        if (self.isPresent()) {
            return withBranchConditions(self.get(), reads);
        }
        // Cây phụ thuộc chuỗi tới QĐ sinh nhánh; không có QĐ sinh nhánh thì cả chuỗi Quyết định tới chứng từ đang mở
        List<DocHeader> keyDocs = anchorIndex >= 0 ? downward.subList(0, anchorIndex + 1)
                : downward.stream().filter(h -> executionStatus.appliesTo(h.getDocTypeCode())).toList();
        String key = treeKey(anchorIndex >= 0 ? "GRID" : "CHAIN", keyDocs);

        // Chuỗi = gốc → Quyết định sinh nhánh; phần dưới (QĐ / chứng từ của nhánh) hiện trong nhánh. QĐ sinh nhánh đã
        // thay / bị thay: QĐ cũ KHÔNG hết hiệu lực, cũ và mới là các gốc ngang cấp, mỗi gốc nhánh riêng (BA chốt vòng 6–7)
        List<DocHeader> chainDocs = anchorIndex < 0 ? downward : downward.subList(0, anchorIndex + 1);
        DocDecisionTreeDto tree = DocDecisionTreeDto.builder()
                .chain(chainNodes(chainDocs, reads, anchorIndex >= 0))
                .build();
        if (anchorIndex >= 0) {
            DocHeader anchor = downward.get(anchorIndex);
            tree.setBranches(branches(anchor, branchIds, reads));
            tree.setPeerRoots(peerRoots(anchor, reads));
        }
        tree.setTreeKey(key);
        return withBranchConditions(tree, reads);
    }

    /** Loại chứng từ có Trạng thái thực hiện (Quyết định). */
    public boolean isDecision(DocHeader h) {
        return h != null && executionStatus.appliesTo(h.getDocTypeCode());
    }

    /**
     * Mã nhánh suy theo cây (chiều nhập): nhánh chứa {@code doc} (Quyết định của nhánh, văn bản phụ hoặc chứng từ) — cùng
     * luật dựng cây lúc đọc. Rỗng = {@code doc} không nằm trong nhánh nào (QĐ cấp trên, chứng từ chưa gắn QĐ) hoặc nhánh
     * chưa xác định Chi cục.
     */
    public Optional<String> branchKeyOf(DocHeader doc) {
        if (doc == null || doc.getDocHeaderId() == null || !AppConstants.Direction.IMPORT.equals(doc.getDirection())) {
            return Optional.empty();
        }
        DocDecisionTreeDto tree = build(doc);
        Long id = doc.getDocHeaderId();
        return allBranches(tree).stream()
                .filter(b -> b.getBranchKey() != null)
                .filter(b -> b.getDecisions().stream().anyMatch(n -> id.equals(n.getDocHeaderId()))
                        || b.getSupplementaryDecisions().stream().anyMatch(n -> id.equals(n.getDocHeaderId()))
                        || b.getDocs().stream().anyMatch(d -> id.equals(d.getDocHeaderId())))
                .map(DocDecisionTreeDto.Branch::getBranchKey)
                .findFirst();
    }

    /** {@code <id QĐ sinh nhánh>:<id Chi cục>}; null khi thiếu một vế. */
    static String branchKey(Long startDocHeaderId, Long branchUnitId) {
        return startDocHeaderId == null || branchUnitId == null ? null : startDocHeaderId + ":" + branchUnitId;
    }

    /** Vế QĐ sinh nhánh của mã nhánh lưu trên {@code h}; null khi chưa gán / sai dạng. */
    private static Long keyAnchor(DocHeader h) {
        return keyPart(h.getBranchKey(), 0);
    }

    /** Vế Chi cục của mã nhánh lưu trên {@code h}; null khi chưa gán / sai dạng. */
    private static Long keyBranch(DocHeader h) {
        return keyPart(h.getBranchKey(), 1);
    }

    private static Long keyBranchWhenKeyed(Long keyedAnchor, DocHeader h) {
        return keyedAnchor == null ? null : keyBranch(h);
    }

    private static Long keyPart(String key, int index) {
        if (key == null) {
            return null;
        }
        String[] parts = key.trim().split(":");
        if (parts.length != 2) {
            return null;
        }
        String part = parts[index].trim();
        return !part.isEmpty() && part.length() <= 18 && part.chars().allMatch(Character::isDigit) ? Long.valueOf(part) : null;
    }

    /**
     * Các bản khác (Đã duyệt / Hết hiệu lực) của chuỗi thay thế QĐ sinh nhánh — gốc ngang cấp với {@code anchor}, mỗi bản
     * dựng nhánh theo bảng phân bổ của chính nó.
     */
    private List<DocDecisionTreeDto.PeerRoot> peerRoots(DocHeader anchor, Reads reads) {
        List<DocHeader> versions = new ArrayList<>(replacement.predecessors(anchor.getDocHeaderId()));
        versions.addAll(replacement.successors(anchor.getDocHeaderId()));
        return versions.stream()
                .filter(v -> !v.getDocHeaderId().equals(anchor.getDocHeaderId()))
                .filter(replacement::isLiveVersion)
                .sorted(Comparator.comparing(DocHeader::getDocHeaderId))
                .map(v -> DocDecisionTreeDto.PeerRoot.builder()
                        .node(node(v, reads))
                        .branches(branches(v, branchIdsOf(v, reads), reads))
                        .build())
                .toList();
    }

    /** Nhánh của gốc chính và của các gốc ngang cấp. */
    private static List<DocDecisionTreeDto.Branch> allBranches(DocDecisionTreeDto tree) {
        List<DocDecisionTreeDto.Branch> all = new ArrayList<>(tree.getBranches());
        tree.getPeerRoots().forEach(p -> all.addAll(p.getBranches()));
        return all;
    }

    /**
     * A stocktake branches on individual rows: +5 and -5 still represent a discrepancy.
     */
    private DocDecisionTreeDto withBranchConditions(DocDecisionTreeDto tree, Reads reads) {
        String direction = null;
        if (!tree.getChain().isEmpty()) {
            Long anchorId = tree.getChain().get(tree.getChain().size() - 1).getDocHeaderId();
            Optional<DocHeader> anchor = DataScopeContext.runUnscoped(() -> headerById(anchorId));
            anchor.map(DocHeader::getProcessKey).ifPresent(tree::setProcessKey);
            direction = anchor.map(DocHeader::getDirection).orElse(null);
        }
        if (direction == null) {
            direction = allBranches(tree).stream().flatMap(b -> b.getDecisions().stream()).findFirst()
                    .flatMap(n -> DataScopeContext.runUnscoped(() -> headerById(n.getDocHeaderId())))
                    .map(DocHeader::getDirection).orElse(null);
        }
        tree.setAfterFinishDocTypes(executionStatus.finishExemptDocTypes());
        tree.setMultiRecordDocTypes(branchKinds.multiRecordDocTypes(direction));
        List<DocDecisionTreeDto.Branch> branches = allBranches(tree);
        for (var branch : branches) {
            applyStocktakeConditions(tree, branch, reads);
            // Nhánh đã Kết thúc: không Hủy được chứng từ của nhánh, trừ loại lập sau mốc Kết thúc (quy-uoc-ql-nk.md §4)
            branch.getDocs().forEach(d -> d.setCancelLocked(branch.isEnded() && !d.isFinishExempt()));
        }
        List<DocDecisionTreeDto.Doc> docs = branches.stream().flatMap(b -> b.getDocs().stream()).toList();
        Map<Long, Map<String, String>> attrs = fillContractNos(docs);
        fillStorehouses(docs, attrs);
        if (branchKinds.on(DocBranchKinds.Rule.STOCKTAKE_ONE_REPORT_PER_STOREHOUSE)) {
            branches.forEach(this::lockReportedStorehouses);
        }
        serialProgress.annotate(docs, attrs);
        return tree;
    }

    /**
     * Vòng 8 Q32 ({@code STOCKTAKE_ONE_REPORT_PER_STOREHOUSE}): dòng nhà kho đã có BC kiểm kê còn hiệu lực — mọi trạng thái
     * trừ Từ chối / Đã hủy, cùng phạm vi với luật {@code UNIQUE_SCOPED} chặn khi lưu — thì khoá ⊕ loại BC đó ở dòng nhà kho.
     * Gọi sau {@link #fillStorehouses} (BC đã mang nhà kho).
     */
    private void lockReportedStorehouses(DocDecisionTreeDto.Branch branch) {
        for (var storehouse : branch.getStocktakeStorehouses()) {
            List<String> locked = new ArrayList<>(storehouse.getLockedDocTypes());
            branch.getDocs().stream()
                    .filter(d -> stocktakeRules.isReport(d.getDocTypeCode()))
                    .filter(d -> Objects.equals(storehouse.getStorehouseId(), d.getStorehouseId()))
                    .filter(d -> !AppConstants.ApprovalStatus.CANCELLED.equals(d.getApprovalStatus())
                            && !AppConstants.ApprovalStatus.REJECTED.equals(d.getApprovalStatus()))
                    .map(DocDecisionTreeDto.Doc::getDocTypeCode)
                    .filter(code -> !locked.contains(code))
                    .forEach(locked::add);
            storehouse.setLockedDocTypes(locked);
        }
    }

    /** Nhà kho của BB / BC kiểm kê (cùng khoá với {@code stocktakeStorehouses}) — FE gắn BC vào dòng nhà kho của nó. */
    private void fillStorehouses(List<DocDecisionTreeDto.Doc> docs, Map<Long, Map<String, String>> attrs) {
        for (var d : docs) {
            if (stocktakeRules.isStocktake(d.getDocTypeCode()) || stocktakeRules.isReport(d.getDocTypeCode())) {
                d.setStorehouseId(DocStocktakeReportGuard.storehouseOf(attrs.get(d.getDocHeaderId())));
            }
        }
    }

    /**
     * Số HĐ ({@code CONTRACT_NO} trong DOC_ATTR — cột DOC_HEADER không đủ) của mọi chứng từ nhánh, đọc một lượt; trả
     * DOC_ATTR đã đọc để dùng tiếp.
     */
    private Map<Long, Map<String, String>> fillContractNos(List<DocDecisionTreeDto.Doc> docs) {
        List<Long> ids = docs.stream().map(DocDecisionTreeDto.Doc::getDocHeaderId).filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        // Chỉ các khoá dùng tiếp (Số HĐ, ô nhà kho / kho của BB-BC kiểm kê, khoá tiến độ serial) — không kéo mọi thuộc tính
        // của hàng trăm chứng từ nhánh
        Set<String> keys = new HashSet<>(Set.of(CONTRACT_NO, DocBranchScope.STOREHOUSE_COL, DocBranchScope.WAREHOUSE_COL));
        keys.addAll(serialProgress.attrKeys());
        Map<Long, Map<String, String>> attrs = workflow.getAttrsByDocHeaderIds(ids, keys);
        for (var d : docs) {
            String no = attrs == null ? null : attrs.getOrDefault(d.getDocHeaderId(), Map.of()).get(CONTRACT_NO);
            d.setContractNo(no == null || no.isBlank() ? null : no.trim());
        }
        return attrs == null ? Map.of() : attrs;
    }

    /**
     * Kết luận có / không chênh lệch chỉ khi MỌI biên bản kiểm kê của nhánh đã Đã duyệt (0-thiet-ke-tong-quan.md §3.5.2,
     * BA chốt vòng 6); còn biên bản Dự thảo / Chờ duyệt thì chưa kết luận. Từ chối / Đã hủy / Hết hiệu lực không tính
     * ({@link DocStocktakeRules#countsForConclusion} — L-2).
     */
    private void applyStocktakeConditions(DocDecisionTreeDto tree, DocDecisionTreeDto.Branch branch, Reads reads) {
        var minutes = branch.getDocs().stream()
                .filter(d -> stocktakeRules.isStocktake(d.getDocTypeCode()))
                .filter(d -> DocStocktakeRules.countsForConclusion(d.getApprovalStatus(), reads.catalog))
                .toList();
        if (minutes.isEmpty()) {
            return;
        }
        var context = new LinkedHashMap<String, String>();
        applyStorehouses(branch, minutes, context);
        lockMinutesAfterReport(branch);
        if (minutes.stream().anyMatch(d -> !AppConstants.ApprovalStatus.APPROVED.equals(d.getApprovalStatus()))) {
            if (!context.isEmpty()) {
                branch.setConditionContext(context);
            }
            return;
        }
        var stocktakes = minutes.stream().map(DocDecisionTreeDto.Doc::getDocHeaderId).toList();
        DocStocktakeRules.Diff diff = stocktakeRules.diffOf(stocktakes);
        if (!diff.known() && !diff.difference()) {
            if (!context.isEmpty()) {
                branch.setConditionContext(context);
            }
            return; // incomplete data cannot assert "no difference"
        }
        context.put("STOCKTAKE_HAS_DIFFERENCE", Boolean.toString(diff.difference()));
        Map<Long, DocHeader> resolutions = diff.difference() && branch.getBranchUnitId() != null
                ? stocktakeResolutions(tree, branch, reads) : Map.of();
        context.put("STOCKTAKE_RESOLUTION_APPROVED", Boolean.toString(!resolutions.isEmpty()));
        branch.setConditionContext(context);
        resolutions.values().forEach(h -> branch.getSupplementaryDecisions().add(node(h, reads)));
        branch.getDecisions().removeIf(n -> resolutions.containsKey(n.getDocHeaderId()));
    }

    /**
     * BC kiểm kê theo từng nhà kho (BA chốt vòng 8 Q32, 0-thiet-ke-tong-quan.md §3.5.2): nhóm BB kiểm kê của nhánh theo ô Nhà
     * kho; nhà kho có mọi BB Đã duyệt thì kết luận chênh lệch của RIÊNG nhà kho đó. Nhánh nhận thêm 2 khoá điều kiện cho
     * BPMN: {@value #STOREHOUSE_DIFF} / {@value #STOREHOUSE_NO_DIFF} = 'true' khi có ít nhất một nhà kho (đã duyệt đủ) có /
     * không có chênh lệch — node BC đề xuất xử lý / BC không chênh lệch cùng hiện khi nhánh lẫn cả hai.
     */
    private void applyStorehouses(DocDecisionTreeDto.Branch branch, List<DocDecisionTreeDto.Doc> minutes,
                                  Map<String, String> context) {
        List<Long> ids = minutes.stream().map(DocDecisionTreeDto.Doc::getDocHeaderId).filter(Objects::nonNull).toList();
        Map<Long, Map<String, String>> attrs = ids.isEmpty() ? Map.of() : workflow.getAttrsByDocHeaderIds(ids);
        Map<String, List<DocDecisionTreeDto.Doc>> byStorehouse = new LinkedHashMap<>();
        for (var m : minutes) {
            String storehouse = DocStocktakeReportGuard.storehouseOf(
                    attrs == null ? null : attrs.getOrDefault(m.getDocHeaderId(), Map.of()));
            if (storehouse != null) {
                byStorehouse.computeIfAbsent(storehouse, k -> new ArrayList<>()).add(m);
            }
        }
        boolean anyDiff = false;
        boolean anyNoDiff = false;
        for (var e : byStorehouse.entrySet()) {
            boolean approved = e.getValue().stream()
                    .allMatch(d -> AppConstants.ApprovalStatus.APPROVED.equals(d.getApprovalStatus()));
            Map<String, String> own = new LinkedHashMap<>();
            if (approved) {
                DocStocktakeRules.Diff diff = stocktakeRules.diffOf(
                        e.getValue().stream().map(DocDecisionTreeDto.Doc::getDocHeaderId).toList());
                if (diff.known() || diff.difference()) {
                    own.put("STOCKTAKE_HAS_DIFFERENCE", Boolean.toString(diff.difference()));
                    anyDiff |= diff.difference();
                    anyNoDiff |= !diff.difference();
                }
            }
            branch.getStocktakeStorehouses().add(DocDecisionTreeDto.StocktakeStorehouse.builder()
                    .storehouseId(e.getKey())
                    .storehouseName(storehouseName(e.getKey()))
                    .minutesApproved(approved)
                    .conditionContext(own)
                    .build());
        }
        if (!byStorehouse.isEmpty()) {
            context.put(STOREHOUSE_DIFF, Boolean.toString(anyDiff));
            context.put(STOREHOUSE_NO_DIFF, Boolean.toString(anyNoDiff));
        }
    }

    private String storehouseName(String value) {
        if (value.length() <= 18 && value.chars().allMatch(Character::isDigit)) {
            String name = branchScope.warehouseName(Long.valueOf(value));
            return name != null ? name : value;
        }
        return value;
    }

    /**
     * Vòng 8 Q9 ({@code STOCKTAKE_LOCK_AFTER_REPORT}): nhánh đã có BC kiểm kê Chờ duyệt / Đã duyệt thì khoá ⊕ BB kiểm kê —
     * muốn thêm BB phải Hủy BC trước.
     */
    private void lockMinutesAfterReport(DocDecisionTreeDto.Branch branch) {
        if (!branchKinds.on(DocBranchKinds.Rule.STOCKTAKE_LOCK_AFTER_REPORT)) {
            return;
        }
        boolean reported = branch.getDocs().stream()
                .filter(d -> stocktakeRules.isReport(d.getDocTypeCode()))
                .anyMatch(d -> DocStocktakeRules.holdsReport(d.getApprovalStatus()));
        if (reported) {
            stocktakeRules.stocktakeDocTypes().stream().filter(code -> !branch.getLockedDocTypes().contains(code))
                    .forEach(branch.getLockedDocTypes()::add);
        }
    }

    /**
     * QĐ xử lý chênh lệch đã duyệt của Chi cục, con của QĐ kiểm kê trong chuỗi hoặc trong nhánh.
     */
    private Map<Long, DocHeader> stocktakeResolutions(DocDecisionTreeDto tree, DocDecisionTreeDto.Branch branch,
                                                      Reads reads) {
        var roots = new ArrayList<DocDecisionTreeDto.Node>(tree.getChain());
        roots.addAll(branch.getDecisions());
        var resolutions = new LinkedHashMap<Long, DocHeader>();
        for (var root : roots) {
            if (stocktakeRules.isInspectionDecision(root.getAttrs())) {
                activeById(root.getDocHeaderId()).ifPresent(parent -> decisionChildren(parent)
                        .stream()
                        .filter(child -> stocktakeRules.isResolution(child, reads.attrsOf(child),
                                branch.getBranchUnitId()))
                        .forEach(child -> resolutions.put(child.getDocHeaderId(), child)));
            }
        }
        return resolutions;
    }

    // ---- Mô hình "Quyết định cấp Chi cục là một nhánh" (Quyết định xuất hàng) ----

    /**
     * Đã cấu hình trường cấp + giá trị Chi cục, và có Quyết định <b>chiều xuất</b> trong chuỗi mang trường cấp.
     * Chỉ xét chiều xuất: chứng từ nhập (QDNH…) cũng mang {@code ISSUER_LEVEL} ("Cấp Chi Cục") nhưng nhánh của chiều
     * nhập sinh từ lưới, không được chuyển sang mô hình này.
     */
    private boolean usesBranchLevelModel(List<DocHeader> downward, Reads reads) {
        if (isBlank(branchLevelField()) || isBlank(branchLevelValues())) {
            return false;
        }
        return downward.stream()
                .filter(h -> executionStatus.appliesTo(h.getDocTypeCode()))
                .anyMatch(h -> !isBlank(levelOf(h, reads)));
    }

    private String levelOf(DocHeader h, Reads reads) {
        if (!AppConstants.Direction.EXPORT.equals(h.getDirection())) {
            return null;
        }
        Map<String, String> attrs = reads.attrsOf(h);
        return attrs == null ? null : attrs.get(branchLevelField().trim());
    }

    /**
     * QĐ nhập Chi cục tự phát sinh ĐỨNG GỐC (loại {@code self-branch-kinds}, không QĐ nào phía trên có lưới Chi cục):
     * chính nó là nhánh, ⊕ "Bắt đầu thực hiện" ghi trên chính nó. QĐ cùng loại nằm dưới QĐ Cục thì là văn bản mở nhánh
     * của QĐ Cục đó — Bắt đầu theo QĐ Cục.
     */
    public boolean isSelfBranchHead(DocHeader h) {
        return inPass(() -> isSelfBranchHeadInPass(h));
    }

    private boolean isSelfBranchHeadInPass(DocHeader h) {
        Reads reads = new Reads();
        if (!hasKind(h, selfBranchKinds(), reads)) {
            return false;
        }
        // QĐ chỉ là căn cứ (QĐ kiểm kê từ Cục) không sinh nhánh dù có bảng Chi cục
        return DataScopeContext.runUnscoped(() -> pathToRoot(h)).stream()
                .allMatch(d -> spawnsNoBranches(d, reads) || branchIdsOf(d, reads).isEmpty());
    }

    /** Chi cục của QĐ tự phát sinh (cột Chi cục, không có thì Chi cục của điểm kho trong lưới); null = không suy được. */
    public Long selfBranchUnit(DocHeader h) {
        return inPass(() -> branchOf(h, new Reads()));
    }

    /**
     * QĐ xuất cấp Chi cục — tự là một nhánh; QĐ cấp Nhà nước · Bộ · Cục không có "+" mở bộ hồ sơ.
     */
    public boolean isBranchHead(DocHeader h) {
        return isBranchLevel(h, new Reads());
    }

    private boolean isBranchLevel(DocHeader h, Reads reads) {
        return DocExecutionStatusService.isBranchLevel(h.getDirection(), reads.attrsOf(h), branchLevelField(),
                branchLevelValues());
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    /**
     * Chuỗi = các Quyết định cấp trên của Quyết định Chi cục đầu tiên trong đường đi; nhánh = các Quyết định Chi cục
     * cùng cha (đọc theo phạm vi quyền của người xem) hoặc, khi mở từ Quyết định cấp trên, các Quyết định Chi cục bên dưới.
     */
    private DocDecisionTreeDto buildByBranchLevel(List<DocHeader> downward, Reads reads) {
        List<DocHeader> decisions = downward.stream()
                .filter(h -> executionStatus.appliesTo(h.getDocTypeCode()))
                .toList();
        int own = -1;
        for (int i = 0; i < decisions.size() && own < 0; i++) {
            if (isBranchLevel(decisions.get(i), reads)) {
                own = i;
            }
        }
        List<DocHeader> chainDocs;
        List<DocHeader> heads;
        if (own >= 0) {
            DocHeader opened = decisions.get(own);
            chainDocs = decisions.subList(0, own);
            heads = own == 0 ? List.of(opened) : branchLevelSiblings(decisions.get(own - 1), opened, reads);
        } else {
            chainDocs = decisions;
            heads = decisions.isEmpty() ? List.of() : branchLevelDescendants(decisions.get(decisions.size() - 1), reads);
        }
        DocDecisionTreeDto tree = DocDecisionTreeDto.builder()
                .chain(chainDocs.stream().map(h -> node(h, reads)).toList())
                .build();
        tree.setBranches(currentVersions(heads).stream().map(h -> selfBranch(h, reads)).toList());
        // Cây phụ thuộc chuỗi Quyết định tới QĐ Chi cục đang mở (own) — hoặc cả chuỗi khi mở từ QĐ cấp trên
        tree.setTreeKey(treeKey("LEVEL", own >= 0 ? decisions.subList(0, own + 1) : decisions));
        return tree;
    }

    /**
     * QĐ Chi cục đã có văn bản thay thế Đã duyệt (loại giữ Đã duyệt — {@code replacement.keep-approved-doc-types}): node
     * chuyển sang bản mới, KHÔNG mọc nhánh thứ 2 (quyet-dinh-xuat-giao-nhiem-vu.md §6.4, BR9c). Bản cũ và bản mới cùng nằm
     * dưới QĐ cấp trên ⇒ gộp về bản mới, giữ thứ tự lập.
     */
    private List<DocHeader> currentVersions(List<DocHeader> heads) {
        Map<Long, DocHeader> current = new LinkedHashMap<>();
        heads.stream().map(replacement::effective).forEach(h -> current.putIfAbsent(h.getDocHeaderId(), h));
        return current.values().stream().sorted(Comparator.comparing(DocHeader::getDocHeaderId)).toList();
    }

    /**
     * Quyết định Chi cục cùng cha, theo thứ tự lập; luôn có {@code opened} dù phạm vi quyền không trả nó.
     */
    private List<DocHeader> branchLevelSiblings(DocHeader parent, DocHeader opened, Reads reads) {
        List<DocHeader> siblings = new ArrayList<>(
                decisionChildren(parent).stream().filter(h -> isBranchLevel(h, reads)).toList());
        if (siblings.stream().noneMatch(h -> h.getDocHeaderId().equals(opened.getDocHeaderId()))) {
            siblings.add(opened);
            siblings.sort(Comparator.comparing(DocHeader::getDocHeaderId));
        }
        return siblings;
    }

    /**
     * Quyết định Chi cục nằm dưới {@code root} (đi xuống theo Quyết định con, không đi sâu vào Quyết định Chi cục).
     */
    private List<DocHeader> branchLevelDescendants(DocHeader root, Reads reads) {
        List<DocHeader> found = new ArrayList<>();
        Set<Long> visited = new HashSet<>(Set.of(root.getDocHeaderId()));
        List<DocHeader> level = List.of(root);
        for (int depth = 0; depth < MAX_DEPTH && !level.isEmpty(); depth++) {
            level = collectNextLevel(level, visited, found, reads);
        }
        found.sort(Comparator.comparing(DocHeader::getDocHeaderId));
        return found;
    }

    /**
     * Một tầng con của {@code parents}: Quyết định Chi cục vào {@code found} (không đi sâu thêm), Quyết định khác trả về
     * làm tầng kế tiếp; {@code visited} chặn liên kết vòng.
     */
    private List<DocHeader> collectNextLevel(List<DocHeader> parents, Set<Long> visited, List<DocHeader> found,
                                             Reads reads) {
        List<DocHeader> next = new ArrayList<>();
        for (DocHeader parent : parents) {
            for (DocHeader child : decisionChildren(parent)) {
                if (visited.add(child.getDocHeaderId())) {
                    (isBranchLevel(child, reads) ? found : next).add(child);
                }
            }
        }
        return next;
    }

    /**
     * Nhánh của một Quyết định Chi cục: chính nó là Quyết định đầu nhánh, chứng từ gắn thẳng vào nó.
     */
    private DocDecisionTreeDto.Branch selfBranch(DocHeader head, Reads reads) {
        return selfBranch(head, reads, null);
    }

    /**
     * {@code basis}: QĐ Cục chỉ là căn cứ phía trên (null nếu không có). Tương thích dữ liệu trước 29/10 khi QĐ này còn
     * sinh nhánh: ⊕ / Kết thúc đã ghi theo Chi cục trên nó vẫn tính, chứng từ gắn thẳng vào nó (kho thuộc đúng Chi cục)
     * vẫn hiện trong nhánh.
     */
    private DocDecisionTreeDto.Branch selfBranch(DocHeader head, Reads reads, DocHeader basis) {
        Long branchId = branchOf(head, reads);
        DocDecisionTreeDto.Branch branch = newSelfBranch(head, branchId);
        boolean importBranch = AppConstants.Direction.IMPORT.equals(head.getDirection());
        addSelfBranchVersions(branch, head, reads, branchId, importBranch);
        Map<String, String> basisMarks = addBasisDocs(branch, basis, branchId, reads);
        branch.setEnded(isEnded(branch)
                || executionStatus.finishedBranches(basisMarks).containsKey(String.valueOf(branchId)));
        if (importBranch) {
            markImportBranchStarted(branch, head, branchId, basisMarks, reads);
        }
        if (AppConstants.Direction.EXPORT.equals(head.getDirection())) {
            markExportBranchStarted(branch, head, reads);
        }
        return branch;
    }

    private DocDecisionTreeDto.Branch newSelfBranch(DocHeader head, Long branchId) {
        String name = branchId != null ? branchScope.warehouseName(branchId) : null;
        return DocDecisionTreeDto.Branch.builder()
                .branchUnitId(branchId)
                .branchName(isBlank(name) ? head.getDocNo() : name)
                // ⊕ / "+" ghi trên chính QĐ đầu nhánh, dù chuỗi phía trên có QĐ Cục làm căn cứ
                .startDocHeaderId(head.getDocHeaderId())
                .build();
    }

    /** Ngữ cảnh dựng nhánh tự phát sinh, dùng chung cho các bước con của {@link #selfBranch}. */
    private record SelfBranchContext(DocHeader head, Reads reads, Long branchId, boolean importBranch,
                                     Set<String> opening, boolean headOpens) {
    }

    private void addSelfBranchVersions(DocDecisionTreeDto.Branch branch, DocHeader head, Reads reads, Long branchId,
                                       boolean importBranch) {
        // Bản đã bị thay thế đứng trước bản đang hiệu lực; chứng từ đã lập theo bản cũ giữ trong nhánh
        List<DocHeader> versions = new ArrayList<>(replacement.predecessors(head.getDocHeaderId()));
        versions.add(head);
        // Quy trình khai văn bản mở nhánh khác loại của QĐ đứng gốc (VT ĐCNB trong 1 Chi cục: QĐ ĐCNB Chi cục là gốc, QĐ
        // giao nhiệm vụ căn cứ nó mở nhánh — BA chốt vòng 8 Q2, vòng 9 Q2) ⇒ QĐ gốc không phải văn bản mở nhánh
        Set<String> opening = importBranch ? branchKinds.opening(head.getProcessKey()) : Set.of();
        boolean headOpens = opening.isEmpty() || DocBranchKinds.hasKind(reads.attrsOf(head), opening);
        branch.setBranchKey(importBranch ? branchKey(versions.get(0).getDocHeaderId(), branchId) : null);
        SelfBranchContext ctx = new SelfBranchContext(head, reads, branchId, importBranch, opening, headOpens);
        for (DocHeader version : versions) {
            addSelfBranchVersion(branch, ctx, version);
        }
    }

    private void addSelfBranchVersion(DocDecisionTreeDto.Branch branch, SelfBranchContext ctx, DocHeader version) {
        DocDecisionTreeDto.Node versionNode = node(version, ctx.reads());
        // QĐ Chi cục tự phát sinh đứng gốc chính là văn bản mở nhánh (0-thiet-ke-tong-quan.md §4.3.2). Xuất: QĐ cấp
        // Chi cục ({@code DOC_EXECUTION_CONFIG.branch-level-field/values}) là văn bản mở nhánh — "+" mở bộ hồ sơ, Số QĐ của
        // chứng từ, đích Kết thúc (xuat-hang/0-thiet-ke-tong-quan.md §4.3)
        versionNode.setBranchOpening(ctx.importBranch() ? ctx.headOpens() : isBranchLevel(version, ctx.reads()));
        // Bản cũ giữ Đã duyệt khi bị thay thế: QĐ xuất ⇒ node là bản mới, chứng từ của bản cũ vẫn thuộc nhánh; nhập ⇒ bản
        // cũ vẫn là node chỉ đọc "(đã thay thế)" (0-thiet-ke-tong-quan.md §4.3.2)
        if (version == ctx.head() || ctx.importBranch() || !replacement.keepsApproved(version)) {
            branch.getDecisions().add(versionNode);
        }
        branchDocs(version, ctx.branchId()).forEach(d -> branch.getDocs().add(doc(d, ctx.reads())));
        // QĐ Chi cục lập tiếp dưới QĐ tự phát sinh (vd QĐ giao nhiệm vụ dưới QĐ điều chuyển nội bộ) cùng nhánh
        for (DocHeader child : decisionChildren(version)) {
            addSelfBranchChild(branch, ctx, child);
        }
    }

    private void addSelfBranchChild(DocDecisionTreeDto.Branch branch, SelfBranchContext ctx, DocHeader child) {
        DocDecisionTreeDto.Node childNode = node(child, ctx.reads());
        childNode.setBranchOpening(ctx.importBranch() && !ctx.headOpens()
                && DocBranchKinds.hasKind(ctx.reads().attrsOf(child), ctx.opening())
                && (AppConstants.ApprovalStatus.APPROVED.equals(child.getApprovalStatus())
                || ctx.reads().catalog.isExpired(child.getApprovalStatus())));
        branch.getDecisions().add(childNode);
        branchDocs(child, ctx.branchId()).forEach(d -> branch.getDocs().add(doc(d, ctx.reads())));
    }

    /** Dấu ⊕ / Kết thúc ghi trên QĐ căn cứ của nhánh (rỗng nếu không có căn cứ); chứng từ gắn thẳng vào căn cứ vào nhánh. */
    private Map<String, String> addBasisDocs(DocDecisionTreeDto.Branch branch, DocHeader basis, Long branchId,
                                             Reads reads) {
        if (basis == null || branchId == null) {
            return Map.of();
        }
        Map<String, String> basisMarks = executionStatus.branchAttrs(basis);
        basisDocs(basis, branchId).forEach(d -> branch.getDocs().add(doc(d, reads)));
        return basisMarks;
    }

    private void markImportBranchStarted(DocDecisionTreeDto.Branch branch, DocHeader head, Long branchId,
                                         Map<String, String> basisMarks, Reads reads) {
        // Nhập: QĐ tự phát sinh cũng phải bấm ⊕ xác nhận (§4.3.2) — nhánh bắt đầu khi Chi cục có trong
        // EXEC_STARTED_BRANCHES của chính QĐ (gộp các bản nó thay thế), hoặc dữ liệu cũ đã ⊕ trên QĐ căn cứ
        Set<Long> started = DocExecutionStatusService.startedBranchIds(executionStatus.branchAttrs(head));
        branch.setStarted(branch.isEnded() || hasLegacyDocs(branch, reads)
                || (branchId == null ? !started.isEmpty() : started.contains(branchId))
                || DocExecutionStatusService.startedBranchIds(basisMarks).contains(branchId));
        if (!branch.isStarted()) {
            branch.setStartBlockedReason(executionStatus.selfStartBlockedReason(head, branchId));
        }
    }

    private void markExportBranchStarted(DocDecisionTreeDto.Branch branch, DocHeader head, Reads reads) {
        // Xuất: bộ chứng từ chỉ hiện sau khi bấm "+" ở QĐ Chi cục (quyet-dinh-xuat-giao-nhiem-vu.md:71); nhánh đã có
        // chứng từ / QĐ con / đã kết thúc (dữ liệu trước khi có nút) coi như đã mở
        branch.setStarted(!branch.getDocs().isEmpty() || currentDecisions(branch) > 1 || branch.isEnded()
                || DocExecutionStatusService.docsOpened(reads.attrsOf(head)));
    }

    /**
     * [QĐ đang mở, cha, ông, …, gốc] — mỗi bước lấy cha còn hiệu lực đầu tiên theo
     * {@link DocBasisLinks#PRIMARY_LINK_FIRST}; chưa có liên kết thì theo Số văn bản căn cứ.
     */
    private List<DocHeader> pathToRoot(DocHeader opened) {
        List<DocHeader> path = new ArrayList<>(List.of(opened));
        Set<Long> visited = new HashSet<>(Set.of(opened.getDocHeaderId()));
        DocHeader current = opened;
        while (path.size() < MAX_DEPTH) {
            Optional<DocHeader> parent = basisLinks.parentIds(current.getDocHeaderId()).stream()
                    .filter(visited::add)
                    .map(this::activeById)
                    .flatMap(Optional::stream)
                    .findFirst();
            if (parent.isEmpty()) {
                break;
            }
            current = parent.get();
            path.add(current);
        }
        return path;
    }

    /**
     * Nhánh theo thứ tự Chi cục trong lưới. Quyết định con là văn bản mở nhánh gán vào nhánh theo Đơn vị ban hành và đứng
     * đầu nhánh; Quyết định con khác gán theo Chi cục suy từ lưới của chính nó, không có thì từ điểm kho của QĐ đồng bộ
     * cùng số. Quyết định con đọc theo phạm vi quyền của người xem. Chi cục có trong bảng phân bổ của bản QĐ cũ hơn: nhánh
     * chỉ đọc (tiếp tục nhập trên bản cũ).
     */
    private List<DocDecisionTreeDto.Branch> branches(DocHeader anchor, List<Long> branchIds, Reads reads) {
        Map<Long, String> names = new LinkedHashMap<>();
        warehouseRepository.findAllById(branchIds).forEach(w -> names.put(w.getId(), w.getName()));

        Map<Object, DocDecisionTreeDto.Branch> byKey = new LinkedHashMap<>();
        for (Long id : branchIds) {
            byKey.put(id, DocDecisionTreeDto.Branch.builder().branchUnitId(id).branchName(names.get(id)).build());
        }
        List<DocHeader> anchorChildren = linkedChildren(anchor);
        BranchKinds kinds = new BranchKinds(branchKinds.opening(anchor.getProcessKey()),
                branchKinds.supplement(anchor.getProcessKey()), names);
        Long anchorId = anchor.getDocHeaderId();
        for (DocHeader child : anchorChildren) {
            // Mã nhánh lưu riêng thắng cách suy: QĐ mang mã nhánh của gốc khác (văn bản thay thế lập dưới QĐ Cục mới
            // nhưng nối nhánh cũ — BA chốt vòng 9 Q3) không xếp vào gốc này
            Long keyedAnchor = keyAnchor(child);
            if (executionStatus.appliesTo(child.getDocTypeCode()) && (keyedAnchor == null || keyedAnchor.equals(anchorId))) {
                placeChild(child, kinds, byKey, reads, keyBranchWhenKeyed(keyedAnchor, child));
            }
        }
        for (DocHeader moved : keyedFromOtherVersions(anchor)) {
            placeChild(moved, kinds, byKey, reads, keyBranch(moved));
        }
        // Văn bản mở nhánh đứng đầu nhánh — QĐ đầu nhánh của Trạng thái thực hiện / Kết thúc
        byKey.values().forEach(b -> b.getDecisions()
                .sort(Comparator.comparing((DocDecisionTreeDto.Node n) -> !n.isBranchOpening())));
        if (hasKind(anchor, anchorDocKinds(), reads)) {
            addAnchorDocs(anchorChildren, byKey, reads);
        }
        Map<String, String> branchAttrs = executionStatus.branchAttrs(anchor);
        Set<String> finishedHere = executionStatus.finishedBranches(branchAttrs).keySet();
        byKey.values().forEach(b -> b.setEnded(isEnded(b)
                || (b.getBranchUnitId() != null && finishedHere.contains(String.valueOf(b.getBranchUnitId())))));
        // ⊕ của mọi nhánh dưới gốc này (kể cả gốc ngang cấp) ghi trên chính QĐ sinh nhánh, theo Chi cục
        byKey.values().forEach(b -> {
            b.setStartDocHeaderId(anchor.getDocHeaderId());
            b.setBranchKey(AppConstants.Direction.IMPORT.equals(anchor.getDirection())
                    ? branchKey(anchor.getDocHeaderId(), b.getBranchUnitId()) : null);
        });
        if (AppConstants.Direction.IMPORT.equals(anchor.getDirection())) {
            markStarted(branchAttrs, byKey.values(), reads);
            markContinuedOnOlder(anchor, byKey.values());
            markStartBlocked(anchor, byKey.values());
        }
        return new ArrayList<>(byKey.values());
    }

    /**
     * Quyết định lập dưới bản KHÁC của QĐ sinh nhánh (bản thay thế / bản bị thay) nhưng mang mã nhánh của {@code anchor} —
     * văn bản thay thế căn cứ QĐ Cục mới vẫn nối nhánh của bản bị thay (BA chốt vòng 8 Q7, vòng 9 Q3).
     */
    private List<DocHeader> keyedFromOtherVersions(DocHeader anchor) {
        Long anchorId = anchor.getDocHeaderId();
        List<DocHeader> versions = new ArrayList<>(replacement.predecessors(anchorId));
        versions.addAll(replacement.successors(anchorId));
        Map<Long, DocHeader> found = new LinkedHashMap<>();
        for (DocHeader version : versions) {
            if (version.getDocHeaderId().equals(anchorId)) {
                continue;
            }
            linkedChildren(version).stream()
                    .filter(c -> executionStatus.appliesTo(c.getDocTypeCode()))
                    .filter(c -> anchorId.equals(keyAnchor(c)))
                    .forEach(c -> found.putIfAbsent(c.getDocHeaderId(), c));
        }
        return found.values().stream().sorted(Comparator.comparing(DocHeader::getDocHeaderId)).toList();
    }

    /**
     * Thay QĐ Cục (BA chốt vòng 7): Chi cục có trong bảng phân bổ của bản cũ hơn thì dưới {@code anchor} chỉ đọc, không ⊕
     * — tiếp tục nhập trên nhánh của bản cũ.
     */
    private void markContinuedOnOlder(DocHeader anchor, Collection<DocDecisionTreeDto.Branch> branches) {
        for (DocDecisionTreeDto.Branch b : branches) {
            if (b.getBranchUnitId() == null) {
                continue;
            }
            replacement.olderVersionWithBranch(anchor.getDocHeaderId(), b.getBranchUnitId()).ifPresent(old -> {
                b.setReadOnly(true);
                b.setStarted(false);
                b.setContinuedOnDocHeaderId(old.getDocHeaderId());
                b.setContinuedOnDocNo(old.getDocNo());
            });
        }
    }

    /**
     * Loại văn bản mở nhánh / văn bản phụ của quy trình, và tên Chi cục trong lưới (khoá Đơn vị ban hành).
     */
    private record BranchKinds(Set<String> opening, Set<String> supplement, Map<Long, String> names) {
    }

    /**
     * Xếp Quyết định con của QĐ sinh nhánh vào nhánh: văn bản mở nhánh và văn bản phụ theo Đơn vị ban hành (văn bản phụ
     * vào {@code supplementaryDecisions}), Quyết định khác theo Chi cục suy từ lưới / kho của chính nó; kèm Quyết định
     * con của nó và chứng từ của nhánh.
     */
    private void placeChild(DocHeader child, BranchKinds kinds, Map<Object, DocDecisionTreeDto.Branch> byKey,
                            Reads reads, Long keyedBranch) {
        Long opened = issuerBranch(child, kinds.opening(), kinds.names(), reads, true);
        Long supplement = opened == null ? issuerBranch(child, kinds.supplement(), kinds.names(), reads, false) : null;
        if (keyedBranch != null) {
            // Mã nhánh lưu riêng quyết nhánh; Đơn vị ban hành lệch mã nhánh thì không coi là văn bản mở nhánh của nhánh đó
            opened = keyedBranch.equals(opened) ? opened : null;
            supplement = keyedBranch.equals(supplement) ? supplement : null;
        }
        Long issuer = opened != null ? opened : supplement;
        Long branchId = placedBranchId(keyedBranch, issuer, child, reads);
        Object key = branchId != null ? branchId : "doc:" + child.getDocHeaderId();
        DocDecisionTreeDto.Branch branch = byKey.computeIfAbsent(key, k -> DocDecisionTreeDto.Branch.builder()
                .branchUnitId(branchId)
                .branchName(branchId != null ? branchScope.warehouseName(branchId) : child.getDocNo())
                .build());
        DocDecisionTreeDto.Node childNode = node(child, reads);
        childNode.setBranchOpening(opened != null);
        // Văn bản phụ theo quy trình đứng đầu nhánh, trước khối nhập kho (prototype: sau chứng từ riêng của nhánh)
        childNode.setLeading(supplement != null);
        (supplement != null ? branch.getSupplementaryDecisions() : branch.getDecisions()).add(childNode);
        List<DocHeader> grandChildren = decisionChildren(child);
        grandChildren.forEach(grandChild -> placeGrandChild(grandChild, branch, kinds, reads));
        // Chứng từ của nhánh: liên kết DECISION tới QĐ giao nhiệm vụ hoặc QĐ nhập kho của nhánh, và kho trên chứng từ
        // thuộc đúng Chi cục của nhánh
        branchDocs(child, branchId).forEach(d -> branch.getDocs().add(doc(d, reads)));
        grandChildren.forEach(grandChild -> branchDocs(grandChild, branchId)
                .forEach(d -> branch.getDocs().add(doc(d, reads))));
    }

    private Long placedBranchId(Long keyedBranch, Long issuer, DocHeader child, Reads reads) {
        if (keyedBranch != null) {
            return keyedBranch;
        }
        return issuer != null ? issuer : branchOf(child, reads);
    }

    /**
     * Quyết định con của văn bản mở nhánh / văn bản phụ (vd QĐ nhập kho căn cứ QĐ giao nhiệm vụ — chốt BA 1.5): đúng
     * loại văn bản phụ, Đã duyệt, Đơn vị ban hành là Chi cục của nhánh thì thành node đầu nhánh; còn lại vào QĐ của nhánh.
     */
    private void placeGrandChild(DocHeader grandChild, DocDecisionTreeDto.Branch branch, BranchKinds kinds,
                                 Reads reads) {
        DocDecisionTreeDto.Node grandNode = node(grandChild, reads);
        Long issuer = issuerBranch(grandChild, kinds.supplement(), kinds.names(), reads, false);
        if (issuer != null && issuer.equals(branch.getBranchUnitId())) {
            grandNode.setLeading(true);
            branch.getSupplementaryDecisions().add(grandNode);
        } else {
            branch.getDecisions().add(grandNode);
        }
    }

    /** Nhánh chưa Bắt đầu: lý do chưa Bắt đầu được (thiếu văn bản mở nhánh Đã duyệt) để FE chặn ngay khi bấm "+". */
    private void markStartBlocked(DocHeader anchor, Collection<DocDecisionTreeDto.Branch> branches) {
        for (DocDecisionTreeDto.Branch b : branches) {
            if (!b.isStarted() && b.getBranchUnitId() != null) {
                b.setStartBlockedReason(executionStatus.startBlockedReason(anchor, b.getBranchUnitId()));
            }
        }
    }

    /**
     * Nhánh nhập đã "Bắt đầu thực hiện nhập hàng" (0-thiet-ke-tong-quan.md §4.3.2): CHỈ khi Chi cục có trong
     * {@code EXEC_STARTED_BRANCHES} của QĐ sinh nhánh (bấm ⊕ xác nhận), nhánh đã Kết thúc, hoặc dữ liệu cũ (chứng từ lập
     * trước {@code DOC_EXECUTION_CONFIG.legacy-start-before}). Văn bản mở nhánh / văn bản phụ / QĐ con có sẵn KHÔNG làm nhánh bắt
     * đầu.
     */
    private void markStarted(Map<String, String> branchAttrs, Collection<DocDecisionTreeDto.Branch> branches,
                             Reads reads) {
        Set<Long> started = DocExecutionStatusService.startedBranchIds(branchAttrs);
        for (DocDecisionTreeDto.Branch b : branches) {
            b.setStarted(b.isEnded() || hasLegacyDocs(b, reads)
                    || (b.getBranchUnitId() != null && started.contains(b.getBranchUnitId())));
        }
    }

    private static boolean hasLegacyDocs(DocDecisionTreeDto.Branch b, Reads reads) {
        return b.getDocs().stream().anyMatch(d -> reads.legacyDocs.contains(d.getDocHeaderId()));
    }

    /**
     * QĐ Chi cục tự phát sinh (vd QĐ kiểm kê định kỳ, không có QĐ cấp trên — qd-nhap-hang.md:64) không có lưới Chi cục:
     * chính nó là nhánh, Chi cục lấy từ điểm kho trong lưới. Không có QĐ loại {@code self-branch-kinds} thì rỗng.
     */
    private Optional<DocDecisionTreeDto> selfBranchTree(List<DocHeader> downward, Reads reads) {
        for (int i = 0; i < downward.size(); i++) {
            if (hasKind(downward.get(i), selfBranchKinds(), reads)) {
                DocHeader head = replacement.effective(downward.get(i));
                DocHeader basis = i > 0 && hasKind(downward.get(i - 1), basisOnlyKinds(), reads) ? downward.get(i - 1) : null;
                DocDecisionTreeDto tree = DocDecisionTreeDto.builder()
                        .chain(chainNodes(downward.subList(0, i), reads, false))
                        .build();
                tree.setBranches(basis == null ? List.of(selfBranch(head, reads)) : basisBranches(basis, head, reads));
                tree.setTreeKey(treeKey("SELF", downward.subList(0, i + 1)));
                return Optional.of(tree);
            }
        }
        // Mở từ chính QĐ căn cứ (QĐ kiểm kê từ Cục): nhánh = các QĐ tự phát sinh của Chi cục căn cứ vào nó
        for (int i = downward.size() - 1; i >= 0; i--) {
            if (hasKind(downward.get(i), basisOnlyKinds(), reads)) {
                DocDecisionTreeDto tree = DocDecisionTreeDto.builder()
                        .chain(chainNodes(downward.subList(0, i + 1), reads, false))
                        .build();
                tree.setBranches(basisBranches(downward.get(i), null, reads));
                tree.setTreeKey(treeKey("BASIS", downward.subList(0, i + 1)));
                return Optional.of(tree);
            }
        }
        return Optional.empty();
    }

    /**
     * Nhánh dưới QĐ chỉ là căn cứ: mỗi QĐ tự phát sinh (bản hiệu lực) căn cứ vào nó là một nhánh — kể cả Chi cục không có
     * trong bảng của QĐ căn cứ. QĐ con đọc theo phạm vi quyền; {@code opened} luôn có mặt.
     */
    private List<DocDecisionTreeDto.Branch> basisBranches(DocHeader basis, DocHeader opened, Reads reads) {
        Map<Long, DocHeader> heads = new LinkedHashMap<>();
        decisionChildren(basis).stream()
                .filter(c -> hasKind(c, selfBranchKinds(), reads))
                .map(replacement::effective)
                .forEach(h -> heads.putIfAbsent(h.getDocHeaderId(), h));
        if (opened != null) {
            heads.putIfAbsent(opened.getDocHeaderId(), opened);
        }
        List<DocDecisionTreeDto.Branch> result = new ArrayList<>(heads.values().stream()
                .sorted(Comparator.comparing(DocHeader::getDocHeaderId))
                .map(h -> selfBranch(h, reads, basis))
                .toList());
        if (branchKinds.on(DocBranchKinds.Rule.BASIS_BRANCH_PLACEHOLDER)) {
            result.addAll(pendingBasisBranches(basis, result, reads));
        }
        return result;
    }

    /**
     * Vòng 8 Q1: QĐ Cục là gốc, MỖI Chi cục trong bảng phân bổ là một nhánh mở bằng QĐ của Chi cục. Chi cục chưa ra QĐ
     * riêng vẫn hiện nhánh (chưa Bắt đầu được, lý do = chưa có QĐ của Chi cục) — kèm chứng từ cũ gắn thẳng QĐ Cục.
     */
    private List<DocDecisionTreeDto.Branch> pendingBasisBranches(DocHeader basis, List<DocDecisionTreeDto.Branch> existing,
                                                                 Reads reads) {
        Set<Long> covered = new HashSet<>();
        existing.forEach(b -> covered.add(b.getBranchUnitId()));
        List<DocDecisionTreeDto.Branch> pending = new ArrayList<>();
        for (Long branchId : branchIdsOf(basis, reads)) {
            if (covered.contains(branchId)) {
                continue;
            }
            DocDecisionTreeDto.Branch branch = DocDecisionTreeDto.Branch.builder()
                    .branchUnitId(branchId)
                    .branchName(branchScope.warehouseName(branchId))
                    .started(false)
                    .startBlockedReason(executionStatus.ownDecisionMissingReason(branchId))
                    .build();
            basisDocs(basis, branchId).forEach(d -> branch.getDocs().add(doc(d, reads)));
            pending.add(branch);
        }
        return pending;
    }

    /** Chứng từ (không phải QĐ) gắn thẳng QĐ căn cứ mà kho thuộc đúng Chi cục — dữ liệu lập khi QĐ đó còn sinh nhánh. */
    private List<DocHeader> basisDocs(DocHeader basis, Long branchId) {
        return linkedChildren(basis).stream()
                .filter(h -> !executionStatus.appliesTo(h.getDocTypeCode()))
                .filter(h -> branchScope.branchesOf(h).contains(branchId))
                .toList();
    }

    /**
     * Chứng từ gắn thẳng QĐ sinh nhánh (vd BBKK lấy QĐ kiểm kê từ Cục khi Chi cục chưa ra QĐ riêng —
     * chi-cuc-bb-kk.md:44): xếp vào nhánh theo Chi cục của kho trên chứng từ. Không suy ra được Chi cục thì không gắn.
     */
    private void addAnchorDocs(List<DocHeader> anchorChildren, Map<Object, DocDecisionTreeDto.Branch> byKey,
                               Reads reads) {
        for (DocHeader d : anchorChildren) {
            if (executionStatus.appliesTo(d.getDocTypeCode())) {
                continue;
            }
            Set<Long> own = branchScope.branchesOf(d);
            byKey.values().stream()
                    .filter(b -> b.getBranchUnitId() != null && own.contains(b.getBranchUnitId()))
                    .findFirst()
                    .ifPresent(b -> b.getDocs().add(doc(d, reads)));
        }
    }

    /**
     * Chi cục của {@code child} theo ba khoá (0-thiet-ke-tong-quan.md §4.3.2): Loại văn bản thuộc {@code kinds}, căn cứ QĐ
     * cấp Cục của cây (là con của nó), Đơn vị ban hành là một Chi cục trong lưới — và Đã duyệt (hoặc Hết hiệu lực khi
     * {@code allowExpired}: văn bản mở nhánh bị thay vẫn hiện node chỉ đọc). Không đủ thì null.
     */
    private Long issuerBranch(DocHeader child, Set<String> kinds, Map<Long, String> names, Reads reads,
                              boolean allowExpired) {
        Map<String, String> attrs = reads.attrsOf(child);
        if (!DocBranchKinds.hasKind(attrs, kinds)) {
            return null;
        }
        boolean retired = replacement.isRetired(child);
        boolean live = AppConstants.ApprovalStatus.APPROVED.equals(child.getApprovalStatus()) && !retired;
        if (!live && !(allowExpired && retired)) {
            return null;
        }
        return names.entrySet().stream()
                .filter(e -> branchKinds.issuedBy(attrs, e.getKey(), e.getValue()))
                .map(Map.Entry::getKey)
                .findFirst()
                .orElse(null);
    }

    /**
     * QĐ chiều nhập có Loại quyết định thuộc danh sách {@code kinds} (cấu hình, cách nhau dấu phẩy).
     */
    /**
     * QĐ có lưới Chi cục nhưng KHÔNG sinh nhánh: loại chỉ là căn cứ ({@code basis-only-kinds}), hoặc loại chỉ dựng cây ở quy
     * trình khác (AP_DOMAIN {@code IMPORT_BRANCH_ROOT_LIMITED_KIND} — Công văn nhập hàng ngoài KH · MTT, vòng 13 Q1).
     */
    private boolean spawnsNoBranches(DocHeader h, Reads reads) {
        return hasKind(h, basisOnlyKinds(), reads) || rootBlocked(h, reads);
    }

    /** Chiều nhập: Loại văn bản của {@code h} không dựng cây ở quy trình của nó ({@link DocBranchKinds#rootBlocked}). */
    private boolean rootBlocked(DocHeader h, Reads reads) {
        return AppConstants.Direction.IMPORT.equals(h.getDirection()) && executionStatus.appliesTo(h.getDocTypeCode())
                && branchKinds.rootBlocked(h.getProcessKey(), reads.attrsOf(h));
    }

    private boolean hasKind(DocHeader h, String kinds, Reads reads) {
        if (isBlank(kinds) || !executionStatus.appliesTo(h.getDocTypeCode())
                || !AppConstants.Direction.IMPORT.equals(h.getDirection())) {
            return false;
        }
        Map<String, String> attrs = reads.attrsOf(h);
        String kind = attrs == null ? null : attrs.get(DECISION_KIND_FIELD);
        return !isBlank(kind) && Arrays.stream(kinds.split(",")).map(String::trim).anyMatch(kind.trim()::equals);
    }

    /**
     * Quyết định con (loại có Trạng thái thực hiện) còn hiệu lực, theo thứ tự lập.
     */
    private List<DocHeader> decisionChildren(DocHeader parent) {
        return linkedChildren(parent).stream().filter(h -> executionStatus.appliesTo(h.getDocTypeCode())).toList();
    }

    /**
     * Chứng từ (không phải Quyết định) liên kết DECISION tới {@code parent}, theo thứ tự lập. Chứng từ có kho thuộc Chi
     * cục khác bị bỏ: dữ liệu lưu trước khi BE chặn (đo 13/10: BBBGK 645, BBNTBQ 716 kho Rịa gắn QĐ Chi cục khác).
     */
    private List<DocHeader> branchDocs(DocHeader parent, Long branchId) {
        return linkedChildren(parent).stream()
                .filter(h -> !executionStatus.appliesTo(h.getDocTypeCode()))
                .filter(h -> inBranch(h, branchId))
                .toList();
    }

    /**
     * Không biết Chi cục của nhánh hoặc của chứng từ thì giữ — chỉ bỏ khi chắc chắn lệch.
     */
    private boolean inBranch(DocHeader h, Long branchId) {
        if (branchId == null) {
            return true;
        }
        Set<Long> own = branchScope.branchesOf(h);
        if (own.isEmpty() || own.contains(branchId)) {
            return true;
        }
        log.warn("Cây Quyết định bỏ chứng từ {} ({}): kho thuộc Chi cục {} khác nhánh {}", h.getDocHeaderId(),
                h.getDocNo(), own, branchId);
        return false;
    }

    /**
     * Chứng từ còn hiệu lực trỏ DECISION (hoặc Số văn bản căn cứ) tới {@code parent}, theo thứ tự lập.
     */
    private List<DocHeader> linkedChildren(DocHeader parent) {
        // Trong lượt đệm: nạp trước cả cây con của parent theo tầng
        basisLinks.prefetchSubtrees(List.of(parent.getDocHeaderId()));
        java.util.function.Supplier<List<DocCrossRef>> refsFromDb = () -> docCrossRefRepository
                .findByLinkDocHeaderIdAndLinkType(parent.getDocHeaderId(), DECISION_LINK_TYPE);
        List<DocCrossRef> refs = readCache == null ? refsFromDb.get()
                : readCache.refsTo(parent.getDocHeaderId(), DECISION_LINK_TYPE, refsFromDb);
        List<Long> ids = Stream.concat(
                        refs.stream().map(DocCrossRef::getDocHeaderId),
                        basisLinks.childIdsByNumber(parent).stream())
                .filter(Objects::nonNull)
                .filter(id -> !id.equals(parent.getDocHeaderId()))
                .distinct()
                .toList();
        if (ids.isEmpty()) {
            return List.of();
        }
        List<DocHeader> found = readCache == null ? docHeaderRepository.findAllById(ids)
                : readCache.findAllById(ids, () -> docHeaderRepository.findAllById(ids));
        return found.stream()
                .filter(h -> AppConstants.Status.isActive(h.getStatus()))
                .sorted(Comparator.comparing(DocHeader::getDocHeaderId))
                .toList();
    }

    /**
     * Chi cục mở nhánh nhập trong lưới (cột Chi cục, bỏ dòng Đi), theo thứ tự xuất hiện, bỏ trùng.
     */
    private List<Long> branchIdsOf(DocHeader h, Reads reads) {
        return new ArrayList<>(branchScope.branchGridIds(reads.gridsOf(h)));
    }

    /**
     * Chi cục của Quyết định con: cột Chi cục trong lưới, không có thì kho cha cấp BRANCH của điểm kho trong lưới.
     * QĐ chọn số từ hệ thống tích hợp (vd QĐ giao nhiệm vụ) không có lưới điểm kho trên form — điểm kho lấy từ
     * {@code SYNC_DECISION_DETAIL} của QĐ đồng bộ cùng số.
     */
    private Long branchOf(DocHeader h, Reads reads) {
        Map<String, List<Map<String, String>>> grids = reads.gridsOf(h);
        Set<Long> branchIds = branchScope.branchGridIds(grids);
        if (!branchIds.isEmpty()) {
            return branchIds.iterator().next();
        }
        Long fromGrid = branchScope.firstBranchAncestor(branchScope.gridValues(grids, DocBranchScope.WAREHOUSE_COL));
        return fromGrid != null ? fromGrid : branchScope.firstBranchAncestor(branchScope.syncWarehouses(h.getDocNo()));
    }

    private DocDecisionTreeDto.Doc doc(DocHeader h, Reads reads) {
        if (executionStatus.legacyStarted(h)) {
            reads.legacyDocs.add(h.getDocHeaderId());
        }
        return DocDecisionTreeDto.Doc.builder()
                .docHeaderId(h.getDocHeaderId())
                .docNo(h.getDocNo())
                .docTypeCode(h.getDocTypeCode())
                .approvalStatus(h.getApprovalStatus())
                .voucherNo(h.getVoucherNo())
                .inspectionKind(h.getInspectionKind())
                .finishExempt(executionStatus.isFinishExempt(h.getDocTypeCode()))
                .branchKey(h.getBranchKey())
                .build();
    }

    private DocDecisionTreeDto.Node node(DocHeader h, Reads reads) {
        return DocDecisionTreeDto.Node.builder()
                .docHeaderId(h.getDocHeaderId())
                .docNo(h.getDocNo())
                .docTypeCode(h.getDocTypeCode())
                .executionStatus(executionStatus.statusOf(h))
                .attrs(reads.attrsOf(h))
                .approvalStatus(h.getApprovalStatus())
                .approvalStatusName(reads.catalog.nameOf(h.getApprovalStatus()))
                .expired(replacement.isRetired(h))
                .branchKey(h.getBranchKey())
                .build();
    }

    /**
     * Node chuỗi kèm các bản đã bị thay thế (chỉ đọc) đứng ngay trước bản đang hiệu lực — trừ QĐ sinh nhánh
     * ({@code lastIsAnchor}): các bản của nó là gốc ngang cấp ({@link DocDecisionTreeDto#getPeerRoots()}).
     */
    private List<DocDecisionTreeDto.Node> chainNodes(List<DocHeader> docs, Reads reads, boolean lastIsAnchor) {
        List<DocDecisionTreeDto.Node> nodes = new ArrayList<>();
        for (int i = 0; i < docs.size(); i++) {
            DocHeader h = docs.get(i);
            if (executionStatus.appliesTo(h.getDocTypeCode())) {
                if (!(lastIsAnchor && i == docs.size() - 1)) {
                    replacement.predecessors(h.getDocHeaderId()).forEach(old -> nodes.add(node(old, reads)));
                }
                nodes.add(node(h, reads));
            }
        }
        return nodes;
    }

    /**
     * Nhánh Kết thúc khi QĐ đầu nhánh (bản còn hiệu lực đầu tiên) Hoàn thành.
     */
    private static boolean isEnded(DocDecisionTreeDto.Branch branch) {
        return branch.getDecisions().stream()
                .filter(n -> !n.isExpired())
                .findFirst()
                .map(n -> COMPLETED.equals(n.getExecutionStatus()))
                .orElse(false);
    }

    private static long currentDecisions(DocDecisionTreeDto.Branch branch) {
        return branch.getDecisions().stream().filter(n -> !n.isExpired()).count();
    }
}
