package com.fis.report.service.execution;


import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lưu/đọc nội dung JRXML qua {@link ReportFileStorage} (MinIO/S3/ổ đĩa) — bảng chỉ giữ object key thay vì CLOB.
 * Nhờ đó DB nhẹ, portable đa CSDL (không phụ thuộc kiểu CLOB/BLOB).
 */
@Slf4j
@Service
public class TemplateStorageService {

    /**
     * Thẻ gốc {@code <jasperReport ...>} có khai {@code xmlns} — dấu hiệu file JRXML đời 6 trở về trước.
     * Bắt tại đây để báo lỗi rõ ràng, xem {@link #rejectLegacyJrxml}.
     */
    private static final Pattern LEGACY_ROOT = Pattern.compile(
            "<jasperReport\\b[^>]*\\bxmlns\\s*=", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    private final ReportFileStorage fileStorage;
    private final MessageHelper messageHelper;

    public TemplateStorageService(ReportFileStorage fileStorage, MessageHelper messageHelper) {
        this.fileStorage = fileStorage;
        this.messageHelper = messageHelper;
    }

    /**
     * Từ chối file JRXML định dạng cũ (JasperReports 6 trở về trước) ngay lúc LƯU.
     *
     * <p>JasperReports 7 thay bộ nạp Digester bằng Jackson và <b>cố ý bỏ tương thích ngược</b>:
     * {@code JacksonReportLoader.detectRootElement} chỉ nhận {@code <jasperReport>} khi
     * {@code getNamespaceURI()} rỗng, nên file JR6 (luôn có
     * {@code xmlns="http://jasperreports.sourceforge.net/jasperreports"}) bị bỏ qua, danh sách loader
     * cạn, và JR ném {@code JRException("Unable to load report")} <b>không kèm cause</b>. Thông điệp
     * đó không nói được gì, lại chỉ nổ lúc XUẤT báo cáo — tức là sau khi người dùng đã lưu xong và
     * tưởng là ổn.</p>
     *
     * <p>Không tự động chuyển đổi: đường chuyển đổi được hãng hỗ trợ là Jaspersoft Studio 7
     * (menu <i>JasperReports → Update JasperReports files</i>). Gỡ mỗi {@code xmlns} thì file vẫn
     * hỏng vì tên phần tử đã đổi ({@code queryString}→{@code query},
     * {@code parameterDescription}→{@code description}, band lồng trong section bị bỏ,
     * phần tử trong band thành {@code <element kind="...">}).</p>
     */
    private void rejectLegacyJrxml(String jrxml) {
        Matcher m = LEGACY_ROOT.matcher(jrxml);
        if (m.find()) {
            throw new ValidationException(messageHelper.getMessage("reportTemplate.jrxml.legacyFormat"));
        }
    }

    /**
     * Ghi JRXML thành 1 object mới, trả object key để lưu xuống DB. Mỗi lần lưu là 1 object mới
     * (immutable) → object cũ vẫn còn để lịch sử/rollback đọc lại; không ghi đè.
     *
     * <p><b>Phải trả về khoá do {@link ReportFileStorage#put} đưa lại, KHÔNG phải khoá tự dựng
     * ở đây.</b> {@code fis-file} ghép thêm {@code base-path} khi ghi (thành
     * {@code report/template/...}) nhưng khi đọc thì nhận khoá đầy đủ. Lưu nhầm khoá tương đối
     * thì ghi được mà đọc lại luôn 404.</p>
     *
     * @param scope   phân loại (vd "config", "variant") để tổ chức key
     * @param ownerId id chủ sở hữu (reportConfigId / reportTemplateId), có thể null khi tạo mới
     */
    public String save(String scope, Long ownerId, String jrxml) {
        rejectLegacyJrxml(jrxml);
        String relativeKey = "template/" + scope + "/" + (ownerId != null ? ownerId : "new")
                + "/" + UUID.randomUUID() + ".jrxml";
        return fileStorage.put(relativeKey, jrxml.getBytes(StandardCharsets.UTF_8), "application/xml");
    }

    /** Đọc nội dung JRXML theo object key (null nếu key null/không tồn tại). */
    public String read(String objectKey) {
        if (objectKey == null || objectKey.isBlank()) {
            return null;
        }
        byte[] content = fileStorage.get(objectKey);
        return content == null ? null : new String(content, StandardCharsets.UTF_8);
    }
}
