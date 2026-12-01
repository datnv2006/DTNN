package com.fis.configengine.specification;

import com.business.common.specification.UnaccentedLike;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Subquery;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.entity.DocAttr;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.entity.GoodsCategoryRef;
import com.fis.configengine.entity.SyncContractGoodsRef;
import com.fis.configengine.entity.SyncContractRef;
import com.fis.configengine.model.request.DocFieldFilter;
import com.fis.configengine.service.validation.CategoryCodesResolver;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Filter động cho Biên bản nhập/xuất hàng (BUSINESS_MINUTES).
 */
public final class DocHeaderSpecification {

    private static final String DOC_HEADER_ID = "docHeaderId";
    private static final String APPROVAL_STATUS = "approvalStatus";
    private static final String GOODS_CATEGORY_ID = "goodsCategoryId";
    private static final String CONTRACT_NO = "contractNo";
    private static final String ATTR_VALUE = "value";
    private static final String ATTR_FIELD_KEY = "fieldKey";
    private static final String CONTRACT_ID = "contractId";
    private static final String STATUS = "status";
    private static final String FIELD_CONTRACT_NO = "CONTRACT_NO";
    private static final String FIELD_GOODS_NAME = "GOODS_NAME";
    private static final String FIELD_GOODS_CATEGORY = "GOODS_CATEGORY";
    private static final String FIELD_INSPECTION_PERIOD_NO = "INSPECTION_PERIOD_NO";
    private static final String FIELD_INSPECTION_FROM_DATE = "INSPECTION_FROM_DATE";

    private DocHeaderSpecification() {
    }

    public static Specification<DocHeader> hasDirection(String direction) {
        return (root, query, cb) -> (direction == null || direction.isBlank())
                ? cb.conjunction()
                : cb.equal(root.get("direction"), direction);
    }

    /** Khoá duyệt theo lô của "Xuất danh sách": chỉ lấy các dòng có id nhỏ hơn dòng cuối của lô trước. */
    public static Specification<DocHeader> idLessThan(Long docHeaderId) {
        return (root, query, cb) -> cb.lessThan(root.get(DOC_HEADER_ID), docHeaderId);
    }

    public static Specification<DocHeader> hasDocNo(String docNo) {
        return (root, query, cb) -> (docNo == null || docNo.isBlank())
                ? cb.conjunction()
                : cb.like(cb.upper(root.get("docNo")), "%" + docNo.toUpperCase() + "%");
    }

    public static Specification<DocHeader> hasDocTypeCode(String docTypeCode) {
        return (root, query, cb) -> (docTypeCode == null || docTypeCode.isBlank())
                ? cb.conjunction()
                : cb.equal(root.get("docTypeCode"), docTypeCode);
    }

    public static Specification<DocHeader> hasPlanYear(Integer planYear) {
        return (root, query, cb) -> planYear == null
                ? cb.conjunction()
                : cb.equal(root.get("planYear"), planYear);
    }

    public static Specification<DocHeader> hasApprovalStatus(String approvalStatus) {
        return (root, query, cb) -> (approvalStatus == null || approvalStatus.isBlank())
                ? cb.conjunction()
                : cb.equal(root.get(APPROVAL_STATUS), approvalStatus);
    }

    public static Specification<DocHeader> hasOrgUnit(Long orgUnitId) {
        return (root, query, cb) -> (orgUnitId == null)
                ? cb.conjunction()
                : cb.equal(root.get("orgUnitId"), orgUnitId);
    }

    public static Specification<DocHeader> hasGoodsCategory(Long goodsCategoryId) {
        return (root, query, cb) -> goodsCategoryId == null
                ? cb.conjunction()
                : cb.equal(root.get(GOODS_CATEGORY_ID), goodsCategoryId);
    }

