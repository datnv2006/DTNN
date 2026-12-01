package com.fis.configengine.service.impl;

import com.fis.common.util.ValidationUtils;
import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.dto.DocDecisionTreeDto;
import com.fis.configengine.entity.DocAttr;
import com.fis.configengine.repository.DocAttrRepository;
import com.fis.common.constants.ZoneIdConstants;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

/**
 * Quá hạn thực hiện của Quyết định xuất nhánh Chi cục (quyet-dinh-xuat-giao-nhiem-vu.md §6.4, BR9a/b/f):
 * <ul>
 *   <li>Hạn hiệu lực = "Thời gian thực hiện đến ngày" của văn bản <b>đang hiệu lực</b> — văn bản thay thế mới nhất
 *   ({@link DocReplacementResolver#effectiveId}), chưa có thì của chính QĐ. Gia hạn làm bằng văn bản thay thế (28/10/2026 —
 *   bỏ luồng đề nghị / phê duyệt gia hạn; bảng {@code DOC_EXTENSION_REQUEST} giữ dữ liệu cũ, không còn đọc).</li>
 *   <li>Khóa từ NGÀY KẾ TIẾP của hạn hiệu lực (còn làm trọn ngày hết hạn); nhánh đã Hoàn thành không tính quá hạn.</li>
 * </ul>
 * Không biết trạng thái thực hiện của QĐ: người gọi truyền {@code completed} để tránh phụ thuộc vòng với
 * {@link DocExecutionStatusService}.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocDeadlineService {

    /** Khoá trường "Thời gian thực hiện đến ngày" của Quyết định xuất. */
    public static final String DEADLINE_ATTR = "INSPECTION_TO_DATE";

    private static final DateTimeFormatter VN_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final DocAttrRepository docAttrRepository;
    private final DocReplacementResolver replacement;
    private final MessageHelper messageHelper;

    /** Kết quả tính quá hạn của một QĐ; {@code deadline} null = không có hạn. */
    public record Overdue(boolean overdue, LocalDate deadline, long days) {
        static final Overdue NONE = new Overdue(false, null, 0);
    }

    public static LocalDate today() {
        return LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
    }

    /**
     * Hạn hiệu lực của QĐ {@code decisionId}: Thời gian thực hiện đến ngày của bản đang hiệu lực (văn bản thay thế mới
     * nhất); rỗng khi bản đó không có trường này.
     */
    public Optional<LocalDate> effectiveDeadline(Long decisionId) {
        Long current = decisionId == null ? null : replacement.effectiveId(decisionId);
        DocAttr attr = docAttrRepository.findByDocHeaderIdAndFieldKey(current, DEADLINE_ATTR);
        return attr == null ? Optional.empty() : parse(attr.getValue());
    }

    public Overdue overdue(Long decisionId, boolean completed) {
        return overdue(decisionId, completed, today());
    }

    Overdue overdue(Long decisionId, boolean completed, LocalDate today) {
        if (completed) {
            return Overdue.NONE;
        }
        LocalDate deadline = effectiveDeadline(decisionId).orElse(null);
        if (deadline == null) {
            return Overdue.NONE;
        }
        long days = ChronoUnit.DAYS.between(deadline, today);
        return new Overdue(days > 0, deadline, Math.max(days, 0));
    }

    /** BR9b: nhánh quá hạn thì không thêm / sửa / xóa chứng từ — ném lỗi nêu số ngày và hạn. */
    public void requireNotOverdue(Long decisionId, boolean completed) {
        Overdue state = overdue(decisionId, completed);
        if (state.overdue()) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.execution.overdue",
                    String.valueOf(state.days()), state.deadline().format(VN_DATE)));
        }
    }

    /** Gắn cờ quá hạn lên từng nhánh của cây XUẤT — QĐ đầu nhánh là QĐ còn hiệu lực đầu tiên của nhánh. */
    public void annotate(DocDecisionTreeDto tree, String direction) {
        if (tree == null || tree.getBranches() == null || !AppConstants.Direction.EXPORT.equals(direction)) {
            return;
        }
        for (DocDecisionTreeDto.Branch branch : tree.getBranches()) {
            branch.getDecisions().stream()
                    .filter(n -> !n.isExpired())
                    .findFirst()
                    .ifPresent(head -> {
                        Overdue state = overdue(head.getDocHeaderId(), branch.isEnded());
                        if (state.deadline() != null) {
                            branch.setDeadline(state.deadline().toString());
                        }
                        branch.setOverdue(state.overdue());
                        branch.setOverdueDays(state.days());
                    });
        }
    }

    private static Optional<LocalDate> parse(String value) {
        if (ValidationUtils.isBlank(value)) {
            return Optional.empty();
        }
        String text = value.trim();
        for (DateTimeFormatter format : new DateTimeFormatter[]{DateTimeFormatter.ISO_LOCAL_DATE, VN_DATE}) {
            try {
                return Optional.of(LocalDate.parse(text.length() > 10 && format == DateTimeFormatter.ISO_LOCAL_DATE
                        ? text.substring(0, 10) : text, format));
            } catch (DateTimeParseException e) {
                log.debug("Hạn thực hiện '{}' không đúng định dạng {}", value, format);
            }
        }
        return Optional.empty();
    }
}
