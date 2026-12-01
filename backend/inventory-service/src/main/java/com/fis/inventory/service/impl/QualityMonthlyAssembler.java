package com.fis.inventory.service.impl;

import com.fis.datapermission.context.DataScopeContext;
import com.fis.inventory.dto.QualityMonthlyResultDto;
import com.fis.inventory.entity.Goods;
import com.fis.inventory.entity.QualityMonthlyResult;
import com.fis.inventory.entity.QualityMonthlyResultValue;
import com.fis.inventory.model.QualityMonthlyTemplate;
import com.fis.inventory.model.QualityMonthlyTemplate.InputColumn;
import com.fis.inventory.repository.GoodsRepository;
import com.fis.inventory.repository.QualityMonthlyResultValueRepository;
import com.fis.inventory.repository.QualityMonthlyStockRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Dựng {@link QualityMonthlyResultDto} từ bản ghi: nạp giá trị cột nhập, suy vị trí từ cây kho, tính Tổng / An toàn /
 * Không an toàn và Lượng xuất trong kỳ rồi xếp thành {@code cells} theo đúng khoá cột lá của mẫu — FE chỉ việc vẽ.
 *
 * <p>Tên hàng hiển thị là tên hàng ĐANG CHỌN trên cây (md: không suy từ ngăn/lô hay hợp đồng). "Hàng của mẫu" (để đối
 * chiếu tồn kho và phiếu xuất) là chính tên hàng đó cùng mọi hàng con các cấp: tồn kho nằm ở cấp quy cách (cấp 3) còn
 * cây chỉ hiện tên hàng cấp 2.</p>
 */
@Component
@RequiredArgsConstructor
public class QualityMonthlyAssembler {

    /** Ngày giờ import hiển thị trên bảng. */
    private static final DateTimeFormatter IMPORT_AT = DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm:ss");
    /** Chặn vòng lặp khi dữ liệu cây hàng hỏng (cha trỏ ngược); cây thật chỉ sâu 3 cấp. */
    private static final int MAX_FAMILY_DEPTH = 8;

    private final QualityMonthlyResultValueRepository valueRepository;
    private final QualityMonthlyStockRepository stockRepository;
    private final GoodsRepository goodsRepository;
    private final QualityMonthlyLocations locations;

    /** Mọi thứ MỘT request cần để dựng DTO: mẫu đã thay biến danh mục, danh mục, tên hàng / loại hàng và hàng của mẫu. */
    public record Context(QualityMonthlyTemplate template, QualityMonthlyCatalog.Snapshot catalog, Long goodsId,
                          String goodsName, String categoryName, Set<Long> family) {
    }

    /** Ngày xuất + tổng lượng xuất (tấn) của một Ngăn/lô trong tháng. */
    record ExportInfo(List<LocalDate> dates, BigDecimal tons) {
    }

    // ------------------------------------------------------------------------------------------------ hàng của mẫu

    /** Tên hàng + mọi hàng con các cấp (duyệt từng tầng, mỗi tầng một truy vấn {@code IN}). Bỏ phân quyền: đây là cấu trúc danh mục. */
    public Set<Long> goodsFamily(Long goodsId) {
        Set<Long> family = new LinkedHashSet<>();
        if (goodsId == null) {
            return family;
        }
        family.add(goodsId);
        List<Long> frontier = List.of(goodsId);
        for (int depth = 0; depth < MAX_FAMILY_DEPTH && !frontier.isEmpty(); depth++) {
            List<Long> parents = frontier;
            List<Goods> children = DataScopeContext.runUnscoped(
                    () -> Chunks.apply(parents, goodsRepository::findByParentIdIn));
            frontier = children.stream().map(Goods::getGoodsId).filter(Objects::nonNull).filter(family::add).toList();
        }
        return family;
    }

    // ------------------------------------------------------------------------------------------------ dựng DTO

    /** Giá trị cột nhập của nhiều dòng một lượt (chia lô cho giới hạn 1000 phần tử của IN). */
    public Map<Long, Map<String, String>> loadValues(Collection<Long> resultIds) {
        Map<Long, Map<String, String>> byResult = new HashMap<>();
        if (resultIds == null || resultIds.isEmpty()) {
            return byResult;
        }
        for (QualityMonthlyResultValue value : Chunks.apply(resultIds, valueRepository::findByResultIdIn)) {
            byResult.computeIfAbsent(value.getResultId(), k -> new LinkedHashMap<>())
                    .put(value.getColCode(), value.getValue());
        }
        return byResult;
    }

    public List<QualityMonthlyResultDto> toDtos(List<QualityMonthlyResult> rows, Context ctx) {
        return toDtos(rows, ctx, locations.describe(rows.stream().map(QualityMonthlyResult::getWarehouseId).toList()));
    }

