package com.fis.feed.service;

import com.fis.feed.model.FeedDefinition;
import com.fis.feed.model.FeedFieldDef;
import com.fis.feed.model.FeedKeyStyle;
import com.fis.feed.model.FeedKeys;
import com.fis.feed.model.FeedKind;
import com.fis.feed.model.SourceRecord;
import com.fis.feed.model.SourceRecord.GridRow;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Xoay bản ghi nguồn (dọc, EAV) thành bản tin phẳng theo cấu hình (spec chốt §3): envelope + trường MAIN ở gốc +
 * {@code du_lieu} (DATA, luôn có) + mỗi lưới là một mảng ở gốc (luôn gửi cả bộ, dòng con có {@code so_dong}).
 * Mọi khoá (envelope, trường, tên mảng, {@code so_dong}) chuẩn hoá theo {@code FEED_CONFIG.KEY_STYLE} (§9), giá trị
 * không đổi. Trường không được cấu hình thì KHÔNG xuất hiện. Thuần hàm, không I/O.
 */
@Component
public class FeedRecordBuilder {

    /**
     * Mapper RIÊNG, mặc định {@code Include.ALWAYS}: ObjectMapper ứng dụng (MapperUtils) đặt {@code NON_NULL} nên
     * Map gửi thẳng sẽ MẤT trường null — trái spec §8 "trường đã cấu hình luôn có mặt" (E2E DEV lần 3, 02/11).
     * Cây {@link com.fasterxml.jackson.databind.node.ObjectNode} giữ {@code NullNode} và không chịu NON_NULL khi ghi.
     */
    private static final com.fasterxml.jackson.databind.ObjectMapper TREE = new com.fasterxml.jackson.databind.ObjectMapper();

    /** Bản tin dạng cây JSON giữ nguyên trường null — dùng cho Kafka và cho preview. */
    public static com.fasterxml.jackson.databind.node.ObjectNode toTree(Map<String, Object> message) {
        return TREE.valueToTree(message);
    }

    /** Luôn in đủ giây ({@code ...T10:15:00+07:00}); {@code OffsetDateTime.toString()} bỏ giây khi bằng 0. */
    private static final java.time.format.DateTimeFormatter ISO = java.time.format.DateTimeFormatter.ISO_OFFSET_DATE_TIME;

    public static final String F_TABLE = "bang";
    public static final String F_SOURCE_CODE = "ma_nguon";
    public static final String F_KEY = "khoa_nguon";
    public static final String F_VERSION = "phien_ban";
    public static final String F_UPDATED = "ngay_cap_nhat_nguon";
    public static final String F_DELETED = "da_xoa";
    public static final String F_STATUS = "trang_thai_nguon";
    public static final String F_DATA = "du_lieu";
    public static final String F_ROW_NO = "so_dong";

    public Map<String, Object> build(FeedDefinition def, SourceRecord rec) {
        String style = def.keyStyle();
        Map<String, Object> msg = envelope(def, rec, style);
        if (rec.hardDeleted()) {
            return msg; // xoá cứng: chỉ envelope + da_xoa=true
        }
        if (rec.approvalStatus() != null || !FeedKind.TABLE.equals(def.sourceKind())) {
            msg.put(FeedKeyStyle.fixedKey(F_STATUS, style), rec.approvalStatus());
        }
        fill(msg, def.headFields(), rec.head(), style);
        for (FeedFieldDef grid : def.gridDefs()) {
            List<FeedFieldDef> cols = def.gridFields(grid.gridKey());
            List<Object> rows = new java.util.ArrayList<>();
            for (GridRow row : rec.grids().getOrDefault(grid.gridKey(), List.of())) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put(FeedKeyStyle.fixedKey(F_ROW_NO, style), row.rowNo());
                fill(item, cols, row.cells(), style);
                rows.add(item);
            }
            msg.put(FeedKeyStyle.apply(grid.targetName(), style), rows);
        }
        return msg;
    }

    /** Bản tin cho bản ghi bị xoá cứng: chỉ envelope và {@code da_xoa=true}. */
    public Map<String, Object> buildDeleted(FeedDefinition def, String key) {
        return build(def, SourceRecord.hardDeleted(key));
    }

    private Map<String, Object> envelope(FeedDefinition def, SourceRecord rec, String style) {
        Map<String, Object> msg = new LinkedHashMap<>();
        msg.put(FeedKeyStyle.fixedKey(F_TABLE, style), def.targetTable());
        msg.put(FeedKeyStyle.fixedKey(F_SOURCE_CODE, style), def.sourceCode());
        msg.put(FeedKeyStyle.fixedKey(F_KEY, style), FeedKeys.sourceKey(def, rec.key()));
        msg.put(FeedKeyStyle.fixedKey(F_VERSION, style), def.schemaVersion());
        msg.put(FeedKeyStyle.fixedKey(F_UPDATED, style), rec.updatedAt() == null ? null : ISO.format(rec.updatedAt()));
        msg.put(FeedKeyStyle.fixedKey(F_DELETED, style), rec.deleted());
        return msg;
    }

    /** MAIN phẳng + DATA vào {@code du_lieu} (luôn có, rỗng thì {@code {}}). Thiếu giá trị ⇒ null. */
    private void fill(Map<String, Object> target, List<FeedFieldDef> fields, Map<String, Object> values,
                      String style) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (FeedFieldDef f : fields) {
            // SOURCE_REF "=abc" là giá trị hằng: không đọc DB
            Object v = f.isConstant() ? f.constantValue() : values.get(f.sourceRef());
            // null: trường đã cấu hình LUÔN có mặt; NULL/chuỗi rỗng đều ra null (bản tin là trạng thái đầy đủ, Kho phân biệt
            // "xoá giá trị" với "không cấu hình trường này")
            if (v instanceof String text && text.isEmpty() && !f.isConstant()) {
                v = null;
            }
            if (f.isData()) {
                data.put(FeedKeyStyle.apply(f.targetName(), style), v);
            } else {
                target.put(FeedKeyStyle.apply(f.targetName(), style), v);
            }
        }
        target.put(FeedKeyStyle.fixedKey(F_DATA, style), data);
    }
}
