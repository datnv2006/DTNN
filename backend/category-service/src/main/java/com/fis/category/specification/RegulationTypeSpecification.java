package com.fis.category.specification;

import com.business.common.specification.UnaccentedLike;
import com.business.common.util.VietnameseText;
import com.fis.category.entity.RegulationType;
import com.fis.category.enums.StandardType;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.text.Normalizer;

public class RegulationTypeSpecification {

    private RegulationTypeSpecification() {
        // Utility class
    }

    /** Ký tự escape dùng cho mệnh đề LIKE SQL */
    private static final char ESCAPE_CHAR = '\\';

    /**
     * Thoát (escape) các ký tự đại diện của SQL LIKE: '\', '%', '_'.
     * Phải escape '\' trước để tránh double-escape.
     */
    private static String escapeLike(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        return text.replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }

    /**
     * Chuẩn hoá từ khoá:
     * 1. Bỏ khoảng trắng 2 đầu và chuẩn hóa Unicode về NFC.
     * 2. Bỏ dấu tiếng Việt và viết hoa bằng VietnameseText.chuanHoa().
     * 3. Escape các ký tự đặc biệt của SQL LIKE (\, %, _).
     * 4. Thay các khoảng trắng liên tiếp bằng % để so khớp linh hoạt giữa các từ (chống lệch 1 hay nhiều space / non-breaking space).
     */
    private static String pattern(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return "%";
        }
        String nfc = Normalizer.normalize(raw.trim(), Normalizer.Form.NFC).replace('\u00A0', ' ');
        String unaccented = VietnameseText.chuanHoa(nfc);
        if (unaccented == null || unaccented.isEmpty()) {
            return "%";
        }
        String escaped = escapeLike(unaccented);
        String flexibleSpaces = escaped.replaceAll("\\s+", "%");
        return "%" + flexibleSpaces + "%";
    }

    /**
     * Dựng Predicate LIKE không phân biệt dấu tiếng Việt và có escape ký tự đại diện (%, _, \).
     */
    private static Predicate like(CriteriaBuilder cb, Expression<?> column, String raw) {
        return cb.like(UnaccentedLike.normalizedColumn(cb, column), pattern(raw), ESCAPE_CHAR);
    }

    /**
     * Filter theo standardType (enum field)
     * Nếu standardType null/empty hoặc không hợp lệ → bỏ qua điều kiện (return conjunction)
     */
    public static Specification<RegulationType> hasStandardType(String standardType){
        return (root, query, criteriaBuilder) -> {
            if(standardType == null || standardType.trim().isEmpty()){
                return criteriaBuilder.conjunction();
            }

            String normalized = standardType.trim();
            StandardType type = null;
            
            for(StandardType st : StandardType.values()){
                if(st.name().equalsIgnoreCase(normalized) || st.getLabel().equalsIgnoreCase(normalized)){
                    type = st;
                    break;
                }
            }

            if (type == null) {
                return criteriaBuilder.conjunction();
            }

            return criteriaBuilder.equal(root.get("standardType"), type);
        };
    }

    /**
     * Filter theo issuerCode (String field, không phải enum)
     * So sánh exact match với giá trị String trong DB
     */
    public static Specification<RegulationType> hasIssuerCode(String issuerCode){
        return(root,query,criteriaBuilder) -> {
            if(issuerCode == null || issuerCode.trim().isEmpty()){
                return criteriaBuilder.conjunction();
            }

            // issuerCode là String field, so sánh trực tiếp
            return criteriaBuilder.equal(root.get("issuerCode"), issuerCode.trim());
        };
    }

    public static Specification<RegulationType> hasStatus(Integer status) {
        return (root, query, cb) -> {
            if (status == null) {
                return cb.conjunction();
            }
            return cb.equal(root.get("status"), status);
        };
    }

    /**
     * Tìm nhanh theo từ khóa (Mã tài liệu hoặc Tên văn bản) không phân biệt hoa thường và dấu tiếng Việt,
     * tự động chuẩn hóa Unicode và escape các ký tự đại diện SQL LIKE (%, _, \).
     */
    public static Specification<RegulationType> hasKeyword(String keyword) {
        return (root, query, cb) -> {
            if (UnaccentedLike.isBlank(keyword)) {
                return cb.conjunction();
            }
            return cb.or(
                    like(cb, root.get("docCode"), keyword),
                    like(cb, root.get("docName"), keyword)
            );
        };
    }
}