    /** {@code infos} đã tra sẵn (service cần vị trí để lọc trước khi dựng). */
    public List<QualityMonthlyResultDto> toDtos(List<QualityMonthlyResult> rows, Context ctx,
                                                Map<Long, QualityMonthlyLocations.Info> infos) {
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<Long, Map<String, String>> values = loadValues(rows.stream().map(QualityMonthlyResult::getId).toList());
        Map<String, Map<Long, ExportInfo>> exportsByPeriod = exportsByPeriod(rows, ctx);
        List<QualityMonthlyResultDto> out = new ArrayList<>(rows.size());
        for (QualityMonthlyResult row : rows) {
            Map<String, String> rowValues = values.getOrDefault(row.getId(), Map.of());
            QualityMonthlyLocations.Info info = infos.get(row.getWarehouseId());
            ExportInfo export = exportsByPeriod.getOrDefault(periodKey(row), Map.of()).get(row.getWarehouseId());
            out.add(toDto(row, rowValues, info, ctx, export));
        }
        return out;
    }

    private QualityMonthlyResultDto toDto(QualityMonthlyResult row, Map<String, String> values,
                                          QualityMonthlyLocations.Info info, Context ctx, ExportInfo export) {
        QualityMonthlyResultDto dto = new QualityMonthlyResultDto();
        dto.setId(row.getId());
        dto.setTemplateCode(row.getTemplateCode());
        dto.setTemplateName(ctx.template().name());
        dto.setGoodsId(row.getGoodsId());
        dto.setGoodsName(ctx.goodsName());
        dto.setGoodsCategoryName(ctx.categoryName());
        dto.setPeriodYear(row.getPeriodYear());
        dto.setPeriodMonth(row.getPeriodMonth());
        dto.setSeqNo(row.getSeqNo());
        dto.setWarehouseId(row.getWarehouseId());
        if (info != null) {
            dto.setBranchName(info.branchName());
            dto.setSiteLabel(info.siteLabel());
            dto.setBuildingCode(info.buildingCode());
            dto.setBuildingName(info.buildingName());
            dto.setBinCode(info.binCode());
            dto.setBinName(info.binName());
        }
        dto.setValues(storedValues(ctx.template(), values));
        dto.setCheckDate(row.getCheckDate());
        dto.setNote(row.getNote());
        dto.setCells(cells(row, values, info, ctx, export));
        dto.setCreatedBy(row.getCreatedBy());
        dto.setCreatedAt(row.getCreatedAt());
        dto.setUpdatedBy(row.getUpdatedBy());
        dto.setUpdatedAt(row.getUpdatedAt());
        return dto;
    }

    /** Chỉ giữ cột còn thuộc mẫu (cột lạ của dữ liệu cũ không lộ ra popup). */
    private static Map<String, String> storedValues(QualityMonthlyTemplate template, Map<String, String> values) {
        Map<String, String> out = new LinkedHashMap<>();
        for (InputColumn column : template.inputs()) {
            if (column.storedAsValue() && values.get(column.code()) != null) {
                out.put(column.code(), values.get(column.code()));
            }
        }
        return out;
    }

    /**
     * Các ô hiển thị theo khoá cột lá của mẫu. Ô trống không có khoá. Số → {@code BigDecimal}; ngày kiểm tra → chuỗi
     * {@code yyyy-MM-dd}; Ngày xuất / Ngày import → chuỗi đã định dạng.
     */
    private static Map<String, Object> cells(QualityMonthlyResult row, Map<String, String> values,
                                             QualityMonthlyLocations.Info info, Context ctx, ExportInfo export) {
        QualityMonthlyTemplate template = ctx.template();
        Map<String, Object> cells = new LinkedHashMap<>();
        if (info != null) {
            put(cells, "chiCuc", info.branchName());
            put(cells, "diemKho", info.siteLabel());
            put(cells, "tenKho", info.buildingName());
            put(cells, "tenNganLo", info.binName());
            put(cells, "maNganLo", info.binCode());
        }
        put(cells, "tenHang", ctx.goodsName());

        BigDecimal total = QualityMonthlyCalculator.total(template, values);
        boolean safe = QualityMonthlyCalculator.isSafe(template, values);
        cells.put("tong", total);
        // md dòng 33: ô còn lại để trống — không có khoá, không ghi 0.
        cells.put(safe ? "anToan" : "khongAnToan", total);

        for (InputColumn column : template.inputs()) {
            String raw = column.storedAsValue() ? values.get(column.code()) : null;
            if (raw == null || raw.isBlank()) {
                continue;
            }
            switch (column.type()) {
                case NUMBER -> {
                    BigDecimal number = number(raw);
                    if (number != null) {
                        cells.put(column.code(), number);
                    }
                }
                case CODE -> cells.put(column.code() + "_NAME", ctx.catalog().conclusionName(raw));
                default -> cells.put(column.code(), raw);
            }
        }
        if (row.getCheckDate() != null) {
            cells.put(QualityMonthlyTemplate.COL_CHECK_DATE, row.getCheckDate().toString());
        }
        put(cells, QualityMonthlyTemplate.COL_NOTE, row.getNote());
        if (export != null && !export.dates().isEmpty()) {
            cells.put("ngayXuat", QualityMonthlyCalculator.joinDates(export.dates()));
            cells.put("luongXuat", export.tons());
        }
        put(cells, "nguoiImport", row.getCreatedBy());
        if (row.getCreatedAt() != null) {
            cells.put("ngayImport", row.getCreatedAt().format(IMPORT_AT));
        }
        return cells;
    }

