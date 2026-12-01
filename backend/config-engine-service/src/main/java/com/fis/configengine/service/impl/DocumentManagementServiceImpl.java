package com.fis.configengine.service.impl;

import com.business.common.service.support.ApDomainCatalog;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.dto.DocSignatureDto;
import com.fis.configengine.dto.DocumentManagementDto;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.model.mapper.DocumentManagementMapper;
import com.fis.configengine.model.request.DocumentManagementFilterRequest;
import com.fis.configengine.repository.DocAttrRepository;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.service.DocAttrService;
import com.fis.configengine.service.DocumentManagementService;
import com.fis.configengine.specification.DocHeaderSpecification;
import com.fis.configengine.specification.DocumentManagementSpecification;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.fis.configengine.constants.DocumentManagementConstants.*;

/**
 * Danh sách Quản lý văn bản trên chứng từ động: đọc {@code QDNH} + {@code QDXH} cùng mọi mã chứng từ khai ở danh mục Phân loại
 * ({@code AP_DOMAIN VB_PHAN_LOAI_*}.VALUE, vd Tờ trình), dịch sang dòng phẳng của FE. Chỉ đọc — mọi thao tác ghi do API chứng
 * từ động ({@code DocHeaderService}) đảm nhiệm.
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class DocumentManagementServiceImpl implements DocumentManagementService {

    /** Trang tối đa — chặn client xin cả bảng trong một lượt. */
    private static final int MAX_PAGE_SIZE = 200;
    private static final int MAX_DON_VI = 200;

    private final DocHeaderRepository headerRepository;
    private final DocAttrRepository attrRepository;
    private final DocAttrService docAttrService;
    private final DocWorkflowSupport workflow;
    private final DocExecutionStatusService executionStatus;
    private final DocumentManagementMapper mapper;
    private final DocReplacementResolver replacement;
    private final ApDomainCatalog apDomainCatalog;

    @Override
    public PageableResponse<DocumentManagementDto> search(SearchRequest<DocumentManagementFilterRequest> request) {
        DocumentManagementFilterRequest filter = request != null && request.getFilter() != null
                ? request.getFilter() : new DocumentManagementFilterRequest();
        int page = 0;
        int size = 10;
        if (request != null && request.getPagination() != null) {
            page = Math.max(0, request.getPagination().getPage() - 1);
            size = Math.clamp(request.getPagination().getSize(), 1, MAX_PAGE_SIZE);
        }
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "docHeaderId"));
        Page<DocHeader> result = headerRepository.findAll(buildSpecification(filter), pageable);

        List<DocHeader> headers = result.getContent();
        Map<Long, Map<String, String>> attrsById = docAttrService.getAttrsByDocHeaderIds(
                headers.stream().map(DocHeader::getDocHeaderId).toList());
        List<DocumentManagementDto> content = headers.stream()
                .map(h -> {
                    DocumentManagementDto dto = mapper.toDto(h, attrsById.get(h.getDocHeaderId()), rejectReasonOf(h),
                            executionStatus.statusOf(h));
                    dto.setSuperseded(replacement.isMarkedReplaced(h));
                    return dto;
                })
                .toList();
        return PageableResponse.<DocumentManagementDto>builder()
                .content(content)
                .pageNumber(result.getNumber())
                .pageSize(result.getSize())
                .totalPages(result.getTotalPages())
                .totalElements(result.getTotalElements())
                .numberOfElements(result.getNumberOfElements())
                .build();
    }

    @Override
    public List<String> listDonViBanHanh() {
        return attrRepository.findDistinctValues(ATTR_ISSUING_ORG, docTypeCodes()).stream()
                .filter(v -> v != null && !v.isBlank())
                .limit(MAX_DON_VI)
                .toList();
    }

    // ─── Nội bộ ──────────────────────────────────────────────────────────────────────────────

    private Specification<DocHeader> buildSpecification(DocumentManagementFilterRequest f) {
        return DocHeaderSpecification.isActive()
                .and(DocumentManagementSpecification.inDocTypes(docTypeCodes()))
                .and(DocHeaderSpecification.hasDirection(directionFilter(f.getNhapXuat())))
                .and(DocHeaderSpecification.hasApprovalStatus(f.getTrangThai()))
                .and(DocumentManagementSpecification.keyword(f.getKeyword()))
                .and(DocumentManagementSpecification.documentNoLike(f.getDocumentNo()))
                .and(DocumentManagementSpecification.attrEquals(AppConstants.GOODS_CATEGORY_ATTR_KEY, f.getLoaiHang()))
                .and(DocHeaderSpecification.hasMethod(f.getHinhThuc()))
                .and(DocumentManagementSpecification.attrEqualsOrDefault(ATTR_PHAN_LOAI, f.getPhanLoai(), PHAN_LOAI_DEFAULT))
                .and(DocumentManagementSpecification.attrEquals(ATTR_ISSUING_ORG, f.getDonViBanHanh()))
                .and(DocumentManagementSpecification.attrDateBetween(ATTR_DOC_DATE, f.getNgayTu(), f.getNgayDen()));
    }

    /** {@code QDNH} + {@code QDXH} và mã chứng từ của từng Phân loại (VALUE của danh mục, đệm 60s). */
    private Set<String> docTypeCodes() {
        Set<String> codes = new LinkedHashSet<>(DOC_TYPE_CODES);
        for (String type : PHAN_LOAI_DOMAIN_TYPES) {
            apDomainCatalog.entries(type).forEach(e -> codes.addAll(e.values()));
        }
        return codes;
    }

    private static String directionFilter(String nhapXuat) {
        return nhapXuat == null || nhapXuat.isBlank() ? null : directionOf(nhapXuat);
    }

    /** Lý do QLVB từ chối: dòng ký bị REJECTED gần nhất; chỉ tra khi văn bản đang ở trạng thái Từ chối. */
    private String rejectReasonOf(DocHeader header) {
        if (!AppConstants.ApprovalStatus.REJECTED.equals(header.getApprovalStatus())) {
            return null;
        }
        List<DocSignatureDto> signatures = workflow.getSignatures(header.getDocHeaderId());
        String reason = null;
        for (DocSignatureDto s : signatures) {
            if ("REJECTED".equals(s.getSignResult()) && s.getRejectReason() != null) {
                reason = s.getRejectReason();
            }
        }
        return reason;
    }
}
