package com.fis.inventory.specification;

import com.fis.inventory.entity.Document;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;

/** Filter động cho màn Tra cứu chứng từ (DOCUMENT). */
public final class DocumentSpecification {
    private static final String ISSUE_DATE = "issueDate";


    private DocumentSpecification() {
    }

    /** Tìm nhanh: OR số chứng từ / tên chứng từ. */
    public static Specification<Document> hasKeyword(String keyword) {
        return (root, query, cb) -> {
            if (keyword == null || keyword.isBlank()) {
                return cb.conjunction();
            }
            String pattern = "%" + keyword.toUpperCase() + "%";
            return cb.or(
                    cb.like(cb.upper(root.get("documentNo")), pattern),
                    cb.like(cb.upper(root.get("documentName")), pattern));
        };
    }

    public static Specification<Document> hasDocumentNo(String documentNo) {
        return (root, query, cb) -> (documentNo == null || documentNo.isBlank())
                ? cb.conjunction()
                : cb.like(cb.upper(root.get("documentNo")), "%" + documentNo.toUpperCase() + "%");
    }

    public static Specification<Document> hasDocumentName(String documentName) {
        return (root, query, cb) -> (documentName == null || documentName.isBlank())
                ? cb.conjunction()
                : cb.like(cb.upper(root.get("documentName")), "%" + documentName.toUpperCase() + "%");
    }

    public static Specification<Document> hasDocumentType(String documentType) {
        return (root, query, cb) -> (documentType == null || documentType.isBlank())
                ? cb.conjunction()
                : cb.equal(root.get("documentType"), documentType);
    }

    public static Specification<Document> hasIssueBy(String issueBy) {
        return (root, query, cb) -> (issueBy == null || issueBy.isBlank())
                ? cb.conjunction()
                : cb.like(cb.upper(root.get("issueBy")), "%" + issueBy.toUpperCase() + "%");
    }

    public static Specification<Document> hasStatus(Integer status) {
        return (root, query, cb) -> status == null
                ? cb.conjunction()
                : cb.equal(root.get("status"), status);
    }

    /** Khoảng ngày chứng từ. */
    public static Specification<Document> inIssueDateRange(LocalDate fromDate, LocalDate toDate) {
        return (root, query, cb) -> {
            if (fromDate == null && toDate == null) {
                return cb.conjunction();
            }
            if (fromDate == null) {
                return cb.lessThanOrEqualTo(root.get(ISSUE_DATE), toDate);
            }
            if (toDate == null) {
                return cb.greaterThanOrEqualTo(root.get(ISSUE_DATE), fromDate);
            }
            return cb.between(root.get(ISSUE_DATE), fromDate, toDate);
        };
    }
}
