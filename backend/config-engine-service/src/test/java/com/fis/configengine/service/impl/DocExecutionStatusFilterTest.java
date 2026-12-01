package com.fis.configengine.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.configengine.entity.DocAttr;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.model.request.DocFieldFilter;
import com.fis.configengine.model.request.DocHeaderFilterRequest;
import com.fis.configengine.repository.*;
import com.fis.configengine.service.DocAttrService;
import com.fis.core.helper.MessageHelper;
import jakarta.persistence.criteria.*;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static com.fis.configengine.constants.AppConstants.ExecutionStatus.*;

class DocExecutionStatusFilterTest {
    private final TestExecConfig exec = new TestExecConfig();
    private final DocHeaderRepository headers = mock(DocHeaderRepository.class);
    private final DocAttrRepository attrs = mock(DocAttrRepository.class);
    private final DocWorkflowSupport workflow = mock(DocWorkflowSupport.class);
    private final DocBranchScope branchScope = mock(DocBranchScope.class);
    private final DocExecutionCollaborators c = new DocExecutionCollaborators(mock(DocCrossRefRepository.class),
            headers, workflow, branchScope);
    private final DocExecutionStatusService service = new DocExecutionStatusService(headers, exec, attrs,
            mock(DocAttrService.class), mock(MessageHelper.class), workflow, branchScope, new ObjectMapper(),
            c.replacement, c.basisLinks, c.branchKinds, c.stocktakeRules);

    private DocHeaderFilterRequest request(String value) {
        exec.set("doc-type-codes", "CUSTOM");
        var request = new DocHeaderFilterRequest();
        request.setDocTypeCode("CUSTOM");
        request.setFieldFilters(List.of(DocFieldFilter.builder().fieldKey("EXECUTION_STATUS").value(value).build()));
        return request;
    }

    @Test void noExecutionFilterKeepsTheOriginalScopedQuery() {
        Specification<DocHeader> scope = mock(Specification.class);
        assertThat(service.filterList(scope, new DocHeaderFilterRequest())).isSameAs(scope);
        verifyNoInteractions(headers);
    }

    @Test void rejectsUnknownStatesBeforeQuerying() {
        Specification<DocHeader> scope = mock(Specification.class);
        var unknownState = request("DuThao");
        assertThatThrownBy(() -> service.filterList(scope, unknownState))
                .isInstanceOf(ValidationException.class);
        verifyNoInteractions(headers);
    }

    @Test @SuppressWarnings("unchecked")
    void filtersBeforePaginationAndChunksOracleInLists() {
        Specification<DocHeader> scope = (root, query, cb) -> cb.conjunction();
        var candidates = LongStream.rangeClosed(1, 1001).mapToObj(id -> DocHeader.builder()
                .docHeaderId(id).docTypeCode("CUSTOM").status(1).build()).toList();
        when(headers.findAll(scope)).thenReturn(candidates);
        when(attrs.findByDocHeaderIdAndFieldKey(anyLong(), eq(FINISHED_AT_ATTR)))
                .thenReturn(DocAttr.builder().value("2026-10-21T12:00:00").build());
        var filtered = service.filterList(scope, request(COMPLETED));
        Root<DocHeader> root = mock(Root.class);
        Path<Object> idPath = mock(Path.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        when(root.get("docHeaderId")).thenReturn(idPath);
        Predicate inPredicate = mock(Predicate.class);
        when(idPath.in(anyCollection())).thenReturn(inPredicate);
        filtered.toPredicate(root, mock(CriteriaQuery.class), cb);
        verify(headers).findAll(scope); // full scoped candidate set, not a page or an unscoped list
        verify(idPath).in(candidates.subList(0, 900).stream().map(DocHeader::getDocHeaderId).toList());
        verify(idPath).in(candidates.subList(900, 1001).stream().map(DocHeader::getDocHeaderId).toList());
    }

    @Test @SuppressWarnings("unchecked")
    void noMatchesReturnsAFalsePredicateInsteadOfDroppingTheFilter() {
        Specification<DocHeader> scope = (root, query, cb) -> cb.conjunction();
        when(headers.findAll(scope)).thenReturn(List.of());
        var filtered = service.filterList(scope, request(NOT_STARTED));
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        filtered.toPredicate(mock(Root.class), mock(CriteriaQuery.class), cb);
        verify(cb).disjunction();
    }
}