    /**
     * Chứng từ thuộc nhóm hàng {@code groupCode} (vd LT / MUOI). Hai nhánh, HOẶC với nhau:
     * <ol>
     *   <li><b>Có hợp đồng</b> — hợp đồng của chứng từ có ít nhất một dòng hàng thuộc loại hàng mang mã đó. DOC_HEADER
     *       không có cột hàng hóa, nên đi qua số hợp đồng: {@code CONTRACT_NO} của đầu chứng từ, thiếu thì lấy ô
     *       {@code CONTRACT_NO} ở DOC_ATTR.</li>
     *   <li><b>Không có hợp đồng</b> (vd Phiếu kiểm nghiệm chất lượng: Tên hàng tự điền theo hàng trong Lô) — theo dữ liệu
     *       đã lưu của chính chứng từ, xem {@link #hasOwnGoodsGroup}.</li>
     * </ol>
     * Chứng từ CÓ số hợp đồng chỉ đi nhánh 1: hợp đồng không ra nhóm này thì không thuộc nhóm, không "cứu" bằng nhánh 2.
     * Chứng từ không có hợp đồng và cũng không có dữ liệu hàng thì không thuộc nhóm nào.
     */
    public static Specification<DocHeader> hasGoodsGroup(String groupCode, List<String> ownGoodsWords) {
        return hasGoodsGroup(groupCode, groupCode == null || groupCode.isBlank()
                ? List.of() : CategoryCodesResolver.codesOfGroup(groupCode), ownGoodsWords);
    }

    /**
     * @param categoryCodes các {@code GOODS_CATEGORY.CATEGORY_CODE} thuộc nhóm {@code groupCode} (AP_DOMAIN
     *                      {@code {MENU}_CATEGORY_CODE}.VALUE); rỗng ⇒ chỉ chính {@code groupCode}
     * @param ownGoodsWords từ mở đầu Tên hàng (chữ thường, dạng NFC) của nhóm khi chứng từ không có hợp đồng — AP_DOMAIN
     *                      {@code GOODS_GROUP_NAME_WORDS}; rỗng ⇒ nhóm chỉ có nhánh theo hợp đồng
     */
    public static Specification<DocHeader> hasGoodsGroup(String groupCode, List<String> categoryCodes,
                                                         List<String> ownGoodsWords) {
        List<String> codes = codesOrGroup(groupCode, categoryCodes);
        return (root, query, cb) -> {
            if (groupCode == null || groupCode.isBlank()) {
                return cb.conjunction();
            }
            Predicate byContract = goodsGroupByContract(root, query, cb, codes);
            Predicate byOwnGoods = hasOwnGoodsGroup(root, query, cb, ownGoodsWords);
            return byOwnGoods == null ? byContract : cb.or(byContract, byOwnGoods);
        };
    }

    /** Danh sách mã loại hàng đã cho; rỗng thì chỉ chính mã nhóm (rỗng nếu không có nhóm). */
    private static List<String> codesOrGroup(String groupCode, List<String> categoryCodes) {
        if (categoryCodes != null && !categoryCodes.isEmpty()) {
            return categoryCodes;
        }
        return groupCode == null ? List.of() : List.of(groupCode.trim());
    }

