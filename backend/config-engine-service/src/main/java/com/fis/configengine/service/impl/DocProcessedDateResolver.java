package com.fis.configengine.service.impl;

import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocSignatureRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Cột danh sách <b>Ngày xử lý</b> (quy-uoc-ql-nk.md §Danh sách và tab trạng thái): ngày của thao tác duyệt cuối cùng theo
 * trạng thái — Đã duyệt = ngày ký số · Từ chối = ngày từ chối · Đã hủy = ngày hủy; Dự thảo / Chờ duyệt để trống.
 *
 * <p>Giá trị TÍNH LÚC ĐỌC, không lưu: trả trong {@code attrs} dưới khoá {@link #FIELD_KEY} (cùng cách lưới đọc mọi cột
 * cấu hình ở {@code DOC_TYPE_LIST_COL}) — chứng từ nào hiện cột là việc của cấu hình, engine không biết mã chứng từ.</p>
 *
 * <p>Ngày ký số = chữ ký {@code SIGNED} muộn nhất ở {@code DOC_SIGNATURE}; gửi duyệt bên ngoài / hệ thống thứ 3 thì
 * {@code EXT_APPROVAL_DATE}; không có cả hai (dữ liệu cũ) thì {@code APPROVED_DATE}.</p>
 */
@Component
@RequiredArgsConstructor
public class DocProcessedDateResolver {

    /** Khoá ảo của cột Ngày xử lý — khai ở DOC_FIELD_KEY (STORAGE=ATTR), không ghi vào DOC_ATTR. */
    public static final String FIELD_KEY = "PROCESSED_AT";

    private static final String OWNER_TABLE = "DOC_HEADER";
    private static final Set<String> EXTERNAL_MODES = Set.of("EXTERNAL", "EXT_SYSTEM");

    private final DocSignatureRepository signatureRepository;

    /** Ngày xử lý của từng chứng từ (chỉ chứng từ có ngày) — một truy vấn chữ ký cho cả lô. */
    public Map<Long, LocalDate> resolve(Collection<DocHeader> docs) {
        List<Long> approvedIds = docs.stream()
                .filter(d -> AppConstants.ApprovalStatus.APPROVED.equals(d.getApprovalStatus()))
                .map(DocHeader::getDocHeaderId).filter(Objects::nonNull).toList();
        Map<Long, LocalDateTime> signed = new HashMap<>();
        if (!approvedIds.isEmpty()) {
            for (Object[] row : signatureRepository.lastSignedAt(OWNER_TABLE, approvedIds)) {
                if (row[0] != null && row[1] != null) {
                    signed.put(((Number) row[0]).longValue(), (LocalDateTime) row[1]);
                }
            }
        }
        Map<Long, LocalDate> result = new HashMap<>();
        for (DocHeader doc : docs) {
            LocalDate date = processedDate(doc, signed.get(doc.getDocHeaderId()));
            if (date != null && doc.getDocHeaderId() != null) {
                result.put(doc.getDocHeaderId(), date);
            }
        }
        return result;
    }

    /** Ngày xử lý của một chứng từ khi đã biết lần ký số muộn nhất ({@code null} nếu không có). */
    static LocalDate processedDate(DocHeader doc, LocalDateTime lastSigned) {
        String status = doc.getApprovalStatus();
        if (AppConstants.ApprovalStatus.REJECTED.equals(status)) {
            return toDate(doc.getRejectedAt());
        }
        if (AppConstants.ApprovalStatus.CANCELLED.equals(status)) {
            return toDate(doc.getCancelledAt());
        }
        if (!AppConstants.ApprovalStatus.APPROVED.equals(status)) {
            return null;
        }
        if (doc.getExtApprovalDate() != null && EXTERNAL_MODES.contains(doc.getSignSubmitMode())) {
            return doc.getExtApprovalDate();
        }
        if (lastSigned != null) {
            return lastSigned.toLocalDate();
        }
        return doc.getExtApprovalDate() != null ? doc.getExtApprovalDate() : doc.getApprovedDate();
    }

    /** Gắn khoá {@link #FIELD_KEY} (yyyy-MM-dd) vào {@code attrs}; chứng từ không có ngày thì bỏ khoá. */
    public static Map<String, String> withProcessedDate(Map<String, String> attrs, LocalDate date) {
        Map<String, String> merged = new LinkedHashMap<>(attrs == null ? Map.of() : attrs);
        if (date == null) {
            merged.remove(FIELD_KEY);
        } else {
            merged.put(FIELD_KEY, date.toString());
        }
        return merged;
    }

    private static LocalDate toDate(LocalDateTime value) {
        return value == null ? null : value.toLocalDate();
    }
}
