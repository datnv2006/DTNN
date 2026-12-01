package com.fis.inventory.service.impl;

import com.fis.core.helper.MessageHelper;
import com.fis.inventory.entity.Warehouse;
import com.fis.inventory.model.QualityMonthlyTemplate;
import com.fis.inventory.model.QualityMonthlyTemplate.InputColumn;
import com.fis.inventory.service.impl.QualityMonthlyExcelHelper.RawCell;
import com.fis.inventory.service.impl.QualityMonthlyExcelHelper.RawRow;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntFunction;

/**
 * Kiểm tra dữ liệu của màn "Import báo cáo chất lượng theo tháng" theo md "Quy tắc đọc và kiểm tra": ô bắt buộc, số, ngày,
 * mã 0/1, độ dài chữ (dùng chung cho nhập file và popup Sửa — {@link #checkColumns}), rồi với từng dòng file: vị trí kho
 * (Mã Kho + Mã ngăn/lô), Ngăn/lô có chứa hàng của mẫu, trùng trong hệ thống / trong file. Một dòng nhiều lỗi thì ghi
 * TẤT CẢ (cách nhau "; ") và chỉ kiểm trùng khi dòng không còn lỗi nào khác.
 *
 * <p>Không đụng DB: mọi dữ liệu tra cứu (bộ tra mã kho, tập Ngăn/lô đã có trong kỳ, tập Ngăn/lô đang chứa hàng) do service
 * nạp một lượt rồi đưa vào, nên kiểm thử được bằng dữ liệu dựng tay.</p>
 */
@Component
@RequiredArgsConstructor
public class QualityMonthlyImporter {

    private final MessageHelper messageHelper;

    /** Kết quả kiểm các cột giá trị của một dòng. */
    public record Checked(Map<String, String> values, LocalDate checkDate, String note, String buildingCode,
                          String binCode, List<String> errors) {
    }

    /** Dòng đã đọc xong và hợp lệ: Ngăn/lô đích + giá trị chuẩn hoá sẵn sàng ghi. */
    public record Parsed(Warehouse leaf, Map<String, String> values, LocalDate checkDate, String note) {
    }

    /** Kết quả một dòng: {@code errors} rỗng ⇒ {@code parsed} có giá trị. */
    public record RowOutcome(RawRow raw, List<String> errors, Parsed parsed) {
        public boolean valid() {
            return errors.isEmpty();
        }
    }

    /** Dữ liệu tra cứu của MỘT lần nhập (đã nạp sẵn). */
    public record Context(QualityMonthlyTemplate template, QualityMonthlyLocations.ImportLookup lookup,
                          Set<Long> existingWarehouseIds, Set<Long> stockWarehouseIds, String goodsName, int month,
                          int year) {
    }

    // ------------------------------------------------------------------------------------------------ cột giá trị

