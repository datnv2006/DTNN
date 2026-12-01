package com.fis.category.specification;

import com.fis.category.entity.GoodsCategory;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Spec lọc Mục đích: khớp chính xác, bỏ trống = không lọc. */
@SuppressWarnings({"unchecked", "rawtypes"})
class GoodsCategorySpecificationTest {

    private final Root<GoodsCategory> root = mock(Root.class);
    private final CriteriaQuery<?> query = mock(CriteriaQuery.class);
    private final CriteriaBuilder cb = mock(CriteriaBuilder.class);

    @Test
    void hasPurpose_matchesBothNewAndLegacyCodeOnPurposeColumn() {
        Path path = mock(Path.class);
        Predicate in = mock(Predicate.class);
        when(root.get("purpose")).thenReturn(path);
        // Sheet BA: 2 = Khác; dữ liệu có thể còn mã cũ KHAC ⇒ lọc theo cả hai.
        when(path.in(java.util.List.of("2", "KHAC"))).thenReturn(in);

        // Nhập mã cũ hay mã mới đều ra cùng một bộ lọc.
        assertSame(in, GoodsCategorySpecification.hasPurpose(" KHAC ").toPredicate(root, query, cb));
        assertSame(in, GoodsCategorySpecification.hasPurpose("2").toPredicate(root, query, cb));
        verify(path, times(2)).in(java.util.List.of("2", "KHAC"));
    }

    @Test
    void hasPurpose_blank_doesNotFilter() {
        Predicate all = mock(Predicate.class);
        when(cb.conjunction()).thenReturn(all);

        assertSame(all, GoodsCategorySpecification.hasPurpose("  ").toPredicate(root, query, cb));
        assertSame(all, GoodsCategorySpecification.hasPurpose(null).toPredicate(root, query, cb));
    }
}
