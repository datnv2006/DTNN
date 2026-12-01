package com.fis.configengine.service.impl;

import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.entity.DocAttr;
import com.fis.configengine.entity.DocCrossRef;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocAttrRepository;
import com.fis.configengine.repository.DocCrossRefRepository;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.service.DocAttrService;
import com.fis.core.helper.MessageHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Đệm trạng thái thực hiện dùng chung trong một lượt đọc (P5): cùng kết quả như tính riêng từng lần với mọi thứ tự gọi;
 * chuỗi có liên kết vòng thì KHÔNG ghi đệm (kết quả phụ thuộc điểm vào) nhưng vẫn trả như cũ.
 */
class DocExecutionStatusSharedMemoTest {
    private static final String DECISION = "DECISION";

    private final Map<Long, DocHeader> headers = new HashMap<>();
    private final Map<Long, List<Long>> parentsOf = new HashMap<>();
    private final Map<String, DocAttr> attrs = new HashMap<>();
    private final Map<String, Object> passMemo = new HashMap<>();

    private DocExecutionStatusService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        DocCrossRefRepository crossRefRepo = mock(DocCrossRefRepository.class);
        DocHeaderRepository headerRepo = mock(DocHeaderRepository.class);
        DocAttrRepository attrRepo = mock(DocAttrRepository.class);
        when(crossRefRepo.findByLinkDocHeaderIdAndLinkType(anyLong(), eq(DECISION))).thenAnswer(i -> {
            Long parent = i.getArgument(0);
            List<DocCrossRef> refs = new ArrayList<>();
            parentsOf.forEach((child, parents) -> {
                if (parents.contains(parent)) {
                    refs.add(DocCrossRef.builder().docHeaderId(child).linkDocHeaderId(parent).linkType(DECISION).build());
                }
            });
            return refs;
        });
        when(headerRepo.findAllById(anyCollection())).thenAnswer(i -> ((Collection<Long>) i.getArgument(0)).stream()
                .map(headers::get).filter(Objects::nonNull).toList());
        when(attrRepo.findByDocHeaderIdAndFieldKey(anyLong(), anyString()))
                .thenAnswer(i -> attrs.get(i.getArgument(0) + ":" + i.getArgument(1)));
        DocWorkflowSupport workflow = mock(DocWorkflowSupport.class);
        DocBranchScope branchScope = mock(DocBranchScope.class);
        when(branchScope.branchesOf(any(DocHeader.class))).thenReturn(Set.of(6L));
        var c = new DocExecutionCollaborators(crossRefRepo, headerRepo, workflow, branchScope);
        service = new DocExecutionStatusService(headerRepo, c.exec, attrRepo, mock(DocAttrService.class),
                mock(MessageHelper.class), workflow, branchScope, new com.fasterxml.jackson.databind.ObjectMapper(),
                c.replacement, c.basisLinks, c.branchKinds, c.stocktakeRules);
        c.exec.set("doc-type-codes", "QDNH");
        // Lượt đọc giả: chỉ cần memo của lượt (các hàm đọc khác hụt đệm ⇒ đọc repository như ngoài lượt)
        // Mặc định các hàm đọc của đệm coi như hụt ⇒ gọi fromDb (đối số cuối) = đọc repository như ngoài lượt
        DocReadCache cache = mock(DocReadCache.class, org.mockito.Mockito.withSettings().defaultAnswer(inv -> {
            Object last = inv.getArguments().length == 0 ? null : inv.getArguments()[inv.getArguments().length - 1];
            if (last instanceof java.util.function.BooleanSupplier fromDb) {
                return fromDb.getAsBoolean();
            }
            if (last instanceof Supplier<?> fromDb) {
                return fromDb.get();
            }
            return inv.getMethod().getReturnType() == boolean.class ? Boolean.FALSE : null;
        }));
        when(cache.active()).thenReturn(true);
        when(cache.memo(anyString(), any())).thenAnswer(i -> passMemo.computeIfAbsent(i.getArgument(0),
                k -> ((Supplier<Object>) i.getArgument(1)).get()));
        when(cache.within(any())).thenAnswer(i -> ((Supplier<Object>) i.getArgument(0)).get());
        service.setReadCache(cache);
    }

    private void decision(Long id, Long... parents) {
        headers.put(id, DocHeader.builder().docHeaderId(id).docTypeCode("QDNH").docNo("QD-" + id).direction("IMPORT")
                .status(1).build());
        parentsOf.put(id, List.of(parents));
    }

    private void finish(Long id) {
        attrs.put(id + ":EXEC_FINISHED_AT", DocAttr.builder().docHeaderId(id).fieldKey("EXEC_FINISHED_AT")
                .value("2026-10-20T08:00:00").build());
    }

    @SuppressWarnings("unchecked")
    private Set<Long> sharedKeys() {
        return ((Map<Long, Object>) passMemo.get("execStatus|shared")).keySet();
    }

    private Map<Long, String> statuses(List<Long> order, boolean shared) {
        service.setSharedMemo(shared);
        passMemo.clear();
        Map<Long, String> out = new LinkedHashMap<>();
        order.forEach(id -> out.put(id, service.statusOf(headers.get(id))));
        return out;
    }

    @Test
    void sharedPassGivesSameStatusesAsFreshComputationInAnyOrder() {
        // 1 ← 2 ← {3, 4}; 4 Kết thúc, 3 chưa ⇒ 2 và 1 chưa Hoàn thành
        decision(1L);
        decision(2L, 1L);
        decision(3L, 2L);
        decision(4L, 2L);
        finish(4L);
        Map<Long, String> fresh = statuses(List.of(1L, 2L, 3L, 4L), false);

        assertThat(statuses(List.of(1L, 2L, 3L, 4L), true)).isEqualTo(fresh);
        assertThat(statuses(List.of(4L, 3L, 2L, 1L), true)).isEqualTo(fresh);
        assertThat(fresh).containsEntry(4L, AppConstants.ExecutionStatus.COMPLETED);
        assertThat(passMemo).containsKey("execStatus|shared");
        assertThat(sharedKeys()).contains(1L, 2L, 3L, 4L);
    }

    @Test
    void cyclicChainIsNotSharedButKeepsFreshResult() {
        decision(1L, 2L);
        decision(2L, 1L);
        decision(3L, 2L);
        finish(3L);
        Map<Long, String> fresh = statuses(List.of(1L, 2L, 3L), false);

        Map<Long, String> freshReverse = statuses(List.of(3L, 2L, 1L), false);
        assertThat(statuses(List.of(3L, 2L, 1L), true)).isEqualTo(freshReverse);
        assertThat(statuses(List.of(1L, 2L, 3L), true)).isEqualTo(fresh);
        // 1 và 2 nằm trên vòng: không được ghi đệm lượt

        assertThat(sharedKeys()).doesNotContain(1L, 2L);
    }

    @Test
    void storeAcrossRequestsReusesStatusesWhileTheDbTokenIsUnchanged() {
        decision(1L);
        decision(2L, 1L);
        decision(3L, 2L);
        finish(3L);
        Map<Long, String> fresh = statuses(List.of(1L, 2L, 3L), false);
        var jdbc = mock(org.springframework.jdbc.core.JdbcTemplate.class);
        when(jdbc.queryForObject(DocExecutionStatusStore.TOKEN_SQL, Long.class)).thenReturn(7L);
        DocExecutionStatusStore store = new DocExecutionStatusStore(jdbc, true, 60);
        service.setCrossRequest(store);
        try {
            assertThat(statuses(List.of(3L, 2L, 1L), true)).isEqualTo(fresh);
            // Request sau (lượt mới), cùng dấu: dùng lại kết quả kể cả khi dữ liệu trong repository giả đổi
            finish(1L);
            assertThat(statuses(List.of(1L, 2L, 3L), true)).isEqualTo(fresh);
            // Dấu đổi (có commit) ⇒ tính lại theo dữ liệu mới, như tính riêng
            when(jdbc.queryForObject(DocExecutionStatusStore.TOKEN_SQL, Long.class)).thenReturn(8L);
            Map<Long, String> after = statuses(List.of(1L, 2L, 3L), true);
            service.setCrossRequest(null);
            assertThat(after).isEqualTo(statuses(List.of(1L, 2L, 3L), false));
        } finally {
            service.setCrossRequest(null);
        }
    }
}