    /**
     * Kiểm + chuẩn hoá các cột của mẫu: số → chuỗi số dấu chấm, ngày → {@link LocalDate}, mã → "0"/"1", chữ → cắt khoảng
     * trắng. {@code cellAt} trả ô theo THỨ TỰ CỘT của mẫu; {@code withLocation = false} bỏ qua Mã Kho / Mã ngăn-lô (popup
     * Sửa chọn vị trí bằng cây, không có hai ô này).
     */
    public Checked checkColumns(QualityMonthlyTemplate template, IntFunction<RawCell> cellAt, boolean withLocation) {
        List<String> errors = new ArrayList<>();
        Map<String, String> values = new LinkedHashMap<>();
        LocalDate checkDate = null;
        String note = null;
        String buildingCode = null;
        String binCode = null;

        List<InputColumn> columns = template.inputs();
        for (int c = 0; c < columns.size(); c++) {
            InputColumn column = columns.get(c);
            if (column.isLocation() && !withLocation) {
                continue;
            }
            RawCell cell = cellAt.apply(c);
            if (cell == null || cell.blank()) {
                if (column.required()) {
                    errors.add(message("qualityMonthly.import.required", column.label()));
                }
                continue;
            }
            String text = cell.text() == null ? "" : cell.text().trim();
            switch (column.type()) {
                case WAREHOUSE_CODE -> buildingCode = text;
                case LOT_CODE -> binCode = text;
                case NUMBER -> {
                    try {
                        BigDecimal number = QualityMonthlyCalculator.parseNumber(text);
                        if (number != null) {
                            values.put(column.code(), QualityMonthlyCalculator.canonical(number));
                        }
                    } catch (NumberFormatException e) {
                        errors.add(message("qualityMonthly.import.notNumber", column.label()));
                    }
                }
                case DATE -> {
                    try {
                        checkDate = cell.date() != null ? cell.date() : QualityMonthlyCalculator.parseDate(text);
                    } catch (IllegalArgumentException e) {
                        errors.add(message("qualityMonthly.import.badDate", column.label()));
                    }
                }
                case CODE -> {
                    if (QualityMonthlyTemplate.CONCLUSION_CODES.contains(text)) {
                        values.put(column.code(), text);
                    } else {
                        errors.add(message("qualityMonthly.import.badCode", column.label(), text));
                    }
                }
                case TEXT -> {
                    if (column.maxLength() > 0 && text.length() > column.maxLength()) {
                        errors.add(message("qualityMonthly.import.textTooLong", column.label(),
                                String.valueOf(column.maxLength())));
                    } else if (QualityMonthlyTemplate.COL_NOTE.equals(column.code())) {
                        note = text;
                    } else {
                        values.put(column.code(), text);
                    }
                }
                default -> {
                }
            }
        }
        return new Checked(values, checkDate, note, buildingCode, binCode, errors);
    }

    // ------------------------------------------------------------------------------------------------ dòng file

    public List<RowOutcome> validate(List<RawRow> rows, Context ctx) {
        List<RowOutcome> outcomes = new ArrayList<>(rows.size());
        Map<Long, Integer> firstLineInFile = new HashMap<>();
        String period = String.format("%02d/%d", ctx.month(), ctx.year());
        for (RawRow row : rows) {
            outcomes.add(validateRow(row, ctx, period, firstLineInFile));
        }
        return outcomes;
    }

    private RowOutcome validateRow(RawRow row, Context ctx, String period, Map<Long, Integer> firstLineInFile) {
        Checked checked = checkColumns(ctx.template(), row::cell, true);
        List<String> errors = new ArrayList<>(checked.errors());

        // Mã Kho / Mã ngăn-lô chỉ đối chiếu khi dòng có đủ cả hai; hàng của ngăn/lô chỉ kiểm khi mã hợp lệ (md).
        Warehouse leaf = null;
        String binCode = checked.binCode();
        if (checked.buildingCode() != null && binCode != null) {
            QualityMonthlyLocations.Resolution resolution = ctx.lookup().resolve(checked.buildingCode(), binCode);
            if (!resolution.valid()) {
                errors.add(message(resolution.errorKey(), resolution.args()));
            } else if (!ctx.stockWarehouseIds().contains(resolution.leaf().getId())) {
                errors.add(message("qualityMonthly.import.binWithoutGoods", binCode, ctx.goodsName()));
            } else {
                leaf = resolution.leaf();
            }
        }

        // Trùng chỉ kiểm khi dòng không còn lỗi nào khác (md).
        if (errors.isEmpty() && leaf != null) {
            if (ctx.existingWarehouseIds().contains(leaf.getId())) {
                errors.add(message("qualityMonthly.import.duplicateInSystem", binCode, period));
            } else if (firstLineInFile.containsKey(leaf.getId())) {
                errors.add(message("qualityMonthly.import.duplicateInFile", binCode, period,
                        String.valueOf(firstLineInFile.get(leaf.getId()))));
            } else {
                firstLineInFile.put(leaf.getId(), row.line());
            }
        }
        Parsed parsed = errors.isEmpty() && leaf != null
                ? new Parsed(leaf, checked.values(), checked.checkDate(), checked.note()) : null;
        return new RowOutcome(row, errors, parsed);
    }

    private String message(String key, Object... args) {
        return messageHelper.getMessage(key, args);
    }
}
