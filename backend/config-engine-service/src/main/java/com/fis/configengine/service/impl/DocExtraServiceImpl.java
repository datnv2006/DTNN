package com.fis.configengine.service.impl;

import com.fis.configengine.dto.DocCrossRefDto;
import com.fis.configengine.entity.DocCrossRef;
import com.fis.configengine.model.mapper.DocCrossRefMapper;
import com.fis.configengine.repository.DocCrossRefRepository;
import com.fis.configengine.service.DocExtraService;
import com.fis.core.util.CoreUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Nghiệp vụ DOC_CROSS_REF — liên kết chéo giữa 2 chứng từ. */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class DocExtraServiceImpl implements DocExtraService {

    private final DocCrossRefRepository docCrossRefRepository;
    private final DocCrossRefMapper docCrossRefMapper;

    @Override
    @Transactional(readOnly = true)
    public List<DocCrossRefDto> getLinks(Long docHeaderId) {
        return docCrossRefMapper.toDtos(docCrossRefRepository.findByDocHeaderIdOrderByCrossRefIdAsc(docHeaderId));
    }

    /**
     * Ghi liên kết theo khoá (vai, SEQ_NO): dòng đã lưu chỉ cập nhật khi đổi nội dung (giữ CREATED_*),
     * dòng mới thì thêm, dòng không còn gửi lên thì xoá.
     */
    @Override
    public void replaceLinks(Long docHeaderId, List<DocCrossRefDto> links) {
        log.info("Lưu liên kết chứng từ: docHeaderId={}, số liên kết={}",
                docHeaderId, links == null ? 0 : links.size());
        Map<String, DocCrossRef> leftover = new HashMap<>();
        for (DocCrossRef saved : docCrossRefRepository.findByDocHeaderIdOrderByCrossRefIdAsc(docHeaderId)) {
            leftover.put(linkKey(saved.getLinkType(), saved.getSeqNo()), saved);
        }
        String username = CoreUtils.getUsername();
        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());
        for (DocCrossRefDto dto : links == null ? List.<DocCrossRefDto>of() : links) {
            // Liên kết phải trỏ được tới đâu đó: hoặc bằng ID, hoặc bằng số hiệu
            if (dto.getLinkDocHeaderId() == null && !StringUtils.hasText(dto.getLinkDocNo())) continue;
            DocCrossRef incoming = docCrossRefMapper.toEntity(dto);
            DocCrossRef saved = leftover.remove(linkKey(incoming.getLinkType(), incoming.getSeqNo()));
            if (saved == null) {
                incoming.setCrossRefId(null);
                incoming.setDocHeaderId(docHeaderId);
                incoming.setCreatedAt(now);
                incoming.setCreatedBy(username);
                incoming.setUpdatedAt(null);
                incoming.setUpdatedBy(null);
                docCrossRefRepository.save(incoming);
            } else if (copyChanged(incoming, saved)) {
                saved.setUpdatedAt(now);
                saved.setUpdatedBy(username);
                docCrossRefRepository.save(saved);
            }
        }
        // Khoá thêm mới không trùng khoá bị xoá nên không vỡ UK_DOC_CROSS_REF_1 dù Hibernate chạy INSERT trước DELETE
        docCrossRefRepository.deleteAll(leftover.values());
    }

    /** Chép nội dung liên kết sang dòng đã lưu; trả {@code true} khi có gì đổi. */
    private static boolean copyChanged(DocCrossRef from, DocCrossRef to) {
        boolean changed = !StoredValues.same(from.getLinkDocHeaderId(), to.getLinkDocHeaderId())
                || !StoredValues.same(from.getLinkDocNo(), to.getLinkDocNo())
                || !StoredValues.same(from.getLinkDocDate(), to.getLinkDocDate())
                || !StoredValues.same(from.getNote(), to.getNote());
        if (changed) {
            to.setLinkDocHeaderId(from.getLinkDocHeaderId());
            to.setLinkDocNo(from.getLinkDocNo());
            to.setLinkDocDate(from.getLinkDocDate());
            to.setNote(from.getNote());
        }
        return changed;
    }

    private static String linkKey(String linkType, Integer seqNo) {
        return linkType + "|" + seqNo;
    }
}
