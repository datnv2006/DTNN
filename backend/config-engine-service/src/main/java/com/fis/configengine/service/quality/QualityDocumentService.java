package com.fis.configengine.service.quality;

import com.business.common.service.support.DocExecutionConfig;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.dto.DocTypeConfigDto;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Business rules shared by the two quality forms, enabled exclusively by QUALITY_POLICY. */
@Service
@RequiredArgsConstructor
public class QualityDocumentService {
    private final ObjectMapper mapper;
    private final NamedParameterJdbcTemplate jdbc;
    private final QualityGoodsKinds goodsKinds;
    private final DocExecutionConfig executionConfig;
    /** DOC_EXECUTION_CONFIG: loại Biên bản nhập đủ kho mà Phiếu kiểm nghiệm lô gắn vào (một nguồn với inventory-service). */
    static final String FULL_STOCK_DOC_TYPES = "full-stock-doc-types";
    private static final String WAREHOUSE_ID = "WAREHOUSE_ID";
    private static final String STOREHOUSE_ID = "STOREHOUSE_ID";
    private static final String COMPARTMENT_ID = "COMPARTMENT_ID";
    private static final String LOT_ID = "LOT_ID";
    private static final String INSPECTION_KIND = "INSPECTION_KIND";
    private static final String QUALITY_LOCATION_ID = "QUALITY_LOCATION_ID";
    private static final String CRITERIA_SENSORY = "CRITERIA_SENSORY";
    private static final String CRITERIA_TECH = "CRITERIA_TECH";
    private static final String STANDARD = "STANDARD";
    private static final String CRITERIA_BASIS = "CRITERIA_BASIS";
    private static final String CRITERIA = "CRITERIA";
    private static final String QUALITY_CRITERIA_ID = "QUALITY_CRITERIA_ID";
    private static final String CRITERIA_VALUE = "CRITERIA_VALUE";
    private static final String CRITERIA_RESULT = "CRITERIA_RESULT";
    private static final String STORED_QTY = "STORED_QTY";
    private static final String GOODS_CATEGORY = "GOODS_CATEGORY";
    private static final String ATTACH_DOC = "ATTACH_DOC";
    private static final String ATTACH_DOC_NO = "ATTACH_DOC_NO";
    private static final String ATTACH_DOC_TYPE = "ATTACH_DOC_TYPE";
    /** Loại chứng từ: mã AP_DOMAIN DOCUMENT_TYPE (sheet 02/11: 0 Chứng thư giám định, 1 Giấy chứng nhận ATTP)
     *  + mã chữ của danh mục cũ ATTACH_DOC_TYPE cho bản ghi chưa chuyển. */
    private static final Set<String> CHUNG_THU_GD = Set.of("0", "CHUNG_THU_GD");
    private static final Set<String> GCN_ATTP = Set.of("1", "GCN_ATTP");
    private static final String QUALITY_HEAD = "QUALITY_HEAD";
    private static final String SITE_HEAD = "SITE_HEAD";
    private static final String DELIVERER = "DELIVERER";
    private static final String RECEIVER_REPS = "RECEIVER_REPS";
    private static final String WAREHOUSE_REPS = "WAREHOUSE_REPS";
    private static final String DELIVERER_REPS = "DELIVERER_REPS";
    private static final String MEMBER_NAME = "MEMBER_NAME";
    private static final String RESULT = "RESULT";
    private static final String PRINT_LABEL = "PRINT_LABEL";
    private static final String PRINT_VALUE = "PRINT_VALUE";
    private static final String PRINT_METHOD = "PRINT_METHOD";
    private static final String FAILED_TEXT = "Không đạt";
    private static final Pattern DIGITS = Pattern.compile("\\d+");
    /** Yêu cầu dạng "≤ 14" / "≥ 97,5" của chỉ tiêu chưa có luật (md 03: chưa có Kiểu dữ liệu ⇒ ≤/≥ số là Số). */
    private static final Pattern BOUND_REQUIREMENT = Pattern.compile("^\\s*(≤|<=|≥|>=)\\s*(-?\\d+(?:[.,]\\d+)?)\\s*$");
    private static final Pattern PACKAGE_PREFIX = Pattern.compile("(?iu)^Gói thầu số\\s*", Pattern.CANON_EQ);
    private static final Pattern SITE_PREFIX = Pattern.compile("(?iu)^Điểm (kho|dự trữ)\\s*", Pattern.CANON_EQ);
    private static final Pattern ADDRESS_HEAD = Pattern.compile("^.*(?:[,;]|\\s++[-–—]\\s++)\\s*+");
    private static final Pattern PROVINCE_PREFIX = Pattern.compile("(?iu)^(TP\\.?|Thành phố|Tỉnh)\\s*", Pattern.CANON_EQ);
    private static final List<String> LOCATIONS = List.of(WAREHOUSE_ID, STOREHOUSE_ID, COMPARTMENT_ID, LOT_ID);
    /** Ngăn is optional: some warehouses place lots directly under the building. */
    private static final List<String> REQUIRED_LOCATIONS = List.of(WAREHOUSE_ID, STOREHOUSE_ID, LOT_ID);
    private static final Map<String, String> LEVEL_KEYS = Map.of("SITE", WAREHOUSE_ID, "BUILDING", STOREHOUSE_ID,
            "COMPARTMENT", COMPARTMENT_ID, "LOT", LOT_ID);
    /** Đoạn EXISTS dựng sẵn cho từng khoá vị trí cố định — giá trị luôn đi qua bind :KEY. */
    private static final Map<String, String> LOCATION_EXISTS = LOCATIONS.stream().collect(Collectors.toUnmodifiableMap(k -> k,
            k -> " AND EXISTS (SELECT 1 FROM DOC_ATTR a WHERE a.DOC_HEADER_ID=h.DOC_HEADER_ID AND a.FIELD_KEY='" + k + "' AND a.VALUE=:" + k + ")"));

