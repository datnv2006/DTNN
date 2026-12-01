package com.fis.configengine.service.impl;

import com.business.common.service.support.DocExecutionConfig;
import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.entity.DocAttr;
import com.fis.configengine.entity.DocContent;
import com.fis.configengine.entity.DocCrossRef;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.entity.Warehouse;
import com.fis.configengine.repository.DocAttrRepository;
import com.fis.configengine.repository.DocContentRepository;
import com.fis.configengine.repository.DocCrossRefRepository;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.repository.WarehouseRepository;
import com.fis.configengine.service.DocContentService;
import com.fis.configengine.service.DocGridAttrService;
import com.fis.datapermission.context.DataScopeContext;
import com.fis.datapermission.spi.DataPermissionResolver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.BooleanSupplier;
import java.util.function.LongPredicate;
import java.util.function.Supplier;

/**
 * Bộ nhớ đệm đọc theo LƯỢT — một lần dựng cây tiến trình, một trang danh sách, một file xuất, một lần tính Trạng thái thực
 * hiện. Cây / trạng thái đọc lặp cùng dữ liệu (liên kết DOC_CROSS_REF, DOC_HEADER theo id, DOC_ATTR / DOC_GRID_ATTR của
 * từng chứng từ, cây kho) hàng nghìn lần mỗi request (đo 01/11: cây QĐ 2199 = 1 869 câu SQL, 1 600 câu là thuộc tính /
 * lưới từng chứng từ). Ở đây đọc THEO LÔ id (IN ≤ {@value #IN_LIMIT}) rồi trả từ bộ nhớ.
 *
 * <p><b>Giữ đúng kết quả:</b> chỉ đệm dữ liệu đọc, không đệm kết luận nghiệp vụ; lượt chỉ mở ở thao tác CHỈ ĐỌC (hoặc
 * trong một hàm đọc thuần như dựng cây) và đóng ngay sau đó ⇒ không có ghi xen giữa. Ngoài lượt các hàm gọi {@code fromDb}
 * của người gọi (đọc DB như cũ). Bảng có luật phân quyền dữ liệu (DATA_PERMISSION_RULE) đang áp cho câu hiện tại: DOC_HEADER
 * kiểm phạm vi theo lô (một câu có chèn luật cho cả tập id, thay vì một câu mỗi nút — D1 làm đọc theo 1 id chậm hơn);
 * bảng khác có luật thì KHÔNG dùng đệm (đọc thẳng như cũ). Phạm vi quyền {@code @DataScope} tường minh ⇒ không dùng đệm.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DocReadCache {

    /** Oracle tối đa 1 000 phần tử mỗi IN — chừa biên. */
    static final int IN_LIMIT = 900;
    /** Trần số chứng từ nạp theo lô mỗi lần hụt đệm (nhóm anh em). */
    private static final int MAX_BATCH = 1800;

    private static final String DOC_HEADER = "DOC_HEADER";
    private static final String DOC_ATTR = "DOC_ATTR";
    private static final String DOC_CONTENT = "DOC_CONTENT";
    private static final String DOC_GRID_ATTR = "DOC_GRID_ATTR";
    private static final String DOC_CROSS_REF = "DOC_CROSS_REF";

    private static final ThreadLocal<Pass> CURRENT = new ThreadLocal<>();

    private final DocHeaderRepository headerRepo;
    private final DocCrossRefRepository crossRefRepo;
    private final DocAttrRepository attrRepo;
    private final DocContentRepository contentRepo;
    private final DocContentService contentService;
    private final DocGridAttrService gridService;
    private final com.fis.configengine.repository.DocGridAttrRepository gridRepo;
    private final WarehouseRepository warehouseRepo;
    private final DocExecutionConfig exec;
    private final ObjectProvider<DataPermissionResolver> permissions;

    /** Dữ liệu đã đọc trong một lượt. */
    static final class Pass {
        final Map<Long, DocHeader> headers = new HashMap<>();
        final Set<Long> missingHeaders = new HashSet<>();
        final Set<Long> scopeChecked = new HashSet<>();
        final Set<Long> visible = new HashSet<>();
        final Map<Long, List<DocCrossRef>> refsFrom = new HashMap<>();
        final Map<Long, List<DocCrossRef>> refsTo = new HashMap<>();
        final Map<Long, Map<String, String>> attrRows = new HashMap<>();
        final Map<Long, Map<String, String>> contentRows = new HashMap<>();
        final Map<Boolean, Map<String, Boolean>> contentKeys = new HashMap<>();
        final Map<Long, Map<String, List<Map<String, String>>>> grids = new HashMap<>();
        final Map<Boolean, Map<Long, List<Long>>> byNumber = new HashMap<>();
        final Map<Boolean, Map<Long, List<Long>>> parents = new HashMap<>();
        final Map<Long, Optional<Warehouse>> warehouses = new HashMap<>();
        final Map<String, List<Long>> syncWarehouses = new HashMap<>();
        final Map<Long, Set<Long>> groupOf = new HashMap<>();
        final Map<Boolean, Set<Long>> expanded = new HashMap<>();
        final Map<String, Boolean> scopedTables = new HashMap<>();
        final Map<String, Object> memo = new HashMap<>();
        final Map<String, Map<Long, Partial>> partials = new HashMap<>();
        int queries;
    }

    /** Chạy {@code action} trong một lượt đệm; đã có lượt (lồng nhau) thì dùng lượt đó. */
    public <T> T within(Supplier<T> action) {
        if (CURRENT.get() != null) {
            return action.get();
        }
        Pass pass = new Pass();
        CURRENT.set(pass);
        try {
            return action.get();
        } finally {
            CURRENT.remove();
            if (log.isDebugEnabled()) {
                log.debug("DocReadCache: lượt đọc dùng {} câu nạp theo lô, {} chứng từ", pass.queries, pass.headers.size());
            }
        }
    }

    public void run(Runnable action) {
        within(() -> {
            action.run();
            return null;
        });
    }

    /** Đang trong một lượt đệm. */
    public boolean active() {
        return CURRENT.get() != null;
    }

    // ---- Phạm vi quyền dữ liệu ----

    /** Câu SQL lúc này có bị chèn luật cho {@code table} không (bỏ qua phạm vi / bảng không có luật ⇒ không). */
    private boolean scopedNow(Pass pass, String table) {
        if (DataScopeContext.isBypassed()) {
            return false;
        }
        return pass.scopedTables.computeIfAbsent(table, t -> {
            DataPermissionResolver resolver = permissions.getIfAvailable();
            if (resolver == null) {
                return false;
            }
            try {
                Set<String> scoped = resolver.scopedEntities();
                return scoped != null && scoped.stream().anyMatch(s -> s.equalsIgnoreCase(t));
            } catch (RuntimeException e) {
                // Không biết ⇒ coi như có luật: không dùng đệm cho bảng đó (đọc thẳng như cũ)
                return true;
            }
        });
    }

    /** Pass dùng được cho bảng {@code table}: có lượt, không có phạm vi tường minh, bảng không bị chèn luật lúc này. */
    private Pass usable(String table) {
        Pass pass = CURRENT.get();
        if (pass == null || DataScopeContext.get() != null || scopedNow(pass, table)) {
            return null;
        }
        return pass;
    }

    // ---- DOC_HEADER ----

    /**
     * Chứng từ theo id như {@code findById} ở phạm vi quyền hiện tại; không dùng được đệm thì gọi {@code fromDb} (đọc DB như cũ).
     */
    public Optional<DocHeader> findById(Long id, Supplier<Optional<DocHeader>> fromDb) {
        Pass pass = headerPass();
        if (pass == null || id == null) {
            return fromDb.get();
        }
        return Optional.ofNullable(visibleHeaders(pass, List.of(id)).get(id));
    }

    /** Như {@code findActiveById}: STATUS khác 0 (hoặc NULL). Không dùng được đệm thì gọi {@code fromDb}. */
    public Optional<DocHeader> findActiveById(Long id, Supplier<Optional<DocHeader>> fromDb) {
        Pass pass = headerPass();
        if (pass == null || id == null) {
            return fromDb.get();
        }
        return Optional.ofNullable(visibleHeaders(pass, List.of(id)).get(id))
                .filter(x -> AppConstants.Status.isActive(x.getStatus()));
    }

    /** Như {@code existsActiveById}: có chứng từ còn hiệu lực. Không dùng được đệm thì gọi {@code fromDb}. */
    public boolean existsActive(Long id, BooleanSupplier fromDb) {
        Pass pass = headerPass();
        if (pass == null || id == null) {
            return fromDb.getAsBoolean();
        }
        return Optional.ofNullable(visibleHeaders(pass, List.of(id)).get(id))
                .filter(x -> AppConstants.Status.isActive(x.getStatus())).isPresent();
    }

    /**
     * Như {@code findAllById}: chứng từ thấy được trong phạm vi quyền hiện tại, theo thứ tự id hỏi. Không dùng được đệm
     * thì gọi {@code fromDb}.
     */
    public List<DocHeader> findAllById(Collection<Long> ids, Supplier<List<DocHeader>> fromDb) {
        Pass pass = headerPass();
        if (pass == null || ids == null) {
            return fromDb.get();
        }
        Map<Long, DocHeader> found = visibleHeaders(pass, ids);
        List<DocHeader> result = new ArrayList<>();
        new LinkedHashSet<>(ids).forEach(id -> {
            DocHeader h = found.get(id);
            if (h != null) {
                result.add(h);
            }
        });
        return result;
    }

    /** Pass dùng được cho DOC_HEADER (có luật thì kiểm phạm vi theo lô — xem {@link #visibleHeaders}). */
    private Pass headerPass() {
        Pass pass = CURRENT.get();
        return pass == null || DataScopeContext.get() != null ? null : pass;
    }

    private Map<Long, DocHeader> visibleHeaders(Pass pass, Collection<Long> ids) {
        loadHeaders(pass, ids);
        Map<Long, DocHeader> result = new HashMap<>();
        if (!scopedNow(pass, DOC_HEADER)) {
            ids.stream().filter(Objects::nonNull).forEach(id -> {
                DocHeader h = pass.headers.get(id);
                if (h != null) {
                    result.put(id, h);
                }
            });
            return result;
        }
        checkScope(pass, ids);
        ids.stream().filter(pass.visible::contains).forEach(id -> result.put(id, pass.headers.get(id)));
        return result;
    }

    /**
     * Kiểm phạm vi quyền DOC_HEADER cho {@code ids} bằng câu {@code findAllById} CÓ chèn luật — gộp luôn các chứng từ đã
     * nạp mà chưa kiểm (đi trước một bước: tầng con của cây thường cần ngay sau) để cả cây chỉ tốn vài câu.
     */
    private void checkScope(Pass pass, Collection<Long> ids) {
        Set<Long> todo = new LinkedHashSet<>();
        ids.stream().filter(Objects::nonNull).filter(id -> !pass.scopeChecked.contains(id))
                .filter(pass.headers::containsKey).forEach(todo::add);
        if (todo.isEmpty()) {
            return;
        }
        for (Long known : pass.headers.keySet()) {
            if (todo.size() >= MAX_BATCH) {
                break;
            }
            if (!pass.scopeChecked.contains(known)) {
                todo.add(known);
            }
        }
        for (List<Long> chunk : chunks(todo)) {
            pass.queries++;
            headerRepo.findAllById(chunk).forEach(h -> pass.visible.add(h.getDocHeaderId()));
            pass.scopeChecked.addAll(chunk);
        }
    }

    /** Nạp DOC_HEADER (bỏ phạm vi quyền — phạm vi kiểm riêng ở {@link #checkScope}) cho id chưa có. */
    void loadHeaders(Pass pass, Collection<Long> ids) {
        List<Long> todo = ids.stream().filter(Objects::nonNull).distinct()
                .filter(id -> !pass.headers.containsKey(id) && !pass.missingHeaders.contains(id)).toList();
        for (List<Long> chunk : chunks(todo)) {
            pass.queries++;
            List<DocHeader> rows = DataScopeContext.runUnscoped(() -> headerRepo.findAllById(chunk));
            rows.forEach(h -> pass.headers.put(h.getDocHeaderId(), h));
            chunk.stream().filter(id -> !pass.headers.containsKey(id)).forEach(pass.missingHeaders::add);
        }
    }

    /** Nạp trước DOC_HEADER (bỏ phạm vi) cho các id — không đổi gì ngoài lượt. Trả các id có thật. */
    public List<DocHeader> preloadHeaders(Collection<Long> ids) {
        Pass pass = CURRENT.get();
        if (pass == null || ids == null || ids.isEmpty()) {
            return List.of();
        }
        loadHeaders(pass, ids);
        return ids.stream().map(pass.headers::get).filter(Objects::nonNull).toList();
    }

    /**
     * Một trang danh sách: nạp theo lô DOC_HEADER + liên kết của các dòng và của chứng từ cha (vai DECISION) của chúng — các
     * cờ theo dòng (khoá Hủy, nhân bản, trạng thái) đọc chuỗi cha của từng dòng. Ngoài lượt không làm gì.
     */
    public void preloadPage(Collection<Long> ids) {
        Pass pass = CURRENT.get();
        if (pass == null || ids == null || ids.isEmpty()) {
            return;
        }
        group(ids);
        preloadHeaders(ids);
        if (!preloadRefs(ids)) {
            return;
        }
        Set<Long> parents = new LinkedHashSet<>();
        ids.forEach(id -> pass.refsFrom.getOrDefault(id, List.of()).stream()
                .filter(r -> AppConstants.ExecutionStatus.DECISION_LINK_TYPE.equals(r.getLinkType()))
                .map(DocCrossRef::getLinkDocHeaderId).filter(Objects::nonNull).forEach(parents::add));
        if (!parents.isEmpty()) {
            group(parents);
            preloadHeaders(parents);
            preloadRefs(parents);
        }
    }

    /** Ghi nhận một nhóm chứng từ anh em: hụt đệm thuộc tính / lưới của một chứng từ thì nạp cả nhóm một lần. */
    public void group(Collection<Long> ids) {
        Pass pass = CURRENT.get();
        if (pass == null || ids == null || ids.size() < 2) {
            return;
        }
        Set<Long> group = new LinkedHashSet<>(ids);
        group.forEach(id -> pass.groupOf.merge(id, group, (a, b) -> {
            Set<Long> merged = new LinkedHashSet<>(a);
            merged.addAll(b);
            return merged;
        }));
    }

    /** Loại có Trạng thái thực hiện ({@code DOC_EXECUTION_CONFIG.doc-type-codes}) — như {@code DocExecutionStatusService.appliesTo}. */
    boolean isDecisionType(String docTypeCode) {
        return docTypeCode != null && Arrays.stream(exec.text("doc-type-codes").split(","))
                .map(String::trim).anyMatch(c -> c.equalsIgnoreCase(docTypeCode.trim()));
    }

    /** Header đã nạp trong lượt (không kiểm phạm vi) — dùng nội bộ cho nạp theo lô. */
    DocHeader loadedHeader(Long id) {
        Pass pass = CURRENT.get();
        return pass == null ? null : pass.headers.get(id);
    }

    // ---- DOC_CROSS_REF ----

    /** Như {@code findByDocHeaderIdAndLinkType}; không dùng được đệm thì gọi {@code fromDb}. */
    public List<DocCrossRef> refsFrom(Long docHeaderId, String linkType, Supplier<List<DocCrossRef>> fromDb) {
        Pass pass = usable(DOC_CROSS_REF);
        if (pass == null || docHeaderId == null) {
            return fromDb.get();
        }
        loadRefs(pass, List.of(docHeaderId));
        return pass.refsFrom.getOrDefault(docHeaderId, List.of()).stream()
                .filter(r -> Objects.equals(linkType, r.getLinkType())).toList();
    }

    /** Như {@code findByLinkDocHeaderIdAndLinkType}; không dùng được đệm thì gọi {@code fromDb}. */
    public List<DocCrossRef> refsTo(Long linkDocHeaderId, String linkType, Supplier<List<DocCrossRef>> fromDb) {
        Pass pass = usable(DOC_CROSS_REF);
        if (pass == null || linkDocHeaderId == null) {
            return fromDb.get();
        }
        loadRefs(pass, List.of(linkDocHeaderId));
        return pass.refsTo.getOrDefault(linkDocHeaderId, List.of()).stream()
                .filter(r -> Objects.equals(linkType, r.getLinkType())).toList();
    }

    /** Nạp liên kết hai chiều (mọi vai) của các id theo lô; trả {@code false} khi không dùng được đệm. */
    public boolean preloadRefs(Collection<Long> ids) {
        Pass pass = usable(DOC_CROSS_REF);
        if (pass == null) {
            return false;
        }
        loadRefs(pass, ids);
        return true;
    }

    private void loadRefs(Pass pass, Collection<Long> ids) {
        List<Long> todo = ids.stream().filter(Objects::nonNull).distinct().filter(id -> !pass.refsFrom.containsKey(id))
                .toList();
        for (List<Long> chunk : chunks(todo)) {
            pass.queries += 2;
            chunk.forEach(id -> {
                pass.refsFrom.put(id, new ArrayList<>());
                pass.refsTo.put(id, new ArrayList<>());
            });
            crossRefRepo.findByDocHeaderIdIn(chunk).forEach(r -> pass.refsFrom.get(r.getDocHeaderId()).add(r));
            crossRefRepo.findByLinkDocHeaderIdIn(chunk).forEach(r -> pass.refsTo.get(r.getLinkDocHeaderId()).add(r));
        }
    }

    // ---- DOC_ATTR / DOC_CONTENT / DOC_GRID_ATTR ----

    /**
     * Như {@code DocAttrService.getAttrs}: DOC_ATTR + DOC_CONTENT (khoá đang khai STORAGE=CONTENT, theo phạm vi quyền
     * hiện tại của DOC_FIELD_KEY). Trả bản sao. Không dùng được đệm thì gọi {@code fromDb}.
     */
    public Map<String, String> attrs(Long docHeaderId, Supplier<Map<String, String>> fromDb) {
        Pass pass = usable(DOC_ATTR);
        if (pass == null || docHeaderId == null || usable(DOC_CONTENT) == null) {
            return fromDb.get();
        }
        loadAttrs(pass, docHeaderId);
        Map<String, String> result = new LinkedHashMap<>(pass.attrRows.getOrDefault(docHeaderId, Map.of()));
        Map<String, String> contents = pass.contentRows.getOrDefault(docHeaderId, Map.of());
        if (!contents.isEmpty()) {
            Set<String> active = activeContentKeys(pass, contents.keySet());
            contents.forEach((k, v) -> {
                if (active.contains(k)) {
                    result.put(k, v);
                }
            });
        }
        return result;
    }

    /**
     * Giá trị DOC_ATTR của một khoá như {@code findByDocHeaderIdAndFieldKey(..).getValue()}; {@code Optional.empty()} khi
     * không có dòng hoặc giá trị NULL. Không dùng được đệm thì gọi {@code fromDb}.
     */
    public Optional<String> attrValue(Long docHeaderId, String fieldKey, Supplier<Optional<String>> fromDb) {
        Pass pass = usable(DOC_ATTR);
        if (pass == null || docHeaderId == null) {
            return fromDb.get();
        }
        loadAttrs(pass, docHeaderId);
        return Optional.ofNullable(pass.attrRows.getOrDefault(docHeaderId, Map.of()).get(fieldKey));
    }

    /** Như {@code DocGridAttrService.getGridAttrs} (bản sao sâu). Không dùng được đệm thì gọi {@code fromDb}. */
    public Map<String, List<Map<String, String>>> grids(Long docHeaderId,
                                                        Supplier<Map<String, List<Map<String, String>>>> fromDb) {
        Pass pass = usable(DOC_GRID_ATTR);
        if (pass == null || docHeaderId == null) {
            return fromDb.get();
        }
        if (!pass.grids.containsKey(docHeaderId)) {
            List<Long> batch = batchOf(pass, docHeaderId, pass.grids.keySet());
            pass.queries++;
            Map<Long, Map<String, List<Map<String, String>>>> loaded = gridService.getGridAttrsByDocHeaderIds(batch);
            batch.forEach(id -> pass.grids.put(id, loaded.getOrDefault(id, Map.of())));
        }
        Map<String, List<Map<String, String>>> copy = new LinkedHashMap<>();
        pass.grids.get(docHeaderId).forEach((grid, rows) -> {
            List<Map<String, String>> list = new ArrayList<>(rows.size());
            rows.forEach(r -> list.add(new LinkedHashMap<>(r)));
            copy.put(grid, list);
        });
        return copy;
    }

    private void loadAttrs(Pass pass, Long docHeaderId) {
        if (pass.attrRows.containsKey(docHeaderId)) {
            return;
        }
        List<Long> batch = batchOf(pass, docHeaderId, pass.attrRows.keySet());
        pass.queries += 2;
        batch.forEach(id -> {
            pass.attrRows.put(id, new LinkedHashMap<>());
            pass.contentRows.put(id, new LinkedHashMap<>());
        });
        for (List<Long> chunk : chunks(batch)) {
            for (DocAttr a : attrRepo.findByDocHeaderIdIn(chunk)) {
                pass.attrRows.get(a.getDocHeaderId()).put(a.getFieldKey(), a.getValue());
            }
            for (DocContent c : contentRepo.findByDocHeaderIdIn(chunk)) {
                pass.contentRows.get(c.getDocHeaderId()).put(c.getFieldKey(), c.getContent());
            }
        }
    }

    /** Khoá đang khai STORAGE=CONTENT — tra trong phạm vi quyền hiện tại (DOC_FIELD_KEY có thể có luật), nhớ theo trạng thái bỏ phạm vi. */
    private Set<String> activeContentKeys(Pass pass, Set<String> keys) {
        Map<String, Boolean> known = pass.contentKeys.computeIfAbsent(DataScopeContext.isBypassed(), b -> new HashMap<>());
        List<String> missing = keys.stream().filter(k -> !known.containsKey(k)).toList();
        if (!missing.isEmpty()) {
            Set<String> active = contentService.contentKeys(missing);
            missing.forEach(k -> known.put(k, active.contains(k)));
        }
        Set<String> result = new HashSet<>();
        keys.forEach(k -> {
            if (Boolean.TRUE.equals(known.get(k))) {
                result.add(k);
            }
        });
        return result;
    }

    /**
     * Lô nạp khi hụt đệm của {@code id}: chính nó + nhóm anh em ({@link #group}) + mọi Quyết định đã biết khi nó là
     * Quyết định — chưa nạp (không có trong {@code loaded}: tập khoá đã đệm).
     */
    private List<Long> batchOf(Pass pass, Long id, Set<Long> loaded) {
        Set<Long> batch = new LinkedHashSet<>(List.of(id));
        for (Long other : pass.groupOf.getOrDefault(id, Set.of())) {
            if (batch.size() >= MAX_BATCH) {
                break;
            }
            if (!loaded.contains(other)) {
                batch.add(other);
            }
        }
        DocHeader h = pass.headers.get(id);
        if (h != null && isDecisionType(h.getDocTypeCode())) {
            addKnownDecisions(pass, batch, loaded::contains);
        }
        return new ArrayList<>(batch);
    }

    private void addKnownDecisions(Pass pass, Set<Long> batch, LongPredicate loaded) {
        for (DocHeader other : pass.headers.values()) {
            if (batch.size() >= MAX_BATCH) {
                break;
            }
            if (isDecisionType(other.getDocTypeCode()) && !loaded.test(other.getDocHeaderId())) {
                batch.add(other.getDocHeaderId());
            }
        }
    }

    /** Thuộc tính đầu form + lưới CHỈ gồm vài khoá (bản sao). */
    public record Partial(Map<String, String> attrs, Map<String, List<Map<String, String>>> grids) {
    }

    /**
     * Như {@code getAttrs} + {@code getGridAttrs} nhưng CHỈ các khoá {@code attrKeys} (đầu form) và {@code gridKeys} (cột lưới)
     * — đủ cho phép tính chỉ đọc vài ô (vd Chi cục của chứng từ khi xếp vào nhánh của cây): nạp theo nhóm anh em mà không kéo
     * cả trăm thuộc tính mỗi chứng từ. Thứ tự lưới / dòng như bản đầy đủ. {@code null} = không dùng được đệm.
     */
    public Partial partial(Long docHeaderId, Set<String> attrKeys, Set<String> gridKeys) {
        Pass pass = usable(DOC_ATTR);
        if (pass == null || docHeaderId == null || usable(DOC_CONTENT) == null || usable(DOC_GRID_ATTR) == null) {
            return null;
        }
        String sig = new java.util.TreeSet<>(attrKeys) + "|" + new java.util.TreeSet<>(gridKeys);
        Map<Long, Partial> known = pass.partials.computeIfAbsent(sig, k -> new HashMap<>());
        if (!known.containsKey(docHeaderId)) {
            loadPartial(pass, batchOf(pass, docHeaderId, known.keySet()), attrKeys, gridKeys, known);
        }
        Partial p = known.get(docHeaderId);
        Map<String, String> attrs = new LinkedHashMap<>(p.attrs());
        Map<String, List<Map<String, String>>> grids = new LinkedHashMap<>();
        p.grids().forEach((g, rows) -> {
            List<Map<String, String>> list = new ArrayList<>(rows.size());
            rows.forEach(r -> list.add(new LinkedHashMap<>(r)));
            grids.put(g, list);
        });
        return new Partial(attrs, grids);
    }

    private void loadPartial(Pass pass, List<Long> batch, Set<String> attrKeys, Set<String> gridKeys,
                             Map<Long, Partial> known) {
        Map<Long, Map<String, String>> attrs = new HashMap<>();
        Map<Long, Map<String, String>> contents = new HashMap<>();
        Map<Long, Map<String, Map<Integer, Map<String, String>>>> grids = new HashMap<>();
        batch.forEach(id -> {
            attrs.put(id, new LinkedHashMap<>());
            contents.put(id, new LinkedHashMap<>());
            grids.put(id, new LinkedHashMap<>());
        });
        for (List<Long> chunk : chunks(batch)) {
            pass.queries += 3;
            attrRepo.findByDocHeaderIdInAndFieldKeyIn(chunk, attrKeys)
                    .forEach(a -> attrs.get(a.getDocHeaderId()).put(a.getFieldKey(), a.getValue()));
            contentRepo.findByDocHeaderIdInAndFieldKeyIn(chunk, attrKeys)
                    .forEach(c -> contents.get(c.getDocHeaderId()).put(c.getFieldKey(), c.getContent()));
            gridRepo.findByDocHeaderIdInAndFieldKeyInOrderByDocHeaderIdAscGridKeyAscRowNoAsc(chunk, gridKeys)
                    .forEach(g -> grids.get(g.getDocHeaderId()).computeIfAbsent(g.getGridKey(), k -> new LinkedHashMap<>())
                            .computeIfAbsent(g.getRowNo(), k -> new LinkedHashMap<>()).put(g.getFieldKey(), g.getValue()));
        }
        for (Long id : batch) {
            Map<String, String> own = attrs.get(id);
            Map<String, String> content = contents.get(id);
            if (!content.isEmpty()) {
                // Như getAttrs: nội dung (khoá đang khai STORAGE=CONTENT) đè giá trị DOC_ATTR cùng khoá
                Set<String> active = activeContentKeys(pass, content.keySet());
                content.forEach((k, v) -> {
                    if (active.contains(k)) {
                        own.put(k, v);
                    }
                });
            }
            Map<String, List<Map<String, String>>> byGrid = new LinkedHashMap<>();
            grids.get(id).forEach((g, rows) -> byGrid.put(g, new ArrayList<>(rows.values())));
            known.put(id, new Partial(own, byGrid));
        }
    }

    // ---- Kết quả suy ra (đệm theo id) ----

    /**
     * Đệm trong lượt một giá trị BẤT BIẾN tính từ cấu hình (vd ACTION_POLICY đã phân tích của một loại chứng từ) theo khoá;
     * ngoài lượt thì tính thẳng. Khoá gồm cả trạng thái bỏ phạm vi quyền (cấu hình đọc theo phạm vi hiện tại).
     */
    @SuppressWarnings("unchecked")
    public <T> T memo(String key, Supplier<T> compute) {
        Pass pass = CURRENT.get();
        if (pass == null || DataScopeContext.get() != null) {
            return compute.get();
        }
        String full = DataScopeContext.isBypassed() + "|" + key;
        if (pass.memo.containsKey(full)) {
            return (T) pass.memo.get(full);
        }
        T value = compute.get();
        pass.memo.put(full, value);
        return value;
    }

    /** Đệm theo id cho kết quả tính từ dữ liệu đọc (vd văn bản cấp trên); ngoài lượt thì tính thẳng. */
    public List<Long> parentIds(Long id, Supplier<List<Long>> compute) {
        Pass pass = CURRENT.get();
        if (pass == null || DataScopeContext.get() != null || id == null) {
            return compute.get();
        }
        Map<Long, List<Long>> memo = pass.parents.computeIfAbsent(DataScopeContext.isBypassed(), b -> new HashMap<>());
        List<Long> cached = memo.get(id);
        if (cached != null) {
            return cached;
        }
        List<Long> value = List.copyOf(compute.get());
        memo.put(id, value);
        return value;
    }

    /** Văn bản con theo Số văn bản căn cứ đã tính trong lượt; {@code null} = chưa có / không trong lượt. */
    public List<Long> byNumber(Long parentId) {
        Pass pass = CURRENT.get();
        return pass == null ? null : pass.byNumber.getOrDefault(DataScopeContext.isBypassed(), Map.of()).get(parentId);
    }

    public void putByNumber(Long parentId, List<Long> children) {
        Pass pass = CURRENT.get();
        if (pass != null && parentId != null) {
            pass.byNumber.computeIfAbsent(DataScopeContext.isBypassed(), b -> new HashMap<>()).put(parentId, List.copyOf(children));
        }
    }

    /** Đánh dấu {@code id} đã nạp trước cây con (theo trạng thái phạm vi quyền); {@code false} nếu đã làm hoặc không trong lượt. */
    boolean markExpanded(Long id) {
        Pass pass = CURRENT.get();
        return pass != null && id != null
                && pass.expanded.computeIfAbsent(DataScopeContext.isBypassed(), b -> new HashSet<>()).add(id);
    }

    // ---- Cây kho (cấu trúc — bỏ phạm vi quyền như {@code DocBranchScope}) ----

    /** Kho theo id (bỏ phạm vi quyền); ngoài lượt thì đọc thẳng. */
    public Warehouse warehouse(Long id) {
        Pass pass = CURRENT.get();
        if (pass == null) {
            return DataScopeContext.runUnscoped(() -> warehouseRepo.findById(id)).orElse(null);
        }
        return pass.warehouses.computeIfAbsent(id, k -> {
            pass.queries++;
            return DataScopeContext.runUnscoped(() -> warehouseRepo.findById(k));
        }).orElse(null);
    }

    /** Điểm kho của QĐ đồng bộ theo số — đệm theo số trong lượt. */
    public List<Long> syncWarehouses(String decisionNo, Function<String, List<Long>> compute) {
        Pass pass = CURRENT.get();
        if (pass == null) {
            return compute.apply(decisionNo);
        }
        String key = decisionNo == null ? "" : decisionNo.trim();
        List<Long> cached = pass.syncWarehouses.get(key);
        if (cached != null) {
            return cached;
        }
        List<Long> value = List.copyOf(compute.apply(decisionNo));
        pass.syncWarehouses.put(key, value);
        return value;
    }

    static <T> List<List<T>> chunks(Collection<T> items) {
        List<T> list = new ArrayList<>(items);
        List<List<T>> out = new ArrayList<>();
        for (int i = 0; i < list.size(); i += IN_LIMIT) {
            out.add(list.subList(i, Math.min(i + IN_LIMIT, list.size())));
        }
        return out;
    }
}
