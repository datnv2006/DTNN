package com.fis.jobrunr.thread;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.integration.entity.ItgEndpoint;
import com.fis.integration.model.IntegrationResult;
import com.fis.integration.repository.ItgEndpointRepository;
import com.fis.integration.service.IntegrationService;
import com.fis.jobrunr.base.BaseThread;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Scope;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Tiến trình đồng bộ dữ liệu ĐỘNG từ API ngoài vào các bảng (thường là {@code SYNC_*}).
 *
 * <p>Gọi API qua {@code ITG_ENDPOINT} ({@link IntegrationService}) — URL, method, header, xác thực
 * (token/mật khẩu ở {@code AUTH_TYPE} + {@code CREDENTIAL_ENC}) đều khai ở bảng endpoint, KHÔNG khai
 * trong {@code params}. Endpoint phải {@code ACTIVE=1} và {@code ENDPOINT_TYPE='EXTERNAL_SYNC'}.
 * {@code RESPONSE_EXTRACT} của endpoint phải có một khoá chứa mảng bản ghi
 * (vd {@code {"items":"$.data.items"}}, tên khoá khai ở {@code itemsField}, mặc định {@code items}).</p>
 *
 * <p>Mỗi bảng chạy trong MỘT transaction: một dòng lỗi thì cả bảng rollback (không đồng bộ dở),
 * khoá của dòng lỗi được log. API gọi xong hết (mọi trang) rồi mới mở transaction ghi DB.</p>
 *
 * <p><b>Quy tắc ID:</b> bảng nào có bảng khác trỏ vào ID của nó (SYNC_CONTRACT, SYNC_CONTRACT_GOODS, ...) PHẢI
 * dùng ID NGUỒN làm khoá chính — {@code fieldMap id → cột PK}, {@code keyColumns = cột PK}, không khai
 * {@code idColumn}. {@code replaceBy}/{@code replaceAll} xoá rồi chèn lại nên ID sinh bằng sequence đổi số mỗi
 * lần chạy và làm mất liên kết; chỉ dành cho bảng lá không ai trỏ vào (và phải khai {@code regenerateId=true}
 * để xác nhận).</p>
 *
 * <pre>{@code
 * {
 *   "schema": "DTNN_BUSINESS",
 *   "batchSize": 500,
 *   "tables": [
 *     {"table": "SYNC_CONTRACT", "endpoint": "SYNC_CONTRACT_LIST", "itemsField": "items",
 *      "input": {"status": "ACTIVE"},
 *      "paging": {"size": 200, "startPage": 1, "maxPages": 100, "totalField": "total"},
 *      "fieldMap": {"id": "CONTRACT_ID", "so": "CONTRACT_NO"},
 *      "keyColumns": ["CONTRACT_ID"], "softDelete": true},
 *     // Bảng có bảng khác trỏ vào: vẫn dùng ID nguồn, giữ khoá ổn định.
 *     {"table": "SYNC_CONTRACT_GOODS", "endpoint": "SYNC_CONTRACT_GOODS_LIST",
 *      "fieldMap": {"id": "CONTRACT_GOODS_ID", "contractId": "CONTRACT_ID", "qty": "QUANTITY"},
 *      "lookups": [{"column": "GOODS_ID", "field": "goodsCode",
 *                   "table": "GOODS", "codeColumn": "GOODS_CODE", "idColumn": "GOODS_ID"}],
 *      "keyColumns": ["CONTRACT_GOODS_ID"], "softDelete": true}
 *   ]
 * }
 * }</pre>
 *
 * <p>Phân trang dừng khi trang trả 0 bản ghi (không dừng vì trang ngắn: API có thể tự hạ {@code size}), hoặc
 * khi đủ {@code totalField}. Hết {@code maxPages} mà chưa dừng thì báo lỗi.</p>
 */
@Slf4j
@Component
@Scope("prototype")
public class ApiTableSyncThread extends BaseThread {

    private static final Pattern ORACLE_IDENTIFIER = Pattern.compile("[A-Z][A-Z0-9_$#]{0,127}");
    private static final String SYNC_USER = "SYNC_JOB";
    private static final String WHERE = " WHERE ";
    /** Giờ DB hiện tại dùng trong câu SQL sinh ra (audit, SYNCED_AT). */
    private static final String NOW = "LOCALTIMESTAMP";
    private static final String ASSIGN_NOW = " = " + NOW;
    private static final String ENDPOINT_TYPE_SYNC = "EXTERNAL_SYNC";
    private static final String DEFAULT_ITEMS_FIELD = "items";
    private static final int ENDPOINT_ACTIVE = 1;
    private static final int DEFAULT_BATCH_SIZE = 500;
    private static final int DEFAULT_START_PAGE = 1;
    private static final int DEFAULT_MAX_PAGES = 1000;
    private static final int MAX_LOGGED = 5;
    private static final int MAX_FAILED_ROWS = 20;
    private static final String COL_STATUS = "STATUS";
    private static final String COL_CREATED_BY = "CREATED_BY";
    private static final String COL_CREATED_AT = "CREATED_AT";
    private static final String COL_UPDATED_BY = "UPDATED_BY";
    private static final String COL_UPDATED_AT = "UPDATED_AT";
    private static final String COL_SYNCED_AT = "SYNCED_AT";
    /** Cột do tiến trình tự điền — API không được ghi đè. */
    private static final Set<String> MANAGED_COLUMNS = Set.of(
            COL_CREATED_BY, COL_CREATED_AT, COL_UPDATED_BY, COL_UPDATED_AT, COL_SYNCED_AT);
    private static final List<DateTimeFormatter> LOCAL_DATE_TIME_FORMATS = List.of(
            DateTimeFormatter.ISO_LOCAL_DATE_TIME,
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss"));
    private static final List<DateTimeFormatter> LOCAL_DATE_FORMATS = List.of(
            DateTimeFormatter.ISO_LOCAL_DATE,
            DateTimeFormatter.ofPattern("dd/MM/yyyy"));

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;
    /** Bản strict: khoá lạ/gõ sai trong params báo lỗi ngay, không lặng lẽ bỏ qua. */
    private final ObjectMapper strictMapper;
    private final IntegrationService integrationService;
    private final ItgEndpointRepository endpointRepository;
    private final TransactionTemplate tx;

    public ApiTableSyncThread(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper,
                              IntegrationService integrationService, ItgEndpointRepository endpointRepository) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
        this.strictMapper = objectMapper.copy().enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        this.integrationService = integrationService;
        this.endpointRepository = endpointRepository;
        // Transaction JDBC thuần trên đúng DataSource của JdbcTemplate (mọi lệnh ghi đều qua JdbcTemplate). KHÔNG
        // dùng JpaTransactionManager của service: nó không hỗ trợ savepoint (NestedTransactionNotSupportedException),
        // mà savepoint cần để dò đúng dòng lỗi sau khi batch hỏng giữa chừng.
        this.tx = new TransactionTemplate(new DataSourceTransactionManager(
                Objects.requireNonNull(jdbcTemplate.getDataSource(), "JdbcTemplate phải có DataSource")));
    }

