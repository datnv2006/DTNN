package com.fis.category.service.impl;

import com.fis.category.entity.GoodsAttribute;
import com.fis.category.entity.GoodsAttributeValue;
import com.fis.category.repository.GoodsAttributeRepository;
import com.fis.category.repository.GoodsAttributeValueRepository;
import com.fis.core.util.CoreUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.time.ZoneId;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Service lưu từng bản ghi import thuộc tính hàng hóa với transaction độc lập (REQUIRES_NEW).
 * Giúp cô lập lỗi SQL/DB ở từng dòng mà không làm hỏng transaction cấp class gây UnexpectedRollbackException.
 * Đảm bảo tính nguyên tử (atomic) khi lưu cả GOODS_ATTRIBUTE và danh sách giá trị con GOODS_ATTRIBUTE_VALUE.
 *
 * @author system
 * @since 2026-09-09
 */
@Service
@RequiredArgsConstructor
public class GoodsAttributeImportRowService {

    private final GoodsAttributeRepository goodsAttributeRepository;
    private final GoodsAttributeValueRepository goodsAttributeValueRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public GoodsAttribute saveImportRow(GoodsAttribute entity) {
        return doSaveImportRow(entity, Collections.emptyList(), false);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public GoodsAttribute saveImportRow(GoodsAttribute entity, List<GoodsAttributeValue> values, boolean isValuelistType) {
        return doSaveImportRow(entity, values, isValuelistType);
    }

    private GoodsAttribute doSaveImportRow(GoodsAttribute entity, List<GoodsAttributeValue> values, boolean isValuelistType) {
        GoodsAttribute saved = goodsAttributeRepository.saveAndFlush(entity);

        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());
        String username = CoreUtils.getUsername();

        if (isValuelistType) {
            syncValueList(saved, values, now, username);
        } else if (saved.getId() != null) {
            // Nếu đổi kiểu dữ liệu sang kiểu không phải danh sách: xóa mềm các giá trị cũ (nếu có)
            deactivateAllValues(saved, now, username);
        }

        return saved;
    }

    private void syncValueList(GoodsAttribute saved, List<GoodsAttributeValue> values,
                               LocalDateTime now, String username) {
        List<GoodsAttributeValue> existingValues = goodsAttributeValueRepository
                .findByAttributeIdOrderBySortOrderAsc(saved.getId());

        Map<String, GoodsAttributeValue> existingMap = existingValues.stream()
                .filter(v -> v.getValueCode() != null)
                .collect(Collectors.toMap(
                        v -> v.getValueCode().trim().toUpperCase(),
                        v -> v,
                        (v1, v2) -> v1
                ));

        Set<String> incomingCodes = new HashSet<>();
        List<GoodsAttributeValue> toSave = new ArrayList<>();

        if (!CollectionUtils.isEmpty(values)) {
            for (GoodsAttributeValue val : values) {
                if (val == null || val.getValueCode() == null) {
                    continue;
                }
                String codeUpper = val.getValueCode().trim().toUpperCase();
                incomingCodes.add(codeUpper);
                toSave.add(upsertValue(saved, val, existingMap.get(codeUpper), now, username));
            }
        }

        // Xóa mềm các giá trị cũ không còn trong danh sách import
        for (GoodsAttributeValue oldVal : existingValues) {
            if (oldVal.getValueCode() != null && isStale(oldVal, incomingCodes)) {
                deactivate(oldVal, now, username);
                toSave.add(oldVal);
            }
        }

        if (!toSave.isEmpty()) {
            goodsAttributeValueRepository.saveAllAndFlush(toSave);
        }
    }

    private GoodsAttributeValue upsertValue(GoodsAttribute saved, GoodsAttributeValue val,
                                            GoodsAttributeValue existingVal, LocalDateTime now, String username) {
        if (existingVal != null) {
            existingVal.setValueLabel(val.getValueLabel());
            existingVal.setSortOrder(val.getSortOrder());
            existingVal.setStatus(1);
            existingVal.setUpdatedAt(now);
            existingVal.setUpdatedBy(username);
            return existingVal;
        }
        val.setId(null);
        val.setAttributeId(saved.getId());
        val.setStatus(1);
        val.setCreatedAt(now);
        val.setCreatedBy(username);
        val.setUpdatedAt(now);
        val.setUpdatedBy(username);
        return val;
    }

    private boolean isStale(GoodsAttributeValue oldVal, Set<String> incomingCodes) {
        String oldCodeUpper = oldVal.getValueCode().trim().toUpperCase();
        return !incomingCodes.contains(oldCodeUpper) && isActive(oldVal);
    }

    private boolean isActive(GoodsAttributeValue v) {
        return v.getStatus() == null || v.getStatus() == 1;
    }

    private void deactivate(GoodsAttributeValue v, LocalDateTime now, String username) {
        v.setStatus(0);
        v.setUpdatedAt(now);
        v.setUpdatedBy(username);
    }

    private void deactivateAllValues(GoodsAttribute saved, LocalDateTime now, String username) {
        List<GoodsAttributeValue> existingValues = goodsAttributeValueRepository
                .findByAttributeIdOrderBySortOrderAsc(saved.getId());
        List<GoodsAttributeValue> toDeactivate = new ArrayList<>();
        for (GoodsAttributeValue oldVal : existingValues) {
            if (isActive(oldVal)) {
                deactivate(oldVal, now, username);
                toDeactivate.add(oldVal);
            }
        }
        if (!toDeactivate.isEmpty()) {
            goodsAttributeValueRepository.saveAllAndFlush(toDeactivate);
        }
    }
}
