package com.fis.configengine.specification;

import com.fis.configengine.constants.DocumentManagementConstants;
import com.fis.configengine.entity.DocAttr;
import com.fis.configengine.entity.DocHeader;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Function;

/**
 * Điều kiện lọc riêng của danh sách văn bản. Dùng cùng {@link DocHeaderSpecification} cho các điều kiện cột
 * DOC_HEADER có sẵn (chiều, hình thức, trạng thái, còn hiệu lực); phần này thêm lọc theo giá trị lưu ở {@code DOC_ATTR}
 * và theo Số văn bản — số hiển thị nằm ở {@code DOC_NO} với {@code QDNH} nhưng ở attr {@code DECISION_NO} với {@code QDXH}.
 */
public final class DocumentManagementSpecification {

    private static final String DOC_HEADER_ID = "docHeaderId";
    private static final String DOC_TYPE_CODE = "docTypeCode";
    private static final String ATTR_VALUE = "value";

    private DocumentManagementSpecification() {
    }

    /** Chỉ các loại chứng từ cho trước; danh sách rỗng = không khớp dòng nào. */
    public static Specification<DocHeader> inDocTypes(Collection<String> docTypeCodes) {
        return (root, query, cb) -> docTypeCodes == null || docTypeCodes.isEmpty()
                ? cb.disjunction()
                : root.get(DOC_TYPE_CODE).in(docTypeCodes);
    }

    /** Tìm nhanh: Số văn bản hoặc Trích yếu, không phân biệt hoa thường. */
    public static Specification<DocHeader> keyword(String keyword) {
        return (root, query, cb) -> {
            if (isBlank(keyword)) {
                return cb.conjunction();
            }
            String like = like(keyword);
            return cb.or(documentNoLike(root, query, cb, like),
                    cb.like(cb.upper(root.get("abstractText")), like));
        };
    }

    public static Specification<DocHeader> documentNoLike(String documentNo) {
        return (root, query, cb) -> isBlank(documentNo)
                ? cb.conjunction()
                : documentNoLike(root, query, cb, like(documentNo));
    }

    /** Trường lưu ở DOC_ATTR bằng đúng {@code value}. */
    public static Specification<DocHeader> attrEquals(String fieldKey, String value) {
        return (root, query, cb) -> isBlank(value)
                ? cb.conjunction()
                : attrExists(root, query, cb, fieldKey, a -> cb.equal(a.get(ATTR_VALUE), value.trim()));
    }

    /**
     * Trường lưu ở DOC_ATTR bằng {@code value}; khi {@code value} là {@code defaultValue} thì khớp cả bản ghi chưa có giá trị
     * (vd Phân loại = Quyết định gồm văn bản lập trước khi có ô Phân loại).
     */
    public static Specification<DocHeader> attrEqualsOrDefault(String fieldKey, String value, String defaultValue) {
        return (root, query, cb) -> {
            if (isBlank(value)) {
                return cb.conjunction();
            }
            Predicate equal = attrExists(root, query, cb, fieldKey, a -> cb.equal(a.get(ATTR_VALUE), value.trim()));
            if (!value.trim().equals(defaultValue)) {
                return equal;
            }
            Predicate filled = attrExists(root, query, cb, fieldKey, a -> cb.isNotNull(a.get(ATTR_VALUE)));
            return cb.or(equal, cb.not(filled));
        };
    }

    /**
     * Trường ngày lưu ở DOC_ATTR dạng ISO {@code yyyy-MM-dd} nằm trong [from, to] — so sánh chuỗi cho kết quả đúng
     * vì định dạng ISO sắp theo thứ tự thời gian. Một đầu trống = không chặn phía đó.
     */
    public static Specification<DocHeader> attrDateBetween(String fieldKey, String from, String to) {
        return (root, query, cb) -> {
            if (isBlank(from) && isBlank(to)) {
                return cb.conjunction();
            }
            return attrExists(root, query, cb, fieldKey, a -> {
                List<Predicate> range = new ArrayList<>();
                if (!isBlank(from)) {
                    range.add(cb.greaterThanOrEqualTo(a.<String>get(ATTR_VALUE), from.trim()));
                }
                if (!isBlank(to)) {
                    range.add(cb.lessThanOrEqualTo(a.<String>get(ATTR_VALUE), to.trim()));
                }
                return cb.and(range.toArray(Predicate[]::new));
            });
        };
    }

    /**
     * Số văn bản đang hiển thị khớp {@code like}: {@code QDXH} lưu số ở attr {@code DECISION_NO} ({@code DOC_NO} của nó là
     * số nội bộ tự sinh, không hiển thị); loại còn lại ({@code QDNH}) dùng {@code DOC_NO}.
     */
    private static Predicate documentNoLike(Root<DocHeader> root, CriteriaQuery<?> query, CriteriaBuilder cb, String like) {
        Predicate xuat = cb.and(
                cb.equal(root.get(DOC_TYPE_CODE), DocumentManagementConstants.DOC_TYPE_XUAT),
                attrExists(root, query, cb, DocumentManagementConstants.ATTR_DECISION_NO,
                        a -> cb.like(cb.upper(a.<String>get(ATTR_VALUE)), like)));
        Predicate nhap = cb.and(
                cb.notEqual(root.get(DOC_TYPE_CODE), DocumentManagementConstants.DOC_TYPE_XUAT),
                cb.like(cb.upper(root.get("docNo")), like));
        return cb.or(nhap, xuat);
    }

    private static Predicate attrExists(Root<DocHeader> root, CriteriaQuery<?> query, CriteriaBuilder cb, String fieldKey,
                                        Function<Root<DocAttr>, Predicate> condition) {
        Subquery<Long> sub = query.subquery(Long.class);
        Root<DocAttr> a = sub.from(DocAttr.class);
        sub.select(a.get("docAttrId")).where(
                cb.equal(a.get(DOC_HEADER_ID), root.get(DOC_HEADER_ID)),
                cb.equal(a.get("fieldKey"), fieldKey),
                condition.apply(a));
        return cb.exists(sub);
    }

    private static String like(String text) {
        return "%" + text.trim().toUpperCase() + "%";
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
