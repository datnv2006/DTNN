package com.fis.data.util;

import com.fis.common.enums.SortDirection;
import com.fis.common.model.SortField;
import com.fis.common.model.request.SearchRequest;
import com.fis.data.entity.Address;
import com.fis.data.entity.Customer;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.Sort;

import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * @author Phuc Vu Minh
 * @since 28/08/2025
 */
@DataJpaTest
@EntityScan(basePackageClasses = {Customer.class, Address.class})
class JpaOrderUtilsTest {
    
    @Autowired
    private EntityManager em;
    
    private CriteriaBuilder cb;
    private Root<Customer> root;
    
    @BeforeEach
    void setUp() {
        cb = em.getCriteriaBuilder();
        CriteriaQuery<Customer> cq = cb.createQuery(Customer.class);
        root = cq.from(Customer.class);
    }
    
    // region buildOrders / buildSort
    
    @Test
    @DisplayName("buildOrders: null/empty -> empty list")
    void buildOrders_null_or_empty() {
        assertThat(JpaOrderUtils.buildOrders(null)).isEmpty();
        assertThat(JpaOrderUtils.buildOrders(new ArrayList<>())).isEmpty();
    }
    
    @Test
    @DisplayName("buildOrders: basic mapping + default ASC when direction null")
    void buildOrders_basic() {
        List<SortField> in = List.of(
                sf("name", SortDirection.DESC),
                sf("createdDate", null) // default ASC
        );
        List<Sort.Order> orders = JpaOrderUtils.buildOrders(in);
        
        assertThat(orders).hasSize(2);
        assertThat(orders.get(0).getProperty()).isEqualTo("name");
        assertThat(orders.get(0).getDirection()).isEqualTo(Sort.Direction.DESC);
        assertThat(orders.get(1).getProperty()).isEqualTo("createdDate");
        assertThat(orders.get(1).getDirection()).isEqualTo(Sort.Direction.ASC);
    }
    
    @Test
    @DisplayName("buildSort: alias + whitelist (skip unknown/disallowed)")
    void buildSort_alias_and_whitelist() {
        List<SortField> in = List.of(
                sf("createdAt", SortDirection.DESC), // alias -> createdDate
                sf("name", SortDirection.ASC),
                sf("hacker", SortDirection.ASC) // not allowed -> skip
        );
        
        Map<String, String> alias = Map.of("createdAt", "createdDate");
        
        // Only allow name & createdDate
        Sort sort = JpaOrderUtils.buildSort(in, alias, Set.of("name", "createdDate"));
        
        Sort expected = Sort.by(
                new Sort.Order(Sort.Direction.DESC, "createdDate"),
                new Sort.Order(Sort.Direction.ASC, "name")
        );
        assertThat(sort).isEqualTo(expected);
    }
    
    @Test
    @DisplayName("buildSort(SearchRequest): take sorts from request")
    void buildSort_from_request() {
        SearchRequest<Void> req = new SearchRequest<>();
        req.setSorts(List.of(
                sf("id", SortDirection.ASC),
                sf("name", SortDirection.DESC)
        ));
        
        Sort sort = JpaOrderUtils.buildSort(req);
        Sort expected = Sort.by(
                new Sort.Order(Sort.Direction.ASC, "id"),
                new Sort.Order(Sort.Direction.DESC, "name")
        );
        assertThat(sort).isEqualTo(expected);
    }
    
    // endregion
    
    // region getQueryOrder / getQueryOrders (Dotted Path)
    
    @Test
    @DisplayName("getQueryOrder: dotted path on root (address.city)")
    void getQueryOrder_dotted_path() {
        var order = JpaOrderUtils.getQueryOrder(cb, root, sf("address.city", SortDirection.ASC));
        assertThat(order).isNotNull();
    }
    
    @Test
    @DisplayName("getQueryOrders: multiple fields")
    void getQueryOrders_multiple() {
        List<SortField> sorts = List.of(
                sf("name", SortDirection.ASC),
                sf("createdDate", SortDirection.DESC)
        );
        var orders = JpaOrderUtils.getQueryOrders(cb, root, sorts);
        assertThat(orders).hasSize(2);
    }
    
    // endregion
    
    // region buildDynamicOrders (JOIN Alias + NULLS LAST)
    
