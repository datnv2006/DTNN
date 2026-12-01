package com.fis.category.service.impl;

import com.fis.category.dto.DocTypeSectionDto;
import com.fis.category.entity.DocTypeSection;
import com.fis.category.model.mapper.DocTypeSectionMapper;
import com.fis.category.repository.DocTypeSectionRepository;
import com.fis.common.util.ValidationUtils;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.ZoneId;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Nạp/ghi tab "Khối trên form" ({@code DOC_TYPE_SECTION}) của một chứng từ.
 *
 * <p>Tách riêng khỏi {@code DocTypeServiceImpl} theo đúng mẫu {@code DossierTypeDocSync}:
 * entity dùng FK raw id (CLAUDE.md §6) nên không có cascade JPA, phải ghi tay.
 *
 * @author system
 * @since 2026-09-22
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DocTypeSectionSync {

    /** Mã khối mặc định của chứng từ mới. */
    public static final String DEFAULT_SECTION_CODE = "BASIS";

    private final DocTypeSectionRepository repo;
    private final DocTypeSectionMapper mapper;
    private final MessageHelper messageHelper;

    /** Danh sách khối của 1 chứng từ, đã sắp theo SORT_ORDER. */
    public List<DocTypeSectionDto> load(Long docTypeId) {
        return mapper.toDtos(repo.findByDocTypeIdOrderBySortOrderAsc(docTypeId));
    }

    /**
     * Thay toàn bộ khối bằng danh sách mới (replace-all — xem lý do chung ở đầu
     * {@code DocTypeServiceImpl}). {@code SORT_ORDER} được đánh lại theo đúng vị trí trong
     * danh sách gửi lên, bỏ qua giá trị client gửi.
     *
     * <p>{@code sections == null} = client không gửi field ⇒ GIỮ NGUYÊN dữ liệu cũ. Muốn xoá
     * hết thì gửi danh sách rỗng.
     */
    public void replace(Long docTypeId, List<DocTypeSectionDto> sections) {
        if (sections == null) {
            return;
        }

        validateNoDuplicateCode(sections);

        repo.deleteByDocTypeId(docTypeId);
        // Derived delete dùng EntityManager.remove nên Hibernate có thể xếp INSERT trước DELETE
        // trong ActionQueue. Flush ngay để giải phóng UK (DOC_TYPE_ID, SECTION_CODE) trên Oracle.
        repo.flush();
        if (sections.isEmpty()) {
            return;
        }

        String username = CoreUtils.getUsername();
        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());
        List<DocTypeSection> rows = new ArrayList<>(sections.size());
        int order = 1;
        for (DocTypeSectionDto dto : sections) {
            if (dto == null || ValidationUtils.isNullOrEmpty(dto.getSectionCode())) {
                continue;
            }
            rows.add(buildSection(docTypeId, dto, order++, username, now));
        }
        repo.saveAll(rows);
        log.info("Ghi khối trên form của chứng từ {} - số dòng: {}", docTypeId, rows.size());
    }

    /**
     * Cấu hình mặc định của chứng từ MỚI tạo (cau-hinh-chung-tu.md §4): 1 khối trường `BASIS`
     * "Căn cứ và đối tượng nhập". Chứng từ đã có khối thì giữ nguyên — không bao giờ ghi đè.
     */
    public void seedDefault(Long docTypeId) {
        if (!repo.findByDocTypeIdOrderBySortOrderAsc(docTypeId).isEmpty()) {
            return;
        }
        replace(docTypeId, List.of(DocTypeSectionDto.builder()
                .sectionCode(DEFAULT_SECTION_CODE)
                .name("Căn cứ và đối tượng nhập")
                .kind("FIELDS")
                .colCount(2)
                .collapsible(0)
                .defaultOpen(1)
                .status(1)
                .build()));
    }

    private DocTypeSection buildSection(Long docTypeId, DocTypeSectionDto dto, int order, String username, LocalDateTime now) {
        String kind = ValidationUtils.isNullOrEmpty(dto.getKind()) ? "FIELDS" : dto.getKind().trim();
        return DocTypeSection.builder()
                .docTypeId(docTypeId)
                .sectionCode(dto.getSectionCode().trim())
                .name(!ValidationUtils.isNullOrEmpty(dto.getName()) ? dto.getName().trim() : dto.getSectionCode().trim())
                .sortOrder(order)
                .kind(kind)
                .gridKey("GRID".equals(kind) ? dto.getGridKey() : null)
                .colCount(dto.getColCount() != null ? dto.getColCount() : 2)
                .collapsible(dto.getCollapsible() != null ? dto.getCollapsible() : 0)
                .defaultOpen(dto.getDefaultOpen() != null ? dto.getDefaultOpen() : 1)
                .visibleWhen(dto.getVisibleWhen())
                .status(dto.getStatus() != null ? dto.getStatus() : 1)
                .createdBy(username)
                .createdAt(now)
                .updatedBy(username)
                .updatedAt(now)
                .build();
    }

    public void deleteAllOf(Long docTypeId) {
        repo.deleteByDocTypeId(docTypeId);
    }

    private void validateNoDuplicateCode(List<DocTypeSectionDto> sections) {
        Set<String> seen = new HashSet<>();
        for (DocTypeSectionDto dto : sections) {
            if (dto == null || ValidationUtils.isNullOrEmpty(dto.getSectionCode())) {
                continue;
            }
            String code = dto.getSectionCode().trim().toUpperCase();
            if (!seen.add(code)) {
                throw new ValidationException(
                        messageHelper.getMessage("docType.section.validation.duplicateCode", dto.getSectionCode()));
            }
        }
    }
}