    /**
     * Nhánh "không có hợp đồng" của {@link #hasGoodsGroup}; {@code null} khi nhóm không có từ khoá.
     *
     * <p>Không có hợp đồng = đầu chứng từ không có {@code CONTRACT_NO} VÀ DOC_ATTR không có ô {@code CONTRACT_NO} có giá
     * trị. Nhóm theo {@code GOODS_NAME} ở DOC_ATTR (bắt đầu bằng từ khoá của nhóm); không có Tên hàng thì theo
     * {@code GOODS_CATEGORY} ở DOC_ATTR (Gạo / Thóc / Muối, hoặc GAO / THOC / MUOI). Có Tên hàng thì Tên hàng thắng
     * Loại hàng để một chứng từ không thuộc hai nhóm.</p>
     *
     * <p>Oracle: giá trị DOC_ATTR là NVARCHAR2 nên so sánh trực tiếp với chữ nhập tay có thể lệch dạng Unicode
     * (NFC / NFD) — bọc {@code COMPOSE} rồi {@code LOWER} + {@code TRIM}, giống cách ô Loại hàng của biểu mẫu so.
     * Không trộn cột VARCHAR2 của DOC_HEADER vào cùng một hàm (ORA-12704, xem {@link #goodsGroupByContract}).</p>
     */
    private static Predicate hasOwnGoodsGroup(Root<DocHeader> root, CriteriaQuery<?> query, CriteriaBuilder cb,
                                              List<String> words) {
        if (words == null || words.isEmpty()) {
            return null;
        }
        Predicate noContract = cb.and(
                cb.isNull(root.get(CONTRACT_NO)),
                cb.not(attrExists(root, query, cb, FIELD_CONTRACT_NO, a -> cb.isNotNull(a.get(ATTR_VALUE)))));
        Predicate nameMatches = attrExists(root, query, cb, FIELD_GOODS_NAME, a -> {
            Expression<String> name = normalizedAttrText(cb, a);
            return cb.or(words.stream().map(word -> cb.like(name, word + "%")).toArray(Predicate[]::new));
        });
        Predicate hasName = attrExists(root, query, cb, FIELD_GOODS_NAME, a -> cb.isNotNull(a.get(ATTR_VALUE)));
        Predicate categoryMatches = attrExists(root, query, cb, FIELD_GOODS_CATEGORY,
                a -> normalizedAttrText(cb, a).in(words));
        return cb.and(noContract, cb.or(nameMatches, cb.and(cb.not(hasName), categoryMatches)));
    }

    /** Giá trị DOC_ATTR dạng so sánh được: {@code LOWER(TRIM(COMPOSE(value)))}. */
    private static Expression<String> normalizedAttrText(CriteriaBuilder cb, Root<DocAttr> attr) {
        return cb.lower(cb.trim(cb.function("COMPOSE", String.class, attr.<String>get(ATTR_VALUE))));
    }

    /** Nhánh "có hợp đồng" của {@link #hasGoodsGroup} — giữ nguyên cách tra cũ. */
    private static Predicate goodsGroupByContract(Root<DocHeader> root, CriteriaQuery<?> query, CriteriaBuilder cb,
                                                  List<String> categoryCodes) {
        Subquery<String> attrContractNo = query.subquery(String.class);
        Root<DocAttr> attr = attrContractNo.from(DocAttr.class);
        attrContractNo.select(cb.greatest(attr.<String>get(ATTR_VALUE))).where(
                cb.equal(attr.get(DOC_HEADER_ID), root.get(DOC_HEADER_ID)),
                cb.equal(attr.get(ATTR_FIELD_KEY), FIELD_CONTRACT_NO));

        Subquery<Long> sub = query.subquery(Long.class);
        Root<SyncContractRef> contract = sub.from(SyncContractRef.class);
        Root<SyncContractGoodsRef> line = sub.from(SyncContractGoodsRef.class);
        Root<GoodsCategoryRef> category = sub.from(GoodsCategoryRef.class);
        sub.select(contract.get(CONTRACT_ID)).where(
                cb.equal(line.get(CONTRACT_ID), contract.get(CONTRACT_ID)),
                cb.equal(category.get(GOODS_CATEGORY_ID), line.get(GOODS_CATEGORY_ID)),
                cb.equal(contract.get(STATUS), AppConstants.Status.ACTIVE_CODE),
                category.get("categoryCode").in(categoryCodes),
                // KHÔNG dùng coalesce/NVL(DOC_HEADER.CONTRACT_NO, DOC_ATTR.VALUE): cột đầu là VARCHAR2, VALUE là
                // NVARCHAR2 — Oracle báo ORA-12704 khi trộn 2 kiểu trong COALESCE. So sánh trần thì được.
                cb.or(
                        cb.equal(contract.get(CONTRACT_NO), root.get(CONTRACT_NO)),
                        cb.and(cb.isNull(root.get(CONTRACT_NO)),
                                cb.equal(contract.get(CONTRACT_NO), attrContractNo))));
        return cb.exists(sub);
    }