    public QualityDocumentPolicy policy(DocTypeConfigDto config) { return QualityDocumentPolicy.of(config, mapper); }

    /** Như {@link #policy(DocTypeConfigDto)} theo danh sách luật đã nạp (dựng form không cần cả cấu hình). */
    public QualityDocumentPolicy policy(java.util.List<com.fis.configengine.dto.DocFieldRuleConfigDto> rules) {
        return QualityDocumentPolicy.of(rules, mapper);
    }

    /** Loại chứng từ khai QUALITY_POLICY kind HANDOVER (Biên bản bàn giao hồ sơ) đang hiệu lực. */
    public List<String> handoverDocTypes() {
        return jdbc.getJdbcTemplate().queryForList("SELECT DISTINCT t.DOC_TYPE_CODE FROM DOC_FIELD_RULE r "
                + "JOIN DOC_TYPE_FIELD f ON f.DOC_TYPE_FIELD_ID = r.DOC_TYPE_FIELD_ID "
                + "JOIN DOC_TYPE t ON t.DOC_TYPE_ID = f.DOC_TYPE_ID "
                + "WHERE r.RULE_KIND = 'QUALITY_POLICY' AND r.STATUS = 1 AND f.STATUS = 1 AND t.STATUS = 1 "
                + "AND JSON_VALUE(r.RULE_PARAM, '$.kind') = 'HANDOVER'", String.class);
    }

    /** Only a matching completed lot intake may attach a lab form to an import execution. */
    public Optional<Long> carrierId(DocTypeConfigDto config, DocHeaderDto dto) {
        var p = policy(config);
        if (p == null || !p.lab() || dto.getAttrs() == null || !"1".equals(dto.getAttrs().get(INSPECTION_KIND)))
            return Optional.empty();
        List<String> fullStockTypes = executionConfig.list(FULL_STOCK_DOC_TYPES);
        if (fullStockTypes.isEmpty()) return Optional.empty();
        var a = dto.getAttrs();
        if (REQUIRED_LOCATIONS.stream().anyMatch(k -> value(a,k).isBlank()) || value(a,"LOT_FULL_DATE").isBlank()) return Optional.empty();
        LocalDate date;
        try { date=LocalDate.parse(value(a,"LOT_FULL_DATE").substring(0,10)); }
        catch (RuntimeException e) { return Optional.empty(); }
        var params = new HashMap<String,Object>(a);
        params.put("fullDate",java.sql.Date.valueOf(date));
        params.put("fullStockTypes",fullStockTypes);
        StringBuilder sql=new StringBuilder("SELECT h.DOC_HEADER_ID FROM DOC_HEADER h WHERE h.DOC_TYPE_CODE IN (:fullStockTypes) AND h.STATUS=1 "
                +"AND NVL(h.APPROVAL_STATUS,'-') NOT IN ('TuChoi','DaHuy') AND h.PROCESS_KEY IS NOT NULL AND TRUNC(h.END_DATE)=:fullDate ");
        for(String key:LOCATIONS) {
            if(!value(a,key).isBlank()) sql.append(LOCATION_EXISTS.get(key));
        }
        // An toàn: chỉ nối đoạn hằng LOCATION_EXISTS (khoá cố định từ LOCATIONS), mọi giá trị người dùng đi qua bind
        return jdbc.queryForList(sql.append(" ORDER BY h.DOC_HEADER_ID DESC").toString(),params,Long.class).stream().findFirst();
    }

    /** Derive values before validation, without trusting hidden client fields. */
    public void normalize(DocTypeConfigDto config, DocHeaderDto dto) {
        var policy = policy(config);
        if (policy == null) return;
        Map<String, String> attrs = new LinkedHashMap<>(dto.getAttrs() == null ? Map.of() : dto.getAttrs());
        var grids = copyGrids(dto.getGridAttrs());
        resolveLocationNode(attrs);
        if (policy.lab()) normalizeLab(attrs, grids);
        else normalizeHandover(attrs, grids);
        if (value(attrs, QUALITY_LOCATION_ID).isBlank()) deepestLocation(attrs).ifPresent(id -> attrs.put(QUALITY_LOCATION_ID, id));
        dto.setAttrs(attrs);
        dto.setGridAttrs(grids);
    }

