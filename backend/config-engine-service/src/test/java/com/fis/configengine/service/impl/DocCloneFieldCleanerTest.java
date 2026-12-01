package com.fis.configengine.service.impl;

import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.entity.DocType;
import com.fis.configengine.entity.DocTypeField;
import com.fis.configengine.repository.DocTypeFieldRepository;
import com.fis.configengine.repository.DocTypeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Nhân bản: chỉ trường CLEAR_ON_CLONE=1 (còn hiệu lực) bị xoá trắng, cả trường đầu form lẫn cột lưới. */
class DocCloneFieldCleanerTest {

    private DocTypeFieldRepository fieldRepo;
    private DocCloneFieldCleaner cleaner;

    @BeforeEach
    void setUp() {
        DocTypeRepository docTypeRepo = mock(DocTypeRepository.class);
        fieldRepo = mock(DocTypeFieldRepository.class);
        when(docTypeRepo.findByCodeIgnoreCase("LNK")).thenReturn(Optional.of(DocType.builder().docTypeId(7L).build()));
        cleaner = new DocCloneFieldCleaner(docTypeRepo, fieldRepo);
    }

    private static DocTypeField field(String key, String grid, Integer clearOnClone, Integer status) {
        return DocTypeField.builder().fieldKey(key).gridKey(grid).clearOnClone(clearOnClone).status(status).build();
    }

    private static DocHeaderDto copy() {
        DocHeaderDto dto = new DocHeaderDto();
        dto.setAttrs(new LinkedHashMap<>(Map.of("DECISION_NO", "QD-01", "ABSTRACT", "Trích yếu")));
        dto.setGridAttrs(new LinkedHashMap<>(Map.of("GOODS", List.of(
                new LinkedHashMap<>(Map.of("LOT_NO", "L1", "QTY", "5")),
                new LinkedHashMap<>(Map.of("LOT_NO", "L2", "QTY", "7"))))));
        return dto;
    }

    @Test
    void clearsFlaggedHeaderFieldAndGridColumnOnly() {
        when(fieldRepo.findByDocTypeId(7L)).thenReturn(List.of(
                field("DECISION_NO", null, 1, 1), field("ABSTRACT", null, 0, 1),
                field("LOT_NO", "GOODS", 1, 1), field("QTY", "GOODS", null, 1)));
        DocHeaderDto dto = copy();

        cleaner.clear("LNK", dto);

        assertThat(dto.getAttrs()).containsEntry("DECISION_NO", "").containsEntry("ABSTRACT", "Trích yếu");
        assertThat(dto.getGridAttrs().get("GOODS")).extracting(r -> r.get("LOT_NO")).containsExactly("", "");
        assertThat(dto.getGridAttrs().get("GOODS")).extracting(r -> r.get("QTY")).containsExactly("5", "7");
    }

    @Test
    void inactiveFieldIsIgnored() {
        when(fieldRepo.findByDocTypeId(7L)).thenReturn(List.of(field("DECISION_NO", null, 1, 0)));
        DocHeaderDto dto = copy();

        cleaner.clear("LNK", dto);

        assertThat(dto.getAttrs()).containsEntry("DECISION_NO", "QD-01");
    }

    @Test
    void unknownDocTypeLeavesCopyUntouched() {
        DocHeaderDto dto = copy();

        cleaner.clear("KHONG_CO", dto);

        assertThat(dto.getAttrs()).containsEntry("DECISION_NO", "QD-01");
    }
}
