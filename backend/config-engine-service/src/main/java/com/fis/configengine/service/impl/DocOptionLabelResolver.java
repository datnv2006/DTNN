package com.fis.configengine.service.impl;

import com.fis.configengine.dto.DocFieldOptionDto;
import com.fis.configengine.entity.DocFieldKey;
import com.fis.configengine.entity.DocType;
import com.fis.configengine.entity.DocTypeField;
import com.fis.configengine.repository.DocFieldKeyRepository;
import com.fis.configengine.repository.DocTypeFieldRepository;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.configengine.service.DocFieldOptionService;
import com.fis.datapermission.context.DataScopeContext;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/**
 * Đổi giá trị của ô chọn (mã / ID lưu ở {@code DOC_ATTR}) thành nhãn để in ra mẫu — vd kho {@code 1} → "Kho Hà Nội",
 * kết quả {@code 1} → "Không đạt" — cho các dòng {@code DOC_TEMPLATE_FIELD.TRANSFORM = OPTION_LABEL}.
 *
 * <p>Nguồn tra theo cấu hình của khoá, giống ô chọn trên form: {@code DOC_TYPE_FIELD.SOURCE_KIND/REF} của chính
 * loại chứng từ, rơi về {@code DOC_FIELD_KEY}. {@code SQL}/{@code API} tra qua {@link DocFieldOptionService}
 * (cùng câu SELECT với form, tham số {@code :ten} lấy từ chính chứng từ nên ô phụ thuộc như Ngăn kho theo Nhà kho vẫn
 * ra đúng). {@code AP_DOMAIN} tra bảng {@code AP_DOMAIN(TYPE=SOURCE_REF, CODE=giá trị)}.</p>
 *
 * <p>An toàn khi hỏng: không tra được (nguồn lỗi, không có nhãn, loại nguồn khác) thì in giá trị gốc chứ không làm hỏng
 * cả văn bản. Tra bỏ qua phân quyền dữ liệu của người đang xem — người đã mở được chứng từ phải thấy đủ tên trên bản in,
 * không bị thay bằng mã chỉ vì kho đó ngoài phạm vi quyền của họ.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DocOptionLabelResolver {

    private static final String CATEGORY_CODES =
            com.fis.configengine.service.validation.DocFieldExpressionEvaluator.CATEGORY_CODES.toUpperCase(Locale.ROOT);
    private static final String CATEGORY_CODE =
            com.fis.configengine.service.validation.DocFieldExpressionEvaluator.CATEGORY_CODE.toUpperCase(Locale.ROOT);
    private static final String MENU_CODE = "MENU_CODE";
    /** Số lô song song tối đa cho mỗi nguồn khi tra trước (bằng cỡ pool dùng chung của {@code RequestScopedParallel}). */
    private static final int PREFETCH_SLICES = 6;
    private static final int PREFETCH_MIN_SLICE = 8;

    private static final String SOURCE_KIND_AP_DOMAIN = "AP_DOMAIN";
    private static final String VALUE_SEPARATOR = ",";
    private static final String LABEL_JOINER = ", ";
    /** Ô chọn trên form: giá trị lưu là mã/ID, người xem cần tên. */
    private static final Set<String> CHOICE_WIDGETS = Set.of("SELECT", "TREESELECT", "MULTISELECT", "MULTITREESELECT", "RADIO");

    private final DocTypeRepository docTypeRepository;
    private final DocTypeFieldRepository docTypeFieldRepository;
    private final DocFieldKeyRepository docFieldKeyRepository;
    private final DocFieldOptionService docFieldOptionService;

    @PersistenceContext
    private EntityManager entityManager;

    /** Một lượt in của một loại chứng từ: nạp cấu hình trường một lần, nhớ danh sách chọn đã tra. */
    public Session open(String docTypeCode) {
        return new Session(docTypeCode);
    }

    /** Bảng {@code mã → tên} của một nhóm {@code AP_DOMAIN.TYPE}; tách ra để test không cần CSDL. */
    protected Map<String, String> loadApDomain(String type) {
        Map<String, String> result = new HashMap<>();
        List<?> rows = entityManager
                .createNativeQuery("SELECT CODE, NAME FROM AP_DOMAIN WHERE TYPE = :type AND (STATUS IS NULL OR STATUS = 1)")
                .setParameter("type", type)
                .getResultList();
        for (Object row : rows) {
            Object[] cols = (Object[]) row;
            if (cols[0] != null && cols[1] != null) {
                result.put(cols[0].toString().trim(), cols[1].toString());
            }
        }
        return result;
    }

    public final class Session {
        private final String docTypeCode;
        private List<DocTypeField> fields;
        /** Cache cả kết quả "không có khoá" (Optional.empty) để không truy vấn lặp cho khoá chỉ có trên form. */
        private final Map<String, Optional<DocFieldKey>> keyInfos = new HashMap<>();
        private final Map<String, Map<String, String>> lookups = new HashMap<>();

        private Session(String docTypeCode) {
            this.docTypeCode = docTypeCode;
        }

        /**
         * @param gridKey khác rỗng khi giá trị nằm ở một cột của lưới
         * @param params  giá trị các trường của chứng từ (và của dòng lưới) — bind cho tham số {@code :ten} của câu SQL
         * @return nhãn; nhiều giá trị cách nhau dấu phẩy ({@code 168,86}) thì nối nhãn bằng ", ". Không tra được thì
         *         trả lại {@code rawValue} nguyên vẹn
         */
        public String label(String fieldKey, String gridKey, String rawValue, Map<String, String> params) {
            if (rawValue == null || rawValue.isBlank() || fieldKey == null || fieldKey.isBlank()) {
                return rawValue;
            }
            try {
                Map<String, String> valueToLabel = lookup(fieldKey, gridKey, params);
                String label = valueToLabel.isEmpty() ? rawValue : translate(rawValue, valueToLabel);
                return label.equals(rawValue) ? apDomainFallback(fieldKey, rawValue) : label;
            } catch (RuntimeException e) {
                log.warn("Không tra được nhãn của trường {} (loại {}): {} — in giá trị gốc", fieldKey, docTypeCode, e.getMessage());
                return rawValue;
            }
        }

        /**
         * Nhãn cho ô của màn danh sách: chỉ tra cột ô chọn (widget chọn, hoặc khoá lưu ID {@code *_ID}) hoặc ô chữ có khoá chung là bảng
         * tra mã đơn giản (vd Cấp thực hiện = mã {@code ORG_LEVEL}) — cột chữ / số / ngày khác trả nguyên giá trị, không chạy nguồn.
         * Tham số của câu SQL chỉ lấy các ô cha ({@code DEPENDS_ON}) thay vì cả chứng từ, để các dòng cùng ô cha dùng chung một lần tra.
         */
        public String listLabel(String fieldKey, String rawValue, Map<String, String> attrs) {
            if (rawValue == null || rawValue.isBlank() || fieldKey == null || fieldKey.isBlank()) {
                return rawValue;
            }
            DocTypeField field = findField(fieldKey, null);
            if (isChoice(fieldKey, field)) {
                return label(fieldKey, null, rawValue, parentParams(field, attrs));
            }
            return isCodeLookupKey(findKeyInfo(fieldKey)) ? keyLabel(fieldKey, rawValue) : rawValue;
        }

        /**
         * Giá trị không có trong lựa chọn hiện tại của ô (vd nguồn SQL chỉ đưa lựa chọn hợp lệ theo ngữ cảnh, phiếu cũ đã
         * lưu giá trị khác) ⇒ tra danh mục của khoá chung nếu khoá khai {@code AP_DOMAIN}. Không có ⇒ giá trị gốc như cũ.
         */
        private String apDomainFallback(String fieldKey, String rawValue) {
            DocFieldKey keyInfo = findKeyInfo(fieldKey);
            if (keyInfo == null || !SOURCE_KIND_AP_DOMAIN.equalsIgnoreCase(keyInfo.getSourceKind())
                    || keyInfo.getSourceRef() == null || keyInfo.getSourceRef().isBlank()) {
                return rawValue;
            }
            Map<String, String> byCode = lookups.computeIfAbsent("AP_DOMAIN|" + keyInfo.getSourceRef(),
                    k -> loadApDomain(keyInfo.getSourceRef().trim()));
            return byCode.isEmpty() ? rawValue : translate(rawValue, byCode);
        }

        private boolean isChoice(String fieldKey, DocTypeField field) {
            String widget = field == null || field.getWidget() == null ? "" : field.getWidget().trim().toUpperCase(Locale.ROOT);
            return CHOICE_WIDGETS.contains(widget) || fieldKey.trim().toUpperCase(Locale.ROOT).endsWith("_ID");
        }

        private Map<String, String> parentParams(DocTypeField field, Map<String, String> attrs) {
            if (field == null || field.getDependsOn() == null || field.getDependsOn().isBlank() || attrs == null) {
                return Map.of();
            }
            Map<String, String> params = new HashMap<>();
            for (String part : field.getDependsOn().split(VALUE_SEPARATOR)) {
                String key = part.trim().replace("?", "");
                String value = key.isEmpty() ? null : attrs.get(key);
                if (value != null) {
                    params.put(key, value);
                }
            }
            return params;
        }

        /** Khoá chung ({@code DOC_FIELD_KEY}) là bảng tra mã → tên đơn giản: {@code AP_DOMAIN}, hoặc SQL không có tham số {@code :ten}. */
        private boolean isCodeLookupKey(DocFieldKey keyInfo) {
            if (keyInfo == null || keyInfo.getSourceKind() == null || keyInfo.getSourceRef() == null) {
                return false;
            }
            String kind = keyInfo.getSourceKind();
            return SOURCE_KIND_AP_DOMAIN.equalsIgnoreCase(kind)
                    || ("SQL".equalsIgnoreCase(kind) && !keyInfo.getSourceRef().contains(":"));
        }

        private String keyLabel(String fieldKey, String rawValue) {
            try {
                DocFieldKey keyInfo = findKeyInfo(fieldKey);
                Map<String, String> valueToLabel = lookups.computeIfAbsent("KEY|" + fieldKey.trim().toUpperCase(Locale.ROOT), k ->
                        SOURCE_KIND_AP_DOMAIN.equalsIgnoreCase(keyInfo.getSourceKind())
                                ? loadApDomain(keyInfo.getSourceRef().trim())
                                : toValueLabelMap(DataScopeContext.runUnscoped(
                                        () -> docFieldOptionService.getOptionsForLabel(null, keyInfo, fieldKey, Map.of()))));
                return valueToLabel.isEmpty() ? rawValue : translate(rawValue, valueToLabel);
            } catch (RuntimeException e) {
                log.warn("Không tra được nhãn của khoá {} (loại {}): {} — in giá trị gốc", fieldKey, docTypeCode, e.getMessage());
                return rawValue;
            }
        }

        /**
         * Tra trước SONG SONG ({@link com.fis.configengine.service.RequestScopedParallel}) nhãn cột danh sách của cả trang:
         * mỗi (khoá, tham số ô cha) khác nhau chạy nguồn một lần — đúng các lần tra mà {@link #listLabel} sẽ làm tuần tự từng ô
         * (cùng khoá đệm, cùng tham số). Lần tra lỗi thì bỏ qua ở đây — {@link #listLabel} tra lại và xử lý lỗi như cũ.
         */
        public void prefetchListLabels(Collection<String> keys, Collection<Map<String, String>> attrsRows) {
            Map<String, Plan> tasks = new java.util.LinkedHashMap<>();
            for (String key : keys) {
                if (key == null || key.isBlank()) {
                    continue;
                }
                DocTypeField field = findField(key, null);
                if (isChoice(key, field)) {
                    collectListPlans(tasks, key, field, attrsRows);
                }
            }
            prefetch(tasks);
        }

        private void collectListPlans(Map<String, Plan> tasks, String key, DocTypeField field,
                                      Collection<Map<String, String>> attrsRows) {
            for (Map<String, String> attrs : attrsRows) {
                String raw = rawOf(attrs, key);
                if (raw == null || raw.isBlank()) {
                    continue;
                }
                addIfParallel(tasks, plan(key, null, parentParams(field, attrs)));
            }
        }

        private static String rawOf(Map<String, String> attrs, String key) {
            return attrs == null ? null : attrs.get(key);
        }

        private void addIfParallel(Map<String, Plan> tasks, Plan plan) {
            if (plan != null && plan.parallel() && !lookups.containsKey(plan.key())) {
                tasks.putIfAbsent(plan.key(), plan);
            }
        }

        /**
         * Như {@link #prefetchListLabels} cho {@link #label} với tham số = cả thuộc tính của dòng (xuất Excel): mỗi (khoá, tham
         * số câu nguồn dùng) khác nhau tra song song một lần trước khi ghi ô.
         */
        public void prefetchLabels(Collection<String> keys, Collection<Map<String, String>> attrsRows) {
            Map<String, Plan> tasks = new java.util.LinkedHashMap<>();
            for (String key : keys) {
                if (key == null || key.isBlank()) {
                    continue;
                }
                for (Map<String, String> attrs : attrsRows) {
                    String raw = rawOf(attrs, key);
                    if (raw == null || raw.isBlank()) {
                        continue;
                    }
                    Plan plan;
                    try {
                        plan = plan(key, null, attrs);
                    } catch (RuntimeException e) {
                        plan = null; // label() tra lại và xử lý lỗi như cũ
                    }
                    addIfParallel(tasks, plan);
                }
            }
            prefetch(tasks);
        }

        /**
         * Chạy trước các lần tra: lần tra cùng nguồn SQL (cùng trường, cùng câu) gom thành LÔ — mỗi lô một transaction đọc
         * ({@link DocFieldOptionService#getOptionsForLabelBatch}), các lô chạy song song; trước đây mỗi bộ tham số (vd mỗi số
         * QĐ căn cứ của một dòng xuất) một transaction. Kết quả từng khoá như {@link Plan#load()}; lần tra lỗi thì bỏ qua
         * (tra lại riêng ở {@link #label} / {@link #listLabel}, xử lý lỗi như cũ).
         */
        private void prefetch(Map<String, Plan> plans) {
            Map<String, List<Plan>> groups = new java.util.LinkedHashMap<>();
            plans.values().forEach(plan -> groups.computeIfAbsent(plan.group(), g -> new java.util.ArrayList<>()).add(plan));
            Map<String, java.util.function.Supplier<Map<String, Map<String, String>>>> tasks = new java.util.LinkedHashMap<>();
            groups.forEach((group, members) -> {
                if (group == null) {
                    members.forEach(plan -> tasks.put(plan.key(), () -> Map.of(plan.key(), plan.load().get())));
                    return;
                }
                // Lô đủ lớn mới đáng tách: tối thiểu PREFETCH_MIN_SLICE bộ / lô, tối đa PREFETCH_SLICES lô song song
                int size = Math.max(PREFETCH_MIN_SLICE, (members.size() + PREFETCH_SLICES - 1) / PREFETCH_SLICES);
                for (int start = 0; start < members.size(); start += size) {
                    List<Plan> slice = members.subList(start, Math.min(start + size, members.size()));
                    tasks.put(group + "#" + start, () -> loadSlice(slice));
                }
            });
            com.fis.configengine.service.RequestScopedParallel.run(tasks, (k, e) -> null).forEach((k, v) -> {
                if (v != null) {
                    v.forEach(lookups::putIfAbsent);
                }
            });
        }

        /** Một lô cùng nguồn SQL: một transaction cho mọi bộ tham số; bộ lỗi không có trong kết quả. */
        private Map<String, Map<String, String>> loadSlice(List<Plan> slice) {
            Plan first = slice.get(0);
            List<Map<String, String>> params = slice.stream().map(Plan::params).toList();
            Map<Map<String, String>, List<DocFieldOptionDto>> loaded = DataScopeContext.runUnscoped(
                    () -> docFieldOptionService.getOptionsForLabelBatch(first.field(), first.keyInfo(), first.fieldKey(),
                            params));
            Map<String, Map<String, String>> out = new HashMap<>();
            for (Plan plan : slice) {
                List<DocFieldOptionDto> options = loaded.get(plan.params());
                if (options != null) {
                    out.put(plan.key(), toValueLabelMap(options));
                }
            }
            return out;
        }

        private Map<String, String> lookup(String fieldKey, String gridKey, Map<String, String> params) {
            Plan plan = plan(fieldKey, gridKey, params);
            return plan == null ? Map.of() : lookups.computeIfAbsent(plan.key(), k -> plan.load().get());
        }

        /**
         * Khoá đệm + cách nạp bảng giá trị → nhãn của một lần tra; null = không có nguồn. {@code group} khác null khi là
         * nguồn SQL tra được theo lô (cùng trường, lưới, câu) — kèm trường / khoá / tham số đã lọc để chạy lô.
         */
        private record Plan(String key, java.util.function.Supplier<Map<String, String>> load, boolean parallel,
                            String group, DocTypeField field, DocFieldKey keyInfo, String fieldKey,
                            Map<String, String> params) {
            Plan(String key, java.util.function.Supplier<Map<String, String>> load, boolean parallel) {
                this(key, load, parallel, null, null, null, null, null);
            }
        }

        private Plan plan(String fieldKey, String gridKey, Map<String, String> params) {
            DocTypeField field = findField(fieldKey, gridKey);
            DocFieldKey keyInfo = findKeyInfo(fieldKey);
            String kind = firstNonBlank(field == null ? null : field.getSourceKind(), keyInfo == null ? null : keyInfo.getSourceKind());
            String ref = firstNonBlank(field == null ? null : field.getSourceRef(), keyInfo == null ? null : keyInfo.getSourceRef());
            if (kind == null) {
                return null;
            }

            if (SOURCE_KIND_AP_DOMAIN.equalsIgnoreCase(kind)) {
                return ref == null ? null : new Plan("AP_DOMAIN|" + ref, () -> loadApDomain(ref.trim()), false);
            }

            // SQL / API: cùng (trường, lưới, tham số) chỉ chạy nguồn một lần — vd nhiều dòng lưới cùng một ô cha.
            // Nguồn SQL chỉ bind các tham số :ten có trong câu (+ CATEGORY_CODE/MENU_CODE khi câu dùng CATEGORY_CODES) ⇒ khoá
            // đệm chỉ gồm các tham số đó: xuất Excel truyền CẢ thuộc tính của dòng, trước đây mỗi dòng một lần chạy nguồn.
            Map<String, String> safeParams = "SQL".equalsIgnoreCase(kind) ? boundParams(ref, params) : orEmpty(params);
            String cacheKey = fieldKey.trim().toUpperCase(Locale.ROOT) + "|" + (gridKey == null ? "" : gridKey.trim().toUpperCase(Locale.ROOT))
                    + "|" + new TreeMap<>(safeParams);
            String gridPart = gridKey == null ? "" : gridKey.trim().toUpperCase(Locale.ROOT);
            String group = "SQL".equalsIgnoreCase(kind) ? fieldKey.trim().toUpperCase(Locale.ROOT) + "|" + gridPart + "|" + ref : null;
            return new Plan(cacheKey, () -> toValueLabelMap(DataScopeContext.runUnscoped(
                    () -> docFieldOptionService.getOptionsForLabel(field, keyInfo, fieldKey, safeParams))), true,
                    group, field, keyInfo, fieldKey, safeParams);
        }

        private static Map<String, String> orEmpty(Map<String, String> params) {
            return params == null ? Map.of() : params;
        }

        /** Tham số mà câu SQL nguồn thật sự dùng (so tên không phân biệt hoa thường) — cùng giá trị bind như truyền đủ. */
        private Map<String, String> boundParams(String sql, Map<String, String> params) {
            if (params == null || params.isEmpty() || sql == null) {
                return Map.of();
            }
            Set<String> names = new java.util.HashSet<>();
            DocFieldOptionService.namedParams(sql).forEach(n -> names.add(n.toUpperCase(Locale.ROOT)));
            if (names.contains(CATEGORY_CODES)) {
                names.add(CATEGORY_CODE);
                names.add(MENU_CODE);
            }
            Map<String, String> used = new HashMap<>();
            params.forEach((k, v) -> {
                if (k != null && names.contains(k.toUpperCase(Locale.ROOT))) {
                    used.put(k, v);
                }
            });
            return used;
        }

        private Map<String, String> toValueLabelMap(List<DocFieldOptionDto> options) {
            Map<String, String> map = new HashMap<>();
            for (DocFieldOptionDto option : options) {
                if (option.getValue() != null && option.getLabel() != null) {
                    map.putIfAbsent(option.getValue().trim(), option.getLabel());
                }
            }
            return map;
        }

        private DocTypeField findField(String fieldKey, String gridKey) {
            if (fields == null) {
                fields = docTypeRepository.findByCodeIgnoreCase(docTypeCode == null ? "" : docTypeCode.trim())
                        .map(DocType::getDocTypeId)
                        .map(docTypeFieldRepository::findByDocTypeId)
                        .orElse(List.of());
            }
            String grid = gridKey == null || gridKey.isBlank() ? null : gridKey.trim();
            Optional<DocTypeField> exact = fields.stream()
                    .filter(f -> f.getStatus() == null || f.getStatus() == 1)
                    .filter(f -> f.getFieldKey() != null && f.getFieldKey().equalsIgnoreCase(fieldKey.trim()))
                    .filter(f -> grid == null ? f.getGridKey() == null : grid.equalsIgnoreCase(f.getGridKey()))
                    .findFirst();
            return exact.orElse(null);
        }

        private DocFieldKey findKeyInfo(String fieldKey) {
            String key = fieldKey.trim();
            return keyInfos.computeIfAbsent(key.toUpperCase(Locale.ROOT),
                    k -> docFieldKeyRepository.findByFieldKeyIn(Set.of(key)).stream().findFirst()).orElse(null);
        }
    }

    /**
     * Khớp nguyên chuỗi trước (giá trị có thể chứa dấu phẩy); không khớp thì tách theo dấu phẩy, từng phần tra nhãn
     * riêng, phần không có nhãn giữ nguyên. Không phần nào có nhãn thì trả nguyên chuỗi gốc.
     */
    static String translate(String rawValue, Map<String, String> valueToLabel) {
        String whole = valueToLabel.get(rawValue.trim());
        if (whole != null) {
            return whole;
        }
        String[] parts = rawValue.split(VALUE_SEPARATOR);
        if (parts.length < 2) {
            return rawValue;
        }
        boolean anyLabelled = false;
        StringBuilder out = new StringBuilder();
        for (String part : parts) {
            String token = part.trim();
            String label = valueToLabel.get(token);
            anyLabelled |= label != null;
            if (!token.isEmpty()) {
                if (!out.isEmpty()) {
                    out.append(LABEL_JOINER);
                }
                out.append(label != null ? label : token);
            }
        }
        return anyLabelled ? out.toString() : rawValue;
    }

    private static String firstNonBlank(String first, String second) {
        if (first != null && !first.isBlank()) {
            return first;
        }
        return second != null && !second.isBlank() ? second : null;
    }
}