    private void resolveLocationNode(Map<String, String> attrs) {
        String node = attrs.get(QUALITY_LOCATION_ID);
        if (node == null || node.isBlank()) return;
        if (!isDigits(node)) throw new ValidationException("Vị trí lưu kho không hợp lệ.");
        LOCATIONS.forEach(k -> attrs.put(k, ""));
        jdbc.query("SELECT WH_LEVEL, WAREHOUSE_ID FROM WAREHOUSE WHERE STATUS=1 "
                        + "START WITH WAREHOUSE_ID=:id CONNECT BY NOCYCLE PRIOR PARENT_ID=WAREHOUSE_ID",
                Map.of("id", Long.valueOf(node)), (org.springframework.jdbc.core.RowCallbackHandler) rs -> {
                    String key = LEVEL_KEYS.get(rs.getString("WH_LEVEL"));
                    if (key != null) attrs.put(key, rs.getString(WAREHOUSE_ID));
                });
    }

    private void normalizeLab(Map<String, String> attrs, Map<String, List<Map<String, String>>> grids) {
        for (String key : List.of(CRITERIA_SENSORY, CRITERIA_TECH))
            grids.computeIfPresent(key, (k, rows) -> rows.stream().filter(QualityDocumentService::enteredCriterion).toList());
        if (STANDARD.equals(attrs.get(CRITERIA_BASIS))) evaluateStandardCriteria(grids);
        summarize(attrs, grids);
        // PM-902: ngày lập phiếu do người dùng chọn, độc lập với ngày lấy mẫu.
        attrs.put("DOC_QTY", value(attrs, STORED_QTY));
        attrs.put("ACTUAL_QTY", value(attrs, STORED_QTY));
    }

    private void evaluateStandardCriteria(Map<String, List<Map<String, String>>> grids) {
        for (var row : grids.getOrDefault(CRITERIA,List.of())) {
            String id=value(row,QUALITY_CRITERIA_ID);
            if(!isDigits(id)) throw new ValidationException("Chỉ tiêu chất lượng không hợp lệ.");
            var rules=jdbc.queryForList("SELECT RULE_TYPE,RULE_MIN,RULE_MAX,RULE_BASE,RULE_TOL,RULE_VAL,REQUIREMENT FROM QUALITY_CRITERIA_ITEM WHERE ITEM_ID=:id",
                    Map.of("id",Long.valueOf(id)));
            if(rules.isEmpty()) throw new ValidationException("Chỉ tiêu chất lượng không còn tồn tại.");
            row.put(CRITERIA_RESULT,evaluateCriterion(rules.get(0),value(row,CRITERIA_VALUE)));
        }
    }

    private void normalizeHandover(Map<String, String> attrs, Map<String, List<Map<String, String>>> grids) {
        String goodsKind = goodsKinds.handoverGoodsKind(attrs);
        if (!goodsKind.isBlank()) attrs.put(GOODS_CATEGORY, goodsKind);
        grids.computeIfPresent(ATTACH_DOC,(k,rows)->rows.stream().filter(r->List.of(ATTACH_DOC_NO,"ATTACH_NOTE","ATTACH_DOC_ISSUE_DATE","ATTACH_FILE_NAME")
                .stream().anyMatch(key->!value(r,key).isBlank())).toList());
        attrs.put(INSPECTION_KIND, "0");
        attrs.put("CERTIFICATE_NUMBERS", numbers(grids.get(ATTACH_DOC), CHUNG_THU_GD));
        attrs.put("FOOD_CERTIFICATE_NUMBERS", numbers(grids.get(ATTACH_DOC), GCN_ATTP));
    }

    /** The tree value was not always stored: derive it from the deepest stored level so edit/view show the selection. */
    public void fillLocationNode(DocTypeConfigDto config, DocHeaderDto dto) {
        if (policy(config) == null || dto.getAttrs() == null || !value(dto.getAttrs(), QUALITY_LOCATION_ID).isBlank()) return;
        var attrs = new LinkedHashMap<>(dto.getAttrs());
        deepestLocation(attrs).ifPresent(id -> { attrs.put(QUALITY_LOCATION_ID, id); dto.setAttrs(attrs); });
    }

    private static Optional<String> deepestLocation(Map<String, String> attrs) {
        return QualityDocumentValues.locationNode(attrs);
    }

    public void validate(DocTypeConfigDto config, DocHeaderDto dto) {
        var policy = policy(config);
        if (policy == null) return;
        Map<String, String> attrs = dto.getAttrs() == null ? Map.of() : dto.getAttrs();
        if(policy.lab()) validateInspectionKind(attrs);
        for (String key : REQUIRED_LOCATIONS) {
            if (value(attrs, key).isBlank())
                throw new ValidationException("Vui lòng chọn vị trí lưu kho đến cấp Lô (thiếu " + config.fieldLabel(key) + ").");
        }
        if (!policy.lab()) {
            validateHandoverQuantities(config, attrs);
            validateAttachDocs(dto);
        }
    }

    private static void validateInspectionKind(Map<String, String> attrs) {
        if(!Set.of("1","2","3","4").contains(value(attrs,INSPECTION_KIND)))
            throw new ValidationException("Vui lòng chọn Loại kiểm tra hợp lệ cho Phiếu kiểm nghiệm chất lượng.");
        if("2".equals(attrs.get(INSPECTION_KIND)) && !Set.of("1","2","3","4").contains(value(attrs,"INSPECTION_PERIOD_NO")))
            throw new ValidationException("Vui lòng chọn Quý I, II, III hoặc IV.");
    }

