package com.fis.category.service.impl;

import com.fis.category.dto.DossierTypeDocDto;
import com.fis.category.entity.DossierTypeDoc;
import com.fis.category.repository.DossierTypeDocRepository;
import com.fis.common.util.ValidationUtils;
import com.fis.core.util.CoreUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.time.ZoneId;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Nạp/ghi checklist "Đầu tài liệu bắt buộc" (DOSSIER_TYPE_DOC) cho loại hồ sơ.
 *
 * <p>Tách riêng khỏi {@code DossierTypeServiceImpl} để service chính không phình: entity
 * {@code DossierType} dùng FK raw id (CLAUDE.md §6) nên không có cascade JPA, phải ghi tay.
 *
 * @author system
 * @since 2026-08-11
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DossierTypeDocSync {

    private final DossierTypeDocRepository docRepo;

    /** Checklist của 1 loại hồ sơ, đã sắp theo SEQ_NO. */
    public List<DossierTypeDocDto> load(Long dossierTypeId) {
        return toDtos(docRepo.findByDossierTypeIdOrderBySeqNoAsc(dossierTypeId));
    }

    /** Checklist của nhiều loại hồ sơ trong 1 query — dùng cho search/export, tránh N+1. */
    public Map<Long, List<DossierTypeDocDto>> loadMany(Collection<Long> dossierTypeIds) {
        if (CollectionUtils.isEmpty(dossierTypeIds)) {
            return Map.of();
        }
        return docRepo.findByDossierTypeIdInOrderByDossierTypeIdAscSeqNoAsc(dossierTypeIds).stream()
                .collect(Collectors.groupingBy(DossierTypeDoc::getDossierTypeId,
                        Collectors.collectingAndThen(Collectors.toList(), this::toDtos)));
    }

    /**
     * Thay toàn bộ checklist của loại hồ sơ bằng danh sách mới (replace-all).
     *
     * <p>Chọn replace-all thay vì diff theo {@code docItemId}: checklist là danh sách ngắn có
     * thứ tự, người dùng chèn/xóa/đổi chỗ dòng liên tục — diff sẽ phức tạp mà không lợi gì.
     * {@code SEQ_NO} được đánh lại theo đúng vị trí trong danh sách gửi lên.
     *
     * <p>{@code docs == null} = client không gửi field ⇒ GIỮ NGUYÊN checklist cũ (cho phép
     * PUT một phần). Muốn xóa hết thì gửi danh sách rỗng.
     */
    public void replace(Long dossierTypeId, List<DossierTypeDocDto> docs) {
        if (docs == null) {
            return;
        }
        docRepo.deleteByDossierTypeId(dossierTypeId);
        if (docs.isEmpty()) {
            return;
        }

        String username = CoreUtils.getUsername();
        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());
        List<DossierTypeDoc> rows = new ArrayList<>(docs.size());
        int seq = 1;
        for (DossierTypeDocDto dto : docs) {
            if (dto == null || ValidationUtils.isNullOrEmpty(dto.getDocName())) {
                continue;
            }
            rows.add(DossierTypeDoc.builder()
                    .dossierTypeId(dossierTypeId)
                    .seqNo(dto.getSeqNo() != null ? dto.getSeqNo() : seq)
                    .docName(dto.getDocName().trim())
                    .isRequired(dto.getIsRequired() != null ? dto.getIsRequired() : 1)
                    .createdBy(username)
                    .createdAt(now)
                    .build());
            seq++;
        }
        docRepo.saveAll(rows);
        log.info("Ghi checklist tài liệu loại hồ sơ {} - số dòng: {}", dossierTypeId, rows.size());
    }

    /** Xóa toàn bộ checklist khi xóa loại hồ sơ (không có ON DELETE CASCADE ở DDL). */
    public void deleteAllOf(Long dossierTypeId) {
        docRepo.deleteByDossierTypeId(dossierTypeId);
    }

    /**
     * Chuỗi checklist 1 dòng để xuất Excel / import Excel — phân tách bằng "; " đúng như
     * prototype lưu (xem danh-muc-registry.js → dm-loai-ho-so.generateSample).
     */
    public static String toFlatText(List<DossierTypeDocDto> docs) {
        if (CollectionUtils.isEmpty(docs)) {
            return "";
        }
        return docs.stream().map(DossierTypeDocDto::getDocName).filter(n -> !ValidationUtils.isNullOrEmpty(n))
                .collect(Collectors.joining("; "));
    }

    /** Ngược của {@link #toFlatText} — tách chuỗi Excel thành từng dòng checklist. */
    public static List<DossierTypeDocDto> fromFlatText(String raw) {
        if (ValidationUtils.isNullOrEmpty(raw)) {
            return List.of();
        }
        List<DossierTypeDocDto> out = new ArrayList<>();
        int seq = 1;
        for (String part : raw.split(";")) {
            String name = part.trim();
            if (name.isEmpty()) {
                continue;
            }
            out.add(DossierTypeDocDto.builder().seqNo(seq++).docName(name).isRequired(1).build());
        }
        return out;
    }

    private List<DossierTypeDocDto> toDtos(List<DossierTypeDoc> rows) {
        return rows.stream()
                .map(r -> DossierTypeDocDto.builder()
                        .docItemId(r.getDocItemId())
                        .seqNo(r.getSeqNo())
                        .docName(r.getDocName())
                        .isRequired(r.getIsRequired())
                        .build())
                .toList();
    }
}
