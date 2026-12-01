package com.fis.data.util;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Predicate;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.*;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * @author Phuc Vu Minh
 * @since 29/08/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class JpaPredicateUtils {
    
    // region Compose (Collections)
    
    /**
     * AND of predicates, skipping nulls. If none -> conjunction (TRUE).
     */
    public static Predicate andAll(CriteriaBuilder cb, Collection<Predicate> predicates) {
        Objects.requireNonNull(cb, Msg.CB_NULL);
        if (predicates == null || predicates.isEmpty()) {
            return cb.conjunction();
        }
        
        List<Predicate> list = nonNulls(predicates);
        if (list.isEmpty()) {
            return cb.conjunction();
        }
        
        Predicate p = list.get(0);
        for (int i = 1; i < list.size(); i++) {
            p = cb.and(p, list.get(i));
        }
        
        return p;
    }
    
    /**
     * OR of predicates, skipping nulls. If none -> disjunction (FALSE).
     */
    public static Predicate orAny(CriteriaBuilder cb, Collection<Predicate> predicates) {
        Objects.requireNonNull(cb, Msg.CB_NULL);
        if (predicates == null || predicates.isEmpty()) {
            return cb.disjunction();
        }
        
        List<Predicate> list = nonNulls(predicates);
        if (list.isEmpty()) {
            return cb.disjunction();
        }
        
        Predicate p = list.get(0);
        for (int i = 1; i < list.size(); i++) {
            p = cb.or(p, list.get(i));
        }
        
        return p;
    }
    
    // endregion
    
    // region Compose (Varargs)
    
    /**
     * AND varargs, skipping nulls. If none -> conjunction (TRUE).
     */
    public static Predicate and(CriteriaBuilder cb, Predicate... predicates) {
        Objects.requireNonNull(cb, Msg.CB_NULL);
        if (predicates == null || predicates.length == 0) {
            return cb.conjunction();
        }
        return andAll(cb, Arrays.asList(predicates));
    }
    
    /**
     * OR varargs, skipping nulls. If none -> disjunction (FALSE).
     */
    public static Predicate or(CriteriaBuilder cb, Predicate... predicates) {
        Objects.requireNonNull(cb, Msg.CB_NULL);
        if (predicates == null || predicates.length == 0) {
            return cb.disjunction();
        }
        return orAny(cb, Arrays.asList(predicates));
    }
    
    // endregion
    
    // region Conditionals / Helpers
    
    /**
     * NOT with null-safety: if p is null -> conjunction (skip filter).
     */
    public static Predicate notSafe(CriteriaBuilder cb, Predicate p) {
        Objects.requireNonNull(cb, Msg.CB_NULL);
        if (p == null) {
            return cb.conjunction();
        }
        return cb.not(p);
    }
    
    /**
     * Conditional build: when condition is true, build predicate via supplier; else conjunction (skip).
     */
    public static Predicate when(CriteriaBuilder cb, boolean condition, Supplier<Predicate> builder) {
        Objects.requireNonNull(cb, Msg.CB_NULL);
        Objects.requireNonNull(builder, "Supplier must not be null");
        
        if (condition) {
            Predicate p = builder.get();
            return (p != null) ? p : cb.conjunction();
        } else {
            return cb.conjunction();
        }
    }
    
    /**
     * Conditional build when value is non-null.
     * Example: whenNonNull(keyword, k -> JpaLikeUtils.likeContains(cb, root.get("name"), k))
     */
    public static <T> Predicate whenNonNull(CriteriaBuilder cb, T value, Function<T, Predicate> builder) {
        Objects.requireNonNull(cb, Msg.CB_NULL);
        Objects.requireNonNull(builder, Msg.FUNC_NULL);
        
        if (value == null) {
            return cb.conjunction();
        }
        
        Predicate p = builder.apply(value);
        return (p != null) ? p : cb.conjunction();
    }
    
    /**
     * Conditional build when string has non-blank text (no Spring dependency).
     */
    public static Predicate whenNotBlank(CriteriaBuilder cb, String text, Function<String, Predicate> builder) {
        Objects.requireNonNull(cb, Msg.CB_NULL);
        Objects.requireNonNull(builder, Msg.FUNC_NULL);
        
        if (text == null) {
            return cb.conjunction();
        }
        
        if (text.trim().isEmpty()) {
            return cb.conjunction();
        }
        
        Predicate p = builder.apply(text);
        return (p != null) ? p : cb.conjunction();
    }
    
    // endregion
    
    // region Internal
    
    private static List<Predicate> nonNulls(Collection<Predicate> in) {
        List<Predicate> out = new ArrayList<>();
        for (Predicate p : in) {
            if (p != null) {
                out.add(p);
            }
        }
        return out;
    }
    
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    private static final class Msg {
        static final String CB_NULL = "CriteriaBuilder must not be null";
        static final String FUNC_NULL = "Function must not be null";
    }
    
    // endregion
}
