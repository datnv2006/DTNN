package com.fis.category.service.impl;

import com.fis.category.dto.WfColumnSetDto;
import com.fis.category.dto.WfColumnSetItemDto;
import com.fis.category.entity.WfColumnSet;
import com.fis.category.entity.WfColumnSetItem;
import com.fis.category.model.mapper.WfColumnSetMapper;
import com.fis.category.repository.WfColumnSetItemRepository;
import com.fis.category.repository.WfColumnSetRepository;
import com.fis.category.service.WfColumnSetService;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.data.service.impl.BaseServiceImpl;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.time.ZoneId;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * @author system
 * @since 2026-08-21
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class WfColumnSetServiceImpl extends BaseServiceImpl<WfColumnSet, Long, WfColumnSetRepository>
        implements WfColumnSetService {

    private static final int SET_CODE_MAX = 100;
    private static final int NAME_MAX = 255;

    private final MessageHelper messageHelper;
    private final WfColumnSetMapper wfColumnSetMapper;
    private final WfColumnSetItemRepository itemRepository;

    @Override
    @Transactional(readOnly = true)
    public WfColumnSetDto getBySetCode(String setCode) {
        WfColumnSet entity = repo.findBySetCode(setCode)
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage("wfColumnSet.notFound", setCode)));
        return withItems(entity);
    }

    @Override
    @Transactional(readOnly = true)
    public List<WfColumnSetDto> getAllActive() {
        List<WfColumnSet> all = repo.findAll(Sort.by(Sort.Direction.ASC, "setCode"));
        List<WfColumnSetDto> result = new ArrayList<>();
        for (WfColumnSet entity : all) {
            if (entity.getStatus() != null && entity.getStatus() == 1) {
                result.add(withItems(entity));
            }
        }
        return result;
    }

    @Override
    public WfColumnSetDto upsert(WfColumnSetDto dto) {
        validate(dto);

        WfColumnSet entity = repo.findBySetCode(dto.getSetCode()).orElse(null);
        String actor = CoreUtils.getUsername();
        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());

        entity = entity == null ? newColumnSet(dto, actor, now) : updateColumnSet(entity, dto, actor, now);
        WfColumnSet saved = repo.save(entity);

        /*
         * Ghi đè TOÀN BỘ danh sách cột: xoá hết rồi ghi lại, không merge từng dòng.
         *
         * Bộ cột là một khối — người sửa nhìn thấy bảng cột trước mắt và mong lưu ra đúng thứ đó.
         * Merge theo fieldKey thì cột bị bỏ khỏi payload sẽ ở lại DB và vẫn hiện trên màn, không có
         * gì báo. Bảng này vài chục dòng nên xoá-ghi-lại không phải vấn đề hiệu năng.
         */
        itemRepository.deleteByColumnSetId(saved.getId());
        saveItems(saved, dto, actor, now);

        log.info("Đã lưu bộ cột {} với {} cột", saved.getSetCode(),
                dto.getItems() != null ? dto.getItems().size() : 0);
        return withItems(saved);
    }

    private WfColumnSet newColumnSet(WfColumnSetDto dto, String actor, LocalDateTime now) {
        return WfColumnSet.builder()
                .setCode(dto.getSetCode())
                .name(dto.getName())
                .description(dto.getDescription())
                .status(dto.getStatus() != null ? dto.getStatus() : 1)
                .createdBy(actor)
                .createdAt(now)
                .build();
    }

    private WfColumnSet updateColumnSet(WfColumnSet entity, WfColumnSetDto dto, String actor, LocalDateTime now) {
        entity.setName(dto.getName());
        entity.setDescription(dto.getDescription());
        if (dto.getStatus() != null) {
            entity.setStatus(dto.getStatus());
        }
        entity.setUpdatedBy(actor);
        entity.setUpdatedAt(now);
        return entity;
    }

    private void saveItems(WfColumnSet saved, WfColumnSetDto dto, String actor, LocalDateTime now) {
        if (CollectionUtils.isEmpty(dto.getItems())) {
            return;
        }
        List<WfColumnSetItem> items = new ArrayList<>();
        int order = 1;
        for (WfColumnSetItemDto itemDto : dto.getItems()) {
            items.add(WfColumnSetItem.builder()
                    .columnSetId(saved.getId())
                    // sortOrder đánh lại theo THỨ TỰ TRONG PAYLOAD, bỏ qua giá trị client gửi:
                    // client kéo-thả để sắp cột, thứ tự mảng mới là ý định thật.
                    .sortOrder(order++)
                    .fieldKey(itemDto.getFieldKey())
                    .labelKey(itemDto.getLabelKey())
                    .staticLabelKey(itemDto.getStaticLabelKey())
                    .isBadge(itemDto.getIsBadge() != null ? itemDto.getIsBadge() : 0)
                    .isDate(itemDto.getIsDate() != null ? itemDto.getIsDate() : 0)
                    .linkTabId(itemDto.getLinkTabId())
                    .createdBy(actor)
                    .createdAt(now)
                    .build());
        }
        itemRepository.saveAll(items);
    }

    @Override
    public void deleteBySetCode(String setCode) {
        WfColumnSet entity = repo.findBySetCode(setCode)
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage("wfColumnSet.notFound", setCode)));
        itemRepository.deleteByColumnSetId(entity.getId());
        repo.deleteById(entity.getId());
        log.info("Đã xóa bộ cột {}", setCode);
    }

    // region Internals

    private WfColumnSetDto withItems(WfColumnSet entity) {
        WfColumnSetDto dto = wfColumnSetMapper.toWfColumnSetDto(entity);
        dto.setItems(wfColumnSetMapper.toWfColumnSetItemDtoList(
                itemRepository.findByColumnSetIdOrderBySortOrderAsc(entity.getId())));
        return dto;
    }

    private void validate(WfColumnSetDto dto) {
        if (dto.getSetCode() == null || dto.getSetCode().isBlank()) {
            throw new ValidationException(messageHelper.getMessage("wfColumnSet.validation.setCode.required"));
        }
        if (dto.getSetCode().length() > SET_CODE_MAX) {
            throw new ValidationException(messageHelper.getMessage("wfColumnSet.validation.setCode.maxLength", SET_CODE_MAX));
        }
        if (dto.getName() == null || dto.getName().isBlank()) {
            throw new ValidationException(messageHelper.getMessage("wfColumnSet.validation.name.required"));
        }
        if (dto.getName().length() > NAME_MAX) {
            throw new ValidationException(messageHelper.getMessage("wfColumnSet.validation.name.maxLength", NAME_MAX));
        }
        validateItems(dto);
    }

    private void validateItems(WfColumnSetDto dto) {
        if (CollectionUtils.isEmpty(dto.getItems())) {
            return;
        }

        // Chặn trùng fieldKey ở tầng service để báo lỗi đọc được, thay vì để DB ném
        // ORA-00001 UK_WF_COLUMN_SET_ITEM_1 lên mặt người dùng.
        Set<String> seen = new HashSet<>();
        for (WfColumnSetItemDto item : dto.getItems()) {
            if (item.getFieldKey() == null || item.getFieldKey().isBlank()) {
                throw new ValidationException(messageHelper.getMessage("wfColumnSet.validation.fieldKey.required"));
            }
            if (item.getLabelKey() == null || item.getLabelKey().isBlank()) {
                throw new ValidationException(
                        messageHelper.getMessage("wfColumnSet.validation.labelKey.required", item.getFieldKey()));
            }
            if (!seen.add(item.getFieldKey())) {
                throw new ValidationException(
                        messageHelper.getMessage("wfColumnSet.validation.fieldKey.duplicate", item.getFieldKey()));
            }
        }
    }

    // endregion
}
