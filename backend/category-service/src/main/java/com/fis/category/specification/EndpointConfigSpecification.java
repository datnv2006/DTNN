package com.fis.category.specification;

import com.business.common.specification.UnaccentedLike;
import com.fis.integration.entity.ItgEndpoint;
import org.springframework.data.jpa.domain.Specification;

/**
 * Điều kiện lọc cho màn Điểm kết nối.
 *
 * <p><b>Mọi điều kiện {@code LIKE} ở đây không phân biệt dấu tiếng Việt</b> — xem {@link UnaccentedLike}:
 * gõ {@code danh sach} ra {@code Danh sách kho} và gõ {@code Danh sách} cũng vẫn ra. Trước đây dùng
 * {@code JpaLikeUtils} (chỉ không phân biệt hoa/thường) nên gõ không dấu ra lưới rỗng dù dữ liệu có.</p>
 *
 * @author system
 * @since 2026-09-23
 */
public class EndpointConfigSpecification {

    private EndpointConfigSpecification() {
    }

    public static Specification<ItgEndpoint> hasCode(String code) {
        return (root, query, cb) -> UnaccentedLike.isBlank(code)
                ? cb.conjunction()
                : UnaccentedLike.like(cb, root.get("code"), code);
    }

    public static Specification<ItgEndpoint> hasName(String name) {
        return (root, query, cb) -> UnaccentedLike.isBlank(name)
                ? cb.conjunction()
                : UnaccentedLike.like(cb, root.get("name"), name);
    }

    public static Specification<ItgEndpoint> hasEndpointType(String endpointType) {
        return (root, query, cb) -> {
            if (endpointType == null || endpointType.trim().isEmpty()) {
                return cb.conjunction();
            }
            return cb.equal(root.get("endpointType"), endpointType.trim());
        };
    }

    public static Specification<ItgEndpoint> hasActive(Integer active) {
        return (root, query, cb) -> {
            if (active == null) {
                return cb.conjunction();
            }
            return cb.equal(root.get("active"), active);
        };
    }

    /**
     * Quét từ khóa trên mã, tên và địa chỉ gốc — người quản trị hay nhớ theo tên dịch vụ.
     *
     * <p>Ghép bằng <b>OR</b>. {@link UnaccentedLike} escape %, _ và \ rồi mới ghép "%…%" kèm ESCAPE —
     * gõ "%" là tìm ký tự "%", không phải "khớp tất cả".</p>
     */
    public static Specification<ItgEndpoint> hasKeyword(String keyword) {
        return (root, query, cb) -> {
            if (UnaccentedLike.isBlank(keyword)) {
                return cb.conjunction();
            }
            return cb.or(UnaccentedLike.like(cb, root.get("code"), keyword),
                    UnaccentedLike.like(cb, root.get("name"), keyword),
                    UnaccentedLike.like(cb, root.get("baseUrl"), keyword));
        };
    }
}