    /**
     * Giai đoạn 1/2 của Biên bản nghiệm thu chất lượng kho (mẫu CT29). ĐỔI NGHĨA 2026-09-13.
     *
     * <p>⚠ Chú thích cũ ghi cột này BẮT BUỘC dùng kèm {@code hasDocTypeCode} vì BB lấy mẫu và BB
     * bàn giao mẫu tồn tại ở CẢ trước và sau khi nhập kho với cùng {@code DOC_TYPE_CODE}. Điều đó
     * NAY KHÔNG CÒN ĐÚNG — cột đã đổi nghĩa. 2 cặp đó (và 2 cặp nữa) sẽ lẫn vào nhau cho tới khi
     * BA tách mã DOC_TYPE. Xem plans/reports/audit-260913-1209-*.md</p>
     */
    public static Specification<DocHeader> hasInspectionKind(String inspectionKind) {
        return (root, query, cb) -> (inspectionKind == null || inspectionKind.isBlank())
                ? cb.conjunction()
                : cb.equal(root.get("inspectionKind"), inspectionKind);
    }

    /**
     * Quý (Định kỳ) của chứng từ — ô {@code INSPECTION_PERIOD_NO} ở DOC_ATTR (lưu chuỗi "1".."4"; cột cùng tên ở
     * DOC_HEADER không được map). Bỏ trống = không lọc.
     */
    public static Specification<DocHeader> hasInspectionPeriodNo(String periodNo) {
        return hasAttrValue(FIELD_INSPECTION_PERIOD_NO, periodNo);
    }

    /**
     * Ngày kiểm tra (Đột xuất) của chứng từ — ô {@code INSPECTION_FROM_DATE} ở DOC_ATTR (lưu {@code yyyy-MM-dd}, cùng
     * dạng {@link #parseValue} dùng cho ô ngày). Bỏ trống = không lọc.
     */
    public static Specification<DocHeader> hasInspectionDate(String isoDate) {
        return hasAttrValue(FIELD_INSPECTION_FROM_DATE, isoDate);
    }

    /** Chứng từ có ô {@code fieldKey} ở DOC_ATTR đúng bằng {@code value}; {@code value} trống = không lọc. */
    private static Specification<DocHeader> hasAttrValue(String fieldKey, String value) {
        return (root, query, cb) -> isBlank(value)
                ? cb.conjunction()
                : attrExists(root, query, cb, fieldKey, a -> cb.equal(a.get(ATTR_VALUE), value.trim()));
    }

    /**
     * Loại các chứng từ đang ở một trong các trạng thái duyệt đã cho (vd {@code DaHuy} — màn Kiểm tra chất lượng không
     * hiện bản Đã hủy). Chứng từ chưa có trạng thái (NULL) vẫn giữ. Danh sách trống/null = không loại gì.
     */
    public static Specification<DocHeader> excludesApprovalStatuses(List<String> statuses) {
        return (root, query, cb) -> {
            List<String> excluded = statuses == null ? List.of()
                    : statuses.stream().filter(s -> !isBlank(s)).map(String::trim).distinct().toList();
            if (excluded.isEmpty()) {
                return cb.conjunction();
            }
            return cb.or(cb.isNull(root.get(APPROVAL_STATUS)), cb.not(root.get(APPROVAL_STATUS).in(excluded)));
        };
    }


    /** Tìm nhanh: số biên bản · số công văn · số hợp đồng. */
    public static Specification<DocHeader> keywordLike(String keyword) {
        return (root, query, cb) -> {
            if (keyword == null || keyword.isBlank()) {
                return cb.conjunction();
            }
            String like = "%" + keyword.trim().toUpperCase() + "%";
            return cb.or(
                    cb.like(cb.upper(root.get("docNo")), like),
                    cb.like(cb.upper(root.get("dispatchNo")), like),
                    cb.like(cb.upper(root.get(CONTRACT_NO)), like));
        };
    }

    public static Specification<DocHeader> hasMethod(String method) {
        return (root, query, cb) -> (method == null || method.isBlank())
                ? cb.conjunction()
                : cb.equal(root.get("method"), method);
    }