    @Override
    public void run() {
        SyncConfig config = strictMapper.convertValue(params, SyncConfig.class);
        if (config.tables() == null || config.tables().isEmpty()) {
            throw new IllegalArgumentException("Tham số 'tables' phải có ít nhất một bảng");
        }
        String owner = isBlank(config.schema()) ? null : validateIdentifier(config.schema());
        int batchSize = config.batchSize() == null || config.batchSize() < 1 ? DEFAULT_BATCH_SIZE : config.batchSize();
        requireNoSharedTableWithDestructiveMode(config.tables());

        List<String> failed = new ArrayList<>();
        for (TableConfig table : config.tables()) {
            if (Boolean.FALSE.equals(table.enabled())) {
                logger.info("Bỏ qua bảng đã tắt: {}", table.table());
                continue;
            }
            try {
                syncTable(table, owner, batchSize);
            } catch (RuntimeException ex) {
                // Một bảng lỗi không được chặn các bảng còn lại; gom lỗi, báo job fail ở cuối.
                logger.error("Đồng bộ bảng {} thất bại: {}", table.table(), ex.getMessage(), ex);
                failed.add(table.table());
            }
        }
        if (!failed.isEmpty()) {
            throw new IllegalStateException("Đồng bộ thất bại ở các bảng: " + failed);
        }
    }

    /**
     * softDelete/replaceAll coi MỘT mục là nguồn đầy đủ của cả bảng. Hai mục cùng bảng đích (vd lọc theo trạng thái
     * khác nhau) thì mục chạy sau khoá/xoá nhầm dòng mà mục chạy trước vừa đồng bộ.
     */
    void requireNoSharedTableWithDestructiveMode(List<TableConfig> tables) {
        Map<String, Integer> uses = new LinkedHashMap<>();
        for (TableConfig table : tables) {
            if (!Boolean.FALSE.equals(table.enabled())) {
                uses.merge(validateIdentifier(table.table()), 1, Integer::sum);
            }
        }
        for (TableConfig table : tables) {
            String name = validateIdentifier(table.table());
            boolean destructive = Boolean.TRUE.equals(table.softDelete()) || Boolean.TRUE.equals(table.replaceAll());
            if (!Boolean.FALSE.equals(table.enabled()) && destructive && uses.get(name) > 1) {
                throw new IllegalArgumentException("Bảng " + name + " khai ở " + uses.get(name) + " mục nhưng có "
                        + "softDelete/replaceAll: các mục sẽ khoá/xoá nhầm dòng của nhau. Gộp thành một mục phủ cả bảng");
            }
        }
    }

    void syncTable(TableConfig table, String owner, int batchSize) {
        String tableName = validateIdentifier(table.table());
        String qualified = qualify(owner, tableName);
        Options opts = resolveOptions(table, tableName);

        Map<String, Integer> columnTypes = loadColumns(qualified);
        requireTableColumns(tableName, opts, columnTypes);
        List<LookupRuntime> lookups = buildLookups(table, owner, tableName, columnTypes, opts.idColumn());

        requireSyncEndpoint(table.endpoint());
        List<JsonNode> records = fetchRecords(table);
        if (records.isEmpty()) {
            logger.info("Endpoint {} không trả bản ghi nào cho bảng {} — không ghi, không soft-delete",
                    table.endpoint(), tableName);
            return;
        }

        Mapping mapping = buildMapping(tableName, table.fieldMap(), opts.autoMap(), columnTypes, opts.idColumn(),
                lookups, records);
        requireMappedColumns(tableName, opts, mapping);

        Prepared prepared = prepareRows(tableName, records, mapping, columnTypes, opts, lookups);
        WritePlan plan = new WritePlan(qualified, tableName, opts.keys(), opts.replaceBy(), opts.replaceAll(),
                opts.softDelete(), opts.idColumn(), opts.sequence(), columnTypes, batchSize, prepared.skipped());
        tx.executeWithoutResult(status -> write(plan, prepared.rows(), status));
        logger.info("Đồng bộ bảng {}: nhận={}, ghi={}, bỏ qua={}, trường API không map={}",
                tableName, records.size(), prepared.rows().size(), prepared.skipped(), mapping.unmapped());
    }

    /** Đọc + kiểm các tuỳ chọn của một mục; chưa đụng DB. */
    private Options resolveOptions(TableConfig table, String tableName) {
        List<String> keys = table.keyColumns() == null ? List.of()
                : table.keyColumns().stream().map(this::validateIdentifier).toList();
        String replaceBy = isBlank(table.replaceBy()) ? null : validateIdentifier(table.replaceBy());
        boolean replaceAll = Boolean.TRUE.equals(table.replaceAll());
        requireValidReplaceMode(table, tableName, keys, replaceBy, replaceAll);

        boolean autoMap = Boolean.TRUE.equals(table.autoMap());
        if (!autoMap && (table.fieldMap() == null || table.fieldMap().isEmpty())) {
            throw new IllegalArgumentException("Bảng " + tableName
                    + " phải khai 'fieldMap' (trường API → cột DB), hoặc bật 'autoMap' để khớp theo tên");
        }
        String idColumn = isBlank(table.idColumn()) ? null : validateIdentifier(table.idColumn());
        String sequence = null;
        if (idColumn != null) {
            sequence = validateIdentifier(isBlank(table.sequence()) ? "SEQ_" + tableName : table.sequence());
        }
        return new Options(keys, replaceBy, replaceAll, Boolean.TRUE.equals(table.softDelete()), idColumn, sequence,
                autoMap);
    }

    private void requireValidReplaceMode(TableConfig table, String tableName, List<String> keys, String replaceBy,
                                         boolean replaceAll) {
        if (replaceBy != null && replaceAll) {
            throw new IllegalArgumentException("Bảng " + tableName + ": 'replaceBy' và 'replaceAll' loại trừ nhau");
        }
        boolean replaceMode = replaceBy != null || replaceAll;
        if (replaceMode && !keys.isEmpty()) {
            throw new IllegalArgumentException("Bảng " + tableName
                    + ": 'replaceBy'/'replaceAll' và 'keyColumns' loại trừ nhau");
        }
        if (replaceMode && !isBlank(table.idColumn()) && !Boolean.TRUE.equals(table.regenerateId())) {
            throw new IllegalArgumentException("Bảng " + tableName + ": xoá-rồi-chèn-lại với 'idColumn' (sequence) làm "
                    + "ID đổi số mỗi lần chạy, bảng nào trỏ vào ID này sẽ mất liên kết. Bảng có bảng khác trỏ vào "
                    + "phải dùng ID nguồn (fieldMap id → cột PK + keyColumns). Bảng lá không ai trỏ vào thì khai "
                    + "'regenerateId': true để xác nhận");
        }
    }