    private static void validateHandoverQuantities(DocTypeConfigDto config, Map<String, String> attrs) {
        for(String key:List.of("BBBGHS_CERT_RECV_COPIES","BBBGHS_CERT_HANDOVER_COPIES","BBBGHS_SAMPLE_TEST_QTY",
                "BBBGHS_SAMPLE_KEEP_QTY","BBBGHS_SAMPLE_REF_QTY","BBBGHS_BAG_KTBQ_QTY","BBBGHS_BAG_SITE_QTY")) {
            if(!value(attrs,key).isBlank() && !isDigits(value(attrs,key)))
                throw new ValidationException(config.fieldLabel(key)+" chỉ được nhập số nguyên không âm.");
        }
    }

    private void validateAttachDocs(DocHeaderDto dto) {
        var grids = dto.getGridAttrs() == null ? Map.<String,List<Map<String,String>>>of() : dto.getGridAttrs();
        for (var row : grids.getOrDefault(ATTACH_DOC, List.of())) {
            String number = value(row, ATTACH_DOC_NO);
            String type = value(row, ATTACH_DOC_TYPE);
            if (!(CHUNG_THU_GD.contains(type) || GCN_ATTP.contains(type)) || number.isBlank()) continue;
            var matches = jdbc.queryForList("SELECT r.DOC_NO, w.NAME WAREHOUSE_NAME FROM DOC_REGISTER r "
                            + "LEFT JOIN WAREHOUSE w ON w.WAREHOUSE_ID=r.WAREHOUSE_ID "
                            + "WHERE r.STATUS=1 AND LOWER(TRIM(r.DOC_NO))=LOWER(:number)", Map.of("number", number));
            if (!matches.isEmpty()) throw new ValidationException("Số chứng từ \"" + number + "\" đã được cấp cho "
                    + Objects.toString(matches.get(0).get("WAREHOUSE_NAME"), "điểm kho")
                    + " (Quản lý chứng thư) — không thể thêm lại.");
        }
    }

    public void validateForSubmit(DocTypeConfigDto config, DocHeaderDto dto) {
        validate(config,dto);
        var p=policy(config);
        if(p==null || !p.lab() || !STANDARD.equals(value(dto.getAttrs(),CRITERIA_BASIS))) return;
        String set=value(dto.getAttrs(),"CRITERIA_SET_ID");
        if(!isDigits(set)) throw new ValidationException("Chưa có bộ chỉ tiêu chất lượng theo lô đã chọn.");
        var required=new HashSet<>(jdbc.queryForList("SELECT TO_CHAR(ITEM_ID) FROM QUALITY_CRITERIA_ITEM WHERE CRITERIA_SET_ID=:id",
                Map.of("id",Long.valueOf(set)),String.class));
        var rows=dto.getGridAttrs().getOrDefault(CRITERIA,List.of());
        var actual=new HashSet<String>();
        for(var row:rows) {
            if(!actual.add(value(row,QUALITY_CRITERIA_ID))) throw new ValidationException("Chỉ tiêu chất lượng bị trùng.");
            if(value(row,CRITERIA_VALUE).isBlank() || value(row,CRITERIA_RESULT).isBlank())
                throw new ValidationException("Vui lòng nhập đầy đủ Kết quả thực tế cho tất cả chỉ tiêu trước khi gửi duyệt.");
        }
        if(required.isEmpty() || !actual.equals(required)) throw new ValidationException("Danh sách chỉ tiêu không khớp bộ chỉ tiêu chất lượng đã chọn.");
    }

    public static String evaluateCriterion(Map<String,Object> stored,String value) {
        if(value.isBlank()) return "";
        Map<String,Object> rule=effectiveRule(stored);
        String type=Objects.toString(rule.get("RULE_TYPE"),"").toUpperCase(Locale.ROOT);
        // Textual requirements without numeric bounds are explicitly assessed as Đạt/Không đạt.
        if("ENUM".equals(type) || type.isBlank()) {
            String text=value.toLowerCase(Locale.ROOT).trim();
            if(Set.of("0","đạt","dat","pass").contains(text)) return "0";
            if(Set.of("1","không đạt","khong dat","fail").contains(text)) return "1";
            throw new ValidationException("Chỉ tiêu cảm quan phải chọn Đạt hoặc Không đạt.");
        }
        try {
            BigDecimal n=new BigDecimal(value.replace(',','.'));
            boolean pass=switch(type) {
                case "MIN" -> n.compareTo(decimal(rule,"RULE_MIN"))>=0;
                case "MAX" -> n.compareTo(decimal(rule,"RULE_MAX"))<=0;
                case "RANGE" -> n.compareTo(decimal(rule,"RULE_MIN"))>=0 && n.compareTo(decimal(rule,"RULE_MAX"))<=0;
                case "PM" -> n.subtract(decimal(rule,"RULE_BASE")).abs().compareTo(decimal(rule,"RULE_TOL"))<=0;
                case "EQ","EQUAL","VALUE" -> n.compareTo(decimal(rule,"RULE_VAL"))==0;
                default -> throw new ValidationException("Chỉ tiêu chưa có điều kiện đánh giá hợp lệ.");
            };
            return pass ? "0" : "1";
        } catch(NumberFormatException e) { throw new ValidationException("Kết quả thực tế phải là số hợp lệ."); }
    }
    /** Chưa khai RULE_TYPE (dữ liệu cũ / màn Yêu cầu chất lượng chỉ ghi chuỗi Yêu cầu): "≤ 14" → MAX 14, "≥ 97" → MIN 97. */
    static Map<String,Object> effectiveRule(Map<String,Object> rule) {
        if(!Objects.toString(rule.get("RULE_TYPE"),"").isBlank()) return rule;
        var m=BOUND_REQUIREMENT.matcher(Objects.toString(rule.get("REQUIREMENT"),""));
        if(!m.matches()) return rule;
        boolean max=m.group(1).equals("≤") || m.group(1).equals("<=");
        var inferred=new HashMap<>(rule);
        inferred.put("RULE_TYPE",max ? "MAX" : "MIN");
        inferred.put(max ? "RULE_MAX" : "RULE_MIN",new BigDecimal(m.group(2).replace(',','.')));
        return inferred;
    }
    private static BigDecimal decimal(Map<String,Object> rule,String key) {
        Object v=rule.get(key);
        if(v==null) throw new ValidationException("Chỉ tiêu chưa khai đủ điều kiện đánh giá.");
        return new BigDecimal(v.toString());
    }