    /** Chứng từ của một quy trình — PROCESS_KEY ghim lúc tạo theo tổ hợp menu × loại hàng × hình thức. */
    public static Specification<DocHeader> hasProcessKey(String processKey) {
        return (root, query, cb) -> (processKey == null || processKey.isBlank())
                ? cb.conjunction()
                : cb.equal(root.get("processKey"), processKey.trim());
    }

    /** Bỏ bản đã xoá mềm (STATUS=0); NULL coi như còn hiệu lực. */
    public static Specification<DocHeader> isActive() {
        return (root, query, cb) -> cb.or(cb.isNull(root.get(STATUS)),
                cb.notEqual(root.get(STATUS), AppConstants.Status.INACTIVE_CODE));
    }

    /**
     * Trường tìm kiếm đã tra cấu hình. {@code headerProperty} khác null = cột DOC_HEADER (kiểu
     * {@code headerType}); null = giá trị ở DOC_ATTR theo {@code fieldKey}, kiểu theo {@code dataType}.
     */
    public record SearchField(String fieldKey, String headerProperty, Class<?> headerType, String dataType, String op) {
    }

    /** Tìm nhanh theo cấu hình IN_QUICK_SEARCH; chưa cấu hình cột nào thì dùng bộ cột mặc định. */
    public static Specification<DocHeader> quickSearch(String keyword, List<SearchField> fields) {
        return quickSearch(keyword, fields, Map.of());
    }

    /**
     * Như {@link #quickSearch(String, List)}, thêm các khoá lưu ID (Điểm kho · Ngăn · Lô…): {@code idMatches} là
     * khoá → các ID đã tra ngược từ tên khớp từ khoá; bản ghi khớp khi giá trị khoá nằm trong tập ID đó.
     */
    public static Specification<DocHeader> quickSearch(String keyword, List<SearchField> fields,
                                                       Map<String, List<String>> idMatches) {
        if ((fields == null || fields.isEmpty()) && (idMatches == null || idMatches.isEmpty())) {
            return keywordLike(keyword);
        }
        return (root, query, cb) -> quickSearchPredicate(root, query, cb, keyword, fields, idMatches);
    }

    private static Predicate quickSearchPredicate(Root<DocHeader> root, CriteriaQuery<?> query, CriteriaBuilder cb,
                                                  String keyword, List<SearchField> fields,
                                                  Map<String, List<String>> idMatches) {
        if (keyword == null || keyword.isBlank()) {
            return cb.conjunction();
        }
        List<Predicate> ors = new ArrayList<>();
        if (idMatches != null) {
            idMatches.forEach((fieldKey, ids) -> {
                if (!ids.isEmpty()) {
                    ors.add(attrExists(root, query, cb, fieldKey, a -> a.<String>get(ATTR_VALUE).in(ids)));
                }
            });
        }
        for (SearchField field : fields == null ? List.<SearchField>of() : fields) {
            if (field.headerProperty() != null) {
                ors.add(UnaccentedLike.like(cb, root.get(field.headerProperty()).as(String.class), keyword));
            } else {
                ors.add(attrExists(root, query, cb, field.fieldKey(), a -> unaccentedAttrLike(cb, a, keyword)));
            }
        }
        return cb.or(ors.toArray(Predicate[]::new));
    }

    /** Một ô lọc nâng cao; toán tử theo cấu hình (EQ mặc định). */
    public static Specification<DocHeader> fieldFilter(SearchField field, DocFieldFilter filter) {
        return fieldFilter(field, filter, false);
    }

