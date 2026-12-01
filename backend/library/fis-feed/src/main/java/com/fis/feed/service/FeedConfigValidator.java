package com.fis.feed.service;

import com.fis.feed.config.FeedProperties;
import com.fis.feed.dto.FeedConfigDto;
import com.fis.feed.dto.FeedFieldDto;
import com.fis.feed.entity.FeedConfig;
import com.fis.feed.model.FeedConfigException;
import com.fis.feed.model.FeedFieldDef;
import com.fis.feed.model.FeedKeyStyle;
import com.fis.feed.model.FeedKind;
import com.fis.feed.repository.FeedConfigRepository;
import com.fis.feed.schema.FeedSchemaGuard;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Kiểm một cấu hình feed trước khi lưu (spec chốt §5) và chuẩn hoá giá trị mặc định tại chỗ. Mọi lỗi là
 * {@link FeedConfigException} mang message key để tầng API dịch i18n. KHÔNG có đường nhận SQL tự do: nguồn chỉ là mã
 * loại chứng từ / tên bảng / mã báo cáo đã tồn tại, tên cột phải có trong {@code USER_TAB_COLUMNS}.
 */
@Component
public class FeedConfigValidator {

    static final Pattern TOPIC = Pattern.compile("^[a-zA-Z0-9._-]{1,249}$");
    /** TARGET_TABLE (giá trị trường {@code bang}) giữ snake. */
    static final Pattern TARGET_TABLE = Pattern.compile("^[a-z][a-z0-9_]{0,99}$");
    /** TARGET_NAME nhập được cả snake_case lẫn camelCase (§9): không dấu, chữ đầu thường. */
    static final Pattern TARGET_NAME = Pattern.compile("^[a-z]\\w{0,99}$");
    private static final Pattern CONNECTION = Pattern.compile("^[a-zA-Z0-9_-]{1,50}$");
    private static final String DEFAULT_CONNECTION = "dwh";
    private static final int MAX_REF = 100;
    private static final int MAX_FIELD_REF = 60;

    private final FeedConfigRepository repository;
    private final FeedSchemaGuard guard;
    private final FeedSourceMetadata metadata;
    private final FeedProperties properties;

    public FeedConfigValidator(FeedConfigRepository repository, FeedSchemaGuard guard, FeedSourceMetadata metadata,
                               FeedProperties properties) {
        this.repository = repository;
        this.guard = guard;
        this.metadata = metadata;
        this.properties = properties;
    }

    /** Bảng gốc để kiểm {@code FILTER_COLUMN}: DOC_HEADER / bảng TABLE / REPORT_INSTANCE. */
    public String baseTable(String kind, String ref) {
        return switch (kind) {
            case FeedKind.DOC -> "DOC_HEADER";
            case FeedKind.REPORT -> "REPORT_INSTANCE";
            default -> guard.feedTable(ref);
        };
    }

    /** @param selfId id đang sửa (null khi tạo) để bỏ qua khi kiểm trùng khoá duy nhất */
    public void validate(FeedConfigDto dto, Long selfId) {
        general(dto);
        source(dto);
        unique(dto, selfId);
        fields(dto);
    }

    private void general(FeedConfigDto dto) {
        String kind = dto.getSourceKind() == null ? "" : dto.getSourceKind().trim().toUpperCase(Locale.ROOT);
        if (!FeedKind.KINDS.contains(kind)) {
            throw new FeedConfigException("feedConfig.validation.sourceKind.invalid", dto.getSourceKind());
        }
        dto.setSourceKind(kind);
        dto.setSourceRef(required(dto.getSourceRef(), "feedConfig.validation.sourceRef.required", MAX_REF));
        dto.setTargetTable(required(dto.getTargetTable(), "feedConfig.validation.targetTable.required", MAX_REF));
        if (!TARGET_TABLE.matcher(dto.getTargetTable()).matches()) {
            throw new FeedConfigException("feedConfig.validation.targetTable.invalid", dto.getTargetTable());
        }
        String style = FeedKeyStyle.parse(dto.getKeyStyle());
        if (style == null) {
            throw new FeedConfigException("feedConfig.validation.keyStyle.invalid", dto.getKeyStyle());
        }
        dto.setKeyStyle(style);
        dto.setSourceCode(required(dto.getSourceCode(), "feedConfig.validation.sourceCode.required", 30));
        dto.setSchemaVersion(blankTo(dto.getSchemaVersion(), "1.0"));
        if (dto.getSchemaVersion().length() > 20) {
            throw new FeedConfigException("feedConfig.validation.schemaVersion.invalid", dto.getSchemaVersion());
        }
        dto.setConnectionName(blankTo(dto.getConnectionName(), DEFAULT_CONNECTION));
        if (!CONNECTION.matcher(dto.getConnectionName()).matches()) {
            throw new FeedConfigException("feedConfig.validation.connection.invalid", dto.getConnectionName());
        }
        // S2: chỉ connection riêng cho Kho — không ghi được vào connection audit/notify/httplog/docevent...
        if (!properties.getAllowedConnections().contains(dto.getConnectionName())) {
            throw new FeedConfigException("feedConfig.validation.connection.notAllowed", dto.getConnectionName(),
                    String.join(", ", properties.getAllowedConnections()));
        }
        dto.setTopic(blankTo(dto.getTopic(), properties.getTopicPrefix() + dto.getTargetTable()));
        if (!TOPIC.matcher(dto.getTopic()).matches()) {
            throw new FeedConfigException("feedConfig.validation.topic.invalid", dto.getTopic());
        }
        // S2: bắt buộc tiền tố dtnn.dwh. — không ghi được vào topic nội bộ (dtnn.doc.cancelled, dtnn.audit.entity-change...)
        if (!dto.getTopic().startsWith(properties.getTopicPrefix()) || dto.getTopic().length() == properties.getTopicPrefix().length()) {
            throw new FeedConfigException("feedConfig.validation.topic.prefix", dto.getTopic(), properties.getTopicPrefix());
        }
        if (dto.getStatus() == null) {
            dto.setStatus(1);
        }
        if (dto.getStatus() != 0 && dto.getStatus() != 1) {
            throw new FeedConfigException("feedConfig.validation.status.invalid", dto.getStatus());
        }
        if (dto.getNote() != null && dto.getNote().length() > 1000) {
            throw new FeedConfigException("feedConfig.validation.note.tooLong");
        }
    }

