package com.fis.configengine.service.impl;

import com.fis.configengine.entity.DocFieldKey;
import com.fis.configengine.entity.DocTypeListCol;
import com.fis.configengine.model.request.DocFieldFilter;
import com.fis.configengine.model.request.DocHeaderFilterRequest;
import com.fis.configengine.repository.DocFieldKeyRepository;
import com.fis.configengine.repository.DocTypeListColRepository;
import com.fis.configengine.repository.WarehouseRepository;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@code DOC_TYPE_LIST_COL.VISIBLE_WHEN / FILTER_WHEN} (30/10): một mã chứng từ dùng chung nhập/xuất (Báo cáo kết quả) có ô tìm
 * nhanh / lọc nâng cao khác nhau theo chiều — md nhập không có Số lệnh xuất kho và không có ô Số báo cáo riêng.
 */
class DocListSearchResolverVisibleWhenTest {

    private DocTypeListColRepository listCols;
    private WarehouseRepository warehouses;
    private DocListSearchResolver resolver;

    @BeforeEach
    void setUp() {
        listCols = mock(DocTypeListColRepository.class);
        warehouses = mock(WarehouseRepository.class);
        DocFieldKeyRepository keys = mock(DocFieldKeyRepository.class);
        when(keys.findByFieldKeyIn(any())).thenReturn(List.<DocFieldKey>of());
        resolver = new DocListSearchResolver(listCols, keys, warehouses, mock(MessageHelper.class),
                mock(com.fis.configengine.service.DocTypePolicyService.class));
        when(listCols.findActiveByDocTypeCode("BCKQ")).thenReturn(List.of(
                DocTypeListCol.builder().fieldKey("DOC_NO").inQuickSearch(1).inAdvFilter(1).filterOp("LIKE")
                        .filterWhen("DIRECTION='EXPORT'").build(),
                DocTypeListCol.builder().fieldKey("WAREHOUSE_ID").inQuickSearch(1).inAdvFilter(0)
                        .visibleWhen("DIRECTION='EXPORT'").build(),
                DocTypeListCol.builder().fieldKey("DECISION_NO").inQuickSearch(1).inAdvFilter(1).filterOp("LIKE").build()));
    }

    private static DocHeaderFilterRequest filter(String direction, String keyword, String advKey) {
        DocHeaderFilterRequest filter = new DocHeaderFilterRequest();
        filter.setDocTypeCode("BCKQ");
        filter.setDirection(direction);
        filter.setKeyword(keyword);
        if (advKey != null) {
            DocFieldFilter f = new DocFieldFilter();
            f.setFieldKey(advKey);
            f.setValue("BCKQ/01");
            filter.setFieldFilters(List.of(f));
        }
        return filter;
    }

    @Test
    void visibleWhenDropsTheWholeRowOutsideItsDirection() {
        var cols = listCols.findActiveByDocTypeCode("BCKQ");
        assertThat(DocListSearchResolver.visibleCols(cols, DocListSearchResolver.listContext("import", null, null)))
                .extracting(DocTypeListCol::getFieldKey).containsExactly("DOC_NO", "DECISION_NO");
        assertThat(DocListSearchResolver.visibleCols(cols, DocListSearchResolver.listContext("EXPORT", null, null)))
                .extracting(DocTypeListCol::getFieldKey).containsExactly("DOC_NO", "WAREHOUSE_ID", "DECISION_NO");
    }

    @Test
    void hiddenQuickSearchColumnIsNotSearchedOnImport() {
        resolver.resolve(filter("IMPORT", "Kho A", null));
        verify(warehouses, never()).findActiveIdsByNameContaining(any());

        resolver.resolve(filter("EXPORT", "Kho A", null));
        verify(warehouses).findActiveIdsByNameContaining("Kho A");
    }

    @Test
    void filterWhenKeepsTheColumnButRejectsItsAdvancedFilterOnImport() {
        var importDocNo = filter("IMPORT", null, "DOC_NO");
        assertThatThrownBy(() -> resolver.resolve(importDocNo)).isInstanceOf(ValidationException.class);
        assertThat(resolver.resolve(filter("EXPORT", null, "DOC_NO"))).isNotNull();
        assertThat(resolver.resolve(filter("IMPORT", null, "DECISION_NO"))).isNotNull();
    }
}
