package com.fis.report.service.execution;

import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.feed.service.FeedService;
import com.fis.report.jasper.RowTap;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.Session;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Clob;
import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Map;
import java.util.function.Function;

/**
 * Chép số liệu CHI TIẾT của một bản báo cáo vào {@code REPORT_INSTANCE_ATTR} — nguồn để tổng hợp báo
 * cáo cấp trên (Chi cục → Cục) từ các bản đã duyệt. Xuất Excel / In sau duyệt KHÔNG đọc bảng này mà
 * lấy file đã ký.
 *
 * <p>Chép ngay TRONG lần Jasper fill ra file sẽ ký (lập / sinh lại khi còn nháp) qua {@link RowTap}: query
 * chạy MỘT lần nên số liệu luôn khớp file, kể cả template dùng {@code $X{}} hay để Jasper tự điền giá trị mặc
 * định tham số (trước 08/10 chạy query 2 lần độc lập — lâu gấp đôi và có thể lệch). Sau Gửi duyệt là bất biến.
 * Ghi bằng JDBC batch qua {@link Session#doReturningWork} trong CÙNG transaction của bên gọi: mỗi ô một dòng
 * nên JPA từng entity (sequence allocationSize=1) quá chậm.</p>
 *
 * <p>Dòng = các {@code <field>} của dataset chính (khoá = tên field), đọc trước {@code filterExpression} /
 * {@code sortField}; dòng nhóm/TỔNG do Jasper tính nên không có.</p>
 *
 * <p>Định dạng {@code VALUE} theo quy ước {@code DOC_ATTR.VALUE}: số dấu chấm thập phân không phân cách
 * nghìn, ngày {@code YYYY-MM-DD}, BOOLEAN {@code 0/1}. Ô NULL không ghi dòng.</p>
 *
 * <p>Field {@value #DATA_DATE_FIELD} của dòng (ngày của dữ liệu, vd ngày kiểm nghiệm phiếu ngăn/lô) không ghi thành ô
 * mà vào cột {@code DATA_DATE} của MỌI ô cùng dòng — cấp trên tổng hợp lọc theo cột này (08/10).</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReportInstanceAttrWriter {

    private static final int FIELD_KEY_MAX = 60;
    private static final int VALUE_MAX = 2000;
    private static final int BATCH_SIZE = 500;
    private static final String DELETE_SQL = "DELETE FROM REPORT_INSTANCE_ATTR WHERE REPORT_INSTANCE_ID = ?";
    private static final String INSERT_SQL = "INSERT INTO REPORT_INSTANCE_ATTR "
            + "(REPORT_INSTANCE_ATTR_ID, REPORT_INSTANCE_ID, ROW_NO, FIELD_KEY, VALUE, CREATED_BY, CREATED_AT, DATA_DATE) "
            + "VALUES (SEQ_REPORT_INSTANCE_ATTR.NEXTVAL, ?, ?, ?, ?, ?, ?, ?)";
    /** Tên field (dataset JRXML) mang ngày của dữ liệu dòng ⇒ cột {@code DATA_DATE}. */
    static final String DATA_DATE_FIELD = "DATA_DATE";

    private final MessageHelper messageHelper;

    @PersistenceContext
    private EntityManager entityManager;

    /**
     * Feed sang Kho dữ liệu dùng chung: số liệu ghi bằng JDBC thô nên không có sự kiện Hibernate ⇒ báo tường minh
     * (FeedService tự hoãn tới afterCommit). Null (unit test dựng bằng {@code new}) thì bỏ qua.
     */
    private FeedService feedService;

    @Autowired(required = false)
    void setFeedService(FeedService feedService) {
        this.feedService = feedService;
    }

    /**
     * Xoá số liệu cũ của bản rồi chạy {@code fill} với một {@link RowTap.Handler} ghi TỪNG dòng của dataset chính
     * vào {@code REPORT_INSTANCE_ATTR} ngay lúc Jasper đọc — query của báo cáo chỉ chạy MỘT lần cho cả PDF lẫn số
     * liệu, nên hai thứ luôn khớp nhau.
     *
     * @param fill chạy xuất báo cáo, nhận handler để truyền xuống {@code ReportExecutionService#export}
     * @return kết quả của {@code fill}
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public <T> T capture(Long instanceId, Function<RowTap.Handler, T> fill) {
        String user = CoreUtils.getUsername();
        Timestamp now = Timestamp.valueOf(LocalDateTime.now(ZoneId.systemDefault()));
        int[] cells = {0};
        T result = entityManager.unwrap(Session.class).doReturningWork(conn -> {
            deleteRows(conn.prepareStatement(DELETE_SQL), instanceId);
            try (PreparedStatement ins = conn.prepareStatement(INSERT_SQL)) {
                // Tham số bất biến đặt 1 lần: JDBC giữ giá trị tham số qua addBatch/executeBatch cho tới khi
                // bị đặt lại (đã đo trên Oracle DEV + ojdbc11, kể cả khi vượt mốc executeBatch).
                ins.setLong(1, instanceId);
                ins.setString(5, user);
                ins.setTimestamp(6, now);
                T out = fill.apply((rowNo, row) -> writeRow(ins, instanceId, rowNo, row, cells));
                if (cells[0] % BATCH_SIZE != 0) {
                    ins.executeBatch();
                }
                return out;
            }
        });
        log.debug("Bản báo cáo {}: chép {} ô số liệu", instanceId, cells[0]);
        feedReport(instanceId);
        return result;
    }

    /** Đưa các ô của 1 dòng vào batch; {@code cells[0]} = số ô đã đưa, đủ {@value #BATCH_SIZE} thì đẩy xuống DB. */
    private void writeRow(PreparedStatement ins, Long instanceId, int rowNo, Map<String, Object> row, int[] cells)
            throws java.sql.SQLException {
        ins.setInt(2, rowNo);
        Timestamp dataDate = dataDate(row.get(DATA_DATE_FIELD));
        if (dataDate == null) {
            ins.setNull(7, Types.TIMESTAMP);
        } else {
            ins.setTimestamp(7, dataDate);
        }
        for (Map.Entry<String, Object> en : row.entrySet()) {
            // DATA_DATE đã vào cột riêng, không chép thành ô
            String value = DATA_DATE_FIELD.equalsIgnoreCase(en.getKey()) ? null
                    : format(en.getValue(), instanceId, en.getKey());
            if (value != null) {
                ins.setString(3, fieldKey(en.getKey()));
                ins.setNString(4, value);
                ins.addBatch();
                if (++cells[0] % BATCH_SIZE == 0) {
                    ins.executeBatch();
                }
            }
        }
    }

    /**
     * Chạy {@code work} trên kết nối JDBC của transaction hiện tại — thấy được các dòng {@link #capture} vừa ghi mà
     * chưa commit (bước 2 của Lập báo cáo tổng hợp lại từ chính số liệu đó).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public <T> T withConnection(Function<java.sql.Connection, T> work) {
        return entityManager.unwrap(Session.class).doReturningWork(work::apply);
    }

    /** Ngày của dữ liệu dòng ⇒ cột DATA_DATE (cắt giờ); null / không đọc được ⇒ null. */
    static Timestamp dataDate(Object v) {
        LocalDate d = null;
        if (v instanceof java.util.Date u) {
            d = new Timestamp(u.getTime()).toLocalDateTime().toLocalDate();
        } else if (v instanceof LocalDate l) {
            d = l;
        } else if (v instanceof LocalDateTime l) {
            d = l.toLocalDate();
        } else if (v instanceof OffsetDateTime o) {
            d = o.toLocalDate();
        } else if (v instanceof String s && s.length() >= 10) {
            try {
                d = LocalDate.parse(s.substring(0, 10));
            } catch (java.time.format.DateTimeParseException e) {
                d = null;
            }
        }
        return d == null ? null : Timestamp.valueOf(d.atStartOfDay());
    }

    /** Xoá số liệu của bản (khi xoá bản nháp) — DB không có FK nên không tự dọn. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void clear(Long instanceId) {
        entityManager.unwrap(Session.class).doWork(conn -> deleteRows(conn.prepareStatement(DELETE_SQL), instanceId));
        feedReport(instanceId);
    }

    private void feedReport(Long instanceId) {
        if (feedService != null && instanceId != null) {
            feedService.publish(com.fis.feed.model.FeedKind.REPORT, java.util.List.of(instanceId));
        }
    }

    private static void deleteRows(PreparedStatement del, Long instanceId) throws java.sql.SQLException {
        try (del) {
            del.setLong(1, instanceId);
            del.executeUpdate();
        }
    }

    /** {@code VARCHAR2(60)} đếm BYTE (DB AL32UTF8) — alias có dấu 25 ký tự đã có thể vượt. */
    private String fieldKey(String label) {
        if (label.getBytes(StandardCharsets.UTF_8).length > FIELD_KEY_MAX) {
            throw new ValidationException(messageHelper.getMessage("reportInstance.snapshot.fieldKeyTooLong", label));
        }
        return label;
    }

    private static String format(Object v, Long instanceId, String key) throws java.sql.SQLException {
        if (v == null) {
            return null;
        }
        String s = scalarText(v);
        if (s == null) {
            s = temporalText(v);
        }
        if (s == null) {
            s = v instanceof Clob c ? clobText(c) : String.valueOf(v);
        }
        if (s.length() > VALUE_MAX) {
            log.warn("Bản {} cột [{}] dài {} ký tự, cắt còn {}", instanceId, key, s.length(), VALUE_MAX);
            s = s.substring(0, VALUE_MAX);
        }
        return s;
    }

    /** Số / boolean; {@code null} nếu {@code v} không thuộc nhóm này. */
    private static String scalarText(Object v) {
        if (v instanceof BigDecimal d) {
            return d.stripTrailingZeros().toPlainString();
        }
        if (v instanceof Double || v instanceof Float) {
            double d = ((Number) v).doubleValue();
            return Double.isFinite(d) ? BigDecimal.valueOf(d).stripTrailingZeros().toPlainString() : String.valueOf(d);
        }
        if (v instanceof Number n) {
            return n.toString();
        }
        if (v instanceof Boolean b) {
            return Boolean.TRUE.equals(b) ? "1" : "0";
        }
        return null;
    }

    /** Ngày / giờ (thứ tự kiểm tra quan trọng: lớp con java.sql trước {@link java.util.Date}); {@code null} nếu không thuộc nhóm. */
    private static String temporalText(Object v) {
        if (v instanceof java.sql.Date d) {
            return d.toLocalDate().toString();
        }
        if (v instanceof Timestamp t) {
            return t.toLocalDateTime().toLocalDate().toString();
        }
        if (v instanceof java.sql.Time t) {
            return t.toLocalTime().toString(); // Time.toInstant() ném UnsupportedOperationException
        }
        if (v instanceof java.util.Date d) {
            return d.toInstant().atZone(ZoneId.systemDefault()).toLocalDate().toString();
        }
        if (v instanceof LocalDateTime t) {
            return t.toLocalDate().toString();
        }
        if (v instanceof OffsetDateTime t) {
            return t.toLocalDate().toString();
        }
        if (v instanceof LocalDate d) {
            return d.toString();
        }
        return null;
    }

    private static String clobText(Clob c) throws java.sql.SQLException {
        try {
            return c.getSubString(1, (int) Math.min(c.length(), VALUE_MAX + 1L));
        } finally {
            c.free(); // LOB tạm (TO_CLOB, XMLAGG) dồn lại trên kết nối pool ngoài nếu không giải phóng
        }
    }
}