    /** Selected internal representatives keep the same SQL source restrictions as the form. */
    public Map<String,String> chosenSigners(DocTypeConfigDto config, Map<String,List<Map<String,String>>> grids) {
        var p=policy(config);
        if(p==null || p.lab()) return Map.of();
        var result=new LinkedHashMap<String,String>();
        Map.of(RECEIVER_REPS,QUALITY_HEAD,WAREHOUSE_REPS,SITE_HEAD,DELIVERER_REPS,DELIVERER).forEach((grid,role)->{
            var selected=signerRow(grids.getOrDefault(grid,List.of()));
            String name=value(selected,MEMBER_NAME);
            if(name.isBlank()) return;
            var users=jdbc.queryForList("SELECT USERNAME FROM SYNC_USER WHERE STATUS=1 AND USERNAME=:name",Map.of("name",name),String.class);
            // An external supplier name is never treated as an authenticated system signer.
            if(users.size()==1) result.put(role,users.get(0));
        });
        return result;
    }

    /** Dòng được đánh dấu ký, không có thì lấy thành viên đầu tiên có tên. */
    private static Map<String,String> signerRow(List<Map<String,String>> rows) {
        return rows.stream().filter(r->"1".equals(r.get("IS_SIGNER")) && !value(r,MEMBER_NAME).isBlank()).findFirst()
                .orElseGet(()->rows.stream().filter(r->!value(r,MEMBER_NAME).isBlank()).findFirst().orElse(Map.of()));
    }

    public static boolean enteredCriterion(Map<String, String> row) {
        return List.of("CRITERIA_NAME", CRITERIA_VALUE, CRITERIA_RESULT).stream().anyMatch(k -> !value(row, k).isBlank());
    }

    public Map<String,String> exportAttrs(DocTypeConfigDto config, Map<String,String> source,
                                          Map<String,List<Map<String,String>>> grids) {
        var p=policy(config);
        if(p==null || p.lab()) return source;
        var a=new LinkedHashMap<>(source);
        String goodsKind = goodsKinds.handoverGoodsKind(a);
        if (!goodsKind.isBlank()) a.put(GOODS_CATEGORY, goodsKind);
        a.put("CERTIFICATE_NUMBERS",numbers(grids.get(ATTACH_DOC),CHUNG_THU_GD));
        a.put("FOOD_CERTIFICATE_NUMBERS",numbers(grids.get(ATTACH_DOC),GCN_ATTP));
        return a;
    }

    public static void summarize(Map<String, String> attrs, Map<String, List<Map<String, String>>> grids) {
        boolean standard = STANDARD.equals(attrs.get(CRITERIA_BASIS));
        List<Map<String,String>> rows = new ArrayList<>();
        for (String key : standard ? List.of(CRITERIA) : List.of(CRITERIA_SENSORY, CRITERIA_TECH))
            rows.addAll(grids.getOrDefault(key, List.of()).stream().filter(r -> standard || enteredCriterion(r)).toList());
        long done = rows.stream().filter(r -> Set.of("0", "1").contains(value(r, CRITERIA_RESULT))).count();
        long failed = rows.stream().filter(r -> "1".equals(r.get(CRITERIA_RESULT))).count();
        attrs.put("PKNCL_CRITERIA_TOTAL", String.valueOf(rows.size()));
        attrs.put("PKNCL_CRITERIA_DONE", String.valueOf(done));
        attrs.put("PKNCL_CRITERIA_FAILED", String.valueOf(failed));
        attrs.put("QUALITY_SUMMARY", "Tổng số chỉ tiêu: " + rows.size() + " · Đạt: " + (done-failed) + " · Không đạt: " + failed);
        String result;
        if (done == 0) result = "";
        else result = failed > 0 ? "1" : "0";
        attrs.put(RESULT, result);
        if (!"1".equals(attrs.get("CONCLUSION_MANUAL"))) attrs.put("CONCLUSION", result);
    }

