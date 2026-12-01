package com.fis.category.service.impl;

import com.fis.category.entity.DocFieldKey;
import com.fis.category.entity.DocTypeListCol;
import com.fis.category.entity.DocTypeSection;
import com.fis.category.model.mapper.DocTypeListColMapper;
import com.fis.category.model.mapper.DocTypeSectionMapper;
import com.fis.category.repository.DocFieldKeyRepository;
import com.fis.category.repository.DocTypeListColRepository;
import com.fis.category.repository.DocTypeSectionRepository;
import com.fis.core.helper.MessageHelper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Cấu hình mặc định của chứng từ MỚI (cau-hinh-chung-tu.md §4, §4.9): 1 khối {@code BASIS} + 4 cột danh sách.
 * Không bao giờ ghi đè chứng từ đã có khối/cột.
 */
@ExtendWith(MockitoExtension.class)
class DocTypeDefaultConfigSeedTest {

    @Mock
    private DocTypeSectionRepository sectionRepository;

    @Mock
    private DocTypeSectionMapper sectionMapper;

    @Mock
    private DocTypeListColRepository listColRepository;

    @Mock
    private DocTypeListColMapper listColMapper;

    @Mock
    private DocFieldKeyRepository docFieldKeyRepository;

    @Mock
    private MessageHelper messageHelper;

    @Captor
    private ArgumentCaptor<List<DocTypeSection>> sectionRows;

    @Captor
    private ArgumentCaptor<List<DocTypeListCol>> listColRows;

    private DocFieldKey key(String fieldKey) {
        return DocFieldKey.builder().fieldKey(fieldKey).labelVi(fieldKey).build();
    }

    @Test
    void seedDefault_newDocType_createsOnlyTheBasisFieldSection() {
        DocTypeSectionSync sync = new DocTypeSectionSync(sectionRepository, sectionMapper, messageHelper);
        when(sectionRepository.findByDocTypeIdOrderBySortOrderAsc(7L)).thenReturn(List.of());

        sync.seedDefault(7L);

        verify(sectionRepository).saveAll(sectionRows.capture());
        assertThat(sectionRows.getValue()).hasSize(1);
        DocTypeSection basis = sectionRows.getValue().get(0);
        assertThat(basis.getSectionCode()).isEqualTo("BASIS");
        assertThat(basis.getName()).isEqualTo("Căn cứ và đối tượng nhập");
        assertThat(basis.getKind()).isEqualTo("FIELDS");
        assertThat(basis.getColCount()).isEqualTo(2);
        assertThat(basis.getCollapsible()).isZero();
        assertThat(basis.getSortOrder()).isEqualTo(1);
    }

    @Test
    void seedDefault_docTypeAlreadyHasSections_leavesThemAlone() {
        DocTypeSectionSync sync = new DocTypeSectionSync(sectionRepository, sectionMapper, messageHelper);
        when(sectionRepository.findByDocTypeIdOrderBySortOrderAsc(7L))
                .thenReturn(List.of(DocTypeSection.builder().sectionCode("S01").build()));

        sync.seedDefault(7L);

        verify(sectionRepository, never()).deleteByDocTypeId(any());
        verify(sectionRepository, never()).saveAll(anyList());
    }

    @Test
    void seedDefaults_createsTheFourColumnsOfTheDocumentTable() {
        DocTypeListColSync sync =
                new DocTypeListColSync(listColRepository, listColMapper, docFieldKeyRepository, messageHelper);
        when(listColRepository.findByDocTypeIdOrderBySortOrderAsc(7L)).thenReturn(List.of());
        for (String k : List.of("DOC_NO", "DOC_DATE", "APPROVAL_STATUS", "UPDATED_AT")) {
            when(docFieldKeyRepository.findByFieldKey(k)).thenReturn(Optional.of(key(k)));
        }

        sync.seedDefaults(7L);

        verify(listColRepository).saveAll(listColRows.capture());
        List<DocTypeListCol> rows = listColRows.getValue();
        assertThat(rows).extracting(DocTypeListCol::getFieldKey)
                .containsExactly("DOC_NO", "DOC_DATE", "APPROVAL_STATUS", "UPDATED_AT");

        DocTypeListCol docNo = rows.get(0);
        assertThat(docNo.getLabel()).isEqualTo("Số chứng từ");
        assertThat(docNo.getInAdvFilter()).isEqualTo(1);
        assertThat(docNo.getFilterOp()).isEqualTo("LIKE");
        assertThat(docNo.getIsDefault()).isEqualTo(1);
        assertThat(docNo.getWidthPx()).isEqualTo(150);
        assertThat(docNo.getClickAction()).isEqualTo("DOC_DETAIL");

        assertThat(rows.get(1).getFilterOp()).isEqualTo("BETWEEN");
        assertThat(rows.get(1).getWidthPx()).isEqualTo(120);
        assertThat(rows.get(2).getFilterOp()).isEqualTo("EQ");

        DocTypeListCol updatedAt = rows.get(3);
        assertThat(updatedAt.getInAdvFilter()).isZero();
        assertThat(updatedAt.getFilterOp()).isNull();
        assertThat(updatedAt.getIsDefault()).isZero();
        assertThat(updatedAt.getWidthPx()).isEqualTo(130);
    }

    @Test
    void seedDefaults_skipsKeysMissingFromTheDictionaryInsteadOfFailing() {
        DocTypeListColSync sync =
                new DocTypeListColSync(listColRepository, listColMapper, docFieldKeyRepository, messageHelper);
        when(listColRepository.findByDocTypeIdOrderBySortOrderAsc(7L)).thenReturn(List.of());
        when(docFieldKeyRepository.findByFieldKey("DOC_NO")).thenReturn(Optional.of(key("DOC_NO")));
        when(docFieldKeyRepository.findByFieldKey("DOC_DATE")).thenReturn(Optional.empty());
        when(docFieldKeyRepository.findByFieldKey("APPROVAL_STATUS")).thenReturn(Optional.empty());
        when(docFieldKeyRepository.findByFieldKey("UPDATED_AT")).thenReturn(Optional.empty());

        sync.seedDefaults(7L);

        verify(listColRepository).saveAll(listColRows.capture());
        assertThat(listColRows.getValue()).extracting(DocTypeListCol::getFieldKey).containsExactly("DOC_NO");
    }

    @Test
    void seedDefaults_docTypeAlreadyHasColumns_leavesThemAlone() {
        DocTypeListColSync sync =
                new DocTypeListColSync(listColRepository, listColMapper, docFieldKeyRepository, messageHelper);
        when(listColRepository.findByDocTypeIdOrderBySortOrderAsc(7L))
                .thenReturn(List.of(DocTypeListCol.builder().fieldKey("DOC_NO").build()));

        sync.seedDefaults(7L);

        verify(listColRepository, never()).deleteByDocTypeId(any());
        verify(listColRepository, never()).saveAll(anyList());
    }
}