    @Test
    @DisplayName("buildDynamicOrders: JOIN by alias then order with NULLS LAST-like behavior")
    void buildDynamicOrders_join_alias() {
        Map<String, Join<?, ?>> joins = new HashMap<>();
        Join<Customer, Address> addressJoin = root.join("address", JoinType.LEFT);
        joins.put("address", addressJoin);
        
        List<SortField> sorts = List.of(
                sf("address.city", SortDirection.ASC), // via alias
                sf("name", SortDirection.DESC) // on root
        );
        
        var orders = JpaOrderUtils.buildDynamicOrders(sorts, cb, root, joins);
        assertThat(orders).hasSize(4);
        
        // Ensure not null and constructed; SQL/NULLs-last specifics are provider-dependent.
        assertThat(orders.get(0)).isNotNull();
        assertThat(orders.get(1)).isNotNull();
        assertThat(orders.get(2)).isNotNull();
        assertThat(orders.get(3)).isNotNull();
    }
    
    // endregion
    
    // region orderByWithNullsLast (String vs Number)
    
    @Test
    @DisplayName("orderByNullsLast: String expression -> two orders, NULLS LAST for ASC/DESC")
    void orderByNullsLast_string() {
        // Given a String path
        Expression<String> expr = root.get("name");
        
        // When building orders with NULLS LAST semantics
        List<Order> ascOrders = JpaOrderUtils.orderByNullsLast(cb, expr, true);
        List<Order> descOrders = JpaOrderUtils.orderByNullsLast(cb, expr, false);
        
        // Then: exactly two orders are produced for both directions
        assertThat(ascOrders).hasSize(2);
        assertThat(descOrders).hasSize(2);
        
        // The first order is the null-flag and MUST be ASC -> NULLS LAST
        assertThat(ascOrders.get(0).isAscending()).isTrue();
        assertThat(descOrders.get(0).isAscending()).isTrue();
        
        // The second order is the actual value with the requested direction
        assertThat(ascOrders.get(1).isAscending()).isTrue(); // ASC
        assertThat(descOrders.get(1).isAscending()).isFalse(); // DESC
    }
    
    @Test
    @DisplayName("orderByNullsLast: numeric expression -> two orders, NULLS LAST for ASC/DESC")
    void orderByNullsLast_number() {
        // Given a numeric/Comparable path
        Expression<Long> expr = root.get("score");
        
        // When building orders with NULLS LAST semantics
        List<Order> ascOrders = JpaOrderUtils.orderByNullsLast(cb, expr, true);
        List<Order> descOrders = JpaOrderUtils.orderByNullsLast(cb, expr, false);
        
        // Then: exactly two orders are produced for both directions
        assertThat(ascOrders).hasSize(2);
        assertThat(descOrders).hasSize(2);
        
        // The first order is the null-flag and MUST be ASC -> NULLS LAST
        assertThat(ascOrders.get(0).isAscending()).isTrue();
        assertThat(descOrders.get(0).isAscending()).isTrue();
        
        // The second order is the actual value with the requested direction
        assertThat(ascOrders.get(1).isAscending()).isTrue(); // ASC
        assertThat(descOrders.get(1).isAscending()).isFalse(); // DESC
    }
    
    // endregion
    
    // region buildCriteriaOrders (Alias/Whitelist)
    
    @Test
    @DisplayName("buildCriteriaOrders: alias + whitelist + dotted path")
    void buildCriteriaOrders_alias_whitelist_dotted() {
        List<SortField> sorts = List.of(
                sf("createdAt", SortDirection.DESC), // Alias -> createdDate
                sf("address.city", SortDirection.ASC), // Dotted on base
                sf("evil", SortDirection.ASC) // Disallowed
        );
        Map<String, String> alias = Map.of("createdAt", "createdDate");
        
        var orders = JpaOrderUtils.buildCriteriaOrders(
                cb, root, sorts, alias, Set.of("createdDate", "address.city")
        );
        
        assertThat(orders).hasSize(2);
    }
    
    // endregion
    
    // region Helpers
    
    private static SortField sf(String field, SortDirection dir) {
        SortField s = new SortField();
        s.setField(field);
        s.setDirection(dir);
        return s;
    }
    
    // endregion
}
