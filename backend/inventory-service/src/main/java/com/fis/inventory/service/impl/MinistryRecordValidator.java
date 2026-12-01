package com.fis.inventory.service.impl;

import com.fis.common.model.response.FieldErrorDetail;
import com.fis.core.helper.MessageHelper;
import com.fis.inventory.entity.StockMovement;
import com.fis.inventory.model.response.MinistryValidationException;
import com.fis.inventory.service.MinistryCatalogService;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Luật kiểm tra dùng chung của Nhập và Xuất hàng Bộ/Ngành (form và Nhập từ file cùng một bộ luật, cùng cách diễn đạt).
 * Thu thập MỌI lỗi của bản ghi thay vì dừng ở lỗi đầu tiên; thông báo lấy từ messages*.properties.
 */
@Component
@RequiredArgsConstructor
class MinistryRecordValidator {

    static final String F_MINISTRY = "ministryCode";
    static final String F_METHOD = "method";
    static final String F_CATEGORY = "goodsCategoryId";
    static final String F_GOODS = "goodsId";
    static final String F_QTY = "qty";
    static final String F_PRICE = "unitPrice";
    static final String F_WAREHOUSE = "warehouseId";

    private static final DateTimeFormatter DMY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    /** Số lượng / Đơn giá tối đa 8 chữ số. */
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("99999999");
    private static final int NOTE_MAX = 1000;

    private final MinistryCatalogService catalog;
    private final MessageHelper messageHelper;

    /** Context cho một lượt kiểm tra: đọc tham số N một lần. */
    MinistryCheckContext context(MinistryDirection direction) {
        return new MinistryCheckContext(catalog, direction, catalog.getParams().get("validDays"));
    }

    /** Kiểm tra form: có lỗi thì ném {@link MinistryValidationException} chứa toàn bộ lỗi. */
    void validate(MinistryRecord rec, MinistryDirection direction) {
        List<FieldErrorDetail> issues = check(rec, context(direction), Set.of());
        if (!issues.isEmpty()) {
            throw new MinistryValidationException(issues);
        }
    }

    /**
     * Trả mọi lỗi của bản ghi (rỗng = hợp lệ).
     *
     * @param skip tên các trường đã được báo lỗi ở bước trước (Nhập từ file tự khớp danh mục theo Mã) — không báo thêm
     *             "Vui lòng nhập" hay kiểm tra thuộc/không thuộc cho các trường đó
     */
    List<FieldErrorDetail> check(MinistryRecord r, MinistryCheckContext ctx, Set<String> skip) {
        List<FieldErrorDetail> issues = new ArrayList<>();
        String prefix = ctx.direction.messagePrefix;
        required(issues, skip, F_MINISTRY, isBlank(r.ministryCode()), "ministry.field.ministry");
        required(issues, skip, ctx.direction.dateField, r.date() == null, prefix + ".field.date");
        required(issues, skip, F_METHOD, isBlank(r.method()), prefix + ".field.method");
        required(issues, skip, F_CATEGORY, r.goodsCategoryId() == null, "ministry.field.category");
        required(issues, skip, F_GOODS, r.goodsId() == null, "ministry.field.goods");
        required(issues, skip, F_QTY, r.qty() == null, "ministry.field.qty");
        required(issues, skip, F_PRICE, r.unitPrice() == null, "ministry.field.unitPrice");
        required(issues, skip, F_WAREHOUSE, r.warehouseId() == null, "ministry.field.warehouse");
        checkDate(issues, r.date(), ctx);
        checkAmount(issues, F_QTY, r.qty(), "ministry.field.qty");
        checkAmount(issues, F_PRICE, r.unitPrice(), "ministry.field.unitPrice");
        if (r.note() != null && r.note().length() > NOTE_MAX) {
            add(issues, ctx.direction.noteField, "TOO_LONG",
                    messageHelper.getMessage("ministry.validation.note.tooLong", String.valueOf(NOTE_MAX)));
        }
        checkMembership(issues, skip, r, ctx);
        return issues;
    }

    /** Quá hạn M ngày kể từ ngày nhập bản ghi lần đầu thì khóa Sửa/Xóa (BA 26/10). */
    void assertEditable(StockMovement mv, MinistryDirection direction, boolean forDelete) {
        int lockDays = catalog.getParams().get("lockDays");
        if (MinistryDates.isLocked(mv.getCreatedAt(), lockDays)) {
            String key = direction.messagePrefix + (forDelete ? ".locked.delete" : ".locked.edit");
            throw new ValidationException(messageHelper.getMessage(key, String.valueOf(lockDays)));
        }
    }