    /**
     * Như {@link #fieldFilter(SearchField, DocFieldFilter)}; {@code reconcile} = Biên bản đối chiếu các chỉ tiêu chất lượng
     * (md 08): ô ngày của cột ngày-giờ (Ngày lập = CREATED_AT) lọc theo cả ngày — mốc "Đến" gồm bản lập trong
     * chính ngày đó. Chứng từ khác giữ cách lọc cũ.
     */
    public static Specification<DocHeader> fieldFilter(SearchField field, DocFieldFilter filter, boolean reconcile) {
        return (root, query, cb) -> {
            if (field.headerProperty() != null) {
                return compare(cb, root.get(field.headerProperty()), field, filter, reconcile);
            }
            if (FILTER_OP_LIKE.equalsIgnoreCase(field.op())) {
                return isBlank(filter.getValue()) ? cb.conjunction()
                        : attrExists(root, query, cb, field.fieldKey(), a -> unaccentedAttrLike(cb, a, filter.getValue()));
            }
            return attrExists(root, query, cb, field.fieldKey(), a -> compare(cb, attrValue(cb, a, field), field, filter, reconcile));
        };
    }

    /**
     * Ép giá trị người dùng nhập sang kiểu của trường. Ném {@link RuntimeException} khi sai định
     * dạng — service kiểm trước bằng hàm này để trả 400 thay vì lỗi lúc dựng câu truy vấn.
     */
    public static Object parseValue(SearchField field, String raw) {
        String v = raw.trim();
        if (field.headerProperty() != null) {
            Class<?> type = field.headerType();
            if (Integer.class.equals(type)) return Integer.valueOf(v);
            if (Long.class.equals(type)) return Long.valueOf(v);
            if (BigDecimal.class.equals(type)) return new BigDecimal(v);
            if (LocalDate.class.equals(type)) return LocalDate.parse(v);
            if (LocalDateTime.class.equals(type)) return LocalDate.parse(v).atStartOfDay();
            return v;
        }
        if (AppConstants.FieldDataType.NUMBER.equals(field.dataType())) return new BigDecimal(v);
        if (AppConstants.FieldDataType.DATE.equals(field.dataType())) return LocalDate.parse(v).toString();
        return v;
    }

    /**
     * Cận trên của ô lọc "đến ngày" trên trường ngày lưu ở DOC_ATTR: giá trị có thể kèm giờ ({@code yyyy-MM-ddTHH:mm}, vd Thời
     * gian giao nhận hàng) nên cận là hết ngày — chuỗi {@code 2026-10-05T14:30} mới không bị loại khi lọc đến 2026-10-05.
     * Giá trị chỉ có ngày vẫn nhỏ hơn cận cùng ngày nên kết quả không đổi với trường ngày thường.
     */
    static String endOfDayBound(String day) {
        return LocalDate.parse(day.trim()).atTime(23, 59, 59).toString();
    }

    private static Predicate attrExists(Root<DocHeader> root, CriteriaQuery<?> query, CriteriaBuilder cb,
                                        String fieldKey, java.util.function.Function<Root<DocAttr>, Predicate> condition) {
        Subquery<Long> sub = query.subquery(Long.class);
        Root<DocAttr> a = sub.from(DocAttr.class);
        sub.select(a.get("docAttrId")).where(
                cb.equal(a.get(DOC_HEADER_ID), root.get(DOC_HEADER_ID)),
                cb.equal(a.get(ATTR_FIELD_KEY), fieldKey),
                condition.apply(a));
        return cb.exists(sub);
    }

    /** Trường số trong DOC_ATTR: TO_NUMBER bọc trong CASE theo FIELD_KEY để Oracle không ép giá trị của trường khác. */
    private static Expression<?> attrValue(CriteriaBuilder cb, Root<DocAttr> a, SearchField field) {
        if (AppConstants.FieldDataType.NUMBER.equals(field.dataType())) {
            return cb.<BigDecimal>selectCase()
                    .when(cb.equal(a.get(ATTR_FIELD_KEY), field.fieldKey()),
                            cb.function("TO_NUMBER", BigDecimal.class, a.get(ATTR_VALUE)))
                    .otherwise(cb.nullLiteral(BigDecimal.class));
        }
        return a.get(ATTR_VALUE);
    }