    /** Supply derived template data for saved records and unsaved previews alike; never write during preview. */
    public void preparePrint(DocTypeConfigDto config, Map<String,String> attrs,
                             Map<String,Map<Integer,Map<String,String>>> gridMap, Map<String,String> signedNames) {
        var policy = policy(config);
        if (policy == null) return;
        var grids = new LinkedHashMap<String,List<Map<String,String>>>();
        gridMap.forEach((k,v) -> grids.put(k, new ArrayList<>(v.values())));
        if (policy.lab()) {
            summarize(attrs, grids);
            printLab(attrs, grids, gridMap);
        } else printHandover(attrs, grids, gridMap);
        Map<String,String> marks = policy.lab() ? Map.of("LAB_TECH","LAB_TECH", QUALITY_HEAD,QUALITY_HEAD, "BRANCH_LEADER","BRANCH_LEADER")
                : Map.of(DELIVERER,DELIVERER, SITE_HEAD,SITE_HEAD, QUALITY_HEAD,QUALITY_HEAD);
        marks.forEach((key, role) -> {
            String name = signedNames.get(role);
            if (name != null && !name.isBlank()) {
                attrs.put("PRINT_MARK_" + key, "✓ Đã ký số");
                attrs.put("PRINT_SIGN_" + key, name);
            }
        });
        fillWarehousePrint(attrs);
    }

    private void printHandover(Map<String,String> a, Map<String,List<Map<String,String>>> grids,
                               Map<String,Map<Integer,Map<String,String>>> output) {
        String category = value(a,GOODS_CATEGORY);
        a.put("PRINT_SAMPLE_NAME", goodsKinds.sampleName(category));
        a.put("PRINT_CERT_LABEL", goodsKinds.certLabel(category));
        a.put("PRINT_PACKAGE_NO", PACKAGE_PREFIX.matcher(value(a,"PACKAGE_NAME")).replaceFirst(""));
        a.put("PRINT_SAMPLE_KEEP_SUM", number(a,"BBBGHS_SAMPLE_TEST_QTY").add(number(a,"BBBGHS_SAMPLE_KEEP_QTY")).toPlainString());
        a.put("PRINT_RESULT_TEXT", resultText(a.get(RESULT)));
        a.put("PRINT_DOC_DATE",dateWords(value(a,"DOC_DATE")));
        a.put("PRINT_KEEP_SEAL_TEXT", seal(value(a,"BBBGHS_SAMPLE_KEEP_SEAL")));
        a.put("PRINT_HANDOVER_SEAL_TEXT", seal(value(a,"BBBGHS_SAMPLE_HANDOVER_SEAL")));
        a.put("PRINT_NOTE", value(a,"NOTE").isBlank() ? "" : "("+value(a,"NOTE")+")");
        Map<Integer,Map<String,String>> members = new LinkedHashMap<>();
        for (String key : List.of(RECEIVER_REPS,WAREHOUSE_REPS,DELIVERER_REPS)) {
            List<Map<String,String>> rows = grids.getOrDefault(key,List.of());
            String suffix = DELIVERER_REPS.equals(key) ? ", "+value(a,"SUPPLIER_NAME") : "";
            addMembers(members, rows, suffix);
            String role = switch(key) { case RECEIVER_REPS -> QUALITY_HEAD; case WAREHOUSE_REPS -> SITE_HEAD; default -> DELIVERER; };
            a.put("PRINT_SIGN_"+role,personName(value(signerRow(rows),MEMBER_NAME)));
        }
        // Chưa nhập thành phần (xem trước biên bản mới): in một dòng chấm chờ, không in ". : ;"
        if (members.isEmpty()) members.put(1, Map.of("PRINT_MEMBER_INDEX","1","PRINT_MEMBER_NAME","……","PRINT_MEMBER_POSITION","……"));
        output.put("PRINT_MEMBERS",members);
    }

    /** STT thành viên nối tiếp qua các lưới (= số dòng đã có + 1). */
    private void addMembers(Map<Integer,Map<String,String>> members, List<Map<String,String>> rows, String positionSuffix) {
        for (var row : rows) {
            String name = personName(value(row,MEMBER_NAME));
            if (name.isBlank()) continue;
            int index = members.size() + 1;
            members.put(index, Map.of("PRINT_MEMBER_INDEX",String.valueOf(index),"PRINT_MEMBER_NAME",name,
                    "PRINT_MEMBER_POSITION",value(row,"MEMBER_POSITION") + positionSuffix));
        }
    }

    private static String resultText(String result) {
        if ("0".equals(result)) return "đạt yêu cầu";
        if ("1".equals(result)) return "không đạt yêu cầu";
        return "……";
    }

