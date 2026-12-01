package com.fis.data.util;

import com.fis.common.util.SqlStringUtils;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.Objects;

/**
 * JPA helpers to build case-insensitive LIKE predicates with ESCAPE.
 * <p>Blank input becomes {@code cb.conjunction()} (no-op filter) for query building.</p>
 *
 * <pre>
 * // Example:
 * Predicate p = JpaLikeUtils.likeContains(cb, root.get("name"), keyword);
 * query.where(p); // If keyword blank -> no-op
 * </pre>
 *
 * @author Phuc Vu Minh
 * @since 28/08/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class JpaLikeUtils {
    
    // region Path Overloads
    
    /**
     * Build UPPER(CONTAINS) LIKE predicate with default escape ('\').
     */
    public static Predicate likeContains(CriteriaBuilder cb, Path<String> path, String keyword) {
        Objects.requireNonNull(path, Msg.PATH_NULL);
        return likeContains(cb, (Expression<String>) path, keyword);
    }
    
    /**
     * Build UPPER(STARTS_WITH) LIKE predicate with default escape ('\').
     */
    public static Predicate likeStartsWith(CriteriaBuilder cb, Path<String> path, String keyword) {
        Objects.requireNonNull(path, Msg.PATH_NULL);
        return likeStartsWith(cb, (Expression<String>) path, keyword);
    }
    
    /**
     * Build UPPER(ENDS_WITH) LIKE predicate with default escape ('\').
     */
    public static Predicate likeEndsWith(CriteriaBuilder cb, Path<String> path, String keyword) {
        Objects.requireNonNull(path, Msg.PATH_NULL);
        return likeEndsWith(cb, (Expression<String>) path, keyword);
    }
    
    /**
     * Build UPPER(EXACT) LIKE predicate with default escape ('\').
     */
    public static Predicate likeExact(CriteriaBuilder cb, Path<String> path, String keyword) {
        Objects.requireNonNull(path, Msg.PATH_NULL);
        return likeExact(cb, (Expression<String>) path, keyword);
    }
    
    // endregion
    
    // region Expression Overloads
    
    /**
     * Build UPPER(CONTAINS) LIKE predicate with default escape ('\').
     * Blank keyword -> {@code cb.conjunction()}.
     */
    public static Predicate likeContains(CriteriaBuilder cb, Expression<String> expr, String keyword) {
        return likeInternal(cb, expr, keyword, SqlStringUtils.LikeMode.CONTAINS, SqlStringUtils.DEFAULT_ESCAPE, true);
    }
    
    /**
     * Build UPPER(STARTS_WITH) LIKE predicate with default escape ('\').
     * Blank keyword -> {@code cb.conjunction()}.
     */
    public static Predicate likeStartsWith(CriteriaBuilder cb, Expression<String> expr, String keyword) {
        return likeInternal(cb, expr, keyword, SqlStringUtils.LikeMode.STARTS_WITH, SqlStringUtils.DEFAULT_ESCAPE, true);
    }
    
    /**
     * Build UPPER(ENDS_WITH) LIKE predicate with default escape ('\').
     * Blank keyword -> {@code cb.conjunction()}.
     */
    public static Predicate likeEndsWith(CriteriaBuilder cb, Expression<String> expr, String keyword) {
        return likeInternal(cb, expr, keyword, SqlStringUtils.LikeMode.ENDS_WITH, SqlStringUtils.DEFAULT_ESCAPE, true);
    }
    
    /**
     * Build UPPER(EXACT) LIKE predicate with default escape ('\').
     * Blank keyword -> {@code cb.conjunction()}.
     */
    public static Predicate likeExact(CriteriaBuilder cb, Expression<String> expr, String keyword) {
        return likeInternal(cb, expr, keyword, SqlStringUtils.LikeMode.EXACT, SqlStringUtils.DEFAULT_ESCAPE, true);
    }
    
    /**
     * If {@code allowAllWhenEmpty} is true and keyword is blank -> {@code cb.conjunction()}.
     */
    public static Predicate likeCustom(CriteriaBuilder cb,
                                       Expression<String> expr,
                                       String keyword,
                                       SqlStringUtils.LikeMode mode,
                                       char escapeChar,
                                       boolean allowAllWhenEmpty) {
        return likeInternal(cb, expr, keyword, mode, escapeChar, allowAllWhenEmpty);
    }
    
    // endregion
    
    // region Core
    
    /**
     * Core builder that reuses SqlStringUtils for pattern generation and escaping.
     */
    private static Predicate likeInternal(CriteriaBuilder cb,
                                          Expression<String> expr,
                                          String keyword,
                                          SqlStringUtils.LikeMode mode,
                                          char escapeChar,
                                          boolean allowAllWhenEmpty) {
        Objects.requireNonNull(cb, "CriteriaBuilder must not be null");
        Objects.requireNonNull(expr, "Expression must not be null");
        Objects.requireNonNull(mode, "LikeMode must not be null");
        
        // Build pattern in UPPER-case, with proper escaping of %, _ and escapeChar.
        String pattern = SqlStringUtils.buildLike(keyword, mode, allowAllWhenEmpty, escapeChar);
        
        if (pattern == null) {
            // When allowAllWhenEmpty = false and keyword blank -> skip filter.
            return cb.conjunction();
        } else {
            // Use UPPER on the DB-side expression for case-insensitive matching.
            return cb.like(cb.upper(expr), pattern, escapeChar);
        }
    }
    
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    private static final class Msg {
        static final String PATH_NULL = "Path must not be null";
    }
    
    // endregion
}