    /** Các cột mà tuỳ chọn nhắc tới phải có trong bảng đích. */
    private static void requireTableColumns(String tableName, Options opts, Map<String, Integer> columnTypes) {
        requireColumns(tableName, columnTypes, opts.keys(), "keyColumns");
        if (opts.replaceBy() != null) {
            requireColumns(tableName, columnTypes, List.of(opts.replaceBy()), "replaceBy");
        }
        if (opts.softDelete()) {
            requireColumns(tableName, columnTypes, List.of(COL_STATUS, COL_SYNCED_AT), "softDelete cần cột");
            if (opts.keys().isEmpty()) {
                throw new IllegalArgumentException("Bảng " + tableName + ": 'softDelete' cần 'keyColumns'");
            }
        }
        if (opts.idColumn() != null) {
            requireColumns(tableName, columnTypes, List.of(opts.idColumn()), "idColumn");
        }
    }

    /** Khoá phải có trong dữ liệu API, nếu không mọi bản ghi đều bị bỏ. */
    private static void requireMappedColumns(String tableName, Options opts, Mapping mapping) {
        if (mapping.columns().isEmpty()) {
            throw new IllegalStateException("Không map được trường API nào vào bảng " + tableName);
        }
        requireColumns(tableName, mapping.columns(), opts.keys(), "keyColumns (phải có trong dữ liệu API)");
        if (opts.replaceBy() != null) {
            requireColumns(tableName, mapping.columns(), List.of(opts.replaceBy()),
                    "replaceBy (phải có trong dữ liệu API)");
        }
    }

    /** Đổi bản ghi API thành dòng ghi; bản ghi lỗi dữ liệu bị bỏ qua (có log). */
    private Prepared prepareRows(String tableName, List<JsonNode> records, Mapping mapping,
                                 Map<String, Integer> columnTypes, Options opts, List<LookupRuntime> lookups) {
        List<String> required = new ArrayList<>(opts.keys());
        if (opts.replaceBy() != null) {
            required.add(opts.replaceBy());
        }
        List<Row> rows = new ArrayList<>(records.size());
        int skipped = 0;
        for (int i = 0; i < records.size(); i++) {
            try {
                rows.add(toRow(i + 1, records.get(i), mapping, columnTypes, required));
            } catch (IllegalArgumentException ex) {
                if (++skipped <= MAX_LOGGED) {
                    logger.warn("Bảng {}: bỏ bản ghi #{}: {}", tableName, i + 1, ex.getMessage());
                }
            }
        }
        for (LookupRuntime lookup : lookups) {
            lookup.logMissing(tableName);
        }
        if (opts.replaceMode() && skipped > 0) {
            // Xoá-rồi-chèn-lại mà bỏ bản ghi thì dòng cũ tương ứng bị xoá mà không có bản mới thay.
            throw new IllegalStateException("Bảng " + tableName + ": " + skipped + " bản ghi bị bỏ qua (lookup không "
                    + "tra được mã, sai kiểu hoặc thiếu khoá) nên KHÔNG xoá-rồi-chèn-lại, tránh mất dòng cũ. "
                    + "Sửa dữ liệu nguồn/danh mục rồi chạy lại");
        }
        return new Prepared(rows, skipped);
    }

    // ---------- Gọi API qua ITG_ENDPOINT ----------

    void requireSyncEndpoint(String code) {
        if (isBlank(code)) {
            throw new IllegalArgumentException("Thiếu 'endpoint' (ITG_ENDPOINT.CODE)");
        }
        ItgEndpoint endpoint = endpointRepository.findByCodeAndActive(code, ENDPOINT_ACTIVE)
                .orElseThrow(() -> new IllegalStateException(
                        "Endpoint '" + code + "' không tồn tại hoặc không ACTIVE=1"));
        if (!ENDPOINT_TYPE_SYNC.equals(endpoint.getEndpointType())) {
            throw new IllegalStateException("Endpoint '" + code + "' có loại '" + endpoint.getEndpointType()
                    + "', chỉ nhận " + ENDPOINT_TYPE_SYNC);
        }
    }

    /** Lấy MỌI bản ghi (mọi trang). Lỗi giữa chừng thì ném, không trả dữ liệu dở. */
    List<JsonNode> fetchRecords(TableConfig table) {
        String itemsField = isBlank(table.itemsField()) ? DEFAULT_ITEMS_FIELD : table.itemsField();
        Map<String, Object> input = table.input() == null ? Map.of() : table.input();
        if (table.paging() == null) {
            return callEndpoint(table.endpoint(), input, itemsField, null).items();
        }
        return fetchAllPages(table, input, itemsField, table.paging());
    }

    private List<JsonNode> fetchAllPages(TableConfig table, Map<String, Object> input, String itemsField,
                                         Paging paging) {
        int size = requireAtLeastOne(paging.size(), "paging.size", table.table());
        int startPage = paging.startPage() == null ? DEFAULT_START_PAGE : paging.startPage();
        int maxPages = requireAtLeastOne(paging.maxPages() == null ? Integer.valueOf(DEFAULT_MAX_PAGES)
                : paging.maxPages(), "paging.maxPages", table.table());

        // KHÔNG dừng vì "trang trả ít hơn size": API có thể tự hạ size (xin 200, chỉ trả 100) và ta sẽ thiếu dữ
        // liệu mà không biết. Dừng khi trang rỗng, hoặc khi đã đủ tổng số (totalField).
        List<JsonNode> all = new ArrayList<>();
        for (int i = 0; i < maxPages; i++) {
            Map<String, Object> pageInput = new LinkedHashMap<>(input);
            pageInput.put("page", startPage + i);
            pageInput.put("size", size);
            Page page = callEndpoint(table.endpoint(), pageInput, itemsField, paging.totalField());
            all.addAll(page.items());
            if (isLastPage(table.endpoint(), page, all.size(), startPage + i)) {
                return all;
            }
        }
        throw new IllegalStateException("Endpoint " + table.endpoint() + " chưa hết dữ liệu sau " + maxPages
                + " trang (paging.maxPages) — dừng để tránh lặp vô hạn. Không khai totalField thì cần thêm 1 trang rỗng"
                + " để biết đã hết: đặt maxPages >= số trang dữ liệu + 1");
    }

    private static int requireAtLeastOne(Integer value, String name, String tableName) {
        if (value == null || value < 1) {
            throw new IllegalArgumentException(name + " phải >= 1 (bảng " + tableName + ")");
        }
        return value;
    }

    /** Trang cuối = trang rỗng, hoặc đã đủ tổng số. Nhận thừa hoặc thiếu so với tổng thì là lỗi, không phải "hết". */
    private static boolean isLastPage(String endpoint, Page page, int received, int pageNo) {
        Long total = page.total();
        if (total != null && received > total) {
            throw new IllegalStateException("Endpoint " + endpoint + ": đã nhận " + received
                    + " bản ghi nhiều hơn tổng " + total + " — API có thể bỏ qua tham số page");
        }
        if (page.items().isEmpty()) {
            if (total != null && received < total) {
                throw new IllegalStateException("Endpoint " + endpoint + ": trang " + pageNo
                        + " rỗng nhưng mới nhận " + received + "/" + total + " bản ghi — thiếu dữ liệu");
            }
            return true;
        }
        return total != null && received == total;
    }

