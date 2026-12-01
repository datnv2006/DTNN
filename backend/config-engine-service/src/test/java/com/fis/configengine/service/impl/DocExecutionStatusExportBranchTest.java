package com.fis.configengine.service.impl;

import com.fis.configengine.entity.DocAttr;
import com.fis.configengine.entity.DocCrossRef;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocAttrRepository;
import com.fis.configengine.repository.DocCrossRefRepository;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.service.DocAttrService;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.StreamSupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Trạng thái thực hiện chiều xuất (quyet-dinh-xuat-giao-nhiem-vu.md §6.1–6.2) và "+" mở bộ hồ sơ ở QĐ Chi cục:
 * QĐ Cục (1) → hai QĐ Chi cục (2, 3). Chiều nhập giữ luật cũ.
 */
class DocExecutionStatusExportBranchTest {
    private TestExecConfig exec;

    private static final String DECISION = "DECISION";
    private static final String OPENED = "EXEC_DOCS_OPENED";

    private final Map<Long, DocHeader> headers = new HashMap<>();
    /** con → cha (liên kết DECISION). */
    private final Map<Long, Long> parentOf = new HashMap<>();
    private final Map<Long, Map<String, String>> attrs = new HashMap<>();

    private DocAttrService docAttrService;
    private DocExecutionStatusService service;

    @BeforeEach
    void setUp() {
        DocHeaderRepository headerRepo = mock(DocHeaderRepository.class);
        DocCrossRefRepository crossRefRepo = mock(DocCrossRefRepository.class);
        DocAttrRepository attrRepo = mock(DocAttrRepository.class);
        docAttrService = mock(DocAttrService.class);
        MessageHelper messageHelper = mock(MessageHelper.class);
        when(messageHelper.getMessage(anyString())).thenAnswer(i -> i.getArgument(0));
        when(messageHelper.getMessage(anyString(), anyString())).thenAnswer(i -> i.getArgument(0));

        when(headerRepo.findAllById(anyCollection())).thenAnswer(i -> StreamSupport
                .stream(i.<Iterable<Long>>getArgument(0).spliterator(), false).map(headers::get).toList());
        when(headerRepo.existsActiveById(anyLong())).thenAnswer(i -> headers.containsKey(i.<Long>getArgument(0)));
        when(crossRefRepo.findByDocHeaderIdAndLinkType(anyLong(), eq(DECISION))).thenAnswer(i -> {
            Long parent = parentOf.get(i.<Long>getArgument(0));
            return parent == null ? List.of() : List.of(link(i.getArgument(0), parent));
        });
        when(crossRefRepo.findByLinkDocHeaderIdAndLinkType(anyLong(), eq(DECISION))).thenAnswer(i -> parentOf.entrySet()
                .stream().filter(e -> e.getValue().equals(i.<Long>getArgument(0))).map(e -> link(e.getKey(), e.getValue()))
                .toList());
        when(attrRepo.findByDocHeaderIdAndFieldKey(anyLong(), anyString())).thenAnswer(i -> {
            String value = attrs.getOrDefault(i.<Long>getArgument(0), Map.of()).get(i.<String>getArgument(1));
            return value == null ? null : DocAttr.builder().fieldKey(i.getArgument(1)).value(value).build();
        });

        var workflow = mock(DocWorkflowSupport.class);
        var branchScope = mock(DocBranchScope.class);
        var c = new DocExecutionCollaborators(crossRefRepo, headerRepo, workflow, branchScope);
        exec = c.exec;
        service = new DocExecutionStatusService(headerRepo, exec, attrRepo, docAttrService, messageHelper,
                workflow, branchScope, new com.fasterxml.jackson.databind.ObjectMapper(), c.replacement, c.basisLinks, c.branchKinds, c.stocktakeRules);
        exec.set("doc-type-codes", "QDNH,QDXH");

        add(1L, "QDXH", null);
        add(2L, "QDXH", 1L);
        add(3L, "QDXH", 1L);
    }

