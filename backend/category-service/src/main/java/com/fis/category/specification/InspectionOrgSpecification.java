package com.fis.category.specification;

import com.business.common.specification.UnaccentedLike;
import com.fis.category.entity.InspectionOrg;
import com.fis.category.entity.InspectionOrgType;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;

/**
 * Filter động cho Tổ chức đánh giá sự phù hợp (INSPECTION_ORG).
 *
 * <p>Mọi điều kiện {@code LIKE} bỏ dấu tiếng Việt (xem {@link UnaccentedLike}). Tham chiếu field bằng
 * <b>tên property Java</b>, không phải tên cột — sai tên chỉ nổ lúc chạy.</p>
 */
public final class InspectionOrgSpecification {

    private InspectionOrgSpecification() {
    }

    /**
     * Tìm nhanh: khớp chứa Mã số thuế HOẶC Tên tổ chức HOẶC Tên viết tắt.
     *
     * <p>Ghép bằng <b>OR</b>, khác mọi spec còn lại (ghép AND bởi lời gọi). "Dọn code" cho về cùng khuôn
     * sẽ biến tìm nhanh thành "phải khớp cả 3 cột" — lưới rỗng nhưng API vẫn 200.</p>
     */
    public static Specification<InspectionOrg> hasKeyword(String keyword) {
        return (root, query, cb) -> {
            if (UnaccentedLike.isBlank(keyword)) {
                return cb.conjunction();
            }
            return cb.or(
                    UnaccentedLike.like(cb, root.get("taxCode"), keyword),
                    UnaccentedLike.like(cb, root.get("name"), keyword),
                    UnaccentedLike.like(cb, root.get("shortName"), keyword)
            );
        };
    }

    /** Khớp chứa (bỏ dấu) trên một cột chuỗi; rỗng thì bỏ qua. */
    public static Specification<InspectionOrg> containsText(String property, String value) {
        return (root, query, cb) -> UnaccentedLike.isBlank(value)
                ? cb.conjunction()
                : UnaccentedLike.like(cb, root.get(property), value);
    }

    /** Khớp chính xác (sau trim) trên một cột chuỗi — cho ô chọn Tỉnh/TP, Phường/Xã. */
    public static Specification<InspectionOrg> equalsText(String property, String value) {
        return (root, query, cb) -> UnaccentedLike.isBlank(value)
                ? cb.conjunction()
                : cb.equal(root.get(property), value.trim());
    }

    /** Khớp khi tổ chức CHỨA loại đã chọn trong bảng con INSPECTION_ORG_TYPE. */
    public static Specification<InspectionOrg> hasOrgType(String orgType) {
        return (root, query, cb) -> {
            if (UnaccentedLike.isBlank(orgType)) {
                return cb.conjunction();
            }
            var subquery = query.subquery(Long.class);
            var subRoot = subquery.from(InspectionOrgType.class);
            subquery.select(subRoot.get("inspectionOrgId"))
                    .where(cb.equal(subRoot.get("orgType"), orgType.trim()));
            return root.get("id").in(subquery);
        };
    }

    public static Specification<InspectionOrg> hasStatus(Integer status) {
        return (root, query, cb) -> status == null
                ? cb.conjunction()
                : cb.equal(root.get("status"), status);
    }

    /** Khoảng ngày (biên đóng) trên cột kiểu {@link LocalDate}; chỉ có một đầu thì lọc một phía. */
    public static Specification<InspectionOrg> dateBetween(String property, LocalDate from, LocalDate to) {
        return (root, query, cb) -> {
            var path = root.<LocalDate>get(property);
            if (from == null && to == null) {
                return cb.conjunction();
            }
            if (from != null && to != null) {
                return cb.between(path, from, to);
            }
            return from != null ? cb.greaterThanOrEqualTo(path, from) : cb.lessThanOrEqualTo(path, to);
        };
    }

    /**
     * Khoảng ngày trên cột thời điểm {@code updatedAt} (LocalDateTime): từ 00:00 của "từ ngày" đến hết ngày "đến ngày"
     * (so với 00:00 ngày kế tiếp, biên mở) để không loại bản ghi cập nhật trong ngày cuối.
     */
    public static Specification<InspectionOrg> updatedBetween(LocalDate from, LocalDate to) {
        return (root, query, cb) -> {
            var path = root.<java.time.LocalDateTime>get("updatedAt");
            var lower = from == null ? null : cb.greaterThanOrEqualTo(path, from.atStartOfDay());
            var upper = to == null ? null : cb.lessThan(path, to.plusDays(1).atStartOfDay());
            if (lower == null && upper == null) {
                return cb.conjunction();
            }
            if (lower == null) {
                return upper;
            }
            return upper == null ? lower : cb.and(lower, upper);
        };
    }
}
