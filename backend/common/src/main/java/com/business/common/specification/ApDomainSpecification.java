package com.business.common.specification;

import com.business.common.entity.ApDomain;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

/**
 * @author system
 * @since 2025-01-30
 */
public class ApDomainSpecification {

    private ApDomainSpecification() {
    }

    /** 4 cột ô "Tìm nhanh" quét gộp — thứ tự theo cột hiển thị trên lưới. */
    private static final String[] KEYWORD_COLUMNS = { "type", "code", "name", "value" };

    /**
     * Điều kiện {@code LIKE} bỏ dấu trên một cột; rỗng/null thì không lọc gì.
     *
     * <p>Cách dựng biểu thức nằm ở {@link UnaccentedLike} — dùng chung với Danh mục loại hàng hoá
     * và Danh mục thuộc tính hàng hoá, đừng chép lại ở đây.</p>
     */
    private static Specification<ApDomain> likeKhongDau(String column, String value) {
        return (root, query, cb) -> UnaccentedLike.isBlank(value)
                ? cb.conjunction()
                : UnaccentedLike.like(cb, root.get(column), value);
    }

    public static Specification<ApDomain> hasType(String type) {
        return likeKhongDau("type", type);
    }

    public static Specification<ApDomain> hasCode(String code) {
        return likeKhongDau("code", code);
    }

    public static Specification<ApDomain> hasName(String name) {
        return likeKhongDau("name", name);
    }

    public static Specification<ApDomain> hasValue(String value) {
        return likeKhongDau("value", value);
    }

    public static Specification<ApDomain> hasStatus(Integer status) {
        return (root, query, cb) -> {
            if (status == null) {
                return cb.conjunction();
            }
            return cb.equal(root.get("status"), status);
        };
    }

    /**
     * Tìm nhanh: khớp <b>BẤT KỲ</b> cột nào trong {@code TYPE / CODE / NAME / VALUE}.
     *
     * <p>Phạm vi 4 cột chốt theo tài liệu nghiệp vụ
     * {@code Document/business/docs/nhap-hang/danh-muc/danh-muc-dung-chung.md} (§Vùng tìm kiếm:
     * "quét gộp <b>Loại danh mục · Mã · Tên · Giá trị</b>") và prototype
     * {@code DanhMucDungChung.matchesFilter()}. ⚠️ Rule/frontend-angular.md §11.6 hiện ghi "tìm
     * nhanh chỉ theo mã và tên" — hanx chốt 26/08/2026 lấy theo tài liệu nghiệp vụ; Rule cần sửa
     * lại câu đó cho khỏi mâu thuẫn.</p>
     *
     * <p>Mọi spec khác trong lớp này ghép bằng AND — riêng cái này OR ở BÊN TRONG một predicate,
     * nên khi {@code .and(...)} với các điều kiện lọc nâng cao thì cả nhóm OR được bọc trong dấu
     * ngoặc: {@code ... AND (upper(translate(type,…)) LIKE ? OR …)}.</p>
     *
     * <p><b>CÓ bỏ dấu tiếng Việt</b> — hanx chốt 23/09/2026, <b>đảo lại</b> quyết định cũ ghi ở
     * Rule §11.6 ("tìm kiếm KHÔNG bỏ dấu... hành vi cố ý"). Cả hai vế đều đi qua
     * {@link UnaccentedLike}, nên <b>một</b> điều kiện phủ được cả hai chiều: gõ {@code luong thuc}
     * ra {@code Lương thực}, mà gõ {@code Lương thực} cũng vẫn ra. Không cần OR thêm vế "có dấu".</p>
     *
     * <p>Đánh đổi đã biết: bỏ dấu thì cũng bỏ luôn phân biệt giữa các dấu — gõ {@code ma} ra cả
     * {@code mà}, {@code mã}, {@code mạ}. Đây là hành vi mà prototype JS đã chạy từ đầu.</p>
     */
    public static Specification<ApDomain> hasKeyword(String keyword) {
        return (root, query, cb) -> {
            if (keyword == null || keyword.trim().isEmpty()) {
                return cb.conjunction();
            }
            Predicate[] matches = new Predicate[KEYWORD_COLUMNS.length];
            for (int i = 0; i < KEYWORD_COLUMNS.length; i++) {
                matches[i] = UnaccentedLike.like(cb, root.get(KEYWORD_COLUMNS[i]), keyword);
            }
            return cb.or(matches);
        };
    }
}