    private static DocCrossRef link(Long child, Long parent) {
        return DocCrossRef.builder().docHeaderId(child).linkDocHeaderId(parent).linkType(DECISION).build();
    }

    private void add(Long id, String docType, Long parent) {
        headers.put(id, DocHeader.builder().docHeaderId(id).docTypeCode(docType).direction("EXPORT").status(1).build());
        if (parent != null) {
            parentOf.put(id, parent);
        }
    }

    private String status(Long id) {
        return service.statusOf(headers.get(id));
    }

    @Test
    void branchWithoutDocumentsIsNotStartedAndSoIsItsParent() {
        assertThat(status(2L)).isEqualTo("ChuaThucHien");
        // §6.2: chưa QĐ Chi cục nào chạy ⇒ QĐ cấp trên Chưa thực hiện (dù đã có QĐ con)
        assertThat(status(1L)).isEqualTo("ChuaThucHien");
    }

    @Test
    void openingDocumentSetDoesNotStartTheBranch() {
        attrs.put(2L, Map.of(OPENED, "true"));

        assertThat(status(2L)).isEqualTo("ChuaThucHien");
        assertThat(status(1L)).isEqualTo("ChuaThucHien");
    }

    @Test
    void savedDocumentStartsOnlyItsOwnBranchAndRollsUp() {
        add(4L, "LXK", 2L);

        assertThat(status(2L)).isEqualTo("DangThucHien");
        assertThat(status(3L)).isEqualTo("ChuaThucHien");
        assertThat(status(1L)).isEqualTo("DangThucHien");
    }

    @Test
    void parentCompletesWhenEveryBranchFinished() {
        add(4L, "LXK", 2L);
        add(5L, "LXK", 3L);
        attrs.put(2L, Map.of("EXEC_FINISHED_AT", "2026-10-23T08:00:00"));
        attrs.put(3L, Map.of("EXEC_FINISHED_AT", "2026-10-23T09:00:00"));

        assertThat(status(1L)).isEqualTo("HoanThanh");
    }

    /** Nhập (0-thiet-ke-tong-quan.md §4.3.1): QĐ con chỉ mới lập không làm QĐ cấp trên Đang thực hiện — phải có nhánh ⊕. */
    @Test
    void importChildDecisionAloneDoesNotStartTheParent() {
        headers.values().forEach(h -> h.setDirection("IMPORT"));
        headers.values().forEach(h -> h.setDocTypeCode("QDNH"));

        assertThat(status(1L)).isEqualTo("ChuaThucHien");
        assertThat(status(2L)).isEqualTo("ChuaThucHien");
    }

    @Test
    void openExportBranchWritesFlagOnce() {
        service.openExportBranch(headers.get(2L));
        verify(docAttrService).upsertAttrs(2L, Map.of(OPENED, "true"));

        attrs.put(3L, Map.of(OPENED, "true"));
        service.openExportBranch(headers.get(3L));
        verify(docAttrService, never()).upsertAttrs(eq(3L), anyMap());
    }

    @Test
    void openExportBranchRejectsImportAndCompletedDecision() {
        DocHeader importDecision = DocHeader.builder().docHeaderId(9L).docTypeCode("QDNH").direction("IMPORT").status(1)
                .build();
        assertThatThrownBy(() -> service.openExportBranch(importDecision)).isInstanceOf(ValidationException.class);

        attrs.put(2L, Map.of("EXEC_FINISHED_AT", "2026-10-23T08:00:00"));
        DocHeader completed = headers.get(2L);
        assertThatThrownBy(() -> service.openExportBranch(completed))
                .isInstanceOf(ValidationException.class).hasMessage("businessMinutes.execution.start.exportCompleted");
    }

    @Test
    void openedFlagIsSystemAttribute() {
        assertThat(service.stripSystemAttrs(Map.of(OPENED, "true", "ABSTRACT", "x"))).containsOnlyKeys("ABSTRACT");
        assertThat(DocExecutionStatusService.docsOpened(Map.of(OPENED, "true"))).isTrue();
        assertThat(DocExecutionStatusService.docsOpened(Map.of())).isFalse();
    }
}
