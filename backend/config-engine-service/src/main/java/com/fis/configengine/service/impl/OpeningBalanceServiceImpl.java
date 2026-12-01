package com.fis.configengine.service.impl;

import com.fis.configengine.constants.OpeningBalanceConstants;
import com.fis.configengine.model.request.OpeningBalanceLine;
import com.fis.configengine.model.request.OpeningBalanceSaveRequest;
import com.fis.configengine.model.response.OpeningBalanceDto;
import com.fis.configengine.model.response.OpeningBalanceDto.Goods;
import com.fis.configengine.model.response.OpeningBalanceDto.Location;
import com.fis.configengine.repository.OpeningBalanceRepository;
import com.fis.configengine.repository.OpeningBalanceRepository.OpeningRow;
import com.fis.configengine.repository.OpeningBalanceRepository.Param;
import com.fis.configengine.service.OpeningBalanceExcel;
import com.fis.configengine.service.OpeningBalanceService;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.datapermission.context.DataScopeContext;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Số dư khởi tạo: lượng hàng đang tồn tại ngày bắt đầu dùng phần mềm, nhập MỘT lần (tay hoặc Excel) rồi chốt.
 *
 * <p>Ghi thẳng vào tồn kho như "chứng từ nhập đầu tiên của sổ" ({@link OpeningBalanceLedger}) nên Tra cứu tồn, Thẻ kho,
 * Thẻ kiểm kê và phiếu xuất dùng được ngay. Trước chốt sửa tự do, chốt là khóa hẳn — không mở chốt (BA vòng 9 Q18).
 * Mốc khởi tạo là một tham số chung toàn hệ thống (vòng 9 Q17). Màn quản trị: đọc/ghi bỏ phân quyền dữ liệu.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OpeningBalanceServiceImpl implements OpeningBalanceService {

    private static final String MSG_OPENING_DATE_REQUIRED = "openingBalance.openingDate.required";

    private final OpeningBalanceRepository repository;
    private final OpeningBalanceValidator validator;
    private final OpeningBalanceLedger ledger;
    private final OpeningBalanceExcel excel;
    private final MessageHelper messageHelper;
    private final OpeningBalanceAreaSource areaSource;

    @Override
    @Transactional(readOnly = true)
    public OpeningBalanceDto get() {
        return DataScopeContext.runUnscoped(this::load);
    }

    @Override
    @Transactional(readOnly = true)
    public OpeningBalanceDto.Options options() {
        return DataScopeContext.runUnscoped(() -> new OpeningBalanceDto.Options(repository.locations(), goods()));
    }

    @Override
    @Transactional
    public OpeningBalanceDto save(OpeningBalanceSaveRequest request) {
        return DataScopeContext.runUnscoped(() -> {
            repository.lockParams();
            requireUnlocked();
            LocalDate openingDate = parseDate(request.getOpeningDate());
            List<OpeningBalanceLine> lines = request.getLines() == null ? new ArrayList<>() : request.getLines();
            lines.forEach(l -> l.setRowNo(null));
            OpeningBalanceContext ctx = context();
            Map<Long, OpeningRow> existing = repository.openingRows().stream()
                    .collect(Collectors.toMap(OpeningRow::id, Function.identity()));
            // Kiểm dòng trước (chuẩn hoá tích lượng của hàng không phải vật tư) rồi mới so với dòng đã lưu
            List<String> errors = new ArrayList<>(validator.validate(lines, ctx));
            errors.addAll(ledger.checkExisting(lines, existing, ctx));
            throwIfAny(errors);
            String user = CoreUtils.getUsername();
            ledger.apply(lines, existing, openingDate, user);
            repository.applyOpeningDate(openingDate, user);
            repository.saveParam(OpeningBalanceConstants.CODE_OPENING_DATE, "Ngày khởi tạo hệ thống",
                    openingDate.toString(), user);
            log.info("Lưu số dư khởi tạo: {} dòng, mốc {}, user={}", lines.size(), openingDate, user);
            return load();
        });
    }

    @Override
    @Transactional
    public OpeningBalanceDto lock() {
        return DataScopeContext.runUnscoped(() -> {
            repository.lockParams();
            requireUnlocked();
            if (repository.param(OpeningBalanceConstants.CODE_OPENING_DATE).map(Param::value).orElse(null) == null) {
                throw new ValidationException(messageHelper.getMessage(MSG_OPENING_DATE_REQUIRED));
            }
            if (repository.openingRows().isEmpty()) {
                throw new ValidationException(messageHelper.getMessage("openingBalance.lock.empty"));
            }
            String user = CoreUtils.getUsername();
            repository.saveParam(OpeningBalanceConstants.CODE_LOCKED, "Đã chốt số dư khởi tạo",
                    OpeningBalanceConstants.LOCKED_VALUE, user);
            log.info("Chốt số dư khởi tạo: user={}", user);
            return load();
        });
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] template() {
        return DataScopeContext.runUnscoped(() -> excel.template(repository.locations(), goods()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<OpeningBalanceLine> importFile(MultipartFile file) {
        return DataScopeContext.runUnscoped(() -> {
            requireUnlocked();
            OpeningBalanceContext ctx = context();
            Map<String, Location> locByCode = ctx.locations().values().stream()
                    .collect(Collectors.toMap(Location::code, Function.identity(), (a, b) -> a));
            Map<String, Goods> goodsByCode = ctx.goods().values().stream()
                    .collect(Collectors.toMap(Goods::code, Function.identity(), (a, b) -> a));
            OpeningBalanceExcel.Parsed parsed = excel.read(file, locByCode, goodsByCode);
            throwIfAny(parsed.errors());
            throwIfAny(validator.validate(parsed.lines(), ctx));
            return parsed.lines();
        });
    }

    // ── Nội bộ ─────────────────────────────────────────────────────────────────

    private OpeningBalanceDto load() {
        Param locked = repository.param(OpeningBalanceConstants.CODE_LOCKED)
                .filter(p -> OpeningBalanceConstants.LOCKED_VALUE.equals(p.value())).orElse(null);
        List<OpeningBalanceLine> lines = repository.openingRows().stream().map(r -> OpeningBalanceLine.builder()
                .id(r.id()).warehouseId(r.warehouseId()).goodsId(r.goodsId()).unitPrice(r.unitPrice())
                .qty(r.openingQty()).usedArea(r.usedArea()).consumed(r.consumed()).build()).toList();
        return OpeningBalanceDto.builder()
                .openingDate(repository.param(OpeningBalanceConstants.CODE_OPENING_DATE).map(Param::value).orElse(null))
                .locked(locked != null)
                .lockedBy(locked == null ? null : locked.updatedBy())
                .lockedAt(locked == null ? null : locked.updatedAt())
                .lines(lines).build();
    }

    private OpeningBalanceContext context() {
        Optional<OpeningBalanceAreaSource.Source> source = areaSource.source();
        Map<Long, Optional<BigDecimal>> remaining = new HashMap<>();
        return OpeningBalanceContext.of(repository.locations(), goods(), repository.openingRows(),
                repository.stockedGoodsByNode(), nodeId -> source.isEmpty() ? Optional.empty()
                        : remaining.computeIfAbsent(nodeId, id -> areaSource.remaining(source.get(), id)));
    }

    /** Mặt hàng + cờ phải nhập m² theo tham số {@code AREA_CATEGORY_CODES} (mã loại hàng, không viết cứng). */
    private List<Goods> goods() {
        Set<String> areaCategories = repository.param(OpeningBalanceConstants.CODE_AREA_CATEGORY_CODES)
                .map(Param::value).map(v -> Arrays.stream(v.split(",")).map(String::trim).filter(s -> !s.isEmpty())
                        .collect(Collectors.toSet())).orElse(Set.of());
        return repository.goods().stream().map(g -> new Goods(g.id(), g.code(), g.name(), g.uom(), g.uomName(),
                g.categoryCode() != null && areaCategories.contains(g.categoryCode()))).toList();
    }

    private void requireUnlocked() {
        boolean locked = repository.param(OpeningBalanceConstants.CODE_LOCKED)
                .filter(p -> OpeningBalanceConstants.LOCKED_VALUE.equals(p.value())).isPresent();
        if (locked) {
            throw new ValidationException(messageHelper.getMessage("openingBalance.locked"));
        }
    }

    private LocalDate parseDate(String text) {
        if (text == null || text.isBlank()) {
            throw new ValidationException(messageHelper.getMessage(MSG_OPENING_DATE_REQUIRED));
        }
        try {
            return LocalDate.parse(text.trim().length() > 10 ? text.trim().substring(0, 10) : text.trim());
        } catch (DateTimeParseException e) {
            throw new ValidationException(messageHelper.getMessage(MSG_OPENING_DATE_REQUIRED));
        }
    }

    private static void throwIfAny(List<String> errors) {
        if (!errors.isEmpty()) {
            throw new ValidationException(String.join("\n", errors));
        }
    }
}