    private void printLab(Map<String,String> a, Map<String,List<Map<String,String>>> grids,
                          Map<String,Map<Integer,Map<String,String>>> output) {
        String goods = value(a,GOODS_CATEGORY);
        // Ô Loại hàng ẩn ở Lương thực nên thường trống: suy từ Tên hàng ("Gạo tẻ" → Gạo), chỉ chưa xác định mới in GẠO (THÓC)
        if (goods.isBlank()) goods = goodsKinds.label(goodsKinds.handoverGoodsKind(a));
        if (goods.isBlank()) goods = goodsKinds.groupLabel(a.get("GOODS_GROUP"));
        a.put("PRINT_GOODS_NAME"," "+goods.toUpperCase(Locale.ROOT));
        a.put("PKNCL_PRINT_SUBTITLE",goods.toUpperCase(Locale.ROOT)+" DỰ TRỮ QUỐC GIA");
        // Nhãn "Số lượng <gạo|thóc|muối> bảo quản (kg)" theo cùng loại hàng của tiêu đề (DTNN_2026_PM-748)
        a.put("PRINT_QTY_GOODS",goods.toLowerCase(Locale.ROOT));
        a.put("PRINT_DOC_DATE",dateWords(value(a,"DOC_DATE")));
        if(!value(a,STORED_QTY).isBlank()) {
            var format=new java.text.DecimalFormat("#,##0.##",java.text.DecimalFormatSymbols.getInstance(Locale.forLanguageTag("vi-VN")));
            a.put("PRINT_STORED_QTY",format.format(number(a,STORED_QTY)));
        }
        Map<Integer,Map<String,String>> rows = new LinkedHashMap<>();
        boolean standard = STANDARD.equals(a.get(CRITERIA_BASIS));
        for (String key : standard ? List.of(CRITERIA) : List.of(CRITERIA_SENSORY,CRITERIA_TECH)) {
            for (var r : grids.getOrDefault(key,List.of()))
                criterionPrintRow(key, standard, r).ifPresent(row -> rows.put(rows.size()+1, row));
        }
        if (rows.isEmpty()) rows.put(1, Map.of(PRINT_LABEL,"Chưa có chỉ tiêu chất lượng.",PRINT_VALUE,"",PRINT_METHOD,""));
        String documents = dossierDocuments(grids);
        String safety = foodSafety(grids);
        rows.put(rows.size()+1,Map.of(PRINT_LABEL,"+ Chỉ tiêu an toàn thực phẩm:",PRINT_VALUE,safety,PRINT_METHOD,documents));
        output.put("PRINT_CRITERIA",rows);
    }

    private Optional<Map<String,String>> criterionPrintRow(String key, boolean standard, Map<String,String> r) {
        String name = standard ? criterionName(value(r,QUALITY_CRITERIA_ID)) : value(r,"CRITERIA_NAME");
        if (name.isBlank()) return Optional.empty();
        String result = value(r,CRITERIA_VALUE);
        boolean sensory = CRITERIA_SENSORY.equals(key) || (standard && value(r,"TEST_METHOD").equalsIgnoreCase("Cảm quan"));
        if (result.isBlank() || sensory && Set.of("0","Đạt","dat").contains(result)) result = value(r,"CRITERIA_REQUIREMENT");
        else if (sensory && Set.of("1",FAILED_TEXT,"khong dat").contains(result)) result = FAILED_TEXT;
        String method = value(r,"TEST_METHOD");
        if (method.isBlank() && sensory) method = "Cảm quan";
        return Optional.of(Map.of(PRINT_LABEL,"+ "+name+(value(r,"UOM").isBlank() ? "" : " ("+value(r,"UOM")+")")+":",
                PRINT_VALUE,result,PRINT_METHOD,method));
    }

    private String dossierDocuments(Map<String,List<Map<String,String>>> grids) {
        return grids.getOrDefault("DOSSIER_DOC",List.of()).stream().filter(r -> !value(r,ATTACH_DOC_NO).isBlank())
                .map(r -> documentType(value(r,ATTACH_DOC_TYPE))+" số: "+value(r,ATTACH_DOC_NO)+" ngày "+dateVi(value(r,"ATTACH_DOC_ISSUE_DATE"))+" của "+value(r,"ATTACH_DOC_ISSUER"))
                .reduce((x,y) -> x+"; "+y).orElse("");
    }

    private static String foodSafety(Map<String,List<Map<String,String>>> grids) {
        List<Map<String,String>> food = grids.getOrDefault(CRITERIA,List.of()).stream()
                .filter(r -> value(r,"CRITERIA_GROUP").toLowerCase(Locale.ROOT).contains("an toàn thực phẩm")).toList();
        if (food.stream().anyMatch(r -> "1".equals(r.get(CRITERIA_RESULT)))) return FAILED_TEXT;
        if (food.stream().anyMatch(r -> "0".equals(r.get(CRITERIA_RESULT)))) return "Đạt";
        return "";
    }

    private void fillWarehousePrint(Map<String,String> a) {
        for (var entry : Map.of(WAREHOUSE_ID,"SITE",STOREHOUSE_ID,"BUILDING",COMPARTMENT_ID,"COMPARTMENT",LOT_ID,"LOT").entrySet())
            fillWarehouseLevel(a, entry.getKey(), entry.getValue());
        a.put("PRINT_LOT_COMPARTMENT",value(a,"PRINT_LOT")+" - "+value(a,"PRINT_COMPARTMENT"));
    }

