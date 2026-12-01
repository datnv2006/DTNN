package com.fis.configengine.service;

import com.fis.configengine.dto.DocFieldOptionBatchResultDto;
import com.fis.configengine.dto.DocFieldOptionDto;
import com.fis.configengine.entity.DocFieldKey;
import com.fis.configengine.entity.DocType;
import com.fis.configengine.entity.DocTypeField;
import com.fis.configengine.model.request.DocFieldOptionBatchRequest;
import com.fis.configengine.repository.DocFieldKeyRepository;
import com.fis.configengine.repository.DocTypeFieldRepository;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.configengine.service.validation.CategoryCodesResolver;
import com.fis.configengine.service.validation.DocFieldExpressionEvaluator;
import com.fis.core.helper.MessageHelper;
import com.fis.datapermission.context.DataScopeContext;
import com.fis.core.util.CoreUtils;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import jakarta.persistence.Tuple;
import jakarta.persistence.TupleElement;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lấy danh sách lựa chọn cho ô chọn có nguồn {@code SQL} hoặc {@code API} (tu-dien-truong.md §4.3), hoặc
 * {@code SIGNER} (cán bộ giữ vai ký theo kho — {@link #SIGNER_SQL}).
 * Nguồn {@code API} được giao cho {@link DocFieldApiOptionLoader}; phần còn lại của mô tả này nói về {@code SQL}.
 *
 * <p>Client chỉ gửi mã chứng từ + khoá trường; câu SELECT luôn đọc từ cấu hình trong DB
 * ({@code DOC_TYPE_FIELD.SOURCE_REF}, rơi về {@code DOC_FIELD_KEY.SOURCE_REF}), KHÔNG nhận SQL từ
 * client. Câu SQL chạy qua {@link EntityManager} của service này nên
 * {@code DataPermissionStatementInspector} vẫn chèn điều kiện quyền dữ liệu.
 *
 * <p>Luật câu SQL: chỉ SELECT, không dấu {@code ;}, tối đa 2000 byte, không từ khoá ghi/DDL,
 * không {@code --} hay {@code /*}, không gói {@code DBMS_}/{@code UTL_}. Cột trả về đặt bí danh
 * {@code VALUE} và {@code LABEL} (thiếu bí danh thì lấy cột 1 và 2). Tham số {@code :ten} được bind
 * từ {@code params}; thiếu thì bind null. Riêng {@code :CURRENT_USERNAME} luôn là người đang gọi API
 * ({@link UserDirectory}), không nhận giá trị client gửi.
 * từ {@code params}; thiếu thì bind null. Riêng {@code :CURRENT_USERNAME} là tham số hệ thống: BE tự gán tên
 * đăng nhập của phiên, bỏ qua giá trị client gửi (vd ô Chi cục "theo phân quyền tài khoản đăng nhập").
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocFieldOptionService {

    private static final String MSG_SQL_FAILED = "docFieldOption.sql.failed";
    static final String SOURCE_KIND_SQL = "SQL";
    static final String SOURCE_KIND_API = "API";
    static final String SOURCE_KIND_SIGNER = "SIGNER";
    private static final int MAX_SQL_BYTES = 2000;
    /** {@code SOURCE_REF} của nguồn SIGNER: mọi vai ký (vd bảng Thành phần chọn người tự do). */
    static final String SIGNER_ANY_ROLE = "*";
    /**
     * Cán bộ giữ vai ký ở cấp GẦN NHẤT (theo từng vai) khi leo cây kho từ kho đang chọn — cùng luật "thuộc kho" của
     * {@code WfSignerRepository} (category-service): {@code SYNC_USER.WAREHOUSE_ID}, không có thì theo đơn vị công
     * tác nối với cây kho (phòng/ban thuộc đơn vị cha gần nhất có nối).
     */
    private static final String SIGNER_SQL = """
            SELECT USERNAME AS VALUE, FULL_NAME AS LABEL FROM (
              SELECT u.USERNAME, NVL(u.FULL_NAME, u.USERNAME) FULL_NAME,
                     DENSE_RANK() OVER (PARTITION BY p.SIGN_ROLE ORDER BY a.DEPTH) RK
                FROM (SELECT WAREHOUSE_ID, LEVEL DEPTH FROM WAREHOUSE
                       START WITH WAREHOUSE_ID = :warehouseId
                     CONNECT BY NOCYCLE PRIOR PARENT_ID = WAREHOUSE_ID) a
                JOIN SYNC_USER u ON u.STATUS = 1
                LEFT JOIN (SELECT o.ORG_UNIT_ID, CONNECT_BY_ROOT o.WAREHOUSE_ID ROOT_WAREHOUSE_ID
                             FROM SYNC_ORG_UNIT o
                            START WITH o.WAREHOUSE_ID IS NOT NULL
                          CONNECT BY NOCYCLE PRIOR o.ORG_UNIT_ID = o.PARENT_ID AND o.WAREHOUSE_ID IS NULL) ow
                  ON ow.ORG_UNIT_ID = u.ORG_UNIT_ID
                JOIN SYNC_POSITION p ON p.POSITION_ID = u.POSITION_ID AND p.STATUS = 1 AND p.SIGN_ROLE IS NOT NULL
                 AND (:signRole = '*' OR p.SIGN_ROLE = :signRole)
               WHERE NVL(u.WAREHOUSE_ID, ow.ROOT_WAREHOUSE_ID) = a.WAREHOUSE_ID)
             WHERE RK = 1
             ORDER BY LABEL
            """;
    /** Số dòng tối đa một danh sách chọn — danh sách đủ số này có thể đã bị cắt. */
    public static final int MAX_ROWS = 500;
    /** Trần riêng cho widget cây (TREESELECT / MULTITREESELECT): cây kho/tổ chức dài hơn danh sách phẳng nhiều. */
    public static final int TREE_MAX_ROWS = 5000;
    static final int MAX_BATCH_ITEMS = 100;
    /** Tham số hệ thống trong câu SQL nguồn: tên đăng nhập của phiên, KHÔNG nhận từ client. */
    static final String CURRENT_USERNAME = "CURRENT_USERNAME";

    private static final Pattern STARTS_WITH_SELECT = Pattern.compile("^SELECT\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern FORBIDDEN_KEYWORD = Pattern.compile(
            "\\b(INSERT|UPDATE|DELETE|MERGE|DROP|ALTER|TRUNCATE|CREATE|GRANT|REVOKE|EXEC|EXECUTE|CALL"
                    + "|COMMIT|ROLLBACK|BEGIN|DECLARE|LOCK|INTO)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern FORBIDDEN_MARKER = Pattern.compile("DBMS_|UTL_|--|/\\*", Pattern.CASE_INSENSITIVE);
    // Possessive (++ / *+) để không backtrack theo từng ký tự — dạng thường gây StackOverflowError với chuỗi dài
    private static final Pattern STRING_LITERAL = Pattern.compile("'(?:[^']++|'')*+'");
    private static final Pattern NAMED_PARAM = Pattern.compile("(?<![:\\w]):([A-Za-z_]\\w*)");
    /** Nguồn có cột SELECTABLE (ô chọn dạng cây chỉ cho chọn một số cấp). */
    private static final Pattern SELECTABLE_COLUMN = Pattern.compile("\\bSELECTABLE\\b", Pattern.CASE_INSENSITIVE);
    /** Tham số hệ thống: tên đăng nhập của người đang gọi API. */
    static final String PARAM_CURRENT_USERNAME = "CURRENT_USERNAME";

    private final DocTypeRepository docTypeRepository;
    private final DocTypeFieldRepository docTypeFieldRepository;
    private final DocFieldKeyRepository docFieldKeyRepository;
    private final MessageHelper messageHelper;
    private final DocFieldApiOptionLoader apiOptionLoader;
    private final PlatformTransactionManager transactionManager;
    private final UserDirectory userDirectory;

    @PersistenceContext
    private EntityManager entityManager;

    /**
     * @param gridKey khác rỗng khi lấy cho một cột của lưới; rỗng khi là trường vùng đầu form
     * @param params  giá trị tham số {@code :ten} của câu SQL (khoá không phân biệt hoa thường)
     */
    // KHÔNG đặt @Transactional ở đây: nhánh API gọi HTTP, không được giữ connection DB trong lúc chờ.
    public List<DocFieldOptionDto> getOptions(String docTypeCode, String fieldKey, String gridKey,
                                                 Map<String, String> params) {
        DocType docType = findDocType(docTypeCode);
        DocTypeField field = findField(docTypeFieldRepository.findByDocTypeId(docType.getDocTypeId()), fieldKey, gridKey);
        DocFieldKey keyInfo = docFieldKeyRepository.findByFieldKeyIn(Set.of(field.getFieldKey())).stream()
                .findFirst().orElse(null);
        return loadOptions(docTypeCode, field, keyInfo, fieldKey, params);
    }

    /**
     * {@code value} có nằm trong nguồn của ô đầu form {@code fieldKey} không (theo tham số {@code params}). Nguồn SQL kiểm
     * ngay trong câu SQL (không bị trần 500 dòng); nguồn khác so trên danh sách chọn. Không có nguồn ⇒ {@code false}.
     */
    public boolean containsOption(String docTypeCode, String fieldKey, Map<String, String> params, String value) {
        if (value == null || value.isBlank()) {
            return false;
        }
        DocType docType = findDocType(docTypeCode);
        DocTypeField field = findField(docTypeFieldRepository.findByDocTypeId(docType.getDocTypeId()), fieldKey, null);
        DocFieldKey keyInfo = docFieldKeyRepository.findByFieldKeyIn(Set.of(field.getFieldKey())).stream()
                .findFirst().orElse(null);
        String kind = firstNonBlank(field.getSourceKind(), keyInfo != null ? keyInfo.getSourceKind() : null);
        if (SOURCE_KIND_SQL.equalsIgnoreCase(kind)) {
            return containsSqlOption(field, keyInfo, params, value);
        }
        String wanted = value.trim();
        return loadOptions(docTypeCode, field, keyInfo, fieldKey, params).stream()
                .anyMatch(o -> o.getValue() != null && wanted.equals(o.getValue().trim()));
    }

    /**
     * Danh sách chọn của một khoá để TRA NHÃN khi in mẫu ({@code OPTION_LABEL}). Khác {@link #getOptions}:
     * {@code field} có thể {@code null} — khoá chỉ có mặt trong mẫu in chứ không nằm trên form của loại chứng
     * từ — khi đó dùng nguồn khai ở {@code DOC_FIELD_KEY}.
     */
    public List<DocFieldOptionDto> getOptionsForLabel(DocTypeField field, DocFieldKey keyInfo, String fieldKey,
                                                      Map<String, String> params) {
        return loadOptions(null, field != null ? field : new DocTypeField(), keyInfo, fieldKey, params);
    }

    /**
     * {@link #getOptionsForLabel} cho NHIỀU bộ tham số của cùng một nguồn (xuất Excel / danh sách: mỗi dòng một số QĐ căn
     * cứ) — nguồn SQL chạy lần lượt trong MỘT transaction đọc thay vì mỗi bộ một transaction; cùng câu, cùng bind, cùng trần
     * dòng nên từng kết quả như gọi riêng. Bộ tham số chạy lỗi thì không có trong kết quả (người gọi tra lại riêng như cũ).
     * Nguồn không phải SQL ⇒ gọi riêng từng bộ.
     */
    public Map<Map<String, String>, List<DocFieldOptionDto>> getOptionsForLabelBatch(
            DocTypeField field, DocFieldKey keyInfo, String fieldKey, List<Map<String, String>> paramsList) {
        DocTypeField target = java.util.Objects.requireNonNullElseGet(field, DocTypeField::new);
        Map<Map<String, String>, List<DocFieldOptionDto>> result = new java.util.LinkedHashMap<>();
        String kind = firstNonBlank(target.getSourceKind(),
                java.util.Optional.ofNullable(keyInfo).map(DocFieldKey::getSourceKind).orElse(null));
        String ref = firstNonBlank(target.getSourceRef(),
                java.util.Optional.ofNullable(keyInfo).map(DocFieldKey::getSourceRef).orElse(null));
        if (!SOURCE_KIND_SQL.equalsIgnoreCase(kind) || paramsList.size() < 2) {
            for (Map<String, String> params : paramsList) {
                try {
                    result.put(params, getOptionsForLabel(field, keyInfo, fieldKey, params));
                } catch (RuntimeException e) {
                    // bỏ qua: người gọi tra lại riêng và xử lý lỗi như cũ
                }
            }
            return result;
        }
        validateSql(ref, fieldKey);
        TransactionTemplate readOnly = new TransactionTemplate(transactionManager);
        readOnly.setReadOnly(true);
        try {
            DataScopeContext.withSourceLabel(sourceLabel(null, target, keyInfo), () -> readOnly.execute(status -> {
                for (Map<String, String> params : paramsList) {
                    try {
                        result.put(params, run(ref.trim(), trustedCategoryParams(params), fieldKey, maxRowsFor(target)));
                    } catch (RuntimeException e) {
                        // bỏ qua bộ lỗi (đã log trong run)
                    }
                }
                return null;
            }));
        } catch (RuntimeException e) {
            // Transaction đọc bị đánh dấu rollback vì một bộ lỗi: các kết quả đã đọc vẫn đúng
            log.debug("Lô tra nhãn của trường {} kết thúc bằng lỗi transaction: {}", fieldKey, e.getMessage());
        }
        return result;
    }

    /** Trần số dòng thực sự áp cho ô này: widget cây ⇒ {@link #TREE_MAX_ROWS}, còn lại {@link #MAX_ROWS}. */
    public static int maxRowsFor(DocTypeField field) {
        String widget = field == null ? null : field.getWidget();
        return "TREESELECT".equalsIgnoreCase(widget) || "MULTITREESELECT".equalsIgnoreCase(widget)
                ? TREE_MAX_ROWS : MAX_ROWS;
    }

    /** Kiểm một giá trị ngay trong nguồn SQL, trước giới hạn 500 dòng của danh sách chọn. */
    public boolean containsSqlOption(DocTypeField field, DocFieldKey keyInfo,
                                     Map<String, String> params, String value) {
        String ref = firstNonBlank(field.getSourceRef(), keyInfo != null ? keyInfo.getSourceRef() : null);
        String fieldKey = field.getFieldKey();
        validateSql(ref, fieldKey);
        Map<String, String> safeParams = trustedCategoryParams(params);
        String source = ref.trim(); // Row-level rules are applied by the shared StatementInspector.
        Set<String> names = namedParams(source);
        String valueParam = uniqueParamName(names, "validatedOptionValue");
        // Nguồn cây khai cột SELECTABLE (vd kho chỉ chọn đến Lô): giá trị phải là node chọn được, như ô chọn trên FE
        String selectableOnly = SELECTABLE_COLUMN.matcher(source).find()
                ? " AND NVL(LOWER(TO_CHAR(allowed_options.SELECTABLE)), '1') NOT IN ('0', 'false')" : "";
        try {
            // An toàn: source là SQL nguồn quản trị khai ở cấu hình (SOURCE_REF), đã qua validateSql (chỉ SELECT,
            // không ";", giới hạn byte); giá trị người dùng đều đi qua setParameter, phần ghép còn lại là hằng.
            Query query = entityManager.createNativeQuery("SELECT 1 FROM (" + source
                    + ") allowed_options WHERE CAST(allowed_options.VALUE AS VARCHAR2(4000)) = :" + valueParam
                    + selectableOnly);
            for (String name : names) {
                query.setParameter(name, bindValue(safeParams, name, CoreUtils::getUsername));
            }
            query.setParameter(valueParam, value.trim());
            query.setMaxResults(1);
            return DataScopeContext.withSourceLabel(sourceLabel(null, field, keyInfo), () -> !query.getResultList().isEmpty());
        } catch (RuntimeException e) {
            log.warn("Kiểm giá trị trong SQL nguồn của trường {} lỗi: {}", fieldKey, e.getMessage());
            throw new ValidationException(messageHelper.getMessage(MSG_SQL_FAILED, fieldKey));
        }
    }

    /** Tên tham số bind không trùng (không phân biệt hoa thường) với tham số đã có trong SQL nguồn. */
    private static String uniqueParamName(Set<String> names, String base) {
        StringBuilder name = new StringBuilder(base);
        while (names.stream().anyMatch(name.toString()::equalsIgnoreCase)) {
            name.append('X');
        }
        return name.toString();
    }

    /**
     * Nhiều ô chọn của cùng một chứng từ trong một lần gọi; kết quả cùng thứ tự với {@code items}.
     * Một ô lỗi chỉ trả {@code options=[]} kèm {@code error}, các ô khác vẫn có dữ liệu.
     *
     * <p>Các nguồn KHÁC NHAU chạy song song ({@link RequestScopedParallel}: pool nhỏ dùng chung, luồng con mang đúng ngữ
     * cảnh của request) — trước đây tuần tự nên thời gian lô = tổng từng ô (PKNCL 51 ô ≈ 28 s). Mỗi ô vẫn một transaction
     * đọc riêng như cũ.</p>
     */
    public List<DocFieldOptionBatchResultDto> getOptionsBatch(DocFieldOptionBatchRequest request) {
        DocType docType = findDocType(request == null ? null : request.getCode());
        List<DocFieldOptionBatchRequest.Item> items = request.getItems() == null ? List.of() : request.getItems();
        if (items.size() > MAX_BATCH_ITEMS) {
            throw new ValidationException(messageHelper.getMessage("docFieldOption.batch.tooMany", MAX_BATCH_ITEMS));
        }
        if (items.isEmpty()) {
            return List.of();
        }

        List<DocTypeField> fields = docTypeFieldRepository.findByDocTypeId(docType.getDocTypeId());
        Map<String, DocFieldKey> keyInfos = loadKeyInfos(fields, items);
        // Cùng (trường, lưới, tham số) chỉ chạy nguồn một lần — vd nhiều dòng lưới cùng một ô cha
        Map<String, java.util.function.Supplier<BatchOutcome>> unique = new java.util.LinkedHashMap<>();
        for (DocFieldOptionBatchRequest.Item item : items) {
            Map<String, String> params = item.getParams() == null ? Map.of() : item.getParams();
            unique.putIfAbsent(batchKey(item, params),
                    () -> loadBatchItem(docType.getCode(), fields, keyInfos, item.getFieldKey(), item.getGridKey(), params));
        }
        Map<String, BatchOutcome> done = runBatch(unique);
        List<DocFieldOptionBatchResultDto> results = new ArrayList<>(items.size());
        for (DocFieldOptionBatchRequest.Item item : items) {
            Map<String, String> params = item.getParams() == null ? Map.of() : item.getParams();
            BatchOutcome outcome = done.get(batchKey(item, params));
            results.add(DocFieldOptionBatchResultDto.builder()
                    .fieldKey(item.getFieldKey())
                    .gridKey(item.getGridKey())
                    .params(params)
                    .options(outcome.options())
                    .error(outcome.error())
                    .build());
        }
        return results;
    }

    private record BatchOutcome(List<DocFieldOptionDto> options, String error) {
    }

    /** Chạy các nguồn của lô song song ({@link RequestScopedParallel}); lỗi bất ngờ của một ô chỉ làm hỏng ô đó. */
    private Map<String, BatchOutcome> runBatch(Map<String, java.util.function.Supplier<BatchOutcome>> unique) {
        return RequestScopedParallel.run(unique, (key, e) -> {
            String fieldKey = key.substring(0, Math.max(0, key.indexOf('|')));
            log.warn("Lấy danh sách chọn của trường {} lỗi: {}", fieldKey, e.getMessage());
            return new BatchOutcome(List.of(), messageHelper.getMessage(MSG_SQL_FAILED, fieldKey));
        });
    }

    private BatchOutcome loadBatchItem(String docTypeCode, List<DocTypeField> fields, Map<String, DocFieldKey> keyInfos,
                                       String fieldKey, String gridKey, Map<String, String> params) {
        try {
            DocTypeField field = findField(fields, fieldKey, gridKey);
            return new BatchOutcome(loadOptions(docTypeCode, field, keyInfos.get(field.getFieldKey()), fieldKey, params), null);
        } catch (ValidationException e) {
            return new BatchOutcome(List.of(), e.getMessage());
        } catch (RuntimeException e) {
            log.warn("Lấy danh sách chọn của trường {} lỗi: {}", fieldKey, e.getMessage());
            return new BatchOutcome(List.of(), messageHelper.getMessage(MSG_SQL_FAILED, fieldKey));
        }
    }

    private static String batchKey(DocFieldOptionBatchRequest.Item item, Map<String, String> params) {
        String grid = item.getGridKey() == null ? "" : item.getGridKey().trim();
        return String.valueOf(item.getFieldKey()).trim().toUpperCase(Locale.ROOT)
                + "|" + grid.toUpperCase(Locale.ROOT) + "|" + new TreeMap<>(params);
    }

    /** {@code DOC_FIELD_KEY} của mọi trường được hỏi — một câu truy vấn cho cả lô. */
    private Map<String, DocFieldKey> loadKeyInfos(List<DocTypeField> fields, List<DocFieldOptionBatchRequest.Item> items) {
        Set<String> requested = new HashSet<>();
        for (DocFieldOptionBatchRequest.Item item : items) {
            if (item.getFieldKey() != null) {
                requested.add(item.getFieldKey().trim().toUpperCase(Locale.ROOT));
            }
        }
        Set<String> keys = new HashSet<>();
        for (DocTypeField f : fields) {
            if (f.getFieldKey() != null && requested.contains(f.getFieldKey().toUpperCase(Locale.ROOT))) {
                keys.add(f.getFieldKey());
            }
        }
        Map<String, DocFieldKey> byKey = new HashMap<>();
        if (!keys.isEmpty()) {
            for (DocFieldKey k : docFieldKeyRepository.findByFieldKeyIn(keys)) {
                byKey.putIfAbsent(k.getFieldKey(), k);
            }
        }
        return byKey;
    }

    private DocType findDocType(String docTypeCode) {
        if (docTypeCode == null || docTypeCode.isBlank()) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.validation.docTypeCode.required"));
        }
        return docTypeRepository.findByCodeIgnoreCase(docTypeCode.trim())
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage("businessMinutes.docType.notFound", docTypeCode)));
    }

    private DocTypeField findField(List<DocTypeField> fields, String fieldKey, String gridKey) {
        String normKey = fieldKey == null ? null : fieldKey.trim();
        String normGrid = gridKey == null || gridKey.isBlank() ? null : gridKey.trim();
        return fields.stream()
                .filter(f -> f.getStatus() == null || f.getStatus() == 1)
                .filter(f -> f.getFieldKey() != null && f.getFieldKey().equalsIgnoreCase(normKey))
                .filter(f -> normGrid == null
                        ? f.getGridKey() == null
                        : normGrid.equalsIgnoreCase(f.getGridKey()))
                .findFirst()
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage("docFieldOption.field.notFound", fieldKey)));
    }

    private List<DocFieldOptionDto> loadOptions(String docTypeCode, DocTypeField field, DocFieldKey keyInfo, String fieldKey,
                                                Map<String, String> params) {
        String kind = firstNonBlank(field.getSourceKind(), keyInfo != null ? keyInfo.getSourceKind() : null);
        String ref = firstNonBlank(field.getSourceRef(), keyInfo != null ? keyInfo.getSourceRef() : null);
        Map<String, String> safeParams = trustedCategoryParams(params);

        if (SOURCE_KIND_API.equalsIgnoreCase(kind)) {
            return apiOptionLoader.load(ref, fieldKey, safeParams);
        }
        if (SOURCE_KIND_SIGNER.equalsIgnoreCase(kind)) {
            return signerOptions(ref, field.getDependsOn(), safeParams, fieldKey);
        }
        if (!SOURCE_KIND_SQL.equalsIgnoreCase(kind)) {
            return List.of();
        }
        validateSql(ref, fieldKey);

        // Mỗi ô một transaction đọc riêng: một câu SQL lỗi không kéo các ô khác trong lô rollback theo
        TransactionTemplate readOnly = new TransactionTemplate(transactionManager);
        readOnly.setReadOnly(true);
        return DataScopeContext.withSourceLabel(sourceLabel(docTypeCode, field, keyInfo),
                () -> readOnly.execute(status -> run(ref.trim(), safeParams, fieldKey, maxRowsFor(field))));
    }

    /**
     * Nguồn {@code SIGNER}: {@code SOURCE_REF} = mã vai ký ({@value #SIGNER_ANY_ROLE} = mọi vai), ô cha đầu tiên của
     * {@code DEPENDS_ON} = kho của chứng từ.
     * Chạy ngoài phạm vi quyền dữ liệu: ô kho đã lọc theo quyền, còn người ký ở cấp trên (Chi cục) vẫn phải thấy.
     */
    private List<DocFieldOptionDto> signerOptions(String signRole, String dependsOn, Map<String, String> params,
                                                  String fieldKey) {
        String parentKey = dependsOn == null ? "" : dependsOn.split(",")[0].trim();
        Object warehouseId = parentKey.isEmpty() ? null : lookupParam(params, parentKey);
        if (signRole == null || signRole.isBlank() || warehouseId == null || String.valueOf(warehouseId).isBlank()) {
            return List.of();
        }
        Map<String, String> args = Map.of("warehouseId", String.valueOf(warehouseId).trim(), "signRole", signRole.trim());
        TransactionTemplate readOnly = new TransactionTemplate(transactionManager);
        readOnly.setReadOnly(true);
        return DataScopeContext.runUnscoped(() -> readOnly.execute(status -> run(SIGNER_SQL, args, fieldKey, MAX_ROWS)));
    }

    private List<DocFieldOptionDto> run(String sql, Map<String, String> params, String fieldKey, int maxRows) {
        try {
            Query query = entityManager.createNativeQuery(sql, Tuple.class);
            Set<String> names = namedParams(sql);
            for (String name : names) {
                query.setParameter(name, bindValue(params, name, CoreUtils::getUsername));
            }
            query.setMaxResults(maxRows);

            @SuppressWarnings("unchecked")
            List<Tuple> rows = query.getResultList();
            List<DocFieldOptionDto> options = new ArrayList<>(rows.size());
            for (Tuple row : rows) {
                options.add(toOption(row));
            }
            return options;
        } catch (RuntimeException e) {
            // Không đẩy chi tiết ORA-xxxxx / nội dung SQL ra ngoài; log đủ để dò lỗi cấu hình
            log.warn("Chạy SQL nguồn chọn của trường {} lỗi: {}", fieldKey, e.getMessage());
            throw new ValidationException(messageHelper.getMessage(MSG_SQL_FAILED, fieldKey));
        }
    }

    static DocFieldOptionDto toOption(Tuple row) {
        List<TupleElement<?>> elements = row.getElements();
        int valueIdx = indexOfAlias(elements, "VALUE");
        int labelIdx = indexOfAlias(elements, "LABEL");
        if (valueIdx < 0) {
            valueIdx = 0;
        }
        if (labelIdx < 0) {
            labelIdx = elements.size() > 1 ? 1 : valueIdx;
        }
        String value = text(row.get(valueIdx));
        String label = text(row.get(labelIdx));
        int parentIdx = indexOfAlias(elements, "PARENT_ID");
        int selectableIdx = indexOfAlias(elements, "SELECTABLE");
        // Cột tuỳ chọn SELECT_GROUP: cây chọn nhiều chỉ được giữ các node cùng một nhóm (FE ép)
        int groupIdx = indexOfAlias(elements, "SELECT_GROUP");
        String selectable = selectableIdx < 0 ? null : text(row.get(selectableIdx));
        int levelIdx = indexOfAlias(elements, "WH_LEVEL");
        // Cột tuỳ chọn DESCRIPTION: dòng phụ của gợi ý (vd "Ngày hợp đồng: … · Nhà cung cấp: …"), cũng dùng để tìm
        int descriptionIdx = indexOfAlias(elements, "DESCRIPTION");
        // Cột tuỳ chọn TONE: màu chữ của giá trị trên giao diện (FE chỉ nhận danh sách cố định, giá trị lạ bỏ qua)
        int toneIdx = indexOfAlias(elements, "TONE");
        return DocFieldOptionDto.builder()
                .level(levelIdx < 0 ? null : text(row.get(levelIdx)))
                .description(descriptionIdx < 0 ? null : text(row.get(descriptionIdx)))
                .tone(toneIdx < 0 ? null : text(row.get(toneIdx)))
                .value(value)
                .label(label == null || label.isBlank() ? value : label)
                .parentId(parentIdx < 0 ? null : text(row.get(parentIdx)))
                .selectGroup(groupIdx < 0 ? null : text(row.get(groupIdx)))
                .selectable(selectable == null ? null : !Set.of("0", "false").contains(selectable.toLowerCase(Locale.ROOT)))
                .build();
    }

    private static int indexOfAlias(List<TupleElement<?>> elements, String alias) {
        for (int i = 0; i < elements.size(); i++) {
            if (alias.equalsIgnoreCase(elements.get(i).getAlias())) {
                return i;
            }
        }
        return -1;
    }

    static String text(Object v) {
        if (v == null) {
            return null;
        }
        if (v instanceof BigDecimal bd) {
            return bd.stripTrailingZeros().toPlainString();
        }
        return String.valueOf(v);
    }

    /**
     * Giá trị bind cho {@code :name}: {@code :CURRENT_USERNAME} lấy từ phiên đăng nhập (client gửi gì cũng bỏ qua),
     * còn lại lấy theo {@code params}. Tách tĩnh để kiểm thử riêng.
     */
    static Object bindValue(Map<String, String> params, String name, Supplier<String> currentUsername) {
        if ("CURRENT_SUBJECT".equalsIgnoreCase(name)) {
            return com.fis.security.util.SecurityUtils.getSubject();
        }
        if (CURRENT_USERNAME.equalsIgnoreCase(name)) {
            return currentUsername.get();
        }
        return lookupParam(params, name);
    }

    /**
     * {@code CATEGORY_CODES} là danh sách mã loại hàng của nhóm đang chọn — BE tự tra AP_DOMAIN theo
     * {@code MENU_CODE} + {@code CATEGORY_CODE} (thiếu menu ⇒ gộp qua mọi menu), LUÔN bỏ giá trị client gửi — client
     * không được tự mở rộng tập loại hàng mà câu SQL nguồn lọc theo. Không có {@code CATEGORY_CODE} ⇒ không có
     * {@code CATEGORY_CODES} (bind NULL): ô SQL dùng {@code :CATEGORY_CODES} phải khai {@code DEPENDS_ON} có
     * {@code CATEGORY_CODE}.
     */
    static Map<String, String> trustedCategoryParams(Map<String, String> params) {
        if (params == null) {
            return Map.of();
        }
        Map<String, String> out = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        params.forEach((k, v) -> {
            if (k != null) {
                out.put(k, v);
            }
        });
        out.remove(DocFieldExpressionEvaluator.CATEGORY_CODES);
        String group = lookupParamText(params, DocFieldExpressionEvaluator.CATEGORY_CODE);
        if (group != null) {
            out.put(DocFieldExpressionEvaluator.CATEGORY_CODES, CategoryCodesResolver.codesTextOf(
                    lookupParamText(params, "MENU_CODE"), group));
        }
        return out;
    }

    private static String lookupParamText(Map<String, String> params, String name) {
        Object v = lookupParam(params, name);
        return v == null || String.valueOf(v).isBlank() ? null : String.valueOf(v).trim();
    }

    static Object lookupParam(Map<String, String> params, String name) {
        for (Map.Entry<String, String> e : params.entrySet()) {
            if (e.getKey() != null && e.getKey().equalsIgnoreCase(name)) {
                return e.getValue();
            }
        }
        return null;
    }

    /** Luật câu SQL nguồn chọn (xem mô tả class). Tách tĩnh để kiểm thử riêng. */
    static boolean isAllowedSql(String sql) {
        String trimmed = sql == null ? "" : sql.trim();
        // Kiểm độ dài TRƯỚC mọi regex: không chạy regex trên chuỗi quá dài
        if (trimmed.isEmpty() || trimmed.getBytes(StandardCharsets.UTF_8).length > MAX_SQL_BYTES) {
            return false;
        }
        // Bỏ nội dung chuỗi ký tự trước khi dò từ khoá: 'DELETE' trong giá trị so sánh không phải lệnh
        String withoutLiterals = STRING_LITERAL.matcher(trimmed).replaceAll("''");
        return STARTS_WITH_SELECT.matcher(trimmed).find()
                && trimmed.indexOf(';') < 0
                && !FORBIDDEN_KEYWORD.matcher(withoutLiterals).find()
                && !FORBIDDEN_MARKER.matcher(withoutLiterals).find();
    }

    private void validateSql(String sql, String fieldKey) {
        if (!isAllowedSql(sql)) {
            log.warn("Câu SQL nguồn chọn của trường {} không hợp lệ (chỉ cho SELECT, <= {} byte, không ';')",
                    fieldKey, MAX_SQL_BYTES);
            throw new ValidationException(messageHelper.getMessage("docFieldOption.sql.invalid", fieldKey));
        }
    }

    public static Set<String> namedParams(String sql) {
        Matcher m = NAMED_PARAM.matcher(STRING_LITERAL.matcher(sql).replaceAll("''"));
        Set<String> names = new LinkedHashSet<>();
        while (m.find()) {
            names.add(m.group(1));
        }
        return names;
    }

    /**
     * Nhãn nguồn câu SQL cho log cảnh báo của phân quyền dữ liệu (câu không phân tích được ⇒ chạy không lọc): loại chứng
     * từ (mã, hoặc #DOC_TYPE_ID khi không biết mã), ô, lưới và dòng cấu hình đang giữ câu. KHÔNG chứa giá trị tham số.
     */
    static String sourceLabel(String docTypeCode, DocTypeField field, DocFieldKey keyInfo) {
        boolean ownRef = field.getDocTypeFieldId() != null && field.getSourceRef() != null && !field.getSourceRef().isBlank();
        Long keyId = keyInfo != null ? keyInfo.getDocFieldKeyId() : null;
        String owner = ownRef ? "DOC_TYPE_FIELD#" + field.getDocTypeFieldId() : "DOC_FIELD_KEY#" + keyId;
        String grid = field.getGridKey() == null || field.getGridKey().isBlank() ? "" : " grid=" + field.getGridKey();
        return "docType=" + (docTypeCode != null ? docTypeCode : "#" + field.getDocTypeId())
                + " field=" + field.getFieldKey() + grid + " source=" + owner;
    }

    private static String firstNonBlank(String a, String b) {
        return a != null && !a.isBlank() ? a : b;
    }
}
