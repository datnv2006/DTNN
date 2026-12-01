package com.fis.data.util;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * Helpers to build (NOT) IN predicates in a DB-friendly way (Oracle 1000-elements limit).
 * <p>
 * Notes:
 * <ul>
 *   <li>Splitting IN into chunks: (path IN c1) OR (path IN c2) ...</li>
 *   <li>Splitting NOT IN into chunks: (path NOT IN c1) AND (path NOT IN c2) ...</li>
 *   <li>When the values contain {@code null} and you want to include NULL rows too,
 *       combine with {@code path IS NULL} via the {@code *WithNull} helpers.</li>
 * </ul>
 * </p>
 *
 * @author Phuc Vu Minh
 * @since 28/08/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class JpaInUtils {
    
    /**
     * Oracle's max number of literals allowed in an IN list.
     */
    public static final int DEFAULT_ORACLE_MAX_IN = 1000;
    
    // region IN
    
    /**
     * Build (path IN values) with chunking (size ≤ chunkSize).
     * <p>Empty/null values -> {@code cb.disjunction()} (match none).</p>
     */
    public static <T> Predicate inChunks(CriteriaBuilder cb,
                                         Path<T> path,
                                         Collection<T> values,
                                         int chunkSize) {
        Objects.requireNonNull(cb, Msg.CB_NULL);
        Objects.requireNonNull(path, Msg.PATH_NULL);
        
        if (values == null || values.isEmpty()) {
            return cb.disjunction(); // No value -> no match
        }
        
        int size = Math.max(1, chunkSize);
        List<Predicate> parts = new ArrayList<>();
        for (List<T> chunk : chunk(values, size, false)) { // Exclude nulls; see *WithNull helpers
            parts.add(path.in(chunk));
        }
        return orAll(cb, parts);
    }
    
    /**
     * Convenience with {@link #DEFAULT_ORACLE_MAX_IN}.
     */
    public static <T> Predicate inChunks(CriteriaBuilder cb,
                                         Path<T> path,
                                         Collection<T> values) {
        return inChunks(cb, path, values, DEFAULT_ORACLE_MAX_IN);
    }
    
    /**
     * Variant where empty values means "no filter" (match all).
     * <p>Empty/null values -> {@code cb.conjunction()}.</p>
     */
    public static <T> Predicate inChunksOrAll(CriteriaBuilder cb,
                                              Path<T> path,
                                              Collection<T> values,
                                              int chunkSize) {
        Objects.requireNonNull(cb, Msg.CB_NULL);
        Objects.requireNonNull(path, Msg.PATH_NULL);
        
        if (values == null || values.isEmpty()) {
            return cb.conjunction(); // Skip filter
        }
        return inChunks(cb, path, values, chunkSize);
    }
    
    /**
     * Optimize single-element list into {@code path = value}; otherwise chunked IN.
     * <p>Empty/null values -> {@code cb.disjunction()} (match none).</p>
     */
    public static <T> Predicate inChunksOptimized(CriteriaBuilder cb,
                                                  Path<T> path,
                                                  Collection<T> values,
                                                  int chunkSize) {
        Objects.requireNonNull(cb, Msg.CB_NULL);
        Objects.requireNonNull(path, Msg.PATH_NULL);
        
        if (values == null || values.isEmpty()) {
            return cb.disjunction();
        }
        
        List<T> nonNull = new ArrayList<>();
        for (T v : values) {
            if (v != null) {
                nonNull.add(v);
            }
        }
        
        if (nonNull.isEmpty()) {
            return cb.disjunction();
        }
        
        if (nonNull.size() == 1) {
            return cb.equal(path, nonNull.get(0));
        }
        
        return inChunks(cb, path, nonNull, chunkSize);
    }
    
    /**
     * IN with explicit handling for NULL: (path IN nonNulls) OR (path IS NULL) if includeNull == true and values contain null.
     * <p>Empty/null values:
     * <ul>
     *   <li>includeNull = true -> returns {@code path IS NULL}</li>
     *   <li>includeNull = false -> {@code cb.disjunction()}</li>
     * </ul></p>
     */
    public static <T> Predicate inChunksWithNull(CriteriaBuilder cb,
                                                 Path<T> path,
                                                 Collection<T> values,
                                                 int chunkSize,
                                                 boolean includeNull) {
        Objects.requireNonNull(cb, Msg.CB_NULL);
        Objects.requireNonNull(path, Msg.PATH_NULL);
        
        if (values == null || values.isEmpty()) {
            return includeNull ? cb.isNull(path) : cb.disjunction();
        }
        
        NullSplitResult<T> split = splitNullValues(values);
        
        Predicate in = split.nonNullValues().isEmpty()
                ? cb.disjunction()
                : inChunks(cb, path, split.nonNullValues(), chunkSize);
        
        if (includeNull && split.hasNull()) {
            return cb.or(in, cb.isNull(path));
        } else {
            return in;
        }
    }
    
    // endregion
    
    // region NOT IN
    
    /**
     * Build (path NOT IN values) with chunking:
     * (path NOT IN c1) AND (path NOT IN c2) ...
     * <p>Empty/null values -> {@code cb.conjunction()} (no restriction).</p>
     */
    public static <T> Predicate notInChunks(CriteriaBuilder cb,
                                            Path<T> path,
                                            Collection<T> values,
                                            int chunkSize) {
        Objects.requireNonNull(cb, Msg.CB_NULL);
        Objects.requireNonNull(path, Msg.PATH_NULL);
        
        if (values == null || values.isEmpty()) {
            return cb.conjunction(); // NOT IN empty -> always true
        }
        
        int size = Math.max(1, chunkSize);
        List<Predicate> parts = new ArrayList<>();
        for (List<T> chunk : chunk(values, size, false)) { // Exclude nulls; see *WithNull
            parts.add(cb.not(path.in(chunk)));
        }
        return andAll(cb, parts);
    }
    
    /**
     * Convenience with {@link #DEFAULT_ORACLE_MAX_IN}.
     */
    public static <T> Predicate notInChunks(CriteriaBuilder cb,
                                            Path<T> path,
                                            Collection<T> values) {
        return notInChunks(cb, path, values, DEFAULT_ORACLE_MAX_IN);
    }
    
    /**
     * Variant where empty values means "match none" (rare):
     * <p>Empty/null values -> {@code cb.disjunction()}.</p>
     */
    public static <T> Predicate notInChunksOrNone(CriteriaBuilder cb,
                                                  Path<T> path,
                                                  Collection<T> values,
                                                  int chunkSize) {
        Objects.requireNonNull(cb, Msg.CB_NULL);
        Objects.requireNonNull(path, Msg.PATH_NULL);
        
        if (values == null || values.isEmpty()) {
            return cb.disjunction();
        }
        return notInChunks(cb, path, values, chunkSize);
    }
    
    /**
     * NOT IN with explicit handling for NULL:
     * <pre>
     *   base = (path NOT IN nonNulls)
     *   includeNull == true  -> base OR path IS NULL
     *   includeNull == false -> base (NULL rows remain excluded by default 3VL)
     * </pre>
     * <p>Empty/null values:
     * <ul>
     *   <li>includeNull = true  -> {@code path IS NULL}</li>
     *   <li>includeNull = false -> {@code cb.conjunction()}</li>
     * </ul></p>
     */
    public static <T> Predicate notInChunksWithNull(CriteriaBuilder cb,
                                                    Path<T> path,
                                                    Collection<T> values,
                                                    int chunkSize,
                                                    boolean includeNull) {
        Objects.requireNonNull(cb, Msg.CB_NULL);
        Objects.requireNonNull(path, Msg.PATH_NULL);
        
        if (values == null || values.isEmpty()) {
            return includeNull ? cb.isNull(path) : cb.conjunction();
        }
        
        NullSplitResult<T> split = splitNullValues(values);
        
        Predicate base = split.nonNullValues().isEmpty()
                ? cb.conjunction()
                : notInChunks(cb, path, split.nonNullValues(), chunkSize);
        
        return (includeNull && split.hasNull())
                ? cb.or(base, cb.isNull(path))
                : base;
    }
    
    // endregion
    
    // region Helpers
    
    /**
     * Split a collection into sub-lists of at most chunkSize.
     *
     * @param excludeNulls if true, all nulls are skipped.
     */
    public static <T> List<List<T>> chunk(Collection<T> src, int chunkSize, boolean excludeNulls) {
        List<T> list = (src instanceof List) ? (List<T>) src : new ArrayList<>(src);
        List<List<T>> out = new ArrayList<>();
        List<T> bucket = new ArrayList<>(Math.min(list.size(), chunkSize));
        for (T v : list) {
            if (excludeNulls && v == null) {
                continue;
            }
            
            bucket.add(v);
            if (bucket.size() == chunkSize) {
                out.add(bucket);
                bucket = new ArrayList<>(chunkSize);
            }
        }
        
        if (!bucket.isEmpty()) {
            out.add(bucket);
        }
        
        return out;
    }
    
    private static Predicate orAll(CriteriaBuilder cb, List<Predicate> parts) {
        if (parts == null || parts.isEmpty()) {
            return cb.disjunction();
        }
        
        Predicate p = parts.get(0);
        for (int i = 1; i < parts.size(); i++) {
            p = cb.or(p, parts.get(i));
        }
        return p;
    }
    
    private static Predicate andAll(CriteriaBuilder cb, List<Predicate> parts) {
        if (parts == null || parts.isEmpty()) {
            return cb.conjunction();
        }
        
        Predicate p = parts.get(0);
        for (int i = 1; i < parts.size(); i++) {
            p = cb.and(p, parts.get(i));
        }
        return p;
    }
    
    /**
     * Split collection into non-null values and a flag indicating if null was present.
     */
    private static <T> NullSplitResult<T> splitNullValues(Collection<T> values) {
        boolean hasNull = false;
        List<T> nonNull = new ArrayList<>();
        
        for (T v : values) {
            if (v == null) {
                hasNull = true;
            } else {
                nonNull.add(v);
            }
        }
        
        return new NullSplitResult<>(hasNull, nonNull);
    }
    
    private record NullSplitResult<T>(boolean hasNull, List<T> nonNullValues) {
    }
    
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    private static final class Msg {
        static final String CB_NULL = "CriteriaBuilder must not be null";
        static final String PATH_NULL = "Path must not be null";
    }
    
    // endregion
}