    private void fillWarehouseLevel(Map<String,String> a, String key, String level) {
        String id = value(a,key);
        if (!isDigits(id)) return;
        var ws = jdbc.queryForList("SELECT NAME,CODE,ADDRESS FROM WAREHOUSE WHERE WAREHOUSE_ID=:id",Map.of("id",Long.valueOf(id)));
        if (ws.isEmpty()) return;
        var w=ws.get(0);
        String name=Objects.toString(w.get("NAME"),"");
        if("SITE".equals(level)) name=SITE_PREFIX.matcher(name).replaceFirst("");
        a.put("PRINT_"+level,name);
        if ("SITE".equals(level)) {
            a.put("PRINT_SITE_CODE",Objects.toString(w.get("CODE"),""));
            String address=Objects.toString(w.get("ADDRESS"),"");
            a.put("PRINT_PLACE",provinceFromAddress(address));
            var branches=jdbc.queryForList("SELECT NAME,CODE FROM WAREHOUSE WHERE WH_LEVEL='BRANCH' "
                    +"START WITH WAREHOUSE_ID=:id CONNECT BY NOCYCLE PRIOR PARENT_ID=WAREHOUSE_ID",Map.of("id",Long.valueOf(id)));
            if(!branches.isEmpty()) a.put("PRINT_BRANCH",Objects.toString(branches.get(0).get("NAME"),""));
            var budgets=jdbc.queryForList("SELECT BUDGET_REL_CODE FROM SYNC_ORG_UNIT WHERE STATUS=1 AND WAREHOUSE_ID IN "
                    +"(SELECT WAREHOUSE_ID FROM WAREHOUSE WHERE WH_LEVEL='BRANCH' START WITH WAREHOUSE_ID=:id "
                    +"CONNECT BY NOCYCLE PRIOR PARENT_ID=WAREHOUSE_ID) AND BUDGET_REL_CODE IS NOT NULL ORDER BY ORG_UNIT_ID",
                    Map.of("id",Long.valueOf(id)),String.class);
            if(!budgets.isEmpty()) a.put("PRINT_BUDGET_CODE",budgets.get(0));
        }
    }
    private String personName(String username) {
        if(username.isBlank()) return "";
        var names=jdbc.queryForList("SELECT FULL_NAME FROM SYNC_USER WHERE USERNAME=:name",Map.of("name",username));
        return names.isEmpty() ? username : Objects.toString(names.get(0).get("FULL_NAME"),username);
    }
    private String criterionName(String id) {
        if(!isDigits(id))return "";
        var names=jdbc.queryForList("SELECT NAME FROM QUALITY_CRITERIA_ITEM WHERE ITEM_ID=:id",Map.of("id",Long.valueOf(id)));
        return names.isEmpty() ? "" : Objects.toString(names.get(0).get("NAME"),"");
    }
    private String documentType(String code) {
        var names=jdbc.queryForList("SELECT NAME FROM AP_DOMAIN WHERE TYPE IN ('DOCUMENT_TYPE','ATTACH_DOC_TYPE') AND CODE=:code"
                +" ORDER BY DECODE(TYPE,'DOCUMENT_TYPE',0,1)",Map.of("code",code));
        return names.isEmpty() ? code : Objects.toString(names.get(0).get("NAME"),code);
    }
    private static Map<String,List<Map<String,String>>> copyGrids(Map<String,List<Map<String,String>>> source) {
        var result=new LinkedHashMap<String,List<Map<String,String>>>();
        if(source!=null) source.forEach((k,rows) -> result.put(k,rows==null ? new ArrayList<>() : rows.stream().map(r -> new LinkedHashMap<>(r)).collect(java.util.stream.Collectors.toCollection(ArrayList::new))));
        return result;
    }
    private static String numbers(List<Map<String,String>> rows,Set<String> types) {
        return (rows==null ? List.<Map<String,String>>of() : rows).stream().filter(r -> types.contains(value(r,ATTACH_DOC_TYPE)))
                .map(r -> value(r,ATTACH_DOC_NO)).filter(v -> !v.isBlank()).distinct().reduce((x,y)->x+", "+y).orElse("");
    }
    private static boolean isDigits(String v) { return DIGITS.matcher(v).matches(); }
    private static String value(Map<String,String> a,String key) { return Objects.toString(a.get(key),"").trim(); }
    private static BigDecimal number(Map<String,String> a,String key) {
        try{return new BigDecimal(value(a,key).replace(',','.'));}catch(NumberFormatException e){return BigDecimal.ZERO;}
    }
    private static String seal(String v){return v.isBlank() ? "" : " ( Niêm phong kẹp chì "+v+" )";}
    static String provinceFromAddress(String address) {
        String tail = ADDRESS_HEAD.matcher(address).replaceFirst("");
        return PROVINCE_PREFIX.matcher(tail).replaceFirst("").trim();
    }
    private static String dateVi(String v){try{return LocalDate.parse(v.substring(0,10)).format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));}catch(Exception e){return v;}}
    private static String dateWords(String v){try{var d=LocalDate.parse(v.substring(0,10));return "ngày "+d.getDayOfMonth()+" tháng "+d.getMonthValue()+" năm "+d.getYear();}catch(Exception e){return "ngày … tháng … năm …";}}
}