    private void source(FeedConfigDto dto) {
        String kind = dto.getSourceKind();
        String ref = dto.getSourceRef();
        checkSourceExists(dto, kind, ref);
        boolean hasColumn = dto.getFilterColumn() != null && !dto.getFilterColumn().isBlank();
        boolean hasValues = dto.getFilterValues() != null && !dto.getFilterValues().isBlank();
        if (hasColumn != hasValues) {
            throw new FeedConfigException("feedConfig.validation.filter.incomplete");
        }
        if (hasColumn) {
            dto.setFilterColumn(guard.column(baseTable(kind, dto.getSourceRef()), dto.getFilterColumn()));
            dto.setFilterValues(String.join(",", com.fis.feed.model.FeedDefinition.splitValues(dto.getFilterValues())));
            if (dto.getFilterValues().length() > 500) {
                throw new FeedConfigException("feedConfig.validation.filter.tooLong");
            }
        } else {
            dto.setFilterColumn(null);
            dto.setFilterValues(null);
        }
    }

    private void checkSourceExists(FeedConfigDto dto, String kind, String ref) {
        if (FeedKind.DOC.equals(kind)) {
            requireExists(metadata.docTypeExists(ref), "feedConfig.validation.docType.unknown", ref);
        } else if (FeedKind.REPORT.equals(kind)) {
            requireExists(metadata.reportConfigExists(ref), "feedConfig.validation.report.unknown", ref);
        } else {
            dto.setSourceRef(guard.feedTable(ref)); // S1: allowlist
        }
    }

    private static void requireExists(boolean exists, String messageKey, String ref) {
        if (!exists) {
            throw new FeedConfigException(messageKey, ref);
        }
    }

    private void unique(FeedConfigDto dto, Long selfId) {
        Optional<FeedConfig> dup = repository.findBySourceKindAndSourceRefAndTargetTable(
                dto.getSourceKind(), dto.getSourceRef(), dto.getTargetTable());
        if (dup.isPresent() && !dup.get().getId().equals(selfId)) {
            throw new FeedConfigException("feedConfig.validation.duplicate", dto.getSourceRef(), dto.getTargetTable());
        }
    }

    /** Tên đã gặp khi duyệt các trường của một cấu hình (kiểm trùng + va chạm tên lưới/trường đầu). */
    private record FieldNames(Set<String> gridDefs, Set<String> headNames, Set<String> arrayNames, Set<String> seen) {
        FieldNames() {
            this(new HashSet<>(), new HashSet<>(), new HashSet<>(), new HashSet<>());
        }
    }

    private void fields(FeedConfigDto dto) {
        List<FeedFieldDto> fields = dto.getFields() == null ? List.of() : dto.getFields();
        FieldNames names = new FieldNames();
        String style = dto.getKeyStyle();
        int order = 0;
        for (FeedFieldDto f : fields) {
            normalize(f, style);
            // trùng tên so SAU chuẩn hoá về kiểu của cấu hình (so_phieu và soPhieu ra cùng một khoá)
            String out = FeedKeyStyle.apply(f.getTargetName(), style);
            f.setSortOrder(f.getSortOrder() == null ? ++order : f.getSortOrder());
            registerField(dto, f, out, names);
        }
        for (FeedFieldDto f : fields) {
            checkFieldRefs(dto, f, style, names);
        }
    }

