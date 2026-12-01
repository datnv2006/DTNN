package com.fis.report.specification;

import com.fis.report.constants.ReportQualityConstants;
import com.fis.report.entity.ReportInstance;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.time.Month;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Điều kiện lọc bản báo cáo đã lập cho màn Báo cáo chất lượng (đơn vị, kỳ, năm, trạng thái, Đợt nhập).
 *
 * <p>DÙNG CHUNG cho mọi báo cáo chất lượng (gạo nhập kho, thóc nhập kho…), không riêng báo cáo nào.</p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ReportQualitySpecification {

    /** Oracle giới hạn 1.000 giá trị trong một mệnh đề {@code IN}. */
    private static final int ORACLE_IN_LIMIT = 1000;

    /** Chỉ lấy bản của một định nghĩa báo cáo; {@code null} thì không lọc. */
    public static Specification<ReportInstance> hasReportConfigId(Long reportConfigId) {
        return (root, query, cb) -> reportConfigId == null
                ? cb.conjunction()
                : cb.equal(root.get("reportConfigId"), reportConfigId);
    }

    /**
     * Chỉ lấy bản do các đơn vị trong danh sách lập; danh sách dài hơn 1.000 được chia thành nhiều mệnh đề
     * {@code IN} nối bằng OR. Danh sách rỗng thì không lọc — bên gọi phải tự trả kết quả rỗng trước.
     */
    public static Specification<ReportInstance> hasOrgIdIn(Collection<Long> orgIds) {
        return (root, query, cb) -> {
            if (orgIds == null || orgIds.isEmpty()) {
                return cb.conjunction();
            }
            List<Long> values = new ArrayList<>(orgIds);
            List<jakarta.persistence.criteria.Predicate> batches = new ArrayList<>();
            for (int start = 0; start < values.size(); start += ORACLE_IN_LIMIT) {
                int end = Math.min(start + ORACLE_IN_LIMIT, values.size());
                batches.add(root.get("orgId").in(values.subList(start, end)));
            }
            return batches.size() == 1
                    ? batches.getFirst()
                    : cb.or(batches.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
    }

    /** Chỉ lấy bản của một năm ({@code TIME} = ngày 01/01 của năm đó); {@code null} thì không lọc. */
    public static Specification<ReportInstance> hasYear(Integer year) {
        return (root, query, cb) -> year == null
                ? cb.conjunction()
                : cb.equal(root.get("time"), LocalDate.of(year, Month.JANUARY, 1));
    }

    /** Chỉ lấy bản ở một trạng thái; trống thì không lọc. */
    public static Specification<ReportInstance> hasApprovalStatus(String status) {
        return (root, query, cb) -> status == null || status.isBlank()
                ? cb.conjunction()
                : cb.equal(root.get("approvalStatus"), status.trim());
    }

    /** Chỉ lấy bản của một loại kỳ báo cáo (vd {@code N} = Năm); trống thì không lọc. */
    public static Specification<ReportInstance> hasPeriodType(String periodType) {
        return (root, query, cb) -> periodType == null || periodType.isBlank()
                ? cb.conjunction()
                : cb.equal(root.get("periodType"), periodType.trim());
    }

    /** Chỉ lấy bản ở một trong các trạng thái; danh sách trống thì không lọc. */
    public static Specification<ReportInstance> hasApprovalStatusIn(Collection<String> statuses) {
        return (root, query, cb) -> statuses == null || statuses.isEmpty()
                ? cb.conjunction()
                : root.get("approvalStatus").in(statuses);
    }

    /**
     * Chỉ lấy bản lập cho một Đợt nhập; {@code null} (Tất cả) thì không lọc. Đợt nằm trong {@code PARAM_JSON}
     * (khóa {@code DOT_NHAP}) vì bảng không có cột riêng; {@code JSON_VALUE} trả chuỗi nên so với chuỗi.
     */
    public static Specification<ReportInstance> hasBatch(String batch) {
        return (root, query, cb) -> {
            if (batch == null) {
                return cb.conjunction();
            }
            var storedBatch = cb.function("JSON_VALUE", String.class,
                    root.get("paramJson"), cb.literal("$." + ReportQualityConstants.Parameter.BATCH));
            return cb.equal(storedBatch, String.valueOf(batch));
        };
    }
}
