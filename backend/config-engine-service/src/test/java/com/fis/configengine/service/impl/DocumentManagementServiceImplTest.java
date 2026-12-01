package com.fis.configengine.service.impl;

import com.business.common.service.support.ApDomainCatalog;
import com.fis.common.model.Pagination;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.configengine.dto.DocSignatureDto;
import com.fis.configengine.dto.DocumentManagementDto;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.model.mapper.DocumentManagementMapper;
import com.fis.configengine.model.request.DocumentManagementFilterRequest;
import com.fis.configengine.repository.DocAttrRepository;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.service.DocAttrService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Danh sách văn bản: gộp QDNH + QDXH, dịch dòng, kèm trạng thái thực hiện và lý do Từ chối. */
@SuppressWarnings("unchecked")
class DocumentManagementServiceImplTest {

    private final DocHeaderRepository headerRepository = mock(DocHeaderRepository.class);
    private final DocAttrRepository attrRepository = mock(DocAttrRepository.class);
    private final DocAttrService docAttrService = mock(DocAttrService.class);
    private final DocWorkflowSupport workflow = mock(DocWorkflowSupport.class);
    private final DocExecutionStatusService executionStatus = mock(DocExecutionStatusService.class);
    private final DocReplacementResolver replacement = mock(DocReplacementResolver.class);
    private final ApDomainCatalog apDomainCatalog = mock(ApDomainCatalog.class);

