package com.fis.category.specification;

import com.fis.category.entity.WfDraft;
import jakarta.persistence.criteria.Expression;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDateTime;

/**
 * @author system
 * @since 2026-08-20
 */
public final class WfDraftSpecification {

    private WfDraftSpecification() {
    }

    /** Ô tìm nhanh của màn danh sách: khớp mã ({@code processKey}) HOẶC tên. */
    public static Specification<WfDraft> hasKeyword(String keyword) {
        return (root, query, cb) -> {
            if (keyword == null || keyword.trim().isEmpty()) {
                return cb.conjunction();
            }
            String pattern = "%" + keyword.trim().toUpperCase() + "%";
            return cb.or(
                    cb.like(cb.upper(root.get("processKey")), pattern),
                    cb.like(cb.upper(root.get("name")), pattern));
        };
    }

    public static Specification<WfDraft> hasProcessKey(String processKey) {
        return (root, query, cb) -> {
            if (processKey == null || processKey.trim().isEmpty()) {
                return cb.conjunction();
            }
            return cb.like(cb.upper(root.get("processKey")), "%" + processKey.trim().toUpperCase() + "%");
        };
    }

    public static Specification<WfDraft> hasName(String name) {
        return (root, query, cb) -> {
            if (name == null || name.trim().isEmpty()) {
                return cb.conjunction();
            }
            return cb.like(cb.upper(root.get("name")), "%" + name.trim().toUpperCase() + "%");
        };
    }

    /**
     * So sánh thẳng chuỗi trạng thái trên cột {@code DRAFT_STATUS}. Không qua bảng tra nào — sai
     * giá trị thì ra 0 dòng (đúng bản chất), chứ không âm thầm bỏ điều kiện.
     */
    public static Specification<WfDraft> hasDraftStatus(String draftStatus) {
        return (root, query, cb) -> {
            if (draftStatus == null || draftStatus.trim().isEmpty()) {
                return cb.conjunction();
            }
            return cb.equal(root.get("draftStatus"), draftStatus.trim().toUpperCase());
        };
    }

    /**
     * Sắp theo LẦN THAY ĐỔI GẦN NHẤT = {@code COALESCE(updatedAt, createdAt)}, khoá phụ {@code id}.
     *
     * <p>Không dùng {@code Sort.by("updatedAt")}: bản chưa sửa lần nào có {@code UPDATED_AT} NULL, mà Oracle
     * xếp NULL lên ĐẦU khi DESC ⇒ các bản chưa từng sửa đứng trên cùng theo thứ tự ngẫu nhiên, bản vừa sửa
     * bị đẩy xuống (DTNN_2026_PM, 06/10). Khoá phụ {@code id} để lật trang không trùng/mất dòng khi 2 bản
     * cùng thời điểm.
     *
     * <p>Chỉ gắn ORDER BY cho câu lấy dữ liệu, bỏ qua câu đếm của phân trang.
     */
    public static Specification<WfDraft> orderByLastChange(boolean desc) {
        return (root, query, cb) -> {
            if (query != null && !Long.class.equals(query.getResultType()) && !long.class.equals(query.getResultType())) {
                Expression<LocalDateTime> lastChange = cb.coalesce(root.get("updatedAt"), root.get("createdAt"));
                query.orderBy(desc ? cb.desc(lastChange) : cb.asc(lastChange),
                        desc ? cb.desc(root.get("id")) : cb.asc(root.get("id")));
            }
            return cb.conjunction();
        };
    }

    public static Specification<WfDraft> hasStatus(Integer status) {
        return (root, query, cb) -> {
            if (status == null) {
                return cb.conjunction();
            }
            return cb.equal(root.get("status"), status);
        };
    }
}
