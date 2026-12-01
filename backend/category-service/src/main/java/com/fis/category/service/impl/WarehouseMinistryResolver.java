package com.fis.category.service.impl;

import com.business.common.entity.ApDomain;
import com.business.common.repository.ApDomainRepository;
import com.fis.category.dto.WarehouseMinistryDto;
import com.fis.category.entity.Warehouse;
import com.fis.category.repository.WarehouseRepository;
import com.fis.core.helper.MessageHelper;
import com.fis.datapermission.context.DataScopeContext;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Luật Bộ/ngành quản lý của Danh mục kho (spec 004).
 *
 * <p>Nút Bộ là bản ghi kho không cha, không cấp, mã = mã Bộ trong {@code AP_DOMAIN} loại MINISTRY
 * (quy ước thiết kế CSDL D9/D10). Cục thuộc Bộ X có cha là nút Bộ X; Cục không cha thuộc Bộ Tài chính.</p>
 */
@Component
@RequiredArgsConstructor
public class WarehouseMinistryResolver {

    /** Bộ Tài chính — không có nút, là Bộ của mọi gốc cây không phải nút Bộ. */
    public static final String BTC = "BTC";
    static final String MINISTRY_TYPE = "MINISTRY";
    static final String DTQG_FLAG = "DTQG";
    private static final String BTC_DEFAULT_NAME = "Bộ Tài chính";
    private static final String LABEL_SEPARATOR = " — ";
    /** Tách "MÃ — Tên" (nhận cả gạch ngắn) để lấy phần mã khi nhập file. */
    private static final Pattern LABEL_SPLIT = Pattern.compile(" [—–-] ");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private final WarehouseRepository repository;
    private final ApDomainRepository apDomainRepository;
    private final MessageHelper messageHelper;

    /** Cho biết bản ghi kho có phải nút Bộ/ngành (không cha, không cấp) hay không. */
    public static boolean isMinistryNode(Warehouse warehouse) {
        return warehouse != null && warehouse.getParentId() == null && warehouse.getWhLevel() == null;
    }

    /** Tính Bộ/ngành của một nút theo gốc cây của nó (Bảng T1 spec 004), dùng bản đồ nút đã nạp sẵn. */
    public String ministryOf(Warehouse node, Map<Long, Warehouse> warehouseById) {
        Warehouse root = rootOf(node, warehouseById);
        return isMinistryNode(root) ? root.getCode() : BTC;
    }

    /** Tính Bộ/ngành của một nút đọc từ CSDL: nạp lần lượt các nút cha (bỏ phân quyền dữ liệu để không hụt gốc). */
    public String ministryOf(Warehouse node) {
        Map<Long, Warehouse> ancestors = new HashMap<>();
        Warehouse current = node;
        while (current.getParentId() != null && !ancestors.containsKey(current.getParentId())) {
            Long parentId = current.getParentId();
            Warehouse parent = DataScopeContext.runUnscoped(() -> repository.findById(parentId).orElse(null));
            if (parent == null) {
                break;
            }
            ancestors.put(parentId, parent);
            current = parent;
        }
        return ministryOf(node, ancestors);
    }

    /** Danh sách Bộ cho combobox: Bộ Tài chính đứng đầu, sau đó các Bộ đang hiệu lực có cờ DTQG. */
    public List<WarehouseMinistryDto> options() {
        List<ApDomain> domains = DataScopeContext.runUnscoped(() -> apDomainRepository.findByTypeActive(MINISTRY_TYPE));
        List<WarehouseMinistryDto> result = new ArrayList<>();
        result.add(new WarehouseMinistryDto(BTC, btcName(domains)));
        domains.stream()
                .filter(domain -> DTQG_FLAG.equals(domain.getValue()) && !BTC.equals(domain.getCode()))
                .map(domain -> new WarehouseMinistryDto(domain.getCode(), domain.getName()))
                .forEach(result::add);
        return result;
    }

    /** Báo lỗi nếu Bộ không thuộc danh sách combobox (Bộ Tài chính hoặc Bộ đang hiệu lực có cờ DTQG) — E-02. */
    public void requireOption(String code) {
        boolean known = options().stream().anyMatch(option -> option.getCode().equals(code));
        if (!known) {
            throw new ValidationException(messageHelper.getMessage("warehouse.validation.ministry.invalid"));
        }
    }

    /**
     * Id nút làm cha của Cục thuộc Bộ: Bộ Tài chính → không cha; Bộ khác → nút Bộ đó.
     * Bộ chưa có nút thì báo lỗi, màn Danh mục kho không tự tạo nút Bộ (E-12).
     */
    public Long parentIdFor(String code) {
        if (BTC.equals(code)) {
            return null;
        }
        return DataScopeContext.runUnscoped(() -> repository.findFirstByCodeAndParentIdIsNullAndWhLevelIsNull(code))
                .map(Warehouse::getId)
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage("warehouse.validation.ministry.notInitialized", code)));
    }

    /** Nhãn hiển thị "MÃ — Tên" của từng Bộ trong combobox, dùng cho file mẫu và file xuất. */
    public Map<String, String> displayLabels() {
        Map<String, String> labels = new HashMap<>();
        options().forEach(option -> labels.put(option.getCode(), option.getCode() + LABEL_SEPARATOR + option.getName()));
        return labels;
    }

    /**
     * Quy giá trị cột "Bộ/ngành quản lý" của file nhập về mã Bộ: nhận mã, tên hoặc nhãn "MÃ — Tên"
     * (không phân biệt hoa thường, gom khoảng trắng); ô trống là Bộ Tài chính. Không khớp → E-07.
     */
    public String matchImportValue(String value) {
        String key = normalizeKey(value);
        if (key.isEmpty()) {
            return BTC;
        }
        String codePart = normalizeKey(LABEL_SPLIT.split(key, 2)[0]);
        return options().stream()
                .filter(option -> matches(option, key, codePart))
                .map(WarehouseMinistryDto::getCode)
                .findFirst()
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage("warehouse.import.ministry.notFound", value.trim())));
    }

    /** Một Bộ khớp khi mã trùng phần trước dấu gạch, hoặc tên trùng toàn bộ giá trị. */
    private boolean matches(WarehouseMinistryDto option, String key, String codePart) {
        return normalizeKey(option.getCode()).equals(codePart) || normalizeKey(option.getName()).equals(key);
    }

    /** Chuẩn hóa để so khớp: cắt đầu cuối, gom khoảng trắng, chữ hoa. */
    private static String normalizeKey(String value) {
        return value == null ? "" : WHITESPACE.matcher(value.trim()).replaceAll(" ").toUpperCase(Locale.ROOT);
    }

    /** Đi ngược theo PARENT_ID tới gốc; dừng khi cha không nạp được hoặc gặp vòng lặp dữ liệu. */
    private Warehouse rootOf(Warehouse node, Map<Long, Warehouse> warehouseById) {
        Warehouse current = node;
        Set<Long> visitedIds = new HashSet<>();
        while (current.getParentId() != null && visitedIds.add(current.getId())) {
            Warehouse parent = warehouseById.get(current.getParentId());
            if (parent == null) {
                return current;
            }
            current = parent;
        }
        return current;
    }

    /** Lấy tên Bộ Tài chính từ danh mục nếu có, không có thì dùng tên mặc định. */
    private String btcName(List<ApDomain> domains) {
        return domains.stream()
                .filter(domain -> BTC.equals(domain.getCode()))
                .map(ApDomain::getName)
                .findFirst()
                .orElse(BTC_DEFAULT_NAME);
    }
}