    private Page callEndpoint(String code, Map<String, Object> input, String itemsField, String totalField) {
        IntegrationResult result = integrationService.execute(code, input);
        if (result == null || !result.isSuccess()) {
            throw new IllegalStateException("Endpoint " + code + " lỗi ["
                    + (result == null ? null : result.getErrorCode()) + "]: "
                    + (result == null ? "không có kết quả" : result.getErrorMessage()));
        }
        Object items = result.getData() == null ? null : result.getData().get(itemsField);
        if (!(items instanceof Collection<?> collection)) {
            throw new IllegalStateException("RESPONSE_EXTRACT của endpoint " + code + " không trích được mảng ở khoá '"
                    + itemsField + "'");
        }
        List<JsonNode> records = new ArrayList<>(collection.size());
        for (Object item : collection) {
            JsonNode node = objectMapper.valueToTree(item);
            if (!node.isObject()) {
                throw new IllegalStateException("Endpoint " + code + ": phần tử trong '" + itemsField
                        + "' không phải object: " + node);
            }
            records.add(node);
        }
        return new Page(records, totalField == null ? null : readTotal(code, result.getData().get(totalField), totalField));
    }

    private static Long readTotal(String code, Object value, String totalField) {
        try {
            return value instanceof Number n ? Long.valueOf(n.longValue()) : Long.valueOf(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            throw new IllegalStateException("RESPONSE_EXTRACT của endpoint " + code + " không trích được tổng số ở khoá '"
                    + totalField + "' (nhận: " + value + ")");
        }
    }

    // ---------- Mapping ----------

    /** Metadata cột: tên cột (hoa) → {@link Types}. Giữ thứ tự cột của bảng. */
    private Map<String, Integer> loadColumns(String qualified) {
        // Safe: `qualified` dựng bởi qualify() từ tên bảng/schema đã qua validateIdentifier (regex whitelist
        // [A-Z][A-Z0-9_$#]*) rồi quoteIdentifier; JDBC không bind được định danh. Không ghép giá trị người dùng nào.
        Map<String, Integer> columns = jdbcTemplate.query("SELECT * FROM " + qualified + " WHERE 1 = 0", rs -> {
            var md = rs.getMetaData();
            Map<String, Integer> result = new LinkedHashMap<>();
            for (int i = 1; i <= md.getColumnCount(); i++) {
                result.put(md.getColumnName(i).toUpperCase(Locale.ROOT), md.getColumnType(i));
            }
            return result;
        });
        if (columns == null || columns.isEmpty()) {
            throw new IllegalStateException("Không có cột nào trong bảng " + qualified);
        }
        return columns;
    }

    private static void requireColumns(String tableName, Map<String, ?> columns, Collection<String> wanted, String what) {
        for (String column : wanted) {
            if (!columns.containsKey(column)) {
                throw new IllegalArgumentException(what + ": bảng " + tableName + " không có cột " + column);
            }
        }
    }

    private static void requireColumns(String tableName, List<String> columns, Collection<String> wanted, String what) {
        for (String column : wanted) {
            if (!columns.contains(column)) {
                throw new IllegalArgumentException(what + ": bảng " + tableName + " không có cột " + column);
            }
        }
    }

    static String normalize(String name) {
        return name.replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT);
    }

    /**
     * Hợp mọi trường xuất hiện trong dữ liệu API → cột DB. {@code fieldMap} (tường minh) luôn thắng.
     * {@code autoMap} khớp theo tên nhưng BỎ QUA mọi cột {@code *_ID}: ID nguồn mà rơi vào cột sinh
     * bằng sequence thì join với bảng con ra rỗng — cột ID chỉ ghi khi khai tường minh.
     */
    private Mapping buildMapping(String tableName, Map<String, String> fieldMap, boolean autoMap,
                                 Map<String, Integer> columnTypes, String idColumn, List<LookupRuntime> lookups,
                                 List<JsonNode> records) {
        Map<String, LookupRuntime> lookupByColumn = new LinkedHashMap<>();
        Set<String> lookupFields = new LinkedHashSet<>();
        for (LookupRuntime lookup : lookups) {
            lookupByColumn.put(lookup.column, lookup);
            lookupFields.add(lookup.field);
        }

        Map<String, String> explicit = explicitMapping(tableName, fieldMap, columnTypes, idColumn);
        Map<String, String> byNormalized = autoMap ? normalizedColumns(columnTypes, idColumn) : Map.of();

        Map<String, String> fieldToColumn = new LinkedHashMap<>();
        Set<String> unmapped = new LinkedHashSet<>();
        Set<String> usedColumns = new LinkedHashSet<>(lookupByColumn.keySet());
        for (JsonNode apiRecord : records) {
            apiRecord.fieldNames().forEachRemaining(field -> {
                // Trường dùng cho lookup thì không tự map; nhưng nếu fieldMap khai tường minh (vd vừa lưu mã vừa tra ID) thì vẫn map.
                if (fieldToColumn.containsKey(field) || unmapped.contains(field)
                        || (lookupFields.contains(field) && !explicit.containsKey(field))) {
                    return;
                }
                String column = explicit.getOrDefault(field, byNormalized.get(normalize(field)));
                bindField(tableName, field, column, fieldToColumn, unmapped, usedColumns);
            });
        }
        Map<String, String> columnToField = new LinkedHashMap<>();
        fieldToColumn.forEach((field, column) -> columnToField.put(column, field));
        return new Mapping(columnToField, lookupByColumn, new ArrayList<>(usedColumns), unmapped);
    }

    /** Chỉ các cột tự map được theo tên: bỏ cột do tiến trình tự điền, cột ID sinh bằng sequence và mọi cột *_ID. */
    private static Map<String, String> normalizedColumns(Map<String, Integer> columnTypes, String idColumn) {
        Map<String, String> byNormalized = new LinkedHashMap<>();
        for (String column : columnTypes.keySet()) {
            if (!MANAGED_COLUMNS.contains(column) && !column.equals(idColumn) && !column.endsWith("_ID")) {
                byNormalized.put(normalize(column), column);
            }
        }
        return byNormalized;
    }

    /** fieldMap: trường API → cột DB (đã kiểm cột có trong bảng và không phải cột tiến trình tự điền). */
    private Map<String, String> explicitMapping(String tableName, Map<String, String> fieldMap,
                                                Map<String, Integer> columnTypes, String idColumn) {
        Map<String, String> explicit = new LinkedHashMap<>();
        if (fieldMap == null) {
            return explicit;
        }
        fieldMap.forEach((field, column) -> {
            String target = validateIdentifier(column);
            if (!columnTypes.containsKey(target) || MANAGED_COLUMNS.contains(target) || target.equals(idColumn)) {
                throw new IllegalArgumentException("fieldMap trỏ tới cột không hợp lệ của " + tableName + ": " + column);
            }
            explicit.put(field, target);
        });
        return explicit;
    }

