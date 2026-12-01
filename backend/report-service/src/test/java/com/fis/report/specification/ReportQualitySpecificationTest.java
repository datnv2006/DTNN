package com.fis.report.specification;

import com.fis.report.entity.ReportInstance;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReportQualitySpecificationTest {

    @Test
    void nullIdsReturnConjunction() {
        CriteriaBuilder criteriaBuilder = mock(CriteriaBuilder.class);
        Predicate conjunction = mock(Predicate.class);
        when(criteriaBuilder.conjunction()).thenReturn(conjunction);

        Predicate actual = ReportQualitySpecification.hasOrgIdIn(null)
                .toPredicate(mock(Root.class), mock(CriteriaQuery.class), criteriaBuilder);

        assertThat(actual).isSameAs(conjunction);
    }

    /** Đợt nhập = Tất cả (null) thì không thêm điều kiện lọc. */
    @Test
    void nullBatchReturnsConjunction() {
        CriteriaBuilder criteriaBuilder = mock(CriteriaBuilder.class);
        Predicate conjunction = mock(Predicate.class);
        when(criteriaBuilder.conjunction()).thenReturn(conjunction);

        Predicate actual = ReportQualitySpecification.hasBatch(null)
                .toPredicate(mock(Root.class), mock(CriteriaQuery.class), criteriaBuilder);

        assertThat(actual).isSameAs(conjunction);
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void batchCodeFiltersAsTheStoredJsonString() {
        Root<ReportInstance> root = mock(Root.class);
        Path paramJson = mock(Path.class);
        CriteriaBuilder criteriaBuilder = mock(CriteriaBuilder.class);
        Expression<String> storedBatch = mock(Expression.class);
        Predicate expected = mock(Predicate.class);
        when(root.get("paramJson")).thenReturn(paramJson);
        when(criteriaBuilder.function("JSON_VALUE", String.class, paramJson,
                criteriaBuilder.literal("$.DOT_NHAP"))).thenReturn(storedBatch);
        when(criteriaBuilder.equal(storedBatch, "BATCH-2027")).thenReturn(expected);

        Predicate actual = ReportQualitySpecification.hasBatch("BATCH-2027")
                .toPredicate(root, mock(CriteriaQuery.class), criteriaBuilder);

        assertThat(actual).isSameAs(expected);
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void yearFiltersUsingJanuaryFirstOfThatYear() {
        Root<ReportInstance> root = mock(Root.class);
        Path time = mock(Path.class);
        CriteriaBuilder criteriaBuilder = mock(CriteriaBuilder.class);
        Predicate expected = mock(Predicate.class);
        when(root.get("time")).thenReturn(time);
        when(criteriaBuilder.equal(time, LocalDate.of(2025, 1, 1))).thenReturn(expected);

        Predicate actual = ReportQualitySpecification.hasYear(2025)
                .toPredicate(root, mock(CriteriaQuery.class), criteriaBuilder);

        assertThat(actual).isSameAs(expected);
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void orgIdsAreSplitIntoOracleSafeBatches() {
        Root<ReportInstance> root = mock(Root.class);
        Path path = mock(Path.class);
        CriteriaBuilder criteriaBuilder = mock(CriteriaBuilder.class);
        when(root.get("orgId")).thenReturn(path);
        Predicate predicate = mock(Predicate.class);
        when(path.in(anyCollection())).thenReturn(predicate);
        List<Long> ids = LongStream.rangeClosed(1, 1001).boxed().toList();

        ReportQualitySpecification.hasOrgIdIn(ids)
                .toPredicate(root, mock(CriteriaQuery.class), criteriaBuilder);

        verify(path, times(2)).in(anyCollection());
    }
}
