package com.business.common.service.support;

import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;

/**
 * Cấu hình luồng thực hiện (cây tiến trình, kết thúc nhánh, serial, văn bản thay thế…) — đọc từ AP_DOMAIN
 * {@code TYPE = 'DOC_EXECUTION_CONFIG'}, {@code CODE} = tên khoá (vd {@code doc-type-codes},
 * {@code serial-progress.type-grids}), {@code VALUE} = giá trị chuỗi (cách nhau dấu phẩy, hoặc {@code k:v}) — thay cho khối
 * {@code doc-execution.*} ở application.yml. Mỗi lần dùng đọc qua {@link ApDomainCatalog} (đệm 60s) nên sửa danh mục có
 * hiệu lực không cần khởi động lại.
 *
 * <p><b>Không có mặc định trong code, và KHÔNG tắt im lặng:</b> khoá chưa có dòng ⇒ {@link ValidationException}
 * "Thiếu cấu hình DOC_EXECUTION_CONFIG.&lt;khoá&gt;" (thiếu khoá đổi nghiệp vụ âm thầm còn nguy hiểm hơn báo lỗi). Muốn tắt
 * một tính năng thì khai dòng với VALUE rỗng. Định dạng khoá {@link #FORMATS} kiểm khi đọc ĐÚNG khoá đó
 * (1 khoá sai không làm hỏng khoá khác). Nạp lại thất bại (lỗi DB, hoặc giá trị mới sai định dạng) ⇒ giữ giá trị đã nạp đúng +
 * log ERROR. Lúc khởi động chỉ log ERROR liệt kê khoá thiếu (ở {@link DocExecutionConfigHealth}), không chặn khởi động; thiếu / sai
 * khoá hiện ở {@link DocExecutionConfigHealth} (readiness); mỗi service khai khoá bắt buộc của mình bằng một bean {@link DocExecutionRequiredKeys}.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DocExecutionConfig {

    public static final String TYPE = "DOC_EXECUTION_CONFIG";

    /** Khoá có định dạng chặt: {@code legacy-start-before} = ISO yyyy-MM-ddTHH:mm:ss; {@code *-grids} = {@code kiểu:lưới,…}. */
    private static final Pattern PAIRS = Pattern.compile("[^,:\\s]++:[^,:\\s]++(?:,[^,:\\s]++:[^,:\\s]++)*+");
    static final List<String> FORMATS = List.of("legacy-start-before", "serial-progress.type-grids", "serial-progress.part-grids");

    private record Snapshot(List<ApDomainCatalog.Entry> source, Map<String, String> values) { }

    /** Sau lỗi nạp lại, chờ khoảng này mới thử lại (tránh dội DB + log ERROR mỗi lần đọc). */
    private static final long RETRY_NANOS = java.util.concurrent.TimeUnit.SECONDS.toNanos(30);

    private final ApDomainCatalog catalog;
    private final AtomicReference<Snapshot> snapshot = new AtomicReference<>();
    private volatile long retryAfterNanos;

    /**
     * Giá trị thô của khoá {@code key}; khoá chưa khai ⇒ ném lỗi rõ; VALUE rỗng ⇒ chuỗi rỗng; khoá có định dạng chặt mà giá
     * trị sai ⇒ ném lỗi rõ CHỈ cho khoá đó (khoá khác vẫn đọc bình thường).
     */
    public String text(String key) {
        Map<String, String> values = values();
        if (!values.containsKey(key)) {
            throw new ValidationException("Thiếu cấu hình DOC_EXECUTION_CONFIG." + key);
        }
        String value = values.get(key);
        String error = formatError(key, value);
        if (error != null) {
            throw new ValidationException(error);
        }
        return value;
    }

    /** {@link #text} tách theo dấu phẩy, bỏ khoảng trắng và phần rỗng. */
    public List<String> list(String key) {
        return Arrays.stream(text(key).split(",")).map(String::trim).filter(v -> !v.isEmpty()).toList();
    }

    /**
     * Bản đồ khoá → giá trị hiện hành. Nạp lại thất bại (lỗi DB) ⇒ giữ snapshot cũ + log ERROR; khoá nào giá trị MỚI sai định dạng
     * mà snapshot cũ có giá trị đúng ⇒ giữ giá trị cũ của khoá đó + log ERROR. Chưa có snapshot nào thì ném lỗi.
     */
    private Map<String, String> values() {
        Snapshot current = snapshot.get();
        if (current != null && System.nanoTime() < retryAfterNanos) {
            return current.values();
        }
        List<ApDomainCatalog.Entry> source;
        try {
            source = catalog.entries(TYPE);
        } catch (RuntimeException e) {
            if (current == null) {
                throw e;
            }
            retryAfterNanos = System.nanoTime() + RETRY_NANOS;
            log.error("Nạp lại DOC_EXECUTION_CONFIG lỗi, giữ cấu hình đã nạp trước đó: {}", e.getMessage());
            return current.values();
        }
        if (current != null && current.source() == source) {
            return current.values();
        }
        Map<String, String> values = new LinkedHashMap<>();
        for (ApDomainCatalog.Entry entry : source) {
            values.put(entry.code(), entry.value() == null ? "" : entry.value().trim());
        }
        if (current != null) {
            keepOldWhereNewIsMalformed(values, current.values());
        }
        snapshot.set(new Snapshot(source, values));
        return values;
    }

    private static void keepOldWhereNewIsMalformed(Map<String, String> values, Map<String, String> old) {
        for (String key : FORMATS) {
            String fresh = values.get(key);
            String error = fresh == null ? null : formatError(key, fresh);
            if (error != null && old.containsKey(key) && formatError(key, old.get(key)) == null) {
                log.error("{} — giữ giá trị cũ '{}' cho tới khi sửa", error, old.get(key));
                values.put(key, old.get(key));
            }
        }
    }

    /** Thông báo lỗi định dạng của khoá {@code key} với {@code value}; {@code null} = hợp lệ / khoá không có định dạng chặt. */
    private static String formatError(String key, String value) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        if ("legacy-start-before".equals(key)) {
            try {
                LocalDateTime.parse(value);
            } catch (DateTimeParseException e) {
                return badFormat(key, value, "yyyy-MM-ddTHH:mm:ss");
            }
        } else if (("serial-progress.type-grids".equals(key) || "serial-progress.part-grids".equals(key))
                && !PAIRS.matcher(value).matches()) {
            return badFormat(key, value, "kiểu:lưới,kiểu:lưới");
        }
        return null;
    }

    private static String badFormat(String key, String value, String expected) {
        return "Cấu hình DOC_EXECUTION_CONFIG." + key + " sai định dạng: '" + value + "' (cần " + expected + ")";
    }

    /** Như {@link #invalidKeys()} nhưng chỉ xét các khoá {@code relevant} (khoá thuộc service) — sai định dạng khoá của service khác không làm service này DOWN. */
    public List<String> invalidKeys(Collection<String> relevant) {
        return invalidKeys().stream().filter(relevant::contains).toList();
    }

    /** Khoá có định dạng chặt mà giá trị hiện hành sai (rỗng = ổn) — cho health. */
    public List<String> invalidKeys() {
        Map<String, String> values = values();
        return FORMATS.stream().filter(k -> values.containsKey(k) && formatError(k, values.get(k)) != null).toList();
    }

    /** Khoá trong {@code required} chưa có dòng ở AP_DOMAIN (rỗng = đủ). */
    public List<String> missingKeys(Collection<String> required) {
        Set<String> present = new HashSet<>();
        catalog.entries(TYPE).forEach(e -> present.add(e.code()));
        return required.stream().filter(k -> !present.contains(k)).toList();
    }
}