    private static void bindField(String tableName, String field, String column, Map<String, String> fieldToColumn,
                                  Set<String> unmapped, Set<String> usedColumns) {
        if (column == null) {
            unmapped.add(field);
        } else if (!usedColumns.add(column)) {
            throw new IllegalStateException("Hai trường API cùng map vào cột " + column + " của " + tableName
                    + " — dùng fieldMap để chỉ rõ");
        } else {
            fieldToColumn.put(field, column);
        }
    }

    /**
     * Một dòng chỉ mang các cột mà bản ghi API CÓ trường. Trường vắng = giữ giá trị cũ (không đưa vào
     * MERGE ... UPDATE); trường có giá trị null tường minh thì ghi NULL.
     *
     * @throws IllegalArgumentException khi phải bỏ bản ghi (thiếu khoá, sai kiểu, không tra được mã)
     */
    private Row toRow(int index, JsonNode apiRecord, Mapping mapping, Map<String, Integer> columnTypes,
                      List<String> required) {
        List<String> columns = new ArrayList<>();
        List<Object> values = new ArrayList<>();
        for (String column : mapping.columns()) {
            LookupRuntime lookup = mapping.lookupByColumn().get(column);
            JsonNode node = apiRecord.get(lookup != null ? lookup.field : mapping.columnToField().get(column));
            if (node == null) {
                continue;
            }
            columns.add(column);
            values.add(lookup != null ? lookup.resolve(node) : convert(node, columnTypes.get(column), column));
        }
        for (String column : required) {
            int at = columns.indexOf(column);
            // Chuỗi rỗng cũng là thiếu: Oracle coi '' là NULL, MERGE không bao giờ khớp và sẽ chèn trùng mỗi lần chạy.
            if (at < 0 || values.get(at) == null || (values.get(at) instanceof String s && s.isBlank())) {
                throw new IllegalArgumentException("thiếu giá trị cột " + column);
            }
        }
        return new Row(index, columns, values.toArray());
    }

    // ---------- Lookup mã → ID nội bộ ----------

    private List<LookupRuntime> buildLookups(TableConfig table, String owner, String tableName,
                                             Map<String, Integer> columnTypes, String idColumn) {
        if (table.lookups() == null) {
            return List.of();
        }
        List<LookupRuntime> result = new ArrayList<>();
        for (Lookup lookup : table.lookups()) {
            if (isBlank(lookup.column()) || isBlank(lookup.field()) || isBlank(lookup.table())
                    || isBlank(lookup.codeColumn()) || isBlank(lookup.idColumn())) {
                throw new IllegalArgumentException("lookups của " + tableName
                        + " phải đủ: column, field, table, codeColumn, idColumn");
            }
            String column = validateIdentifier(lookup.column());
            if (!columnTypes.containsKey(column) || column.equals(idColumn) || MANAGED_COLUMNS.contains(column)) {
                throw new IllegalArgumentException("lookups trỏ tới cột không hợp lệ của " + tableName + ": " + column);
            }
            String lookupOwner = isBlank(lookup.schema()) ? owner : validateIdentifier(lookup.schema());
            String sql = "SELECT " + quoteIdentifier(validateIdentifier(lookup.idColumn()))
                    + " FROM " + qualify(lookupOwner, validateIdentifier(lookup.table()))
                    + WHERE + quoteIdentifier(validateIdentifier(lookup.codeColumn())) + " = ?";
            result.add(new LookupRuntime(column, lookup.field(), lookup.table().toUpperCase(Locale.ROOT), sql));
        }
        return result;
    }

    /**
     * Tra ID theo mã, có cache theo lượt chạy (kể cả mã không tra được / mã trùng, để khỏi hỏi lại).
     * Mã khớp NHIỀU dòng thì coi là không tra được: chọn đại một dòng sẽ gắn nhầm ID mà không ai biết.
     */
    private final class LookupRuntime {
        private static final Object NO_MATCH = new Object();
        private static final Object MANY_MATCHES = new Object();

        private final String column;
        private final String field;
        private final String table;
        private final String sql;
        private final Map<String, Object> cache = new LinkedHashMap<>();
        private final Set<String> missing = new LinkedHashSet<>();

        private LookupRuntime(String column, String field, String table, String sql) {
            this.column = column;
            this.field = field;
            this.table = table;
            this.sql = sql;
        }

        /** @return ID tra được; null nếu API gửi mã rỗng/null (xoá tham chiếu). */
        Object resolve(JsonNode node) {
            String code = node.isNull() ? "" : node.asText().trim();
            if (code.isEmpty()) {
                return null;
            }
            Object id = cache.computeIfAbsent(code, c -> {
                List<Object> found = jdbcTemplate.queryForList(sql, Object.class, c);
                return pickMatch(found);
            });
            if (id == NO_MATCH || id == MANY_MATCHES) {
                missing.add(code);
                throw new IllegalArgumentException((id == NO_MATCH ? "không tra được " : "mã trùng nhiều dòng trong ")
                        + table + " theo mã '" + code + "' (cột " + column + ")");
            }
            return id;
        }

        private static Object pickMatch(List<Object> found) {
            if (found.isEmpty()) {
                return NO_MATCH;
            }
            return found.size() > 1 ? MANY_MATCHES : found.get(0);
        }

        void logMissing(String tableName) {
            if (!missing.isEmpty()) {
                logger.warn("Bảng {}: {} mã không tra được (thiếu hoặc trùng) trong {} nên bỏ các bản ghi liên quan, ví dụ: {}", tableName,
                        missing.size(), table, missing.stream().limit(MAX_LOGGED * 4L).toList());
            }
        }
    }

    // ---------- Ghi DB (trong 1 transaction / bảng) ----------

    private void write(WritePlan plan, List<Row> rows, TransactionStatus status) {
        // Mốc lấy theo đồng hồ DB (cùng nguồn với SYNCED_AT = LOCALTIMESTAMP) để khỏi lệch giờ JVM ↔ DB.
        Timestamp startMark = plan.softDelete() ? currentDbSecond() : null;

        if (plan.replaceAll()) {
            // Safe: plan.qualified() dựng bởi qualify() từ tên bảng/schema đã qua validateIdentifier (regex
            // [A-Z][A-Z0-9_$#]*) rồi quoteIdentifier; JDBC không bind được định danh. Không có giá trị người dùng nào được ghép.
            int deleted = jdbcTemplate.update("DELETE FROM " + plan.qualified());
            logger.info("Bảng {}: replaceAll — xoá {} dòng cũ trước khi chèn lại", plan.tableName(), deleted);
        } else if (plan.replaceBy() != null) {
            deleteChildren(plan, rows);
        }

        // Ghi theo ĐÚNG thứ tự của API: gom các dòng LIỀN NHAU có cùng tập cột thành một lượt. Không gom theo tập cột
        // trên toàn bộ dữ liệu — cùng một khoá xuất hiện 2 lần với tập trường khác nhau thì bản ghi đứng sau phải thắng.
        Map<List<String>, String> sqlByColumns = new LinkedHashMap<>();
        List<Row> run = new ArrayList<>();
        for (Row row : rows) {
            if (!run.isEmpty() && !run.get(0).columns().equals(row.columns())) {
                writeRun(plan, sqlByColumns, run, status);
                run = new ArrayList<>();
            }
            run.add(row);
        }
        if (!run.isEmpty()) {
            writeRun(plan, sqlByColumns, run, status);
        }

        if (plan.softDelete()) {
            softDelete(plan, startMark);
        }
    }

