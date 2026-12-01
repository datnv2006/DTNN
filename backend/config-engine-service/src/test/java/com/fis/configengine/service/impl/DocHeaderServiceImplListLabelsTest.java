package com.fis.configengine.service.impl;

import com.fis.configengine.dto.DocFieldOptionDto;
import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.entity.DocType;
import com.fis.configengine.entity.DocTypeField;
import com.fis.configengine.entity.DocTypeListCol;
import com.fis.configengine.repository.DocFieldKeyRepository;
import com.fis.configengine.repository.DocTypeFieldRepository;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.configengine.service.DocFieldOptionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * Checklist xuất hàng 1.2: danh sách hiện TÊN cho cột ô chọn (Điểm kho · Nhà kho…) thay vì ID — {@code attrLabels} chỉ gắn khi
 * tra được tên khác giá trị gốc, chỉ cho cột danh sách đang hiện.
 */
@ExtendWith(MockitoExtension.class)
class DocHeaderServiceImplListLabelsTest {

    @Mock private DocTypeRepository docTypeRepository;
    @Mock private DocTypeFieldRepository docTypeFieldRepository;
    @Mock private DocFieldKeyRepository docFieldKeyRepository;
    @Mock private DocFieldOptionService docFieldOptionService;

    private DocOptionLabelResolver.Session session;

    @BeforeEach
    void setUp() {
        when(docTypeRepository.findByCodeIgnoreCase("LXK"))
                .thenReturn(Optional.of(DocType.builder().docTypeId(9L).code("LXK").build()));
        when(docTypeFieldRepository.findByDocTypeId(9L)).thenReturn(List.of(
                DocTypeField.builder().docTypeId(9L).fieldKey("WAREHOUSE_ID").widget("SELECT").sourceKind("SQL").sourceRef("S").status(1).build(),
                DocTypeField.builder().docTypeId(9L).fieldKey("DOC_NO").widget("LABEL").status(1).build()));
        lenient().when(docFieldOptionService.getOptionsForLabel(any(), any(), eq("WAREHOUSE_ID"), any()))
                .thenReturn(List.of(DocFieldOptionDto.builder().value("5").label("Điểm kho Hà Đông").build()));
        session = new DocOptionLabelResolver(docTypeRepository, docTypeFieldRepository, docFieldKeyRepository, docFieldOptionService)
                .open("LXK");
    }

    private static DocTypeListCol col(String key, Integer isDefault) {
        DocTypeListCol c = new DocTypeListCol();
        c.setFieldKey(key);
        c.setIsDefault(isDefault);
        return c;
    }

    private static DocHeaderDto row(Map<String, String> attrs) {
        DocHeaderDto dto = new DocHeaderDto();
        dto.setAttrs(new HashMap<>(attrs));
        return dto;
    }

    @Test
    void ganTenChoCotOChon_khongGanChoCotGiuNguyenGiaTri() {
        DocHeaderDto lxk = row(Map.of("WAREHOUSE_ID", "5", "DOC_NO", "LXK-01"));

        DocHeaderExportService.applyListLabels(session, List.of(col("DOC_NO", 1), col("WAREHOUSE_ID", null)), List.of(lxk));

        assertThat(lxk.getAttrLabels()).containsExactly(Map.entry("WAREHOUSE_ID", "Điểm kho Hà Đông"));
        assertThat(lxk.getAttrs()).containsEntry("WAREHOUSE_ID", "5");
    }

    @Test
    void cotDangAn_dongChuaCoGiaTri_maKhongTraDuoc_khongGanTen() {
        DocHeaderDto hidden = row(Map.of("WAREHOUSE_ID", "5"));
        DocHeaderDto empty = row(Map.of());
        DocHeaderDto unknown = row(Map.of("WAREHOUSE_ID", "999"));

        DocHeaderExportService.applyListLabels(session, List.of(col("WAREHOUSE_ID", 0)), List.of(hidden));
        DocHeaderExportService.applyListLabels(session, List.of(col("WAREHOUSE_ID", 1)), List.of(empty, unknown));

        assertThat(hidden.getAttrLabels()).isEmpty();
        assertThat(empty.getAttrLabels()).isEmpty();
        assertThat(unknown.getAttrLabels()).isEmpty();
    }
}
