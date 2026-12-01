package com.fis.configengine.service.impl;

import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocHeaderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * D-11 (tester lần 6), BA chốt vòng 13: Năm kế hoạch của QĐ / Công văn nhập = năm Ngày ban hành văn bản cấp Cục gốc cây;
 * không có văn bản cấp Cục thì năm của chính nó (0-thiet-ke-tong-quan.md "Năm kế hoạch", qd-nhap-hang.md:20).
 */
class DocPlanYearResolverTest {

    private final TestExecConfig exec = TestExecConfig.seeded();
    private final DocBasisLinks links = mock(DocBasisLinks.class);
    private final DocHeaderRepository headers = mock(DocHeaderRepository.class);
    private final DocWorkflowSupport workflow = mock(DocWorkflowSupport.class);
    private final Map<Long, DocHeader> docs = new HashMap<>();
    private final Map<Long, Map<String, String>> attrs = new HashMap<>();
    private DocPlanYearResolver resolver;

    @BeforeEach
    void setUp() {
        resolver = new DocPlanYearResolver(exec, links, headers, workflow);
        when(links.parentIds(anyLong())).thenReturn(List.of());
        when(headers.findActiveById(anyLong())).thenAnswer(i -> Optional.ofNullable(docs.get(i.<Long>getArgument(0))));
        when(workflow.getAttrs(any(DocHeader.class))).thenAnswer(i ->
                attrs.getOrDefault(i.<DocHeader>getArgument(0).getDocHeaderId(), Map.of()));
    }

    private DocHeader doc(long id, String type, String level, String date, Long parent) {
        DocHeader h = DocHeader.builder().docHeaderId(id).docNo("VB-" + id).docTypeCode(type).direction("IMPORT").status(1)
                .build();
        docs.put(id, h);
        Map<String, String> a = new HashMap<>();
        if (level != null) {
            a.put("ISSUER_LEVEL", level);
        }
        if (date != null) {
            a.put("DOC_DATE", date);
        }
        attrs.put(id, a);
        if (parent != null) {
            when(links.parentIds(id)).thenReturn(List.of(parent));
        }
        return h;
    }

    @Test
    void chiCucDecisionTakesTheYearOfTheCucRootNotItsOwnNorTheMinistry() {
        doc(1L, "QDNH", "2", "2025-10-01", null);              // Bộ
        doc(2L, "QDNH", "3", "2025-12-20", 1L);                 // Cục — gốc cấp Cục
        doc(3L, "QDNH", "4", "2026-01-05", 2L);                 // Chi cục giao NV
        DocHeader nk = doc(4L, "QDNH", "4", "2026-02-10", 3L);  // QĐ nhập kho
        nk.setPlanYear(2026);                                    // client gửi sai

        assertThat(resolver.apply(nk, attrs.get(4L))).isTrue();
        assertThat(nk.getPlanYear()).isEqualTo(2025);
        assertThat(resolver.apply(docs.get(2L), null)).isTrue();
        assertThat(docs.get(2L).getPlanYear()).isEqualTo(2025);
    }

    @Test
    void farthestCucDocumentWinsAndLabelLevelsCount() {
        doc(1L, "QDNH", "Cấp Cục", "2024-12-30", null);
        doc(2L, "QDNH", "3", "2025-01-15", 1L);
        DocHeader child = doc(3L, "QDNH", "4", "2025-02-01", 2L);

        assertThat(resolver.resolve(child, attrs.get(3L))).contains(2024);
    }

    @Test
    void withoutACucDocumentTheYearIsItsOwnFallingBackToTheDateColumn() {
        DocHeader kk = doc(5L, "QDNH", "4", "2026-11-02", null);   // QĐ kiểm kê / điều chuyển trong Chi cục
        assertThat(resolver.resolve(kk, attrs.get(5L))).contains(2026);

        DocHeader ministry = doc(6L, "QDNH", "2", null, null);
        ministry.setDocDate(LocalDate.of(2025, 3, 1));
        assertThat(resolver.resolve(ministry, attrs.get(6L))).contains(2025);

        DocHeader noDate = doc(7L, "QDNH", "4", "", null);
        assertThat(resolver.apply(noDate, attrs.get(7L))).isFalse();
        assertThat(noDate.getPlanYear()).isNull();
    }

    @Test
    void cucRootWithoutADateFallsBackToTheNearestDatedCucOrOwnYear() {
        doc(1L, "QDNH", "3", null, null);
        DocHeader child = doc(2L, "QDNH", "4", "2026-04-01", 1L);
        assertThat(resolver.resolve(child, attrs.get(2L))).contains(2026);
    }

    @Test
    void basisCycleStopsAndOtherDocTypesAreUntouched() {
        doc(1L, "QDNH", "3", "2025-05-05", 2L);
        DocHeader b = doc(2L, "QDNH", "4", "2026-05-05", 1L);
        assertThat(resolver.resolve(b, attrs.get(2L))).contains(2025);

        DocHeader pnk = doc(9L, "PNK", "4", "2026-05-05", 1L);
        pnk.setPlanYear(2030);
        assertThat(resolver.apply(pnk, attrs.get(9L))).isFalse();
        assertThat(pnk.getPlanYear()).isEqualTo(2030);
        verify(links, never()).parentIds(9L);
    }

    @Test
    void unchangedYearIsNotRewritten() {
        DocHeader cuc = doc(1L, "QDNH", "3", "2025-05-05", null);
        cuc.setPlanYear(2025);
        assertThat(resolver.apply(cuc, attrs.get(1L))).isFalse();
    }
}