    private void registerField(FeedConfigDto dto, FeedFieldDto f, String out, FieldNames names) {
        if (!names.seen().add(f.getGridKey() + "\u0000" + out)) {
            throw new FeedConfigException("feedConfig.validation.field.duplicate", f.getTargetName());
        }
        if (FeedKind.SLOT_GRID.equals(f.getTargetSlot())) {
            if (f.getGridKey() == null || f.getSourceRef() != null) {
                throw new FeedConfigException("feedConfig.validation.grid.shape", f.getTargetName());
            }
            if (!names.arrayNames().add(out)) {
                throw new FeedConfigException("feedConfig.validation.grid.nameCollision", f.getTargetName());
            }
            if (!names.gridDefs().add(f.getGridKey())) {
                throw new FeedConfigException("feedConfig.validation.grid.duplicate", f.getGridKey());
            }
            checkGridExists(dto, f.getGridKey());
        }
        if (f.getGridKey() == null) {
            names.headNames().add(out);
        }
    }

    private void checkFieldRefs(FeedConfigDto dto, FeedFieldDto f, String style, FieldNames names) {
        if (FeedKind.SLOT_GRID.equals(f.getTargetSlot())) {
            if (names.headNames().contains(FeedKeyStyle.apply(f.getTargetName(), style))) {
                throw new FeedConfigException("feedConfig.validation.grid.nameCollision", f.getTargetName());
            }
            return;
        }
        if (f.getSourceRef() == null) {
            throw new FeedConfigException("feedConfig.validation.field.sourceRef.required", f.getTargetName());
        }
        if (f.getGridKey() != null && !names.gridDefs().contains(f.getGridKey())) {
            throw new FeedConfigException("feedConfig.validation.grid.missingDef", f.getGridKey());
        }
        checkSourceRef(dto, f);
    }

    private void normalize(FeedFieldDto f, String keyStyle) {
        f.setGridKey(blankToNull(f.getGridKey()));
        f.setSourceRef(blankToNull(f.getSourceRef()));
        String slot = f.getTargetSlot() == null ? "" : f.getTargetSlot().trim().toUpperCase(Locale.ROOT);
        if (!FeedKind.SLOTS.contains(slot)) {
            throw new FeedConfigException("feedConfig.validation.slot.invalid", f.getTargetSlot());
        }
        f.setTargetSlot(slot);
        String name = f.getTargetName() == null ? "" : f.getTargetName().trim();
        if (!TARGET_NAME.matcher(name).matches() 
                // reservedNames so sau chuẩn hoá (SNAKE/CAMEL: về snake — chặn phien_ban lẫn phienBan; EN_CAMEL: bộ tiếng Anh)
                || FeedKeyStyle.isReserved(name, keyStyle)) {
            throw new FeedConfigException("feedConfig.validation.targetName.invalid", f.getTargetName());
        }
        f.setTargetName(name);
        if (f.getGridKey() != null && f.getGridKey().length() > MAX_FIELD_REF
                || f.getSourceRef() != null && f.getSourceRef().length() > MAX_REF) {
            throw new FeedConfigException("feedConfig.validation.field.tooLong", name);
        }
    }

    private void checkGridExists(FeedConfigDto dto, String gridKey) {
        boolean ok = switch (dto.getSourceKind()) {
            case FeedKind.DOC -> metadata.docGrids(dto.getSourceRef()).stream().anyMatch(g -> g.ref().equals(gridKey));
            case FeedKind.REPORT -> FeedKind.REPORT_ROWS.equals(gridKey);
            default -> false;
        };
        if (!ok) {
            throw new FeedConfigException("feedConfig.validation.grid.unknown", gridKey);
        }
    }

    private void checkSourceRef(FeedConfigDto dto, FeedFieldDto f) {
        String ref = f.getSourceRef();
        if (FeedFieldDef.isConstant(ref)) {
            return; // giá trị hằng "=abc": không đọc DB nên không có gì để đối chiếu (độ dài đã kiểm ở normalize)
        }
        switch (dto.getSourceKind()) {
            case FeedKind.TABLE -> guard.column(dto.getSourceRef(), ref);
            case FeedKind.REPORT -> {
                if (f.getGridKey() == null) {
                    guard.column("REPORT_INSTANCE", ref);
                } else if (ref.length() > MAX_FIELD_REF) { // FIELD_KEY dataset do JRXML đặt, không có danh mục để đối chiếu
                    throw new FeedConfigException("feedConfig.validation.field.tooLong", ref);
                }
            }
            default -> {
                Map<String, FeedSourceMetadata.FieldKeyMeta> known = metadata.fieldKeys(List.of(ref));
                if (!known.containsKey(ref) && !(f.getGridKey() == null && guard.hasColumn("DOC_HEADER", ref))) {
                    throw new FeedConfigException("feedConfig.validation.field.unknown", ref);
                }
            }
        }
    }

    private static String required(String v, String key, int max) {
        String t = v == null ? "" : v.trim();
        if (t.isEmpty() || t.length() > max) {
            throw new FeedConfigException(key);
        }
        return t;
    }

    private static String blankTo(String v, String dflt) {
        return v == null || v.isBlank() ? dflt : v.trim();
    }

    private static String blankToNull(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }
}
