package com.fis.category.service.impl;

import com.fis.category.dto.DocTypeListColDto;
import com.fis.category.entity.DocFieldKey;
import com.fis.category.entity.DocTypeListCol;
import com.fis.category.model.mapper.DocTypeListColMapper;
import com.fis.category.repository.DocFieldKeyRepository;
import com.fis.category.repository.DocTypeListColRepository;
import com.fis.common.util.ValidationUtils;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.ZoneId;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Nạp/ghi tab "Màn danh sách" ({@code DOC_TYPE_LIST_COL}) — cột hiển thị trên lưới tra cứu của
 * RIÊNG chứng từ này.
 *
 * @author system
 * @since 2026-09-22
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DocTypeListColSync {

    /** Bảng "4 cột mặc định khi khai chứng từ mới" của cau-hinh-chung-tu.md §4.9. */
    static final List<DocTypeListColDto> DEFAULT_COLUMNS = List.of(
            defaultColumn("DOC_NO", "Số chứng từ", 1, "LIKE", 1, 150, "DOC_DETAIL"),
            defaultColumn("DOC_DATE", "Ngày lập", 1, "BETWEEN", 1, 120, null),
            defaultColumn("APPROVAL_STATUS", "Trạng thái duyệt", 1, "EQ", 1, 150, null),
            defaultColumn("UPDATED_AT", "Ngày cập nhật", 0, null, 0, 130, null));

    private static DocTypeListColDto defaultColumn(String fieldKey, String label, int inAdvFilter, String filterOp,
                                                   int isDefault, int widthPx, String clickAction) {
        return DocTypeListColDto.builder()
                .fieldKey(fieldKey)
                .label(label)
                .inAdvFilter(inAdvFilter)
                .filterOp(filterOp)
                .isDefault(isDefault)
                .widthPx(widthPx)
                .clickAction(clickAction)
                .status(1)
                .build();
    }

    private final DocTypeListColRepository repo;
    private final DocTypeListColMapper mapper;
    private final DocFieldKeyRepository docFieldKeyRepo;
    private final MessageHelper messageHelper;

    public List<DocTypeListColDto> load(Long docTypeId) {
        return mapper.toDtos(repo.findByDocTypeIdOrderBySortOrderAsc(docTypeId));
    }

    public void replace(Long docTypeId, List<DocTypeListColDto> listCols) {
        if (listCols == null) {
            return;
        }

        validateNoDuplicateFieldKey(listCols);

        Map<String, DocTypeListCol> stored = storedByFieldKey(docTypeId);
        repo.deleteByDocTypeId(docTypeId);
        // Thực thi delete trước insert lại cùng FIELD_KEY trong mô hình replace-all.
        repo.flush();
        if (listCols.isEmpty()) {
            return;
        }

        String username = CoreUtils.getUsername();
        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());
        List<DocTypeListCol> rows = new ArrayList<>(listCols.size());
        int order = 1;
        for (DocTypeListColDto dto : listCols) {
            if (dto == null || ValidationUtils.isNullOrEmpty(dto.getFieldKey())) {
                continue;
            }
            DocTypeListCol before = stored.get(dto.getFieldKey().trim().toUpperCase(Locale.ROOT));
            rows.add(buildListColumn(docTypeId, dto, before, order++, username, now));
        }
        repo.saveAll(rows);
        log.info("Ghi cột màn danh sách của chứng từ {} - số cột: {}", docTypeId, rows.size());
    }

    /**
     * 4 cột mặc định của chứng từ MỚI tạo (cau-hinh-chung-tu.md §4.9): Số chứng từ · Ngày lập · Trạng thái duyệt
     * · Ngày cập nhật. Khoá chưa có trong Từ điển trường thì bỏ qua (không để việc tạo chứng từ thất bại),
     * chứng từ đã có cột thì giữ nguyên — không bao giờ ghi đè.
     */
    public void seedDefaults(Long docTypeId) {
        if (!repo.findByDocTypeIdOrderBySortOrderAsc(docTypeId).isEmpty()) {
            return;
        }
        List<DocTypeListColDto> defaults = DEFAULT_COLUMNS.stream()
                .filter(col -> docFieldKeyRepo.findByFieldKey(col.getFieldKey()).isPresent())
                .toList();
        replace(docTypeId, defaults);
    }

    /** Cột đang lưu của chứng từ, khoá = FIELD_KEY viết hoa — để lưu lại không đổi giá trị của cột đã có. */
    private Map<String, DocTypeListCol> storedByFieldKey(Long docTypeId) {
        Map<String, DocTypeListCol> result = new HashMap<>();
        for (DocTypeListCol c : repo.findByDocTypeIdOrderBySortOrderAsc(docTypeId)) {
            if (c != null && c.getFieldKey() != null) {
                result.putIfAbsent(c.getFieldKey().trim().toUpperCase(Locale.ROOT), c);
            }
        }
        return result;
    }

    private DocTypeListCol buildListColumn(Long docTypeId, DocTypeListColDto dto, DocTypeListCol before, int order,
                                           String username, LocalDateTime now) {
        DocFieldKey fk = docFieldKeyRepo.findByFieldKey(dto.getFieldKey().trim())
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage("docType.listCol.validation.fieldKeyNotFound", dto.getFieldKey())));
        if (before != null) {
            return keptListColumn(docTypeId, dto, before, fk, order, username, now);
        }

        /* Cột MỚI: mặc định nhãn/hành động lấy từ Từ điển trường khi FE không khai riêng — đặc tả mục 158, 163-164. */
        return DocTypeListCol.builder()
                .docTypeId(docTypeId)
                .fieldKey(fk.getFieldKey())
                .label(!ValidationUtils.isNullOrEmpty(dto.getLabel()) ? dto.getLabel() : fk.getLabelVi())
                .sortOrder(order)
                .isSortable(dto.getIsSortable() != null ? dto.getIsSortable() : 1)
                .isDefault(dto.getIsDefault() != null ? dto.getIsDefault() : 1)
                .widthPx(dto.getWidthPx() != null ? dto.getWidthPx() : 150)
                .inQuickSearch(dto.getInQuickSearch() != null ? dto.getInQuickSearch() : 0)
                .inAdvFilter(dto.getInAdvFilter() != null ? dto.getInAdvFilter() : 0)
                .filterOp(dto.getFilterOp())
                .filterSortOrder(dto.getFilterSortOrder())
                .filterLabel(dto.getFilterLabel())
                .clickAction(!ValidationUtils.isNullOrEmpty(dto.getClickAction()) ? dto.getClickAction() : fk.getClickAction())
                .clickTarget(!ValidationUtils.isNullOrEmpty(dto.getClickTarget()) ? dto.getClickTarget() : fk.getClickTarget())
                .status(dto.getStatus() != null ? dto.getStatus() : 1)
                .visibleWhen(trimToNull(dto.getVisibleWhen()))
                .filterWhen(trimToNull(dto.getFilterWhen()))
                .createdBy(username).createdAt(now).updatedBy(username).updatedAt(now)
                .build();
    }

    /**
     * Cột ĐÃ CÓ trước lượt lưu: ghi đúng giá trị client gửi, KHÔNG điền mặc định Từ điển trường / 150px vào ô trống.
     * Runtime đọc thẳng cột này (NULL {@code CLICK_ACTION} = không bấm được, NULL {@code WIDTH_PX} = độ rộng tự co) —
     * điền mặc định lúc lưu lại làm đổi hành vi màn danh sách dù người cấu hình không sửa gì (BCKQ {@code ORDER_NO} thành
     * bấm được, 30/10). Cờ NOT NULL client bỏ trống thì giữ giá trị đang lưu.
     */
    private static DocTypeListCol keptListColumn(Long docTypeId, DocTypeListColDto dto, DocTypeListCol before,
                                                 DocFieldKey fk, int order, String username, LocalDateTime now) {
        return DocTypeListCol.builder()
                .docTypeId(docTypeId)
                .fieldKey(fk.getFieldKey())
                .label(blankToNull(dto.getLabel()))
                .sortOrder(order)
                .isSortable(firstNonNull(dto.getIsSortable(), before.getIsSortable(), 1))
                .isDefault(firstNonNull(dto.getIsDefault(), before.getIsDefault(), 1))
                .widthPx(dto.getWidthPx())
                .inQuickSearch(firstNonNull(dto.getInQuickSearch(), before.getInQuickSearch(), 0))
                .inAdvFilter(firstNonNull(dto.getInAdvFilter(), before.getInAdvFilter(), 0))
                .filterOp(dto.getFilterOp())
                .filterSortOrder(dto.getFilterSortOrder())
                .filterLabel(dto.getFilterLabel())
                .clickAction(blankToNull(dto.getClickAction()))
                .clickTarget(blankToNull(dto.getClickTarget()))
                .status(dto.getStatus() != null ? dto.getStatus() : before.getStatus())
                .visibleWhen(trimToNull(dto.getVisibleWhen()))
                .filterWhen(trimToNull(dto.getFilterWhen()))
                .createdBy(username).createdAt(now).updatedBy(username).updatedAt(now)
                .build();
    }

    private static Integer firstNonNull(Integer value, Integer stored, int fallback) {
        if (value != null) {
            return value;
        }
        return stored != null ? stored : fallback;
    }

    public void deleteAllOf(Long docTypeId) {
        repo.deleteByDocTypeId(docTypeId);
    }

    private void validateNoDuplicateFieldKey(List<DocTypeListColDto> listCols) {
        Set<String> seen = new HashSet<>();
        for (DocTypeListColDto dto : listCols) {
            if (dto == null || ValidationUtils.isNullOrEmpty(dto.getFieldKey())) {
                continue;
            }
            String key = dto.getFieldKey().trim().toUpperCase();
            if (!seen.add(key)) {
                throw new ValidationException(
                        messageHelper.getMessage("docType.listCol.validation.duplicateFieldKey", dto.getFieldKey()));
            }
        }
    }

    /** Rỗng/chỉ khoảng trắng ⇒ NULL, còn lại giữ nguyên ký tự (như lượt lưu trước). */
    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