    private DocumentManagementServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new DocumentManagementServiceImpl(headerRepository, attrRepository, docAttrService, workflow,
                executionStatus, new DocumentManagementMapper(), replacement, apDomainCatalog);
    }

    private static DocHeader header(long id, String docType, String direction, String status) {
        DocHeader h = new DocHeader();
        h.setDocHeaderId(id);
        h.setDocTypeCode(docType);
        h.setDirection(direction);
        h.setDocNo("N-" + id);
        h.setApprovalStatus(status);
        return h;
    }

    private static SearchRequest<DocumentManagementFilterRequest> request(int page, int size) {
        SearchRequest<DocumentManagementFilterRequest> request = new SearchRequest<>();
        request.setFilter(new DocumentManagementFilterRequest());
        Pagination pagination = new Pagination();
        pagination.setPage(page);
        pagination.setSize(size);
        request.setPagination(pagination);
        return request;
    }

    @Test
    @DisplayName("search dịch từng dòng theo loại chứng từ, kèm trạng thái thực hiện; phân trang 1-based đổi về 0-based")
    void searchMapsRows() {
        DocHeader nhap = header(1, "QDNH", "IMPORT", "DaDuyet");
        DocHeader xuat = header(2, "QDXH", "EXPORT", "DaDuyet");
        when(headerRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(xuat, nhap), PageRequest.of(1, 5), 12));
        when(docAttrService.getAttrsByDocHeaderIds(anyList())).thenReturn(Map.of(
                1L, Map.of("GOODS_CATEGORY_CODE", "MUOI"),
                2L, Map.of("DECISION_NO", "38/QĐ")));
        when(executionStatus.statusOf(nhap)).thenReturn("DangThucHien");

        PageableResponse<DocumentManagementDto> result = service.search(request(2, 5));

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(headerRepository).findAll(any(Specification.class), pageable.capture());
        assertThat(pageable.getValue().getPageNumber()).isEqualTo(1);
        assertThat(pageable.getValue().getPageSize()).isEqualTo(5);
        assertThat(result.getTotalElements()).isEqualTo(12);
        assertThat(result.getContent()).extracting(DocumentManagementDto::getId).containsExactly(2L, 1L);
        DocumentManagementDto first = result.getContent().get(0);
        assertThat(first.getDocumentNo()).isEqualTo("38/QĐ");
        assertThat(first.getTrangThaiThucHien()).isEqualTo("ChuaThucHien");
        DocumentManagementDto second = result.getContent().get(1);
        assertThat(second.getLoaiHang()).isEqualTo("MUOI");
        assertThat(second.getTrangThaiThucHien()).isEqualTo("DangThucHien");
    }

    @Test
    @DisplayName("search đánh dấu 'đã bị thay thế' theo DocReplacementResolver, trạng thái vẫn Đã duyệt (quan-ly-van-ban.md:30)")
    void searchMarksSuperseded() {
        DocHeader old = header(3, "QDXH", "EXPORT", "DaDuyet");
        DocHeader current = header(4, "QDXH", "EXPORT", "DaDuyet");
        when(headerRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(current, old), PageRequest.of(0, 10), 2));
        when(docAttrService.getAttrsByDocHeaderIds(anyList())).thenReturn(Map.of());
        when(replacement.isMarkedReplaced(old)).thenReturn(true);

        PageableResponse<DocumentManagementDto> result = service.search(request(1, 10));

        assertThat(result.getContent()).extracting(DocumentManagementDto::getId, DocumentManagementDto::isSuperseded,
                DocumentManagementDto::getTrangThai).containsExactly(
                org.assertj.core.groups.Tuple.tuple(4L, false, "DaDuyet"), org.assertj.core.groups.Tuple.tuple(3L, true, "DaDuyet"));
    }

    @Test
    @DisplayName("search không có request vẫn chạy với trang đầu 10 dòng; cỡ trang bị chặn ở 200")
    void searchDefaultsAndClamp() {
        when(headerRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 10), 0));
        service.search(null);
        service.search(request(1, 100000));

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(headerRepository, times(2)).findAll(any(Specification.class), pageable.capture());
        assertThat(pageable.getAllValues().get(0).getPageSize()).isEqualTo(10);
        assertThat(pageable.getAllValues().get(1).getPageSize()).isEqualTo(200);
    }

    @Test
    @DisplayName("lý do Từ chối lấy dòng ký REJECTED gần nhất; trạng thái khác không tra chữ ký")
    void rejectReason() {
        DocHeader rejected = header(3, "QDNH", "IMPORT", "TuChoi");
        DocHeader draft = header(4, "QDNH", "IMPORT", "DuThao");
        when(headerRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(rejected, draft), PageRequest.of(0, 10), 2));
        when(docAttrService.getAttrsByDocHeaderIds(anyList())).thenReturn(Map.of());
        DocSignatureDto older = new DocSignatureDto();
        older.setSignResult("REJECTED");
        older.setRejectReason("Lý do cũ");
        DocSignatureDto latest = new DocSignatureDto();
        latest.setSignResult("REJECTED");
        latest.setRejectReason("Thiếu căn cứ");
        when(workflow.getSignatures(3L)).thenReturn(List.of(older, latest));

        List<DocumentManagementDto> rows = service.search(request(1, 10)).getContent();

        assertThat(rows.get(0).getLyDo()).isEqualTo("Thiếu căn cứ");
        assertThat(rows.get(1).getLyDo()).isEmpty();
        verify(workflow, never()).getSignatures(4L);
    }

    @Test
    @DisplayName("gợi ý đơn vị ban hành đọc ISSUING_ORG_NAME của QDNH + QDXH và bỏ giá trị trống")
    void listDonVi() {
        when(attrRepository.findDistinctValues(eq("ISSUING_ORG_NAME"), anyCollection()))
                .thenReturn(Arrays.asList("Cục Dự trữ Nhà nước", " ", null, "Chi cục Hà Nội"));

        assertThat(service.listDonViBanHanh()).containsExactly("Cục Dự trữ Nhà nước", "Chi cục Hà Nội");
        ArgumentCaptor<java.util.Collection<String>> types = ArgumentCaptor.forClass(java.util.Collection.class);
        verify(attrRepository).findDistinctValues(eq("ISSUING_ORG_NAME"), types.capture());
        assertThat(types.getValue()).containsExactlyInAnyOrder("QDNH", "QDXH");
    }

    @Test
    @DisplayName("danh mục Phân loại khai thêm chứng từ (Tờ trình) ⇒ danh sách đọc cả mã đó, không trùng QDNH")
    void docTypesFromPhanLoaiCatalog() {
        when(apDomainCatalog.entries("VB_PHAN_LOAI_NHAP")).thenReturn(List.of(
                new ApDomainCatalog.Entry("QD", "Quyết định", "QDNH"),
                new ApDomainCatalog.Entry("CV", "Công văn", "QDNH"),
                new ApDomainCatalog.Entry("TTR", "Tờ trình", "TTNH")));
        when(attrRepository.findDistinctValues(eq("ISSUING_ORG_NAME"), anyCollection())).thenReturn(List.of());

        service.listDonViBanHanh();

        ArgumentCaptor<java.util.Collection<String>> types = ArgumentCaptor.forClass(java.util.Collection.class);
        verify(attrRepository).findDistinctValues(eq("ISSUING_ORG_NAME"), types.capture());
        assertThat(types.getValue()).containsExactly("QDNH", "QDXH", "TTNH");
    }
}