    private void writeRun(WritePlan plan, Map<List<String>, String> sqlByColumns, List<Row> run,
                          TransactionStatus status) {
        List<String> columns = run.get(0).columns();
        String sql = sqlByColumns.computeIfAbsent(columns,
                c -> plan.keys().isEmpty() ? buildInsert(plan, c) : buildMerge(plan, c));
        int[] argTypes = columns.stream().mapToInt(c -> argType(plan.columnTypes().get(c))).toArray();
        writeBatches(plan, sql, argTypes, run, status);
    }

    /**
     * Giờ DB, CẮT VỀ GIÂY. SYNCED_AT của các bảng SYNC_* là kiểu DATE (chỉ tới giây) còn LOCALTIMESTAMP có phần
     * lẻ giây: lấy nguyên LOCALTIMESTAMP làm mốc thì dòng vừa ghi trong cùng giây (SYNCED_AT 14:48:55 &lt; mốc
     * 14:48:55.420) bị soft-delete ngay sau khi đồng bộ.
     */
    Timestamp currentDbSecond() {
        return jdbcTemplate.queryForObject("SELECT CAST(LOCALTIMESTAMP AS DATE) FROM DUAL", Timestamp.class);
    }

    /**
     * Xoá con theo cha rồi chèn lại, để chạy lần nào cũng ra đúng tập dòng hiện tại của nguồn.
     * Chỉ xoá con của những cha CÓ MẶT trong dữ liệu lần này — cha hết con ở nguồn thì dùng {@code replaceAll}.
     */
    private void deleteChildren(WritePlan plan, List<Row> rows) {
        Set<Object> parents = new LinkedHashSet<>();
        for (Row row : rows) {
            parents.add(row.values()[row.columns().indexOf(plan.replaceBy())]);
        }
        // Safe: bảng qua qualify() và cột replaceBy qua validateIdentifier + quoteIdentifier (cùng regex whitelist,
        // đã kiểm cột có trong bảng ở syncTable); giá trị cha đi qua tham số bind `?`, không ghép vào chuỗi.
        String sql = "DELETE FROM " + plan.qualified() + WHERE + quoteIdentifier(plan.replaceBy()) + " = ?";
        int type = argType(plan.columnTypes().get(plan.replaceBy()));
        List<Object[]> args = parents.stream().map(p -> new Object[]{p}).toList();
        for (int from = 0; from < args.size(); from += plan.batchSize()) {
            jdbcTemplate.batchUpdate(sql, args.subList(from, Math.min(from + plan.batchSize(), args.size())),
                    new int[]{type});
        }
    }

    /**
     * Một dòng lỗi (vd ORA-12899) làm hỏng cả batch. Dò lại từng dòng để biết KHOÁ của dòng nào lỗi rồi
     * ném — transaction của bảng rollback, không để bảng đồng bộ dở.
     *
     * <p>Batch hỏng giữa chừng thì các dòng đứng trước dòng lỗi đã được ghi. Phải quay về savepoint đặt trước
     * batch rồi mới dò, nếu không dò lại sẽ báo nhầm cả dòng lành (vd INSERT trùng chính bản vừa ghi dở).</p>
     */
    private void writeBatches(WritePlan plan, String sql, int[] argTypes, List<Row> rows, TransactionStatus status) {
        for (int from = 0; from < rows.size(); from += plan.batchSize()) {
            List<Row> chunk = rows.subList(from, Math.min(from + plan.batchSize(), rows.size()));
            Object savepoint = createSavepoint(status);
            try {
                jdbcTemplate.batchUpdate(sql, chunk.stream().map(Row::values).toList(), argTypes);
                releaseSavepoint(status, savepoint);
            } catch (DataAccessException batchError) {
                restoreBeforeBatch(plan, status, savepoint);
                throw failedBatch(plan, sql, argTypes, chunk, batchError);
            }
        }
    }

    private void restoreBeforeBatch(WritePlan plan, TransactionStatus status, Object savepoint) {
        if (savepoint != null) {
            status.rollbackToSavepoint(savepoint);
        } else {
            logger.warn("Bảng {}: transaction không hỗ trợ savepoint — danh sách dòng lỗi có thể thừa dòng lành",
                    plan.tableName());
        }
    }

    /** Ghi lại từng dòng của batch hỏng để biết khoá của dòng nào lỗi; trả exception để ném (rollback cả bảng). */
    private IllegalStateException failedBatch(WritePlan plan, String sql, int[] argTypes, List<Row> chunk,
                                              DataAccessException batchError) {
        List<String> failures = new ArrayList<>();
        for (Row row : chunk) {
            try {
                jdbcTemplate.update(sql, row.values(), argTypes);
            } catch (DataAccessException rowError) {
                String where = describe(plan, row);
                logger.error("Bảng {}: dòng lỗi [{}]: {}", plan.tableName(), where, rootMessage(rowError));
                failures.add(where);
                if (failures.size() >= MAX_FAILED_ROWS) {
                    break;
                }
            }
        }
        return new IllegalStateException("Ghi bảng " + plan.tableName() + " lỗi, đã rollback. Dòng lỗi: "
                + (failures.isEmpty() ? "không tách được (" + rootMessage(batchError) + ")" : failures), batchError);
    }

    /** @return savepoint, hoặc null nếu transaction manager không hỗ trợ (chỉ ảnh hưởng độ chính xác khi dò dòng lỗi). */
    private static Object createSavepoint(TransactionStatus status) {
        try {
            return status.createSavepoint();
        } catch (TransactionException ex) {
            return null;
        }
    }

    private static void releaseSavepoint(TransactionStatus status, Object savepoint) {
        if (savepoint != null) {
            try {
                status.releaseSavepoint(savepoint);
            } catch (TransactionException ignored) {
                // Oracle không hỗ trợ release; savepoint tự mất khi commit.
            }
        }
    }