    /**
     * LIKE bỏ dấu trên giá trị DOC_ATTR: COMPOSE trước để dạng NFD (dấu tách rời) cũng được TRANSLATE.
     * Chỉ chạy trong EXISTS đã khoá theo DOC_HEADER_ID + FIELD_KEY nên không quét cả bảng DOC_ATTR.
     */
    private static Predicate unaccentedAttrLike(CriteriaBuilder cb, Root<DocAttr> a, String raw) {
        return UnaccentedLike.like(cb, cb.function("COMPOSE", String.class, a.<String>get(ATTR_VALUE)), raw);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Predicate compare(CriteriaBuilder cb, Expression expr, SearchField field, DocFieldFilter filter,
                                     boolean reconcile) {
        String op = field.op() == null ? FILTER_OP_EQ : field.op().toUpperCase();
        // md 08: cột ngày-giờ lọc theo ngày [ngày 00:00, ngày kế tiếp 00:00) — riêng Biên bản đối chiếu các chỉ tiêu chất lượng
        boolean byDay = reconcile && field.headerProperty() != null && LocalDateTime.class.equals(field.headerType());
        return switch (op) {
            case FILTER_OP_LIKE -> isBlank(filter.getValue())
                    ? cb.conjunction()
                    : UnaccentedLike.like(cb, expr.as(String.class), filter.getValue());
            case FILTER_OP_IN -> inValues(cb, expr, field, filter);
            case FILTER_OP_BETWEEN -> between(cb, expr, field, filter, byDay);
            default -> equalTo(cb, expr, field, filter.getValue(), byDay);
        };
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Predicate inValues(CriteriaBuilder cb, Expression expr, SearchField field, DocFieldFilter filter) {
        if (filter.getValues() == null || filter.getValues().isEmpty()) return cb.conjunction();
        return expr.in(filter.getValues().stream().filter(v -> !isBlank(v)).map(v -> parseValue(field, v)).toList());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Predicate between(CriteriaBuilder cb, Expression expr, SearchField field, DocFieldFilter filter,
                                     boolean byDay) {
        List<Predicate> range = new ArrayList<>();
        if (!isBlank(filter.getFrom())) {
            range.add(cb.greaterThanOrEqualTo(expr, (Comparable) parseValue(field, filter.getFrom())));
        }
        if (!isBlank(filter.getTo())) {
            range.add(upTo(cb, expr, field, filter.getTo(), byDay));
        }
        return range.isEmpty() ? cb.conjunction() : cb.and(range.toArray(Predicate[]::new));
    }

    /** Cận trên "đến": lọc theo ngày ⇒ trước 00:00 ngày kế tiếp; ngày ở DOC_ATTR ⇒ hết ngày; còn lại ⇒ không vượt giá trị nhập. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Predicate upTo(CriteriaBuilder cb, Expression expr, SearchField field, String to, boolean byDay) {
        if (byDay) {
            return cb.lessThan(expr, nextDayStart(to));
        }
        Comparable upper = AppConstants.FieldDataType.DATE.equals(field.dataType()) && field.headerProperty() == null
                ? endOfDayBound(to)
                : (Comparable) parseValue(field, to);
        return cb.lessThanOrEqualTo(expr, upper);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Predicate equalTo(CriteriaBuilder cb, Expression expr, SearchField field, String value, boolean byDay) {
        if (isBlank(value)) return cb.conjunction();
        if (byDay) {
            return cb.and(cb.greaterThanOrEqualTo(expr, (Comparable) parseValue(field, value)),
                    cb.lessThan(expr, nextDayStart(value)));
        }
        return cb.equal(expr, parseValue(field, value));
    }

    /** 00:00 của ngày sau ngày {@code yyyy-MM-dd} — cận trên (không lấy) khi lọc cột ngày-giờ theo ngày. */
    private static LocalDateTime nextDayStart(String raw) {
        return LocalDate.parse(raw.trim()).plusDays(1).atStartOfDay();
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static final String FILTER_OP_EQ = "EQ";
    private static final String FILTER_OP_LIKE = "LIKE";
    private static final String FILTER_OP_IN = "IN";
    private static final String FILTER_OP_BETWEEN = "BETWEEN";
}
