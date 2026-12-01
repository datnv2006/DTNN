package com.fis.inventory.service.impl;

import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.datapermission.context.DataScopeContext;
import com.fis.inventory.dto.QualityMonthlyFilterOptionsDto;
import com.fis.inventory.dto.QualityMonthlyImportResultDto;
import com.fis.inventory.dto.QualityMonthlyListDto;
import com.fis.inventory.dto.QualityMonthlyLocationNodeDto;
import com.fis.inventory.dto.QualityMonthlyMetaDto;
import com.fis.inventory.dto.QualityMonthlyPeriodsDto;
import com.fis.inventory.dto.QualityMonthlyResultDto;
import com.fis.inventory.dto.QualityMonthlyTreeDto;
import com.fis.inventory.entity.Goods;
import com.fis.inventory.entity.GoodsCategory;
import com.fis.inventory.entity.QualityCriteriaItem;
import com.fis.inventory.entity.QualityCriteriaSet;
import com.fis.inventory.entity.QualityMonthlyResult;
import com.fis.inventory.entity.QualityMonthlyResultValue;
import com.fis.inventory.entity.Warehouse;
import com.fis.inventory.model.QualityMonthlyTemplate;
import com.fis.inventory.model.QualityMonthlyTemplate.InputColumn;
import com.fis.inventory.model.request.QualityMonthlyResultFilterRequest;
import com.fis.inventory.repository.GoodsCategoryMinistryRepository;
import com.fis.inventory.repository.GoodsCategoryRepository;
import com.fis.inventory.repository.GoodsRepository;
import com.fis.inventory.repository.QualityCriteriaItemRepository;
import com.fis.inventory.repository.QualityCriteriaSetRepository;
import com.fis.inventory.repository.QualityMonthlyResultRepository;
import com.fis.inventory.repository.QualityMonthlyResultValueRepository;
import com.fis.inventory.repository.QualityMonthlyStockRepository;
import com.fis.inventory.repository.WarehouseRepository;
import com.fis.inventory.service.QualityMonthlyResultService;
import com.fis.inventory.service.impl.QualityMonthlyExcelHelper.CriteriaRow;
import com.fis.inventory.service.impl.QualityMonthlyExcelHelper.ImportException;
import com.fis.inventory.service.impl.QualityMonthlyExcelHelper.RawCell;
import com.fis.inventory.service.impl.QualityMonthlyExcelHelper.ReadResult;
import com.fis.inventory.service.impl.QualityMonthlyImporter.RowOutcome;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.text.Collator;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Màn "Import báo cáo chất lượng theo tháng" (md {@code 7-Import_du_lieu_hang/Import_du_lieu_gao.md}).
 *
 * <p>Điểm dễ sai nếu đọc lướt:</p>
 * <ol>
 *   <li><b>Dữ liệu vào CHỈ bằng "Nhập từ file", TẤT CẢ HOẶC KHÔNG.</b> Có bất kỳ cột / dòng nào lỗi thì không ghi dòng nào,
 *       trả danh sách lỗi (HTTP 200, {@code success = false}) kèm file "kết quả nhập" — không ném exception, popup
 *       giữ nguyên để người dùng sửa file.</li>
 *   <li><b>Luật trùng rộng hơn khoá DB.</b> md: Ngăn/lô đã có trong cùng kỳ là trùng BẤT KỂ mẫu, còn UNIQUE của bảng chỉ
 *       gồm cả mẫu — nên service tự kiểm (có bọc {@code runUnscoped}: bản ghi của người khác cũng tính là trùng).</li>
 *   <li><b>Ngăn/lô phải đang chứa hàng của mẫu</b> (theo tồn kho): "hàng của mẫu" là tên hàng chọn trên cây cùng mọi hàng
 *       con (cấp quy cách). Popup Sửa chỉ ép luật này khi ĐỔI vị trí — vị trí cũ hết tồn vẫn mở / sửa được.</li>
 *   <li><b>Sửa ghi giá trị tại chỗ</b> (cập nhật dòng cũ, xóa dòng cột đã bỏ trống) chứ không xóa-rồi-thêm: Hibernate
 *       chạy INSERT trước DELETE khi flush nên xóa-thêm cùng khoá {@code (RESULT_ID, COL_CODE)} vỡ UNIQUE.</li>
 * </ol>
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class QualityMonthlyResultServiceImpl implements QualityMonthlyResultService {

    /** Loại hàng của Cục DTNN: Bộ/ngành quản lý chứa mã này (md dòng 13). */
    private static final String MINISTRY_DTNN = "BTC";
    private static final int STATUS_ACTIVE = 1;
    private static final String CRITERIA_GROUP_GOODS = "HANG";
    private static final int MIN_YEAR = 2000;
    private static final int MAX_YEAR = 2100;
    /** md: danh sách lỗi hiện tối đa 50 dòng, còn lại nói bằng một dòng "… còn K dòng lỗi". */
    static final int MAX_ERROR_LINES = 50;
    /** Mã cấp UNIT_LEVEL: 5 Ngăn, 6 Lô. */
    private static final String LEVEL_COMPARTMENT = "5";
    private static final String LEVEL_LOT = "6";

    private static final Collator VI_COLLATOR = Collator.getInstance(Locale.forLanguageTag("vi"));
    private static final Comparator<String> VI_ORDER = VI_COLLATOR::compare;

    private final QualityMonthlyResultRepository resultRepository;
    private final QualityMonthlyResultValueRepository valueRepository;
    private final QualityMonthlyStockRepository stockRepository;
    private final GoodsRepository goodsRepository;
    private final GoodsCategoryRepository goodsCategoryRepository;
    private final GoodsCategoryMinistryRepository categoryMinistryRepository;
    private final QualityCriteriaSetRepository criteriaSetRepository;
    private final QualityCriteriaItemRepository criteriaItemRepository;
    private final WarehouseRepository warehouseRepository;
    private final QualityMonthlyCatalog catalog;
    private final QualityMonthlyLocations locations;
    private final QualityMonthlyAssembler assembler;
    private final QualityMonthlyImporter importer;
    private final QualityMonthlyExcelHelper excelHelper;
    private final MessageHelper messageHelper;

    // =================================================================================================================
    // Khai báo, cây, kỳ, bộ lọc
    // =================================================================================================================

    @Override
    public QualityMonthlyMetaDto getMeta() {
        QualityMonthlyCatalog.Snapshot snapshot = catalog.snapshot();
        return QualityMonthlyMetaDto.builder()
                .templates(QualityMonthlyTemplate.ALL.stream().map(t -> toInfo(snapshot.resolve(t))).toList())
                .conclusions(snapshot.conclusions())
                .build();
    }

    private static QualityMonthlyMetaDto.TemplateInfo toInfo(QualityMonthlyTemplate t) {
        return QualityMonthlyMetaDto.TemplateInfo.builder()
                .code(t.code()).name(t.name()).sheetName(t.sheetName()).templateFileName(t.templateFileName())
                .unitLabel(t.unitLabel()).goodsNames(t.goodsNames())
                .inputs(t.inputs().stream().map(c -> QualityMonthlyMetaDto.InputInfo.builder()
                        .code(c.code()).label(c.label()).type(c.type().name()).required(c.required())
                        .maxLength(c.maxLength()).build()).toList())
                .tableHeader(t.tableHeader().stream().map(row -> row.stream()
                        .map(h -> QualityMonthlyMetaDto.HeaderCellInfo.builder().label(h.label()).colSpan(h.colSpan())
                                .rowSpan(h.rowSpan()).columnKey(h.columnKey()).build()).toList()).toList())
                .tableColumns(t.tableColumns().stream().map(c -> QualityMonthlyMetaDto.ColumnInfo.builder()
                        .key(c.key()).kind(c.kind().name()).decimals(c.decimals()).warning(c.warning())
                        .secondaryKey(c.secondaryKey()).build()).toList())
                .build();
    }

    @Override
    public QualityMonthlyTreeDto getTree() {
        log.info("Lấy cây Loại hàng / Tên hàng của màn Import báo cáo chất lượng theo tháng");
        List<Long> categoryIds = categoryMinistryRepository.findDistinctGoodsCategoryIdsByMinistryCode(MINISTRY_DTNN);
        if (categoryIds.isEmpty()) {
            // Lỗi cấu hình dữ liệu, không phải lỗi mã: màn trống mà không có exception nào — để lại dấu ở log cho người vận hành.
            log.warn("Cây Import báo cáo chất lượng theo tháng rỗng: chưa có loại hàng nào gắn Bộ/ngành quản lý '{}' "
                    + "(bảng GOODS_CATEGORY_MINISTRY)", MINISTRY_DTNN);
            return QualityMonthlyTreeDto.builder().categories(List.of()).build();
        }
        List<GoodsCategory> categories = goodsCategoryRepository
                .findByIdInAndStatusOrderByCategoryNameAsc(categoryIds, STATUS_ACTIVE);
        Map<Long, List<Goods>> goodsByCategory = goodsRepository
                .findByGoodsCategoryIdInAndStatusOrderByGoodsNameAsc(categoryIds, STATUS_ACTIVE).stream()
                // Cây chỉ hiện tên hàng CẤP 2 (không cha) đã có mẫu; cấp quy cách (cấp 3) là con của chúng.
                .filter(g -> g.getParentId() == null && g.getGoodsCategoryId() != null
                        && QualityMonthlyTemplate.forGoodsName(g.getGoodsName()) != null)
                .collect(Collectors.groupingBy(Goods::getGoodsCategoryId));

        List<QualityMonthlyTreeDto.CategoryNode> nodes = categories.stream()
                .filter(c -> goodsByCategory.containsKey(c.getId()))
                .sorted(Comparator.comparing(c -> nullToEmpty(c.getCategoryName()), VI_ORDER))
                .map(c -> QualityMonthlyTreeDto.CategoryNode.builder()
                        .id(c.getId()).code(c.getCategoryCode()).name(c.getCategoryName())
                        .goods(goodsByCategory.get(c.getId()).stream()
                                // Trùng tên (cùng loại có 2 bản ghi "Gạo tẻ") thì xếp theo mã hàng rồi id: thứ tự luôn như nhau
                                // giữa các lần nạp nên nút chọn sẵn không nhảy qua lại giữa hai bản.
                                .sorted(Comparator.comparing((Goods g) -> nullToEmpty(g.getGoodsName()), VI_ORDER)
                                        .thenComparing(g -> nullToEmpty(g.getGoodsCode()))
                                        .thenComparing(Goods::getGoodsId, Comparator.nullsLast(Comparator.naturalOrder())))
                                .map(g -> QualityMonthlyTreeDto.GoodsNode.builder()
                                        .id(g.getGoodsId()).code(g.getGoodsCode()).name(g.getGoodsName())
                                        .templateCode(QualityMonthlyTemplate.forGoodsName(g.getGoodsName()).code())
                                        .build())
                                .toList())
                        .build())
                .toList();
        if (nodes.isEmpty()) {
            log.warn("Cây Import báo cáo chất lượng theo tháng rỗng: có {} loại hàng gắn Bộ/ngành '{}' nhưng không có tên hàng cấp 2 "
                    + "đang hiệu lực nào khớp mẫu import ({})", categoryIds.size(), MINISTRY_DTNN,
                    QualityMonthlyTemplate.ALL.stream().map(t -> String.join("/", t.goodsNames())).collect(Collectors.joining(", ")));
        }
        return QualityMonthlyTreeDto.builder().categories(nodes).build();
    }

    @Override
    public QualityMonthlyPeriodsDto getPeriods(Long goodsId) {
        requireGoods(goodsId);
        Set<Integer> years = new TreeSet<>(Comparator.reverseOrder());
        years.addAll(resultRepository.findDistinctYears(goodsId));
        years.add(LocalDate.now().getYear());
        QualityMonthlyResult latest = resultRepository.findFirstByGoodsIdOrderByPeriodYearDescPeriodMonthDesc(goodsId)
                .orElse(null);
        return QualityMonthlyPeriodsDto.builder()
                .years(List.copyOf(years))
                .latestYear(latest == null ? null : latest.getPeriodYear())
                .latestMonth(latest == null ? null : latest.getPeriodMonth())
                .build();
    }

    @Override
    public QualityMonthlyFilterOptionsDto getFilterOptions(Long goodsId) {
        Goods goods = requireGoods(goodsId);
        List<QualityMonthlyResult> rows = resultRepository.findByGoodsId(goodsId);
        Map<Long, QualityMonthlyLocations.Info> infos = locations.describe(
                rows.stream().map(QualityMonthlyResult::getWarehouseId).toList());
        return QualityMonthlyFilterOptionsDto.builder()
                .branches(distinctSorted(infos.values().stream().map(QualityMonthlyLocations.Info::branchName)))
                .sites(distinctSorted(infos.values().stream().map(QualityMonthlyLocations.Info::siteLabel)))
                .goodsNames(rows.isEmpty() ? List.of() : List.of(goods.getGoodsName()))
                .build();
    }

    private static List<String> distinctSorted(Stream<String> values) {
        return values.filter(v -> v != null && !v.isBlank()).distinct().sorted(VI_ORDER).toList();
    }

    // =================================================================================================================
    // Bảng dữ liệu
    // =================================================================================================================

    @Override
    public QualityMonthlyListDto search(QualityMonthlyResultFilterRequest filter) {
        requireFilter(filter);
        log.info("Tìm báo cáo chất lượng theo tháng: goodsId={}, kỳ {}/{}", filter.getGoodsId(), filter.getPeriodMonth(),
                filter.getPeriodYear());
        QualityMonthlyAssembler.Context ctx = context(filter.getGoodsId());
        List<QualityMonthlyResultDto> rows = filteredRows(filter, ctx);
        return QualityMonthlyListDto.builder().rows(rows).total(rows.size()).build();
    }

    private List<QualityMonthlyResultDto> filteredRows(QualityMonthlyResultFilterRequest filter,
                                                       QualityMonthlyAssembler.Context ctx) {
        List<QualityMonthlyResult> rows = resultRepository.findByGoodsIdAndPeriodYearAndPeriodMonthOrderBySeqNoAscIdAsc(
                filter.getGoodsId(), filter.getPeriodYear(), filter.getPeriodMonth());
        Map<Long, QualityMonthlyLocations.Info> infos = locations.describe(
                rows.stream().map(QualityMonthlyResult::getWarehouseId).toList());
        List<QualityMonthlyResult> kept = rows.stream()
                .filter(r -> matches(filter, infos.get(r.getWarehouseId()), ctx.goodsName()))
                .toList();
        return assembler.toDtos(kept, ctx, infos);
    }

    /** Ô tìm nhanh (Điểm kho, Kho, Ngăn/lô, Tên hàng; gần đúng, bỏ dấu) và Lọc nâng cao ghép AND (md dòng 14-15). */
    static boolean matches(QualityMonthlyResultFilterRequest filter, QualityMonthlyLocations.Info info, String goodsName) {
        if (hasText(filter.getBranchName())
                && (info == null || !sameText(filter.getBranchName(), info.branchName()))) {
            return false;
        }
        if (hasText(filter.getSiteLabel()) && (info == null || !sameText(filter.getSiteLabel(), info.siteLabel()))) {
            return false;
        }
        if (hasText(filter.getGoodsName()) && !sameText(filter.getGoodsName(), goodsName)) {
            return false;
        }
        if (hasText(filter.getKeyword())) {
            String needle = QualityMonthlyTemplate.normalize(filter.getKeyword());
            String haystack = QualityMonthlyTemplate.normalize(String.join(" ",
                    info == null ? "" : nullToEmpty(info.siteLabel()), info == null ? "" : nullToEmpty(info.buildingCode()),
                    info == null ? "" : nullToEmpty(info.buildingName()), info == null ? "" : nullToEmpty(info.binCode()),
                    info == null ? "" : nullToEmpty(info.binName()), nullToEmpty(goodsName)));
            return haystack.contains(needle);
        }
        return true;
    }

    @Override
    public QualityMonthlyResultDto getById(Long id) {
        QualityMonthlyResult row = findRow(id);
        return assembler.toDtos(List.of(row), context(row.getGoodsId())).get(0);
    }

    // =================================================================================================================
    // Sửa / Xóa
    // =================================================================================================================

    @Override
    @Transactional
    public QualityMonthlyResultDto update(QualityMonthlyResultDto dto) {
        if (dto == null || dto.getId() == null) {
            throw validation("qualityMonthly.validation.id.required");
        }
        log.info("Cập nhật báo cáo chất lượng theo tháng: id={}", dto.getId());
        QualityMonthlyResult row = findRow(dto.getId());
        QualityMonthlyAssembler.Context ctx = context(row.getGoodsId());

        Warehouse leaf = requireLeaf(dto.getWarehouseId());
        String period = String.format("%02d/%d", row.getPeriodMonth(), row.getPeriodYear());
        // Trùng Ngăn/lô cùng kỳ ở bản ghi KHÁC: bỏ phân quyền — bản ghi của người khác cũng tính là trùng.
        boolean duplicate = DataScopeContext.runUnscoped(() -> resultRepository
                .existsByWarehouseIdAndPeriodYearAndPeriodMonthAndIdNot(leaf.getId(), row.getPeriodYear(),
                        row.getPeriodMonth(), row.getId()));
        if (duplicate) {
            throw validation("qualityMonthly.validation.location.duplicate", leaf.getCode(), period);
        }
        if (!Objects.equals(leaf.getId(), row.getWarehouseId()) && !holdsGoods(ctx, leaf.getId())) {
            throw validation("qualityMonthly.validation.location.noGoods", leaf.getCode(), ctx.goodsName());
        }

        QualityMonthlyTemplate template = ctx.template();
        List<InputColumn> columns = template.inputs();
        QualityMonthlyImporter.Checked checked = importer.checkColumns(template, index -> cellOf(dto, columns.get(index)),
                false);
        if (!checked.errors().isEmpty()) {
            throw new ValidationException(String.join("; ", checked.errors()));
        }

        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());
        String user = CoreUtils.getUsername();
        row.setWarehouseId(leaf.getId());
        row.setCheckDate(checked.checkDate());
        row.setNote(checked.note());
        row.setUpdatedBy(user);
        row.setUpdatedAt(now);
        resultRepository.save(row);
        replaceValues(row.getId(), checked.values(), user, now);

        log.info("Cập nhật báo cáo chất lượng theo tháng thành công: id={}", row.getId());
        return assembler.toDtos(List.of(row), ctx).get(0);
    }

    /** Ô của popup Sửa theo cột của mẫu: ngày kiểm tra / ghi chú ở trường riêng, còn lại trong {@code values}. */
    private static RawCell cellOf(QualityMonthlyResultDto dto, InputColumn column) {
        if (QualityMonthlyTemplate.COL_CHECK_DATE.equals(column.code())) {
            LocalDate date = dto.getCheckDate();
            return date == null ? RawCell.EMPTY : new RawCell(QualityMonthlyCalculator.formatDate(date), date);
        }
        String text = QualityMonthlyTemplate.COL_NOTE.equals(column.code()) ? dto.getNote()
                : dto.getValues() == null ? null : dto.getValues().get(column.code());
        return text == null || text.isBlank() ? RawCell.EMPTY : new RawCell(text.trim(), null);
    }

    /**
     * Ghi giá trị tại chỗ: dòng có sẵn được cập nhật, cột mới thêm, cột đã bỏ trống thì xóa (xem javadoc lớp: không
     * xóa-rồi-thêm vì INSERT chạy trước DELETE khi flush).
     */
    private void replaceValues(Long resultId, Map<String, String> values, String user, LocalDateTime now) {
        Map<String, QualityMonthlyResultValue> existing = valueRepository.findByResultId(resultId).stream()
                .collect(Collectors.toMap(QualityMonthlyResultValue::getColCode, v -> v, (a, b) -> a, LinkedHashMap::new));
        List<QualityMonthlyResultValue> toSave = new ArrayList<>();
        for (Map.Entry<String, String> entry : values.entrySet()) {
            QualityMonthlyResultValue value = existing.remove(entry.getKey());
            if (value == null) {
                value = new QualityMonthlyResultValue();
                value.setResultId(resultId);
                value.setColCode(entry.getKey());
                value.setCreatedBy(user);
                value.setCreatedAt(now);
            }
            value.setValue(entry.getValue());
            value.setUpdatedBy(user);
            value.setUpdatedAt(now);
            toSave.add(value);
        }
        valueRepository.saveAll(toSave);
        valueRepository.deleteAll(existing.values());
    }

    @Override
    @Transactional
    public void delete(Long id) {
        // CỐ Ý không runUnscoped: dòng ngoài phạm vi dữ liệu của người dùng thì trả "không tìm thấy" (CLAUDE.md §16b).
        QualityMonthlyResult row = findRow(id);
        log.info("Xóa báo cáo chất lượng theo tháng: id={}, goodsId={}, kỳ {}/{}", id, row.getGoodsId(),
                row.getPeriodMonth(), row.getPeriodYear());
        valueRepository.deleteByResultId(id);
        resultRepository.delete(row);
    }

    // =================================================================================================================
    // Cây vị trí lưu kho
    // =================================================================================================================

    @Override
    public List<QualityMonthlyLocationNodeDto> getLocations(Long goodsId, Long includeWarehouseId) {
        requireGoods(goodsId);
        List<Long> candidates = stockRepository.warehouseIdsWithGoods(assembler.goodsFamily(goodsId)).stream()
                .map(Number::longValue).toList();
        return locations.tree(candidates, includeWarehouseId);
    }

    /** Popup Sửa chỉ chọn tới Lô, hoặc Ngăn không chia lô — nút cấp cao hơn / không tồn tại báo cùng một câu. */
    private Warehouse requireLeaf(Long warehouseId) {
        if (warehouseId == null) {
            throw validation("qualityMonthly.validation.location.required");
        }
        Warehouse node = warehouseRepository.findById(warehouseId).orElse(null);
        if (node == null || !isSavableLeaf(node)) {
            throw validation("qualityMonthly.validation.location.required");
        }
        return node;
    }

    /** Lô, hoặc Ngăn không có lô con (đủ Nhà kho phía trên, vì cột "Kho" của bảng suy từ Nhà kho). */
    private boolean isSavableLeaf(Warehouse node) {
        if (WarehouseTreeHelper.LOT.equals(node.getWhLevel())) {
            return true;
        }
        if (!WarehouseTreeHelper.COMPARTMENT.equals(node.getWhLevel())) {
            return false;
        }
        return DataScopeContext.runUnscoped(() -> warehouseRepository.findByParentIdIn(List.of(node.getId())).stream()
                .noneMatch(child -> WarehouseTreeHelper.LOT.equals(child.getWhLevel())));
    }

    private boolean holdsGoods(QualityMonthlyAssembler.Context ctx, Long warehouseId) {
        return stockRepository.warehouseIdsWithGoods(ctx.family()).stream()
                .anyMatch(id -> Objects.equals(id.longValue(), warehouseId));
    }

    // =================================================================================================================
    // File mẫu / Nhập từ file / Xuất danh sách
    // =================================================================================================================

    @Override
    public byte[] importTemplate(Long goodsId) {
        QualityMonthlyAssembler.Context ctx = context(goodsId);
        log.info("Tải file mẫu import báo cáo chất lượng theo tháng: mẫu={}", ctx.template().code());
        QualityMonthlyCatalog.Snapshot snapshot = catalog.snapshot();
        return excelHelper.buildTemplate(ctx.template(), locations.allLeaves(), storedGoodsByWarehouse(),
                criteriaRows(ctx, snapshot), snapshot.conclusions(), levelName(snapshot, LEVEL_LOT, "Lô"),
                levelName(snapshot, LEVEL_COMPARTMENT, "Ngăn"), LocalDate.now());
    }

    @Override
    public String importTemplateFileName(Long goodsId) {
        return templateOf(requireGoods(goodsId)).templateFileName();
    }

    private static String levelName(QualityMonthlyCatalog.Snapshot snapshot, String code, String fallback) {
        String name = snapshot.name(QualityMonthlyCatalog.UNIT_LEVEL, code);
        return name == null ? fallback : name;
    }

    /** Cột "Tên hàng đang bảo quản" của sheet DM kho: mọi tên hàng còn tồn của Ngăn/lô, cách nhau dấu phẩy. */
    private Map<Long, String> storedGoodsByWarehouse() {
        Map<Long, Set<String>> names = new HashMap<>();
        for (Object[] row : stockRepository.storedGoods()) {
            if (row[0] instanceof Number id && row[1] != null) {
                names.computeIfAbsent(id.longValue(), k -> new LinkedHashSet<>()).add(row[1].toString());
            }
        }
        Map<Long, String> out = new HashMap<>();
        names.forEach((id, goods) -> out.put(id, String.join(", ", goods)));
        return out;
    }

    /** Sheet tham chiếu "DM chỉ tiêu chất lượng": bộ chỉ tiêu HÀNG còn hiệu lực của hàng của mẫu, từng dòng chỉ tiêu. */
    private List<CriteriaRow> criteriaRows(QualityMonthlyAssembler.Context ctx, QualityMonthlyCatalog.Snapshot snapshot) {
        LocalDate today = LocalDate.now();
        List<QualityCriteriaSet> sets = criteriaSetRepository
                .findByCriteriaGroupAndStatusAndGoodsIdIn(CRITERIA_GROUP_GOODS, STATUS_ACTIVE, ctx.family()).stream()
                .filter(s -> s.getExpiryDate() == null || !s.getExpiryDate().isBefore(today))
                .toList();
        if (sets.isEmpty()) {
            return List.of();
        }
        Map<Long, Goods> goods = goodsRepository.findByGoodsIdIn(
                        sets.stream().map(QualityCriteriaSet::getGoodsId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(Goods::getGoodsId, g -> g, (a, b) -> a));
        Map<Long, List<QualityCriteriaItem>> itemsBySet = Chunks.apply(
                        sets.stream().map(QualityCriteriaSet::getCriteriaSetId).toList(),
                        criteriaItemRepository::findByCriteriaSetIdInOrderByCriteriaSetIdAscItemIdAsc).stream()
                .collect(Collectors.groupingBy(QualityCriteriaItem::getCriteriaSetId, LinkedHashMap::new, Collectors.toList()));

        List<CriteriaRow> rows = new ArrayList<>();
        sets.stream().sorted(Comparator.comparing(
                        (QualityCriteriaSet s) -> nullToEmpty(goods.containsKey(s.getGoodsId())
                                ? goods.get(s.getGoodsId()).getGoodsCode() : s.getCriteriaCode()), VI_ORDER)
                .thenComparing(s -> nullToEmpty(s.getCriteriaSetName()), VI_ORDER))
                .forEach(set -> {
                    Goods g = goods.get(set.getGoodsId());
                    // Mã bộ chỉ tiêu hiển thị là Mã hàng DTQG (QualityCriteriaServiceImpl); chưa có hàng thì mã nội bộ.
                    String setCode = g != null ? g.getGoodsCode() : set.getCriteriaCode();
                    String setName = hasText(set.getCriteriaSetName()) ? set.getCriteriaSetName()
                            : g != null ? g.getGoodsName() : "";
                    for (QualityCriteriaItem item : itemsBySet.getOrDefault(set.getCriteriaSetId(), List.of())) {
                        String type = snapshot.indicatorName(item.getSectionType());
                        rows.add(new CriteriaRow(setCode, setName,
                                type != null ? type : firstText(item.getSectionTitle(), item.getSectionType()),
                                item.getItemCode(), item.getName(), firstText(item.getRequirement(), item.getSpecValue()),
                                item.getUom()));
                    }
                });
        return rows;
    }

    @Override
    @Transactional
    public QualityMonthlyImportResultDto importFile(MultipartFile file, Long goodsId, Integer month, Integer year) {
        requirePeriod(month, year);
        QualityMonthlyAssembler.Context ctx = context(goodsId);
        QualityMonthlyTemplate template = ctx.template();
        String period = String.format("%02d/%d", month, year);
        String fileName = file == null ? null : file.getOriginalFilename();
        log.info("Nhập báo cáo chất lượng theo tháng: mẫu={}, goodsId={}, kỳ {}, file={}", template.code(), goodsId,
                period, MinistryMovementQuery.logSafe(fileName));

        if (file == null || file.isEmpty()) {
            return rejected("qualityMonthly.import.file.required");
        }
        if (!QualityMonthlyExcelHelper.isSupported(fileName)) {
            return rejected("qualityMonthly.import.file.type");
        }
        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException e) {
            log.error("Không đọc được file import báo cáo chất lượng theo tháng: {}", e.getMessage(), e);
            return rejected("qualityMonthly.import.file.unreadable", String.valueOf(e.getMessage()));
        }

        ReadResult read;
        try {
            read = excelHelper.read(content, template);
        } catch (ImportException e) {
            return rejected(e.getMessageKey(), e.getArgs());
        }
        if (!read.headerErrors().isEmpty()) {
            return headerRejected(read);
        }

        QualityMonthlyImporter.Context importContext = importContext(ctx, read, month, year);
        List<RowOutcome> outcomes = importer.validate(read.rows(), importContext);
        List<RowOutcome> bad = outcomes.stream().filter(o -> !o.valid()).toList();
        if (!bad.isEmpty()) {
            return rowsRejected(ctx, read, outcomes.size(), bad, content, fileName, month, year);
        }

        save(ctx, outcomes, month, year);
        log.info("Nhập báo cáo chất lượng theo tháng thành công: mẫu={}, kỳ {}, {} Ngăn/lô", template.code(), period,
                outcomes.size());
        return QualityMonthlyImportResultDto.builder()
                .success(true).total(outcomes.size()).imported(outcomes.size()).errorRows(0)
                .message(messageHelper.getMessage("qualityMonthly.import.success", String.valueOf(outcomes.size()), period))
                .errors(List.of()).periodMonth(month).periodYear(year).build();
    }

    /** Nạp MỘT lượt mọi dữ liệu tra cứu của lần nhập: mã kho của cả file, Ngăn/lô đã có trong kỳ, Ngăn/lô đang chứa hàng. */
    private QualityMonthlyImporter.Context importContext(QualityMonthlyAssembler.Context ctx, ReadResult read, int month,
                                                         int year) {
        Set<String> codes = new LinkedHashSet<>();
        List<InputColumn> inputs = ctx.template().inputs();
        for (int c = 0; c < inputs.size(); c++) {
            if (inputs.get(c).isLocation()) {
                for (QualityMonthlyExcelHelper.RawRow row : read.rows()) {
                    String text = row.cell(c).text();
                    if (text != null && !text.isBlank()) {
                        codes.add(text.trim());
                    }
                }
            }
        }
        Set<Long> existing = DataScopeContext.runUnscoped(() -> new HashSet<>(resultRepository
                .findWarehouseIdsByPeriod(year, month)));
        Set<Long> stock = stockRepository.warehouseIdsWithGoods(ctx.family()).stream().map(Number::longValue)
                .collect(Collectors.toSet());
        return new QualityMonthlyImporter.Context(ctx.template(), locations.importLookup(codes), existing, stock,
                ctx.goodsName(), month, year);
    }

    private void save(QualityMonthlyAssembler.Context ctx, List<RowOutcome> outcomes, int month, int year) {
        String user = CoreUtils.getUsername();
        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());
        int seq = Objects.requireNonNullElse(resultRepository.findMaxSeqNo(ctx.template().code(), year, month), 0);

        List<QualityMonthlyResult> entities = new ArrayList<>(outcomes.size());
        for (RowOutcome outcome : outcomes) {
            QualityMonthlyImporter.Parsed parsed = outcome.parsed();
            QualityMonthlyResult entity = new QualityMonthlyResult();
            entity.setTemplateCode(ctx.template().code());
            entity.setGoodsId(ctx.goodsId());
            entity.setPeriodYear(year);
            entity.setPeriodMonth(month);
            entity.setWarehouseId(parsed.leaf().getId());
            entity.setSeqNo(++seq);
            entity.setCheckDate(parsed.checkDate());
            entity.setNote(parsed.note());
            entity.setCreatedBy(user);
            entity.setCreatedAt(now);
            entities.add(entity);
        }
        try {
            List<QualityMonthlyResult> saved = resultRepository.saveAll(entities);
            List<QualityMonthlyResultValue> values = new ArrayList<>();
            for (int i = 0; i < saved.size(); i++) {
                for (Map.Entry<String, String> entry : outcomes.get(i).parsed().values().entrySet()) {
                    QualityMonthlyResultValue value = new QualityMonthlyResultValue();
                    value.setResultId(saved.get(i).getId());
                    value.setColCode(entry.getKey());
                    value.setValue(entry.getValue());
                    value.setCreatedBy(user);
                    value.setCreatedAt(now);
                    values.add(value);
                }
            }
            valueRepository.saveAll(values);
            resultRepository.flush();
        } catch (DataIntegrityViolationException e) {
            // Hai người nhập cùng Ngăn/lô cùng kỳ gần như đồng thời: người sau vỡ UNIQUE của bảng.
            log.warn("Nhập báo cáo chất lượng theo tháng bị trùng khoá: {}", e.getMostSpecificCause().getMessage());
            throw validation("qualityMonthly.import.conflict");
        }
    }

    // -------------------------------------------------------------------------------------------- kết quả bị từ chối

    /** Lỗi cả file (sai định dạng / sai sheet / rỗng …): không có danh sách dòng, popup hiện đúng câu này. */
    private QualityMonthlyImportResultDto rejected(String messageKey, Object... args) {
        return QualityMonthlyImportResultDto.builder()
                .success(false).message(messageHelper.getMessage(messageKey, args)).errors(List.of()).build();
    }

    /** Sai tiêu đề cột: liệt kê từng cột sai, không kèm file kết quả (md dòng 88). */
    private QualityMonthlyImportResultDto headerRejected(ReadResult read) {
        List<String> lines = new ArrayList<>();
        List<QualityMonthlyExcelHelper.HeaderError> errors = read.headerErrors();
        for (int i = 0; i < Math.min(errors.size(), MAX_ERROR_LINES); i++) {
            QualityMonthlyExcelHelper.HeaderError e = errors.get(i);
            lines.add(e.actual() == null || e.actual().isBlank()
                    ? messageHelper.getMessage("qualityMonthly.import.headerErrorEmpty", String.valueOf(e.line()),
                    e.column(), e.expected())
                    : messageHelper.getMessage("qualityMonthly.import.headerError", String.valueOf(e.line()), e.column(),
                    e.expected(), e.actual()));
        }
        if (errors.size() > MAX_ERROR_LINES) {
            lines.add(messageHelper.getMessage("qualityMonthly.import.errorMore",
                    String.valueOf(errors.size() - MAX_ERROR_LINES)));
        }
        return QualityMonthlyImportResultDto.builder()
                .success(false).errorRows(errors.size())
                .message(messageHelper.getMessage("qualityMonthly.import.headerErrorSummary")).errors(lines).build();
    }

    /** Có dòng lỗi: không nhập dòng nào; trả tối đa 50 dòng lỗi + file "kết quả nhập" (file gốc + cột Ghi chú lỗi). */
    private QualityMonthlyImportResultDto rowsRejected(QualityMonthlyAssembler.Context ctx, ReadResult read, int total,
                                                       List<RowOutcome> bad, byte[] content, String fileName,
                                                       int month, int year) {
        List<String> lines = new ArrayList<>();
        for (int i = 0; i < Math.min(bad.size(), MAX_ERROR_LINES); i++) {
            RowOutcome outcome = bad.get(i);
            lines.add(messageHelper.getMessage("qualityMonthly.import.errorLine", String.valueOf(outcome.raw().line()),
                    String.join("; ", outcome.errors())));
        }
        if (bad.size() > MAX_ERROR_LINES) {
            lines.add(messageHelper.getMessage("qualityMonthly.import.errorMore",
                    String.valueOf(bad.size() - MAX_ERROR_LINES)));
        }
        Map<Integer, String> byRow = new LinkedHashMap<>();
        bad.forEach(o -> byRow.put(o.raw().rowIndex(), String.join("; ", o.errors())));
        byte[] result = excelHelper.buildResult(content, read.sheetName(), read.headerRowIndex(),
                ctx.template().importHeader().size(), ctx.template().inputs().size(), byRow);
        return QualityMonthlyImportResultDto.builder()
                .success(false).total(total).imported(0).errorRows(bad.size())
                .message(messageHelper.getMessage("qualityMonthly.import.errorSummary", String.valueOf(bad.size()),
                        String.valueOf(total)))
                .errors(lines).periodMonth(month).periodYear(year)
                .resultFileName(QualityMonthlyExcelHelper.resultFileName(fileName, content))
                .resultFileBase64(Base64.getEncoder().encodeToString(result))
                .build();
    }

    // -------------------------------------------------------------------------------------------- xuất danh sách

    @Override
    public byte[] exportList(QualityMonthlyResultFilterRequest filter) {
        requireFilter(filter);
        QualityMonthlyAssembler.Context ctx = context(filter.getGoodsId());
        List<QualityMonthlyResultDto> rows = filteredRows(filter, ctx);
        if (rows.isEmpty()) {
            throw validation("qualityMonthly.export.empty");
        }
        log.info("Xuất danh sách báo cáo chất lượng theo tháng: mẫu={}, kỳ {}/{}, {} dòng", ctx.template().code(),
                filter.getPeriodMonth(), filter.getPeriodYear(), rows.size());
        return excelHelper.export(ctx.template(), rows,
                QualityMonthlyExcelHelper.exportSheetName(ctx.template(), filter.getPeriodMonth(), filter.getPeriodYear()));
    }

    @Override
    public String exportFileName(QualityMonthlyResultFilterRequest filter) {
        requireFilter(filter);
        return QualityMonthlyExcelHelper.exportFileName(requireGoods(filter.getGoodsId()).getGoodsName(),
                filter.getPeriodMonth(), filter.getPeriodYear());
    }

    // =================================================================================================================
    // Tiện ích
    // =================================================================================================================

    private QualityMonthlyResult findRow(Long id) {
        if (id == null) {
            throw validation("qualityMonthly.validation.id.required");
        }
        return resultRepository.findById(id).orElseThrow(() -> validation("qualityMonthly.notFound"));
    }

    private Goods requireGoods(Long goodsId) {
        if (goodsId == null) {
            throw validation("qualityMonthly.validation.goods.required");
        }
        return goodsRepository.findById(goodsId).orElseThrow(() -> validation("qualityMonthly.goods.notFound"));
    }

    private QualityMonthlyTemplate templateOf(Goods goods) {
        QualityMonthlyTemplate template = QualityMonthlyTemplate.forGoodsName(goods.getGoodsName());
        if (template == null) {
            throw validation("qualityMonthly.goods.noTemplate", goods.getGoodsName());
        }
        return template;
    }

    /** Ngữ cảnh một request: tên hàng → mẫu (đã thay biến danh mục) + loại hàng + hàng của mẫu. */
    private QualityMonthlyAssembler.Context context(Long goodsId) {
        Goods goods = requireGoods(goodsId);
        QualityMonthlyTemplate template = templateOf(goods);
        QualityMonthlyCatalog.Snapshot snapshot = catalog.snapshot();
        String categoryName = goods.getGoodsCategoryId() == null ? null
                : goodsCategoryRepository.findById(goods.getGoodsCategoryId()).map(GoodsCategory::getCategoryName)
                        .orElse(null);
        return new QualityMonthlyAssembler.Context(snapshot.resolve(template), snapshot, goods.getGoodsId(),
                goods.getGoodsName(), categoryName, assembler.goodsFamily(goodsId));
    }

    private void requireFilter(QualityMonthlyResultFilterRequest filter) {
        if (filter == null || filter.getGoodsId() == null) {
            throw validation("qualityMonthly.validation.goods.required");
        }
        requirePeriod(filter.getPeriodMonth(), filter.getPeriodYear());
    }

    private void requirePeriod(Integer month, Integer year) {
        if (month == null || year == null || month < 1 || month > 12 || year < MIN_YEAR || year > MAX_YEAR) {
            throw validation("qualityMonthly.validation.period.invalid", String.valueOf(MIN_YEAR),
                    String.valueOf(MAX_YEAR));
        }
    }

    private ValidationException validation(String key, Object... args) {
        return new ValidationException(messageHelper.getMessage(key, args));
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static boolean sameText(String a, String b) {
        return QualityMonthlyTemplate.normalize(a).equals(QualityMonthlyTemplate.normalize(b));
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private static String firstText(String first, String second) {
        return hasText(first) ? first : nullToEmpty(second);
    }
}
