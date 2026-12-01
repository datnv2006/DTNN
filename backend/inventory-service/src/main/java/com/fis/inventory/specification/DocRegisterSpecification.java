package com.fis.inventory.specification;

import com.business.common.specification.UnaccentedLike;
import com.fis.inventory.entity.DocRegister;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.util.Collection;

/** Filter động cho màn "Quản lý chứng thư" (DOC_REGISTER). Mỗi hàm một điều kiện, rỗng thì không lọc. */
public final class DocRegisterSpecification {

    private DocRegisterSpecification() {
    }

    /**
     * Ô "Tìm nhanh" — gần đúng, KHÔNG phân biệt dấu/hoa thường, OR giữa Loại chứng từ và Số chứng thư / Số phiếu
     * (md 6-Quan-ly-chung-thu.md dòng 20).
     *
     * <p>Chứng thư chỉ lưu MÃ loại ({@code DOC_TYPE_CODE}); tên loại nằm ở Danh mục dùng chung {@code AP_DOMAIN
     * TYPE='QUALITY_DOC_TYPE'} (anh Tú A6) — bảng không có entity ở service này, nên service tìm trước các MÃ có tên khớp
     * từ khóa rồi truyền vào {@code matchedTypeCodes}. Số chứng thư khớp bằng {@link UnaccentedLike} của module common.</p>
     */
    public static Specification<DocRegister> hasKeyword(String keyword, Collection<String> matchedTypeCodes) {
        return (root, query, cb) -> {
            if (UnaccentedLike.isBlank(keyword)) {
                return cb.conjunction();
            }
            Predicate docNo = UnaccentedLike.like(cb, root.get("docNo"), keyword);
            // Loại chứng từ dạng chữ (nhập từ file, không khớp danh mục) cũng tìm được.
            Predicate typeText = UnaccentedLike.like(cb, root.get("docTypeName"), keyword);
            return matchedTypeCodes == null || matchedTypeCodes.isEmpty()
                    ? cb.or(docNo, typeText)
                    : cb.or(docNo, typeText, root.get("docTypeCode").in(matchedTypeCodes));
        };
    }

    /** Lọc nâng cao — Điểm kho. */
    public static Specification<DocRegister> hasWarehouse(Long warehouseId) {
        return (root, query, cb) -> warehouseId == null
                ? cb.conjunction() : cb.equal(root.get("warehouseId"), warehouseId);
    }

    /**
     * Chỉ chứng thư của MỘT Chi cục (anh Tú A7). {@code orgUnitId} null ⇒ không bản ghi nào — không có chuyện "không lọc".
     */
    public static Specification<DocRegister> hasOrgUnit(Long orgUnitId) {
        return (root, query, cb) -> orgUnitId == null
                ? cb.disjunction() : cb.equal(root.get("orgUnitId"), orgUnitId);
    }

    /** Lọc nâng cao — Nhà cung cấp. */
    public static Specification<DocRegister> hasSupplier(Long supplierId) {
        return (root, query, cb) -> supplierId == null
                ? cb.conjunction() : cb.equal(root.get("supplierId"), supplierId);
    }

    /** Lọc nâng cao — Tổ chức giám định (khớp đúng TÊN đã lưu, giá trị lấy từ chính combobox). */
    public static Specification<DocRegister> hasInspectionOrg(String inspectionOrg) {
        return (root, query, cb) -> blank(inspectionOrg)
                ? cb.conjunction() : cb.equal(root.get("inspectionOrg"), inspectionOrg.trim());
    }

    /** Loại hàng — dùng cho cả Lọc nâng cao lẫn nút cây. */
    public static Specification<DocRegister> hasGoodsCategory(Long goodsCategoryId) {
        return (root, query, cb) -> goodsCategoryId == null
                ? cb.conjunction() : cb.equal(root.get("goodsCategoryId"), goodsCategoryId);
    }

    /** Tên hàng hóa — dùng cho cả Lọc nâng cao lẫn nút cây. */
    public static Specification<DocRegister> hasGoods(Long goodsId) {
        return (root, query, cb) -> goodsId == null
                ? cb.conjunction() : cb.equal(root.get("goodsId"), goodsId);
    }

    /** Lọc nâng cao — Số hợp đồng. */
    public static Specification<DocRegister> hasContractNo(String contractNo) {
        return (root, query, cb) -> blank(contractNo)
                ? cb.conjunction() : cb.equal(root.get("contractNo"), contractNo.trim());
    }

    /** Lọc nâng cao — Gói thầu. */
    public static Specification<DocRegister> hasBidPackage(String bidPackage) {
        return (root, query, cb) -> blank(bidPackage)
                ? cb.conjunction() : cb.equal(root.get("bidPackage"), bidPackage.trim());
    }

    /**
     * Lọc nâng cao — Ngày cấp từ ngày. So sánh với NULL luôn sai nên bản ghi không có Ngày cấp tự bị loại khi có điều
     * kiện ngày (md dòng 30) — cột này vốn NOT NULL, không cần xử lý thêm.
     */
    public static Specification<DocRegister> docDateFrom(LocalDate from) {
        return (root, query, cb) -> from == null
                ? cb.conjunction() : cb.greaterThanOrEqualTo(root.get("docDate"), from);
    }

    /** Lọc nâng cao — Ngày cấp đến ngày (gồm cả ngày đó). */
    public static Specification<DocRegister> docDateTo(LocalDate to) {
        return (root, query, cb) -> to == null
                ? cb.conjunction() : cb.lessThanOrEqualTo(root.get("docDate"), to);
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
