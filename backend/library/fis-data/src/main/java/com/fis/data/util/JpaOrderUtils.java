package com.fis.data.util;

import com.fis.common.enums.SortDirection;
import com.fis.common.model.SortField;
import com.fis.common.model.request.SearchRequest;
import jakarta.persistence.criteria.*;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.Sort;

import java.util.*;

/**
 * Utility class for building sorting and ordering constructs in JPA Criteria API and Spring Data.
 * <p>
 * Features:
 * <ul>
 *   <li>Convert {@link com.fis.common.model.SortField} into {@link org.springframework.data.domain.Sort.Order} or {@link org.springframework.data.domain.Sort}.</li>
 *   <li>Support for field alias mapping and whitelist filtering to enforce safe sort fields.</li>
 *   <li>Resolve dotted property paths safely on JPA {@link From} or {@link Root} entities.</li>
 *   <li>Build dynamic orders with JOIN-aware alias resolution and conservative {@code NULLS LAST} handling.</li>
 *   <li>Provide helpers to normalize sort definitions, including trimming, default direction, and alias substitution.</li>
 * </ul>
 * </p>
 *
 * <p>Typical use cases:</p>
 * <ul>
 *   <li>Constructing Spring Data {@link Sort} from API request payloads.</li>
 *   <li>Generating {@link jakarta.persistence.criteria.Order} lists for Criteria queries with dotted paths.</li>
 *   <li>Handling database joins with alias-based field references.</li>
 *   <li>Ensuring safe query building with allowed-field restrictions.</li>
 * </ul>
 *
 * @author Phuc Vu Minh
 * @since 28/08/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class JpaOrderUtils {
    
    // region Build Sort.Order & Sort
    
    /**
     * Build a list of {@link Sort.Order} from {@link SortField}.
     *
     * @param sorts         input list (nullable)
     * @param fieldAlias    external name → entity property (nullable)
     * @param allowedFields whitelist of allowed properties (nullable)
     * @return non-null list of orders
     */
    public static List<Sort.Order> buildOrders(List<SortField> sorts,
                                               Map<String, String> fieldAlias,
                                               Set<String> allowedFields) {
        List<NormalizedSort> ns = normalizeSorts(sorts, fieldAlias, allowedFields);
        if (ns.isEmpty()) {
            return List.of();
        }
        
        List<Sort.Order> result = new ArrayList<>(ns.size());
        for (NormalizedSort it : ns) {
            Sort.Direction dir = it.asc() ? Sort.Direction.ASC : Sort.Direction.DESC;
            result.add(new Sort.Order(dir, it.field()));
        }
        return result;
    }
    
    /**
     * Build {@link Sort} from list of {@link SortField}.
     */
    public static Sort buildSort(List<SortField> sorts,
                                 Map<String, String> fieldAlias,
                                 Set<String> allowedFields) {
        List<Sort.Order> orders = buildOrders(sorts, fieldAlias, allowedFields);
        if (orders.isEmpty()) {
            return Sort.unsorted();
        }
        return Sort.by(orders);
    }
    
    /**
     * Build {@link Sort} from {@link SearchRequest#getSorts()}.
     */
    public static Sort buildSort(SearchRequest<?> request,
                                 Map<String, String> fieldAlias,
                                 Set<String> allowedFields) {
        if (request == null) {
            return Sort.unsorted();
        }
        return buildSort(request.getSorts(), fieldAlias, allowedFields);
    }
    
    /**
     * Convenience overload of {@link #buildOrders(List, Map, Set)} without alias or whitelist.
     *
     * @param sorts input list (nullable)
     * @return non-null list of orders
     */
    public static List<Sort.Order> buildOrders(List<SortField> sorts) {
        return buildOrders(sorts, null, null);
    }
    
    /**
     * Convenience overload of {@link #buildSort(List, Map, Set)} without alias or whitelist.
     *
     * @param sorts list of sort fields (nullable)
     * @return {@link Sort#unsorted()} if empty or null
     */
    public static Sort buildSort(List<SortField> sorts) {
        return buildSort(sorts, null, null);
    }
    
    /**
     * Build {@link Sort} from a single {@link SortField}.
     *
     * @param sort single sort field (nullable)
     * @return {@link Sort#unsorted()} if null, otherwise {@link Sort} with one order
     */
    public static Sort buildSort(SortField sort) {
        if (sort == null) {
            return Sort.unsorted();
        }
        return buildSort(Collections.singletonList(sort), null, null);
    }
    
    /**
     * Convenience overload of {@link #buildSort(SearchRequest, Map, Set)} without alias or whitelist.
     *
     * @param request search request containing sorts (nullable)
     * @return {@link Sort#unsorted()} if no sorts
     */
    public static Sort buildSort(SearchRequest<?> request) {
        return buildSort(request, null, null);
    }
    
    // endregion
    
    // region Single Order for Criteria (Basic From + Dotted Path)
    
    /**
     * Build a single Criteria {@link Order} from a {@link SortField}.
     * <p>Resolves dotted path from the provided {@link From}.</p>
     *
     * @return {@code null} if any input invalid, field missing, or direction unknown
     */
    public static Order getQueryOrder(CriteriaBuilder cb,
                                      From<?, ?> from,
                                      SortField orderBy) {
        if (cb == null || from == null || orderBy == null) {
            return null;
        }
        
        String field = trimToNull(orderBy.getField());
        if (field == null) {
            return null;
        }
        
        Path<?> path = safeResolvePath(from, field);
        if (path == null) {
            return null;
        }
        
        SortDirection dir = (orderBy.getDirection() == null) ? SortDirection.ASC : orderBy.getDirection();
        if (dir == SortDirection.ASC) {
            return cb.asc(path);
        } else {
            return cb.desc(path);
        }
    }
    
    /**
     * Build multiple Criteria orders from a list of {@link SortField}.
     */
    public static List<Order> getQueryOrders(CriteriaBuilder cb,
                                             From<?, ?> from,
                                             List<SortField> orderByList) {
        List<Order> orders = new ArrayList<>();
        if (cb == null || from == null || orderByList == null) {
            return orders;
        }
        
        for (SortField orderBy : orderByList) {
            Order o = getQueryOrder(cb, from, orderBy);
            if (o != null) {
                orders.add(o);
            }
        }
        return orders;
    }
    
    // endregion
    
    // region JOIN-Aware Dynamic Orders (NULLS LAST Helpers)
    
    /**
     * Build orders that may target joined paths using an alias map and apply a conservative NULLS LAST.
     * <p>
     * Field syntax:
     * <ul>
     *   <li>{@code "alias.prop"} → looks up {@code joins.get("alias")} and resolves {@code prop} on it.</li>
     *   <li>Otherwise resolve on {@code root} (supports dotted path).</li>
     * </ul>
     * </p>
     */
    public static List<Order> buildDynamicOrders(List<SortField> orderByList,
                                                 CriteriaBuilder cb,
                                                 Root<?> root,
                                                 Map<String, Join<?, ?>> joins) {
        List<Order> orders = new ArrayList<>();
        if (orderByList == null || orderByList.isEmpty()) {
            return orders;
        }
        
        for (SortField orderBy : orderByList) {
            if (orderBy == null) {
                continue;
            }
            
            String raw = trimToNull(orderBy.getField());
            if (raw != null) {
                Path<?> targetPath = resolveJoinAwarePath(root, joins, raw);
                if (targetPath != null) {
                    boolean asc = isAscending(orderBy);
                    appendOrderWithNullsLast(orders, cb, targetPath, asc);
                }
            }
        }
        
        return orders;
    }
    
    /**
     * Create two Orders to enforce NULLS LAST regardless of DB defaults.
     *
     * @param cb        CriteriaBuilder
     * @param expr      Comparable expression to sort
     * @param ascending true for ASC, false for DESC
     * @param <T>       Comparable type
     * @return List of two Orders: [null-flag ASC, value ASC/DESC]
     */
    public static <T extends Comparable<? super T>> List<Order> orderByNullsLast(CriteriaBuilder cb,
                                                                                 Expression<T> expr,
                                                                                 boolean ascending) {
        // CASE WHEN expr IS NULL THEN 1 ELSE 0 END (ASC) -> nulls last
        Expression<Integer> nullFlag = cb.<Integer>selectCase()
                .when(cb.isNull(expr), 1)
                .otherwise(0);
        
        List<Order> orders = new ArrayList<>(2);
        orders.add(cb.asc(nullFlag)); // Ensures NULLS LAST
        orders.add(ascending ? cb.asc(expr) : cb.desc(expr));
        return orders;
    }
    
    // endregion
    
    // region Alias / Whitelist Aware Criteria Builders
    
    /**
     * Build Criteria orders with alias/whitelist and dotted path resolution on a base {@link From}.
     */
    public static List<Order> buildCriteriaOrders(CriteriaBuilder cb,
                                                  From<?, ?> base,
                                                  List<SortField> sorts,
                                                  Map<String, String> fieldAlias,
                                                  Set<String> allowedFields) {
        Objects.requireNonNull(cb, "CriteriaBuilder must not be null");
        Objects.requireNonNull(base, "From must not be null");
        
        List<NormalizedSort> ns = normalizeSorts(sorts, fieldAlias, allowedFields);
        if (ns.isEmpty()) {
            return List.of();
        }
        
        List<Order> result = new ArrayList<>(ns.size());
        for (NormalizedSort it : ns) {
            Path<?> path = safeResolvePath(base, it.field());
            if (path == null) {
                continue;
            }
            result.add(it.asc() ? cb.asc(path) : cb.desc(path));
        }
        return result;
    }
    
    /**
     * Convenience overload of {@link #buildCriteriaOrders(CriteriaBuilder, From, List, Map, Set)}
     * without alias or whitelist.
     */
    public static List<Order> buildCriteriaOrders(CriteriaBuilder cb,
                                                  From<?, ?> base,
                                                  List<SortField> sorts) {
        return buildCriteriaOrders(cb, base, sorts, null, null);
    }
    
    // endregion
    
    // region Helpers
    
    /**
     * Resolve a property path that may start with a join alias (e.g., "u.name").
     * Falls back to resolving on the root if alias is absent or unknown.
     *
     * @param root  Root entity
     * @param joins Map of join aliases (nullable)
     * @param raw   Raw field string (trimmed, non-blank)
     * @return Path or {@code null} if resolution fails
     */
    private static Path<?> resolveJoinAwarePath(Root<?> root,
                                                Map<String, Join<?, ?>> joins,
                                                String raw) {
        String alias = firstSegment(raw);
        String remainder = remainderAfterFirstDot(raw);
        
        if (remainder != null && joins != null && joins.containsKey(alias)) {
            Join<?, ?> join = joins.get(alias);
            return safeResolvePath(join, remainder);
        }
        return safeResolvePath(root, raw);
    }
    
    /**
     * Decide ascending flag with default ASC when direction is null.
     */
    private static boolean isAscending(SortField sf) {
        return sf.getDirection() == null || sf.getDirection() == SortDirection.ASC;
    }
    
    /**
     * Append order to the list. If the expression type is Comparable, add a pair of
     * orders to enforce NULLS LAST; otherwise, use a simple asc/desc order.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void appendOrderWithNullsLast(List<Order> orders,
                                                 CriteriaBuilder cb,
                                                 Path<?> path,
                                                 boolean ascending) {
        Class<?> javaType = path.getJavaType();
        if (Comparable.class.isAssignableFrom(javaType)) {
            Expression<? extends Comparable> expr = (Expression) path;
            orders.addAll(orderByNullsLast(cb, (Expression) expr, ascending));
            return;
        }
        orders.add(ascending ? cb.asc(path) : cb.desc(path));
    }
    
    /**
     * Normalize incoming SortField list:
     * <ul>
     *   <li>trim/alias map</li>
     *   <li>allow-list filter</li>
     *   <li>default direction = ASC when null</li>
     * </ul>
     */
    private static List<NormalizedSort> normalizeSorts(List<SortField> sorts,
                                                       Map<String, String> fieldAlias,
                                                       Set<String> allowedFields) {
        if (sorts == null || sorts.isEmpty()) {
            return List.of();
        }
        
        List<NormalizedSort> result = new ArrayList<>(sorts.size());
        for (SortField sf : sorts) {
            if (sf == null) {
                continue;
            }
            
            String raw = trimToNull(sf.getField());
            if (raw != null) {
                String mapped = mapField(raw, fieldAlias);
                if (isAllowed(mapped, allowedFields)) {
                    boolean asc = (sf.getDirection() == null) || sf.getDirection() == SortDirection.ASC;
                    result.add(new NormalizedSort(mapped, asc));
                }
            }
        }
        return result;
    }
    
    private static String trimToNull(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        if (t.isEmpty()) {
            return null;
        }
        return t;
    }
    
    private static boolean isAllowed(String field, Set<String> allowed) {
        if (allowed == null || allowed.isEmpty()) {
            return true;
        }
        return allowed.contains(field);
    }
    
    private static String mapField(String field, Map<String, String> alias) {
        if (alias == null || alias.isEmpty()) {
            return field;
        }
        return alias.getOrDefault(field, field);
    }
    
    /**
     * Resolve dotted path via chained {@code get()}; returns {@code null} if any segment missing.
     */
    private static Path<?> safeResolvePath(Path<?> base, String propertyPath) {
        if (base == null || propertyPath == null) {
            return null;
        }
        try {
            Path<?> p = base;
            String[] segs = propertyPath.split("\\.");
            for (String seg : segs) {
                if (seg.isEmpty()) {
                    return null;
                }
                p = p.get(seg);
            }
            return p;
        } catch (IllegalArgumentException | IllegalStateException ex) {
            return null;
        }
    }
    
    private static String firstSegment(String path) {
        if (path == null) {
            return null;
        }
        int idx = path.indexOf('.');
        if (idx <= 0) {
            return path;
        }
        return path.substring(0, idx);
    }
    
    private static String remainderAfterFirstDot(String path) {
        if (path == null) {
            return null;
        }
        int idx = path.indexOf('.');
        if (idx < 0 || idx + 1 >= path.length()) {
            return null;
        }
        return path.substring(idx + 1);
    }
    
    private record NormalizedSort(String field, boolean asc) {
    }
    
    // endregion
}
