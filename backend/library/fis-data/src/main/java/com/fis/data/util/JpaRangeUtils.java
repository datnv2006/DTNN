package com.fis.data.util;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.Objects;

/**
 * Helpers to build range predicates (from/to), skipping null bounds.
 * All methods are null-safe and return conjunction (TRUE) when no bound is provided.
 *
 * @author Phuc Vu Minh
 * @since 29/08/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class JpaRangeUtils {
    
    // region Generic Comparable Ranges
    
    /**
     * Build an arbitrary range on a Comparable path with configurable inclusiveness.
     * Null lower/upper are skipped.
     */
    public static <T extends Comparable<? super T>> Predicate range(CriteriaBuilder cb,
                                                                    Path<T> path,
                                                                    T lower,
                                                                    T upper,
                                                                    boolean inclusiveLower,
                                                                    boolean inclusiveUpper) {
        Objects.requireNonNull(cb, Msg.CB_NULL);
        Objects.requireNonNull(path, Msg.PATH_NULL);
        
        Predicate p = cb.conjunction();
        if (lower != null) {
            Predicate ge = inclusiveLower ? cb.greaterThanOrEqualTo(path, lower)
                    : cb.greaterThan(path, lower);
            p = cb.and(p, ge);
        }
        if (upper != null) {
            Predicate le = inclusiveUpper ? cb.lessThanOrEqualTo(path, upper)
                    : cb.lessThan(path, upper);
            p = cb.and(p, le);
        }
        return p;
    }
    
    /**
     * Inclusive both ends: [lower, upper].
     */
    public static <T extends Comparable<? super T>> Predicate rangeClosed(
            CriteriaBuilder cb, Path<T> path, T lower, T upper) {
        return range(cb, path, lower, upper, true, true);
    }
    
    /**
     * Half-open range: [lower, upper).
     */
    public static <T extends Comparable<? super T>> Predicate rangeClosedOpen(
            CriteriaBuilder cb, Path<T> path, T lower, T upper) {
        return range(cb, path, lower, upper, true, false);
    }
    
    /**
     * Convenience: >= lower if not null.
     */
    public static <T extends Comparable<? super T>> Predicate geIfNotNull(CriteriaBuilder cb, Expression<T> expr,
                                                                          T lower,
                                                                          boolean inclusive) {
        Objects.requireNonNull(cb, Msg.CB_NULL);
        Objects.requireNonNull(expr, Msg.EXP_NULL);
        
        if (lower == null) {
            return cb.conjunction();
        }
        return inclusive ? cb.greaterThanOrEqualTo(expr, lower) : cb.greaterThan(expr, lower);
    }
    
    /**
     * Convenience: <= upper if not null.
     */
    public static <T extends Comparable<? super T>> Predicate leIfNotNull(CriteriaBuilder cb, Expression<T> expr,
                                                                          T upper,
                                                                          boolean inclusive) {
        Objects.requireNonNull(cb, Msg.CB_NULL);
        Objects.requireNonNull(expr, Msg.EXP_NULL);
        
        if (upper == null) {
            return cb.conjunction();
        }
        return inclusive ? cb.lessThanOrEqualTo(expr, upper) : cb.lessThan(expr, upper);
    }
    
    /**
     * > lower if not null.
     */
    public static <T extends Comparable<? super T>> Predicate gtIfNotNull(CriteriaBuilder cb, Expression<T> expr, T lower) {
        return geIfNotNull(cb, expr, lower, false);
    }
    
    /**
     * < upper if not null.
     */
    public static <T extends Comparable<? super T>> Predicate ltIfNotNull(CriteriaBuilder cb, Expression<T> expr, T upper) {
        return leIfNotNull(cb, expr, upper, false);
    }
    
    // endregion
    
    // region LocalDateTime Ranges
    
    /**
     * Range on LocalDateTime with configurable inclusiveness.
     */
    public static Predicate dateTimeRange(CriteriaBuilder cb,
                                          Path<LocalDateTime> path,
                                          LocalDateTime from,
                                          LocalDateTime to,
                                          boolean inclusiveLower,
                                          boolean inclusiveUpper) {
        return range(cb, path, from, to, inclusiveLower, inclusiveUpper);
    }
    
    /**
     * Half-open range: [from, to) on LocalDateTime.
     */
    public static Predicate dateTimeRangeClosedOpen(CriteriaBuilder cb,
                                                    Path<LocalDateTime> path,
                                                    LocalDateTime from,
                                                    LocalDateTime toExclusive) {
        return rangeClosedOpen(cb, path, from, toExclusive);
    }
    
    // endregion
    
    // region Date-only Helpers on LocalDateTime Columns
    
    /**
     * Date-only range inclusive on both ends using day bounds:
     * [fromDate 00:00:00, toDate 23:59:59.999999999].
     */
    public static Predicate dateRangeInclusive(CriteriaBuilder cb,
                                               Path<LocalDateTime> path,
                                               LocalDate fromDate,
                                               LocalDate toDate) {
        Objects.requireNonNull(cb, Msg.CB_NULL);
        Objects.requireNonNull(path, Msg.PATH_NULL);
        
        Predicate p = cb.conjunction();
        if (fromDate != null) {
            LocalDateTime start = fromDate.atStartOfDay();
            p = cb.and(p, cb.greaterThanOrEqualTo(path, start));
        }
        if (toDate != null) {
            LocalDateTime end = toDate.atTime(LocalTime.MAX);
            p = cb.and(p, cb.lessThanOrEqualTo(path, end));
        }
        return p;
    }
    
    /**
     * Date-only half-open range: [fromDate 00:00, toDateExclusive 00:00).
     * Recommended for performance and correctness across DBs.
     */
    public static Predicate dateRangeClosedOpen(CriteriaBuilder cb,
                                                Path<LocalDateTime> path,
                                                LocalDate fromDate,
                                                LocalDate toDateExclusive) {
        Objects.requireNonNull(cb, Msg.CB_NULL);
        Objects.requireNonNull(path, Msg.PATH_NULL);
        
        Predicate p = cb.conjunction();
        if (fromDate != null) {
            p = cb.and(p, cb.greaterThanOrEqualTo(path, fromDate.atStartOfDay()));
        }
        if (toDateExclusive != null) {
            p = cb.and(p, cb.lessThan(path, toDateExclusive.atStartOfDay()));
        }
        return p;
    }
    
    /**
     * YearMonth half-open range on a LocalDateTime column: [fromMonthStart, toMonthStart).
     */
    public static Predicate monthRangeClosedOpen(CriteriaBuilder cb,
                                                 Path<LocalDateTime> path,
                                                 YearMonth fromMonth,
                                                 YearMonth toMonthExclusive) {
        Objects.requireNonNull(cb, Msg.CB_NULL);
        Objects.requireNonNull(path, Msg.PATH_NULL);
        
        LocalDateTime from = (fromMonth != null)
                ? fromMonth.atDay(1).atStartOfDay()
                : null;
        LocalDateTime toEx = (toMonthExclusive != null)
                ? toMonthExclusive.atDay(1).atStartOfDay()
                : null;
        
        return dateTimeRangeClosedOpen(cb, path, from, toEx);
    }
    
    /**
     * YearMonth inclusive range on a LocalDateTime column: [fromMonthStart, endOfToMonth].
     */
    public static Predicate monthRangeInclusive(CriteriaBuilder cb,
                                                Path<LocalDateTime> path,
                                                YearMonth fromMonth,
                                                YearMonth toMonthInclusive) {
        Objects.requireNonNull(cb, Msg.CB_NULL);
        Objects.requireNonNull(path, Msg.PATH_NULL);
        
        LocalDateTime from = (fromMonth != null)
                ? fromMonth.atDay(1).atStartOfDay()
                : null;
        LocalDateTime to = (toMonthInclusive != null)
                ? toMonthInclusive.atEndOfMonth().atTime(LocalTime.MAX)
                : null;
        
        return dateTimeRange(cb, path, from, to, true, true);
    }
    
    // endregion
    
    // region Utilities
    
    /**
     * Swap bounds if lower &gt; upper.
     */
    public static <T extends Comparable<? super T>> RangePair<T> normalizeBounds(T lower, T upper) {
        if (lower != null && upper != null && lower.compareTo(upper) > 0) {
            return new RangePair<>(upper, lower);
        }
        return new RangePair<>(lower, upper);
    }
    
    /**
     * Simple pair for bounds.
     */
    public record RangePair<T>(T lower, T upper) {
    }
    
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    private static final class Msg {
        static final String CB_NULL = "CriteriaBuilder must not be null";
        static final String PATH_NULL = "Path must not be null";
        static final String EXP_NULL = "Expression must not be null";
    }
    
    // endregion
}