    private static void put(Map<String, Object> cells, String key, String value) {
        if (value != null && !value.isBlank()) {
            cells.put(key, value);
        }
    }

    private static BigDecimal number(String raw) {
        try {
            return QualityMonthlyCalculator.parseNumber(raw);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    // ------------------------------------------------------------------------------------------------ lượng xuất

    private static String periodKey(QualityMonthlyResult row) {
        return row.getPeriodYear() + "-" + row.getPeriodMonth();
    }

    /** Lượng xuất theo từng kỳ có trong {@code rows} (thực tế chỉ một kỳ) → (Ngăn/lô → ngày + tấn). */
    private Map<String, Map<Long, ExportInfo>> exportsByPeriod(List<QualityMonthlyResult> rows, Context ctx) {
        Map<String, Set<Long>> warehousesByPeriod = new LinkedHashMap<>();
        Map<String, QualityMonthlyResult> sample = new HashMap<>();
        for (QualityMonthlyResult row : rows) {
            warehousesByPeriod.computeIfAbsent(periodKey(row), k -> new LinkedHashSet<>()).add(row.getWarehouseId());
            sample.putIfAbsent(periodKey(row), row);
        }
        Map<String, Map<Long, ExportInfo>> out = new HashMap<>();
        warehousesByPeriod.forEach((key, warehouseIds) -> {
            QualityMonthlyResult first = sample.get(key);
            out.put(key, exports(ctx, warehouseIds, first.getPeriodYear(), first.getPeriodMonth()));
        });
        return out;
    }

    /**
     * Phiếu xuất ĐÃ DUYỆT của các Ngăn/lô trong tháng của kỳ → Ngày xuất (tăng dần, bỏ trùng) + tổng lượng đổi ra TẤN.
     * Không có phiếu → không có mục (ô trống, đúng prototype: "Không có phiếu trong tháng → để trống").
     */
    Map<Long, ExportInfo> exports(Context ctx, Collection<Long> warehouseIds, int year, int month) {
        if (warehouseIds.isEmpty() || ctx.family().isEmpty()) {
            return Map.of();
        }
        LocalDate from = LocalDate.of(year, month, 1);
        LocalDate to = from.withDayOfMonth(from.lengthOfMonth());
        List<Object[]> movements = Chunks.apply(warehouseIds,
                chunk -> stockRepository.exports(ctx.family(), chunk, from, to));

        Map<Long, List<LocalDate>> dates = new HashMap<>();
        Map<Long, BigDecimal> tons = new HashMap<>();
        for (Object[] row : movements) {
            Long warehouseId = row[0] instanceof Number n ? n.longValue() : null;
            LocalDate day = toLocalDate(row[1]);
            if (warehouseId == null || day == null) {
                continue;
            }
            BigDecimal qty = row[2] instanceof BigDecimal b ? b : row[2] instanceof Number n ? new BigDecimal(n.toString())
                    : BigDecimal.ZERO;
            dates.computeIfAbsent(warehouseId, k -> new ArrayList<>()).add(day);
            tons.merge(warehouseId, toTons(qty, row[3] == null ? null : row[3].toString()), BigDecimal::add);
        }
        return dates.entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey,
                e -> new ExportInfo(e.getValue(), tons.getOrDefault(e.getKey(), BigDecimal.ZERO))));
    }

    /** Đổi số lượng theo ĐVT của hàng ra tấn, theo MÃ UNIT của hàng ({@code GOODS.UOM}). */
    static BigDecimal toTons(BigDecimal qty, String uomCode) {
        return QualityMonthlyCalculator.toTons(qty, uomCode);
    }

    /** Cột thời điểm của truy vấn native: Hibernate trả {@link Timestamp} hoặc {@link LocalDateTime} tùy driver. */
    static LocalDate toLocalDate(Object value) {
        if (value instanceof Timestamp ts) {
            return ts.toLocalDateTime().toLocalDate();
        }
        if (value instanceof LocalDateTime dt) {
            return dt.toLocalDate();
        }
        if (value instanceof LocalDate d) {
            return d;
        }
        if (value instanceof java.sql.Date sd) {
            return sd.toLocalDate();
        }
        if (value instanceof java.util.Date date) {
            return new Timestamp(date.getTime()).toLocalDateTime().toLocalDate();
        }
        return null;
    }
}
