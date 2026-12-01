package com.fis.category.service.impl;

import com.fis.category.dto.DocTypeGridDto;
import com.fis.category.dto.DocTypeGridParamDto;
import com.fis.category.dto.DocTypeSectionDto;
import com.fis.category.entity.DocTypeGrid;
import com.fis.category.entity.DocTypeGridParam;
import com.fis.category.model.mapper.DocTypeGridMapper;
import com.fis.category.repository.DocTypeGridParamRepository;
import com.fis.category.repository.DocTypeGridRepository;
import com.fis.common.util.ValidationUtils;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import jakarta.persistence.Tuple;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.time.ZoneId;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Nạp/ghi tab "Lưới trong form" ({@code DOC_TYPE_GRID} + {@code DOC_TYPE_GRID_PARAM}) của một
 * chứng từ. {@code cols} (danh sách khoá làm cột) KHÔNG thuộc 2 bảng này — do
 * {@code DocTypeFieldSync} quản lý cùng với trường đầu form; service điều phối
 * ({@code DocTypeServiceImpl}) ghép lại khi đọc.
 *
 * @author system
 * @since 2026-09-22
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DocTypeGridSync {

    private final DocTypeGridRepository gridRepo;
    private final DocTypeGridParamRepository paramRepo;
    private final DocTypeGridMapper gridMapper;
    private final MessageHelper messageHelper;

    /**
     * Danh sách lưới của 1 chứng từ kèm tham số, CHƯA có {@code cols} (service điều phối tự
     * ghép). Gộp DOC_TYPE_GRID + DOC_TYPE_GRID_PARAM thành 1 round trip (LEFT JOIN) thay vì 2.
     */
    public List<DocTypeGridDto> load(Long docTypeId) {
        List<Tuple> rows = gridRepo.findWithParamsByDocTypeId(docTypeId);
        if (rows.isEmpty()) {
            return List.of();
        }

        Map<Long, DocTypeGrid> gridsById = new LinkedHashMap<>();
        Map<Long, List<DocTypeGridParamDto>> paramsByGrid = new LinkedHashMap<>();
        for (Tuple row : rows) {
            DocTypeGrid grid = row.get("grid", DocTypeGrid.class);
            gridsById.putIfAbsent(grid.getDocTypeGridId(), grid);

            Long paramId = row.get("paramId", Long.class);
            if (paramId != null) {
                paramsByGrid.computeIfAbsent(grid.getDocTypeGridId(), k -> new ArrayList<>())
                        .add(DocTypeGridParamDto.builder()
                                .docTypeGridParamId(paramId)
                                .paramName(row.get("paramName", String.class))
                                .fromFieldKey(row.get("fromFieldKey", String.class))
                                .fixedValue(row.get("fixedValue", String.class))
                                .sortOrder(row.get("paramSortOrder", Integer.class))
                                .build());
            }
        }

        return gridsById.values().stream().map(g -> {
            DocTypeGridDto dto = gridMapper.toDto(g);
            dto.setParams(paramsByGrid.getOrDefault(g.getDocTypeGridId(), List.of()));
            return dto;
        }).toList();
    }

    /**
     * Thay toàn bộ lưới + tham số bằng danh sách mới (replace-all). {@code grids == null} =
     * giữ nguyên dữ liệu cũ. Trả về danh sách lưới ĐÃ LƯU (có ID mới) để
     * {@code DocTypeFieldSync} dùng làm đích cho các cột.
     */
    public List<DocTypeGrid> replace(Long docTypeId, List<DocTypeGridDto> grids) {
        if (grids == null) {
            return gridRepo.findByDocTypeIdOrderByDocTypeGridIdAsc(docTypeId);
        }

        validateNoDuplicateGridKey(grids);

        List<Long> oldGridIds = gridRepo.findByDocTypeIdOrderByDocTypeGridIdAsc(docTypeId).stream()
                .map(DocTypeGrid::getDocTypeGridId).toList();
        if (!oldGridIds.isEmpty()) {
            paramRepo.deleteByDocTypeGridIdIn(oldGridIds);
        }
        gridRepo.deleteByDocTypeId(docTypeId);
        // Bảo đảm các dòng cũ đã bị xóa trước khi chèn lại cùng GRID_KEY trong transaction này.
        gridRepo.flush();

        List<DocTypeGridDto> valid = grids.stream()
                .filter(g -> g != null && !ValidationUtils.isNullOrEmpty(g.getGridKey()))
                .toList();
        if (valid.isEmpty()) {
            return List.of();
        }

        String username = CoreUtils.getUsername();
        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());
        List<DocTypeGrid> rows = new ArrayList<>(valid.size());
        for (DocTypeGridDto dto : valid) {
            rows.add(buildGrid(docTypeId, dto, username, now));
        }
        List<DocTypeGrid> saved = gridRepo.saveAll(rows);

        List<DocTypeGridParam> allParams = new ArrayList<>();
        for (int i = 0; i < saved.size(); i++) {
            allParams.addAll(buildGridParams(saved.get(i).getDocTypeGridId(), valid.get(i).getParams(), username, now));
        }
        if (!allParams.isEmpty()) {
            paramRepo.saveAll(allParams);
        }

        log.info("Ghi lưới của chứng từ {} - số lưới: {}, số tham số: {}", docTypeId, saved.size(), allParams.size());
        return saved;
    }

    private DocTypeGrid buildGrid(Long docTypeId, DocTypeGridDto dto, String username, LocalDateTime now) {
        String gridKey = dto.getGridKey().trim();
        String sourceKind = ValidationUtils.isNullOrEmpty(dto.getSourceKind()) ? "MANUAL" : dto.getSourceKind().trim();
        return DocTypeGrid.builder()
                .docTypeId(docTypeId)
                .gridKey(gridKey)
                .name(!ValidationUtils.isNullOrEmpty(dto.getName()) ? dto.getName().trim() : gridKey)
                .sectionCode(trimToNull(dto.getSectionCode()))
                .sortOrder(dto.getSortOrder())
                .groupByField(trimToNull(dto.getGroupByField()))
                .visibleWhen(trimToNull(dto.getVisibleWhen()))
                .leadRowLabel(trimToNull(dto.getLeadRowLabel()))
                .groupBadgeLabel(trimToNull(dto.getGroupBadgeLabel()))
                .allowAddRow(dto.getAllowAddRow() != null ? dto.getAllowAddRow() : 1)
                .allowDelRow(dto.getAllowDelRow() != null ? dto.getAllowDelRow() : 1)
                .minRows(dto.getMinRows() != null ? dto.getMinRows() : 0)
                .maxRows(dto.getMaxRows())
                .allowImportXls(dto.getAllowImportXls() != null ? dto.getAllowImportXls() : 0)
                .sourceKind(sourceKind)
                .sourceRef(dto.getSourceRef())
                .hasTotalRow(dto.getHasTotalRow() != null ? dto.getHasTotalRow() : 0)
                .status(dto.getStatus() != null ? dto.getStatus() : 1)
                .createdBy(username)
                .createdAt(now)
                .updatedBy(username)
                .updatedAt(now)
                .build();
    }

    private List<DocTypeGridParam> buildGridParams(Long gridId, List<DocTypeGridParamDto> params,
            String username, LocalDateTime now) {
        if (CollectionUtils.isEmpty(params)) {
            return List.of();
        }
        List<DocTypeGridParam> rows = new ArrayList<>();
        int order = 1;
        for (DocTypeGridParamDto p : params) {
            if (p == null || ValidationUtils.isNullOrEmpty(p.getParamName())) {
                continue;
            }
            if (ValidationUtils.isNullOrEmpty(p.getFromFieldKey()) == ValidationUtils.isNullOrEmpty(p.getFixedValue())) {
                throw new ValidationException(messageHelper.getMessage(
                        "docType.grid.validation.paramSourceRequired", p.getParamName()));
            }
            rows.add(DocTypeGridParam.builder()
                    .docTypeGridId(gridId)
                    .paramName(p.getParamName().trim())
                    .fromFieldKey(p.getFromFieldKey())
                    .fixedValue(p.getFixedValue())
                    .sortOrder(order++)
                    .createdBy(username)
                    .createdAt(now)
                    .updatedBy(username)
                    .updatedAt(now)
                    .build());
        }
        return rows;
    }

    /**
     * Chuẩn hoá payload trước khi kiểm/ghi (29/10):
     * <ul>
     *   <li>Kiểu cũ: lưới gắn khối qua khối {@code KIND=GRID} + {@code GRID_KEY} ⇒ chuyển sang {@code DOC_TYPE_GRID.SECTION_CODE}
     *       cho lưới chưa khai khối, đưa khối về {@code FIELDS}. Chỉ làm khi CÓ gửi lưới: không gửi lưới = giữ lưới trên DB,
     *       mà xoá dấu GRID của khối lúc đó là cắt mất mối nối của lưới chưa có SECTION_CODE.</li>
     *   <li>{@code SECTION_CODE} của lưới về đúng mã khối (so không phân biệt hoa/thường) và {@code GROUP_BY_FIELD} về đúng khoá
     *       cột — FE so chính xác từng ký tự.</li>
     * </ul>
     */
    public static void normalizeGridSections(List<DocTypeSectionDto> sections, List<DocTypeGridDto> grids) {
        if (sections == null || grids == null) {
            return;
        }
        Map<String, String> sectionByGrid = new HashMap<>();
        Map<String, String> sectionCodes = new HashMap<>();
        for (DocTypeSectionDto s : sections) {
            indexSection(s, sectionByGrid, sectionCodes);
        }
        for (DocTypeGridDto g : grids) {
            assignSection(g, sectionByGrid, sectionCodes);
        }
    }

    /** Ghi nhận mã khối và (với khối kiểu cũ KIND=GRID) lưới nó trỏ tới, rồi đưa khối về FIELDS. */
    private static void indexSection(DocTypeSectionDto s, Map<String, String> sectionByGrid, Map<String, String> sectionCodes) {
        if (s == null || ValidationUtils.isNullOrEmpty(s.getSectionCode())) {
            return;
        }
        sectionCodes.putIfAbsent(upper(s.getSectionCode()), s.getSectionCode().trim());
        if ("GRID".equalsIgnoreCase(s.getKind())) {
            if (!ValidationUtils.isNullOrEmpty(s.getGridKey())) {
                sectionByGrid.putIfAbsent(upper(s.getGridKey()), s.getSectionCode().trim());
            }
            s.setKind("FIELDS");
            s.setGridKey(null);
        }
    }

    private static void assignSection(DocTypeGridDto g, Map<String, String> sectionByGrid, Map<String, String> sectionCodes) {
        if (g == null || ValidationUtils.isNullOrEmpty(g.getGridKey())) {
            return;
        }
        String code = ValidationUtils.isNullOrEmpty(g.getSectionCode()) ? sectionByGrid.get(upper(g.getGridKey()))
                : sectionCodes.getOrDefault(upper(g.getSectionCode()), g.getSectionCode());
        g.setSectionCode(code);
        if (!ValidationUtils.isNullOrEmpty(g.getGroupByField()) && g.getCols() != null) {
            g.getCols().stream().filter(c -> c != null && upper(c).equals(upper(g.getGroupByField())))
                    .findFirst().ifPresent(c -> g.setGroupByField(c.trim()));
        }
    }

    private static String upper(String value) {
        return value.trim().toUpperCase(Locale.ROOT);
    }

    private static String trimToNull(String value) {
        return ValidationUtils.isNullOrEmpty(value) || value.isBlank() ? null : value.trim();
    }

    public void deleteAllOf(Long docTypeId) {
        List<Long> gridIds = gridRepo.findByDocTypeIdOrderByDocTypeGridIdAsc(docTypeId).stream()
                .map(DocTypeGrid::getDocTypeGridId).toList();
        if (!gridIds.isEmpty()) {
            paramRepo.deleteByDocTypeGridIdIn(gridIds);
        }
        gridRepo.deleteByDocTypeId(docTypeId);
    }

    private void validateNoDuplicateGridKey(List<DocTypeGridDto> grids) {
        Set<String> seen = new HashSet<>();
        for (DocTypeGridDto dto : grids) {
            if (dto == null || ValidationUtils.isNullOrEmpty(dto.getGridKey())) {
                continue;
            }
            String key = dto.getGridKey().trim().toUpperCase();
            if (!seen.add(key)) {
                throw new ValidationException(
                        messageHelper.getMessage("docType.grid.validation.duplicateKey", dto.getGridKey()));
            }
        }
    }
}