    private void softDelete(WritePlan plan, Timestamp startMark) {
        if (plan.skipped() > 0) {
            logger.warn("Bảng {}: có {} bản ghi bị bỏ qua nên KHÔNG chạy soft-delete (tránh khoá nhầm dòng chưa kịp cập nhật)",
                    plan.tableName(), plan.skipped());
            return;
        }
        StringBuilder sql = new StringBuilder("UPDATE ").append(plan.qualified())
                .append(" SET ").append(quoteIdentifier(COL_STATUS)).append(" = 0");
        if (plan.columnTypes().containsKey(COL_UPDATED_BY)) {
            sql.append(", ").append(quoteIdentifier(COL_UPDATED_BY)).append(" = '").append(SYNC_USER).append("'");
        }
        if (plan.columnTypes().containsKey(COL_UPDATED_AT)) {
            sql.append(", ").append(quoteIdentifier(COL_UPDATED_AT)).append(ASSIGN_NOW);
        }
        sql.append(WHERE).append(quoteIdentifier(COL_SYNCED_AT)).append(" < ?")
                .append(" AND (").append(quoteIdentifier(COL_STATUS)).append(" IS NULL OR ")
                .append(quoteIdentifier(COL_STATUS)).append(" <> 0)");
        int updated = jdbcTemplate.update(sql.toString(), startMark);
        logger.info("Bảng {}: soft-delete {} dòng không còn ở nguồn", plan.tableName(), updated);
    }

    private static String describe(WritePlan plan, Row row) {
        List<String> parts = new ArrayList<>();
        List<String> idColumns = plan.keys().isEmpty() && plan.replaceBy() != null
                ? List.of(plan.replaceBy()) : plan.keys();
        for (String column : idColumns) {
            parts.add(column + "=" + row.values()[row.columns().indexOf(column)]);
        }
        parts.add("bản ghi #" + row.index());
        return String.join(", ", parts);
    }

    private static String rootMessage(Throwable ex) {
        Throwable root = ex;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        return root.getMessage();
    }

    // ---------- Type conversion ----------

    private static int argType(int sqlType) {
        return switch (sqlType) {
            // 100/101 = BINARY_FLOAT/BINARY_DOUBLE của Oracle
            case Types.NUMERIC, Types.DECIMAL, Types.INTEGER, Types.BIGINT, Types.SMALLINT, Types.TINYINT,
                 Types.FLOAT, Types.DOUBLE, Types.REAL, 100, 101 -> Types.NUMERIC;
            // -101/-102 = TIMESTAMP WITH TIME ZONE / WITH LOCAL TIME ZONE của Oracle (không có trong java.sql.Types)
            case Types.DATE, Types.TIMESTAMP, Types.TIMESTAMP_WITH_TIMEZONE, -101, -102 -> Types.TIMESTAMP;
            case Types.CLOB, Types.NCLOB -> Types.CLOB;
            default -> Types.VARCHAR;
        };
    }

    static Object convert(JsonNode node, int sqlType, String column) {
        if (node == null || node.isNull() || node.isMissingNode()) {
            return null;
        }
        int type = argType(sqlType);
        if (node.isContainerNode()) {
            return type == Types.VARCHAR || type == Types.CLOB ? node.toString() : failType(column, node);
        }
        return switch (type) {
            case Types.NUMERIC -> toNumber(node, column);
            case Types.TIMESTAMP -> toTimestampOrNull(node, column);
            default -> node.asText();
        };
    }

    private static Object toNumber(JsonNode node, String column) {
        if (node.isBoolean()) {
            return node.asBoolean() ? BigDecimal.ONE : BigDecimal.ZERO;
        }
        String text = node.asText().trim();
        if (text.isEmpty()) {
            return null;
        }
        try {
            return node.isNumber() ? node.decimalValue() : new BigDecimal(text);
        } catch (NumberFormatException ex) {
            return failType(column, node);
        }
    }

    private static Timestamp toTimestampOrNull(JsonNode node, String column) {
        String text = node.asText().trim();
        return text.isEmpty() ? null : toTimestamp(node, text, column);
    }

    private static Timestamp toTimestamp(JsonNode node, String text, String column) {
        if (node.isNumber()) {
            return Timestamp.from(Instant.ofEpochMilli(node.asLong()));
        }
        try {
            return Timestamp.from(OffsetDateTime.parse(text).toInstant());
        } catch (DateTimeParseException ignored) {
            // thử dạng không offset bên dưới
        }
        for (DateTimeFormatter f : LOCAL_DATE_TIME_FORMATS) {
            try {
                return Timestamp.valueOf(LocalDateTime.parse(text, f));
            } catch (DateTimeParseException ignored) {
                // thử format kế
            }
        }
        for (DateTimeFormatter f : LOCAL_DATE_FORMATS) {
            try {
                return Timestamp.valueOf(LocalDate.parse(text, f).atStartOfDay());
            } catch (DateTimeParseException ignored) {
                // thử format kế
            }
        }
        return (Timestamp) failType(column, node);
    }

    private static Object failType(String column, JsonNode node) {
        throw new IllegalArgumentException("Cột " + column + " không nhận được giá trị: " + node);
    }

    // ---------- SQL ----------

    private static String sourceSelect(List<String> columns, Map<String, Integer> columnTypes) {
        // Alias c0..cn thay tên cột để không đụng từ khoá Oracle. Bind được ép kiểu theo cột đích để DB không
        // phải đoán kiểu của `?` trong select-list (nhất là khi bind NULL).
        StringBuilder sb = new StringBuilder("SELECT ");
        for (int i = 0; i < columns.size(); i++) {
            sb.append(i > 0 ? ", " : "").append(castBind(columnTypes.get(columns.get(i)))).append(" c").append(i);
        }
        return sb.append(" FROM DUAL").toString();
    }

    private static String castBind(int sqlType) {
        return switch (argType(sqlType)) {
            case Types.NUMERIC -> "CAST(? AS NUMBER)";
            case Types.TIMESTAMP -> "CAST(? AS TIMESTAMP)";
            case Types.CLOB -> "CAST(? AS CLOB)";
            default -> "CAST(? AS VARCHAR2(4000))";
        };
    }

    private String buildInsert(WritePlan plan, List<String> columns) {
        List<String> names = new ArrayList<>();
        List<String> values = new ArrayList<>();
        if (plan.idColumn() != null) {
            names.add(quoteIdentifier(plan.idColumn()));
            values.add(quoteIdentifier(plan.sequence()) + ".NEXTVAL");
        }
        for (String column : columns) {
            names.add(quoteIdentifier(column));
            values.add("?");
        }
        addAuditInsert(plan, columns, names, values);
        return "INSERT INTO " + plan.qualified() + " (" + String.join(", ", names) + ") VALUES ("
                + String.join(", ", values) + ")";
    }

    private String buildMerge(WritePlan plan, List<String> columns) {
        StringBuilder on = new StringBuilder();
        for (String key : plan.keys()) {
            on.append(on.isEmpty() ? "" : " AND ")
                    .append("t.").append(quoteIdentifier(key)).append(" = s.c").append(columns.indexOf(key));
        }

        List<String> updates = new ArrayList<>();
        for (int i = 0; i < columns.size(); i++) {
            if (!plan.keys().contains(columns.get(i))) {
                updates.add("t." + quoteIdentifier(columns.get(i)) + " = s.c" + i);
            }
        }
        if (activateStatus(plan, columns)) {
            updates.add("t." + quoteIdentifier(COL_STATUS) + " = 1");
        }
        addAuditUpdate(plan.columnTypes(), updates);

        List<String> names = new ArrayList<>();
        List<String> values = new ArrayList<>();
        if (plan.idColumn() != null) {
            names.add(quoteIdentifier(plan.idColumn()));
            values.add(quoteIdentifier(plan.sequence()) + ".NEXTVAL");
        }
        for (int i = 0; i < columns.size(); i++) {
            names.add(quoteIdentifier(columns.get(i)));
            values.add("s.c" + i);
        }
        addAuditInsert(plan, columns, names, values);

        StringBuilder sql = new StringBuilder("MERGE INTO ").append(plan.qualified()).append(" t USING (")
                .append(sourceSelect(columns, plan.columnTypes())).append(") s ON (").append(on).append(")");
        if (!updates.isEmpty()) {
            sql.append(" WHEN MATCHED THEN UPDATE SET ").append(String.join(", ", updates));
        }
        return sql.append(" WHEN NOT MATCHED THEN INSERT (").append(String.join(", ", names))
                .append(") VALUES (").append(String.join(", ", values)).append(")").toString();
    }

