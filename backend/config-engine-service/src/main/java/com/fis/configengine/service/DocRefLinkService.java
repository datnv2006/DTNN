package com.fis.configengine.service;

import com.fis.configengine.dto.DocRefLinkDto;
import com.fis.configengine.entity.DocCrossRef;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.model.request.DocRefLinkRequest;
import com.fis.configengine.repository.DocCrossRefRepository;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Đích của hành động bấm vào ô {@code REF_DOC} ở màn danh sách: với mỗi dòng, chứng từ liên kết (DOC_CROSS_REF) theo
 * vai {@code CLICK_TARGET} của cột. Một lần truy vấn cho cả trang, không gọi từng dòng.
 *
 * <p>Một vai có nhiều liên kết (SEQ_NO) thì lấy liên kết đầu tiên. Đích trong hệ thống nhưng người dùng không đọc được
 * (đã bị lọc phạm vi dữ liệu) hoặc đã bị xoá ⇒ coi như chỉ còn số chứng từ, không có đích mở.</p>
 */
@Service
@RequiredArgsConstructor
public class DocRefLinkService {

    /** Số dòng tối đa một lần tra — trang danh sách tối đa 100 dòng, chừa dư. */
    static final int MAX_DOCS = 200;
    /** Số vai tối đa một lần tra — mỗi cột REF_DOC một vai. */
    static final int MAX_TYPES = 20;

    private static final Pattern LINK_TYPE = Pattern.compile("\\w{1,30}");

    private final DocCrossRefRepository crossRefRepository;
    private final DocHeaderRepository docHeaderRepository;
    private final MessageHelper messageHelper;

    @Transactional(readOnly = true)
    public List<DocRefLinkDto> resolve(DocRefLinkRequest request) {
        Set<Long> docIds = distinctNonNull(request == null ? null : request.getDocHeaderIds());
        Set<String> types = distinctNonNull(request == null ? null : request.getLinkTypes());
        if (docIds.isEmpty() || types.isEmpty()) {
            return List.of();
        }
        if (docIds.size() > MAX_DOCS || types.size() > MAX_TYPES
                || types.stream().anyMatch(t -> !LINK_TYPE.matcher(t).matches())) {
            throw new ValidationException(messageHelper.getMessage("docRefLink.invalidRequest"));
        }

        Map<String, DocCrossRef> firstByDocAndType = firstLinkPerDocAndType(
                crossRefRepository.findByDocHeaderIdInAndLinkTypeIn(docIds, types));
        Map<Long, DocHeader> targets = loadTargets(firstByDocAndType.values());

        List<DocRefLinkDto> result = new ArrayList<>();
        for (DocCrossRef ref : firstByDocAndType.values()) {
            result.add(toDto(ref, targets.get(ref.getLinkDocHeaderId())));
        }
        return result;
    }

    private static Map<String, DocCrossRef> firstLinkPerDocAndType(List<DocCrossRef> refs) {
        Map<String, DocCrossRef> first = new LinkedHashMap<>();
        refs.stream()
                .sorted(Comparator.comparing(DocCrossRef::getDocHeaderId)
                        .thenComparing(DocCrossRef::getLinkType, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(DocCrossRef::getSeqNo, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(DocCrossRef::getCrossRefId, Comparator.nullsLast(Comparator.naturalOrder())))
                .forEach(ref -> first.putIfAbsent(ref.getDocHeaderId() + "|" + ref.getLinkType(), ref));
        return first;
    }

    private Map<Long, DocHeader> loadTargets(Iterable<DocCrossRef> refs) {
        Set<Long> ids = new LinkedHashSet<>();
        for (DocCrossRef ref : refs) {
            if (ref.getLinkDocHeaderId() != null) {
                ids.add(ref.getLinkDocHeaderId());
            }
        }
        Map<Long, DocHeader> byId = new HashMap<>();
        if (!ids.isEmpty()) {
            docHeaderRepository.findAllById(ids).forEach(h -> byId.put(h.getDocHeaderId(), h));
        }
        return byId;
    }

    private static DocRefLinkDto toDto(DocCrossRef ref, DocHeader target) {
        DocRefLinkDto.DocRefLinkDtoBuilder dto = DocRefLinkDto.builder()
                .docHeaderId(ref.getDocHeaderId())
                .linkType(ref.getLinkType());
        if (target != null) {
            return dto.linkDocHeaderId(target.getDocHeaderId())
                    .linkDocTypeCode(target.getDocTypeCode())
                    .linkDocNo(target.getDocNo() != null ? target.getDocNo() : ref.getLinkDocNo())
                    .build();
        }
        return dto.linkDocNo(ref.getLinkDocNo()).build();
    }

    private static <T> Set<T> distinctNonNull(List<T> values) {
        Set<T> set = new LinkedHashSet<>();
        if (values != null) {
            values.stream().filter(Objects::nonNull).forEach(set::add);
        }
        return set;
    }
}