    /** Thông báo của các lỗi nối bằng "; " — một dòng Excel có nhiều lỗi thì ghi chung một ô. */
    static String joinMessages(List<FieldErrorDetail> issues) {
        return issues.stream().map(FieldErrorDetail::getMessage).collect(Collectors.joining("; "));
    }

    private void required(List<FieldErrorDetail> issues, Set<String> skip, String field, boolean missing,
                          String labelKey) {
        if (missing && !skip.contains(field)) {
            add(issues, field, "REQUIRED", messageHelper.getMessage("ministry.validation.required",
                    messageHelper.getMessage(labelKey)));
        }
    }

    private void checkDate(List<FieldErrorDetail> issues, LocalDate date, MinistryCheckContext ctx) {
        if (date == null) {
            return;
        }
        String label = messageHelper.getMessage(ctx.direction.messagePrefix + ".field.date");
        if (date.isAfter(ctx.today)) {
            add(issues, ctx.direction.dateField, "DATE_IN_FUTURE", messageHelper.getMessage(
                    "ministry.validation.date.future", label, ctx.today.format(DMY)));
        } else if (date.isBefore(ctx.earliestDate())) {
            add(issues, ctx.direction.dateField, "DATE_OUT_OF_RANGE", messageHelper.getMessage(
                    "ministry.validation.date.range", label, ctx.earliestDate().format(DMY), ctx.today.format(DMY),
                    String.valueOf(ctx.validDays)));
        }
    }

    /** Số nguyên, &gt; 0, tối đa 8 chữ số. */
    private void checkAmount(List<FieldErrorDetail> issues, String field, BigDecimal value, String labelKey) {
        if (value == null) {
            return;
        }
        String label = messageHelper.getMessage(labelKey);
        if (value.signum() <= 0) {
            add(issues, field, "MUST_BE_POSITIVE", messageHelper.getMessage("ministry.validation.number.positive", label));
        } else if (value.stripTrailingZeros().scale() > 0) {
            add(issues, field, "MUST_BE_INTEGER", messageHelper.getMessage("ministry.validation.number.integer", label));
        } else if (value.compareTo(MAX_AMOUNT) > 0) {
            add(issues, field, "TOO_LARGE", messageHelper.getMessage("ministry.validation.number.max", label));
        }
    }

    /** Bộ/Ngành, Loại nhập/xuất hợp lệ; danh mục thuộc Bộ, hàng thuộc danh mục, kho thuộc nhánh của Bộ. */
    private void checkMembership(List<FieldErrorDetail> issues, Set<String> skip, MinistryRecord r,
                                 MinistryCheckContext ctx) {
        String methodLabel = messageHelper.getMessage(ctx.direction.messagePrefix + ".field.method");
        if (!isBlank(r.method()) && !skip.contains(F_METHOD) && !ctx.hasMethod(r.method().trim())) {
            add(issues, F_METHOD, "INVALID", messageHelper.getMessage("ministry.validation.invalid", methodLabel));
        }
        if (isBlank(r.ministryCode()) || skip.contains(F_MINISTRY)) {
            return;
        }
        String ministry = r.ministryCode().trim();
        if (!ctx.hasMinistry(ministry)) {
            add(issues, F_MINISTRY, "INVALID", messageHelper.getMessage("ministry.validation.ministry.invalid"));
            return;
        }
        boolean categoryOk = r.goodsCategoryId() != null && !skip.contains(F_CATEGORY);
        if (categoryOk && !ctx.hasCategory(ministry, r.goodsCategoryId())) {
            add(issues, F_CATEGORY, "NOT_IN_MINISTRY",
                    messageHelper.getMessage("ministry.validation.category.notInMinistry"));
            categoryOk = false;
        }
        if (categoryOk && r.goodsId() != null && !skip.contains(F_GOODS) && !ctx.hasGoods(r.goodsCategoryId(), r.goodsId())) {
            add(issues, F_GOODS, "NOT_IN_CATEGORY", messageHelper.getMessage("ministry.validation.goods.notInCategory"));
        }
        if (r.warehouseId() != null && !skip.contains(F_WAREHOUSE) && !ctx.hasWarehouse(ministry, r.warehouseId())) {
            add(issues, F_WAREHOUSE, "NOT_IN_MINISTRY",
                    messageHelper.getMessage("ministry.validation.warehouse.notInMinistry"));
        }
    }

    private static void add(List<FieldErrorDetail> issues, String field, String code, String message) {
        issues.add(FieldErrorDetail.builder().field(field).code(code).message(message).build());
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