    /** Có soft-delete thì dòng xuất hiện lại ở nguồn phải được bật lại (STATUS=1), trừ khi API tự gửi STATUS. */
    private static boolean activateStatus(WritePlan plan, List<String> columns) {
        return plan.softDelete() && !columns.contains(COL_STATUS);
    }

    private static void addAuditInsert(WritePlan plan, List<String> columns, List<String> names, List<String> values) {
        Map<String, String> audit = new LinkedHashMap<>();
        audit.put(COL_CREATED_BY, "'" + SYNC_USER + "'");
        audit.put(COL_CREATED_AT, NOW);
        audit.put(COL_UPDATED_BY, "'" + SYNC_USER + "'");
        audit.put(COL_UPDATED_AT, NOW);
        audit.put(COL_SYNCED_AT, NOW);
        audit.forEach((column, expr) -> {
            if (plan.columnTypes().containsKey(column)) {
                names.add(quoteIdentifier(column));
                values.add(expr);
            }
        });
        if (activateStatus(plan, columns)) {
            names.add(quoteIdentifier(COL_STATUS));
            values.add("1");
        }
    }

    private static void addAuditUpdate(Map<String, Integer> columnTypes, List<String> updates) {
        if (columnTypes.containsKey(COL_UPDATED_BY)) {
            updates.add("t." + quoteIdentifier(COL_UPDATED_BY) + " = '" + SYNC_USER + "'");
        }
        if (columnTypes.containsKey(COL_UPDATED_AT)) {
            updates.add("t." + quoteIdentifier(COL_UPDATED_AT) + ASSIGN_NOW);
        }
        if (columnTypes.containsKey(COL_SYNCED_AT)) {
            updates.add("t." + quoteIdentifier(COL_SYNCED_AT) + ASSIGN_NOW);
        }
    }

    // ---------- Misc ----------

    private String validateIdentifier(String identifier) {
        String normalized = identifier == null ? "" : identifier.trim().toUpperCase(Locale.ROOT);
        if (!ORACLE_IDENTIFIER.matcher(normalized).matches()) {
            throw new IllegalArgumentException("Invalid Oracle identifier: " + identifier);
        }
        return normalized;
    }

    private static String qualify(String owner, String table) {
        return owner == null ? quoteIdentifier(table) : quoteIdentifier(owner) + "." + quoteIdentifier(table);
    }

    private static String quoteIdentifier(String identifier) {
        return "\"" + identifier.replace("\"", "\"\"") + "\"";
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    /** Một dòng sẽ ghi: chỉ các cột mà bản ghi API có trường. */
    private record Row(int index, List<String> columns, Object[] values) {
        // Record chứa mảng: equals/hashCode/toString mặc định so tham chiếu mảng, nên phải so theo nội dung.
        @Override
        public boolean equals(Object other) {
            return other instanceof Row row && index == row.index && columns.equals(row.columns)
                    && Arrays.equals(values, row.values);
        }

        @Override
        public int hashCode() {
            return Objects.hash(index, columns, Arrays.hashCode(values));
        }

        @Override
        public String toString() {
            return "Row[index=" + index + ", columns=" + columns + ", values=" + Arrays.toString(values) + "]";
        }
    }

    /** Tuỳ chọn của một mục đã kiểm: tên cột đã qua validateIdentifier. */
    private record Options(List<String> keys, String replaceBy, boolean replaceAll, boolean softDelete,
                           String idColumn, String sequence, boolean autoMap) {
        boolean replaceMode() {
            return replaceBy != null || replaceAll;
        }
    }

    private record Prepared(List<Row> rows, int skipped) {
    }

    private record Mapping(Map<String, String> columnToField, Map<String, LookupRuntime> lookupByColumn,
                           List<String> columns, Set<String> unmapped) {
    }

    private record WritePlan(String qualified, String tableName, List<String> keys, String replaceBy,
                             boolean replaceAll, boolean softDelete, String idColumn, String sequence,
                             Map<String, Integer> columnTypes, int batchSize, int skipped) {
    }

    /** Một trang kết quả: bản ghi + tổng số (null nếu không khai totalField). */
    private record Page(List<JsonNode> items, Long total) {
    }

    record SyncConfig(String schema, Integer batchSize, List<TableConfig> tables) {
    }

    /**
     * @param endpoint   ITG_ENDPOINT.CODE (ACTIVE=1, ENDPOINT_TYPE=EXTERNAL_SYNC)
     * @param input      tham số truyền vào template của endpoint (${input.x})
     * @param itemsField khoá trong RESPONSE_EXTRACT chứa mảng bản ghi (mặc định "items")
     * @param paging     không khai = gọi 1 lần
     * @param fieldMap   trường API → cột DB
     * @param autoMap    khớp thêm theo tên cột (bỏ qua cột *_ID)
     * @param lookups    cột trỏ sang bảng nội bộ, tra ID theo mã
     * @param replaceBy  cột cha: xoá con của các cha có mặt rồi chèn lại (bảng lá không có khoá nguồn)
     * @param replaceAll xoá TOÀN BỘ bảng rồi chèn lại (nguồn là snapshot đầy đủ; cha hết con cũng sạch)
     * @param regenerateId xác nhận chấp nhận ID đổi số khi dùng replaceBy/replaceAll cùng idColumn
     * @param softDelete dòng không còn ở nguồn thì STATUS=0 (cần STATUS, SYNCED_AT, keyColumns)
     */
    record TableConfig(String table, String endpoint, Map<String, Object> input, String itemsField, Paging paging,
                       List<String> keyColumns, Map<String, String> fieldMap, Boolean autoMap, List<Lookup> lookups,
                       String replaceBy, Boolean replaceAll, Boolean regenerateId, Boolean softDelete,
                       String idColumn, String sequence, Boolean enabled) {
    }

    /** @param totalField khoá trong RESPONSE_EXTRACT chứa tổng số bản ghi (tuỳ chọn, để dừng sớm + đối soát) */
    record Paging(Integer size, Integer startPage, Integer maxPages, String totalField) {
    }

    record Lookup(String column, String field, String schema, String table, String codeColumn, String idColumn) {
    }
}
