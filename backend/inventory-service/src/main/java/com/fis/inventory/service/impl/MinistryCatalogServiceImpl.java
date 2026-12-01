package com.fis.inventory.service.impl;

import com.business.common.entity.ApDomain;
import com.business.common.repository.ApDomainRepository;
import com.business.common.service.support.ApDomainCatalog;
import com.fis.core.exception.BadRequestException;
import com.fis.core.helper.MessageHelper;
import com.fis.datapermission.context.DataScopeContext;
import com.fis.inventory.constants.AppConstants;
import com.fis.inventory.dto.MinistryOptionDto;
import com.fis.inventory.dto.QualityOptionDto;
import com.fis.inventory.entity.Goods;
import com.fis.inventory.entity.GoodsCategory;
import com.fis.inventory.repository.GoodsCategoryMinistryRepository;
import com.fis.inventory.repository.GoodsCategoryRepository;
import com.fis.inventory.repository.GoodsRepository;
import com.fis.inventory.service.MinistryCatalogService;
import com.fis.inventory.service.MinistryQualityCheckCatalogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** Danh mục và tham số dùng chung của các màn Bộ/Ngành, đọc qua repository của từng bảng nguồn. */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MinistryCatalogServiceImpl implements MinistryCatalogService {

    private static final String MINISTRY_TYPE = "MINISTRY";
    /** Cờ DTQG của Bộ/Ngành (AP_DOMAIN.VALUE); Bộ Tài chính không đánh dấu nên không là lựa chọn. */
    private static final String DTQG_FLAG = "DTQG";
    private static final String FINANCE_MINISTRY = "BTC";
    private static final String METHOD_TYPE = "METHOD";
    /** AP_DOMAIN: CODE = mã hình thức (METHOD), VALUE = IMPORT / EXPORT — chiều của hình thức, thay cho tiền tố NHAP_ / XUAT_. */
    static final String METHOD_DIRECTION_TYPE = "METHOD_DIRECTION";
    private static final String GOODS_SCOPE = "BO_NGANH";
    private static final int STATUS_ACTIVE = 1;

    private final ApDomainRepository apDomainRepository;
    private final GoodsCategoryMinistryRepository categoryMinistryRepository;
    private final GoodsCategoryRepository categoryRepository;
    private final GoodsRepository goodsRepository;
    private final MinistryQualityCheckCatalogService warehouseCatalog;
    private final MessageHelper messageHelper;
    private final ApDomainCatalog apDomainCatalog;

    @Override
    public List<MinistryOptionDto> getMinistries() {
        List<ApDomain> ministries = DataScopeContext.runUnscoped(() -> apDomainRepository.findByTypeActive(MINISTRY_TYPE));
        return ministries.stream()
                .filter(m -> DTQG_FLAG.equals(m.getValue()) && !FINANCE_MINISTRY.equals(m.getCode()))
                .map(m -> option(null, m.getCode(), m.getName(), null))
                .toList();
    }

    @Override
    public List<MinistryOptionDto> getMethods(String direction) {
        String wanted = switch (direction == null ? "" : direction.trim().toUpperCase(Locale.ROOT)) {
            case "IMPORT" -> "IMPORT";
            case "EXPORT" -> "EXPORT";
            default -> throw new BadRequestException(messageHelper.getMessage("ministry.catalog.direction.invalid"));
        };
        // Hình thức chưa khai chiều ở METHOD_DIRECTION thì không thuộc chiều nào (không đoán theo tên mã).
        Set<String> inDirection = apDomainCatalog.entries(METHOD_DIRECTION_TYPE).stream()
                .filter(e -> e.value() != null && wanted.equalsIgnoreCase(e.value().trim()))
                .map(e -> e.code().toUpperCase(Locale.ROOT)).collect(Collectors.toSet());
        List<ApDomain> methods = DataScopeContext.runUnscoped(() -> apDomainRepository.findByTypeActive(METHOD_TYPE));
        Set<String> declared = apDomainCatalog.codes(METHOD_DIRECTION_TYPE);
        methods.stream().filter(m -> m.getCode() != null && !declared.contains(m.getCode().toUpperCase(Locale.ROOT)))
                .forEach(m -> log.warn("Hình thức {} chưa khai chiều ở AP_DOMAIN {} — không hiện ở menu Bộ/Ngành", m.getCode(),
                        METHOD_DIRECTION_TYPE));
        return methods.stream()
                .filter(m -> m.getCode() != null && inDirection.contains(m.getCode().toUpperCase(Locale.ROOT)))
                .map(m -> option(null, m.getCode(), m.getName(), null))
                .toList();
    }

    @Override
    public List<MinistryOptionDto> getCategories(String ministryCode) {
        if (ministryCode == null || ministryCode.isBlank()) {
            return List.of();
        }
        List<Long> categoryIds = categoryMinistryRepository
                .findDistinctGoodsCategoryIdsByMinistryCode(ministryCode.trim());
        if (categoryIds.isEmpty()) {
            return List.of();
        }
        List<GoodsCategory> categories = categoryRepository
                .findByIdInAndStatusOrderByCategoryNameAsc(categoryIds, STATUS_ACTIVE);
        return categories.stream()
                .sorted(Comparator.comparing(GoodsCategory::getCategoryCode))
                .map(c -> option(c.getId(), c.getCategoryCode(), c.getCategoryName(), null))
                .toList();
    }

    @Override
    public List<MinistryOptionDto> getGoods(Long categoryId) {
        if (categoryId == null) {
            return List.of();
        }
        List<Goods> goods = goodsRepository.findByGoodsCategoryIdAndScopeAndStatusOrderByGoodsCodeAsc(
                categoryId, GOODS_SCOPE, STATUS_ACTIVE);
        // ĐVT trả TÊN (cùng dạng với danh sách / màn Xem), không trả mã.
        Map<String, String> uomNames = new HashMap<>();
        return goods.stream()
                .map(g -> option(g.getGoodsId(), g.getGoodsCode(), g.getGoodsName(), uomName(g.getUom(), uomNames)))
                .toList();
    }

    @Override
    public List<QualityOptionDto> getWarehouses(String ministryCode) {
        return warehouseCatalog.getWarehousesByMinistry(ministryCode);
    }

    @Override
    public Map<String, Integer> getParams() {
        Map<String, Integer> out = new LinkedHashMap<>();
        out.put("validDays", readDays(AppConstants.MinistryParam.CODE_DATE_RANGE_DAYS));
        out.put("lockDays", readDays(AppConstants.MinistryParam.CODE_LOCK_DAYS));
        return out;
    }

    /** Đọc số ngày từ AP_DOMAIN.VALUE; thiếu cấu hình hoặc sai định dạng thì lấy mặc định 7 (BA 26/10). */
    private int readDays(String code) {
        List<ApDomain> configs = DataScopeContext.runUnscoped(
                () -> apDomainRepository.findByTypeActive(AppConstants.MinistryParam.TYPE));
        for (ApDomain config : configs) {
            if (!code.equals(config.getCode()) || config.getValue() == null) {
                continue;
            }
            try {
                int days = Integer.parseInt(config.getValue().trim());
                return days >= 0 ? days : DEFAULT_DAYS;
            } catch (NumberFormatException e) {
                log.warn("Tham số {} = '{}' không phải số, dùng mặc định {}", code, config.getValue(), DEFAULT_DAYS);
                return DEFAULT_DAYS;
            }
        }
        return DEFAULT_DAYS;
    }

    private String uomName(String uomCode, Map<String, String> cache) {
        if (uomCode == null) {
            return null;
        }
        return cache.computeIfAbsent(uomCode,
                code -> Objects.requireNonNullElse(goodsRepository.findUomNameByCode(code), code));
    }

    private static MinistryOptionDto option(Long id, String code, String name, String uom) {
        return MinistryOptionDto.builder().id(id).code(code).name(name).uom(uom)
                .label(code + " — " + name).build();
    }
}
