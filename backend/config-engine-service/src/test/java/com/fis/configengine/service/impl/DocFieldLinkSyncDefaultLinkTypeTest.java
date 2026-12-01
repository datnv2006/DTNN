package com.fis.configengine.service.impl;

import com.fis.configengine.entity.DocFieldKey;
import com.fis.configengine.entity.DocType;
import com.fis.configengine.entity.DocTypeField;
import com.fis.configengine.repository.DocCrossRefRepository;
import com.fis.configengine.repository.DocFieldKeyRepository;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.repository.DocTypeFieldRepository;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.configengine.service.DocFieldOptionService;
import com.fis.core.helper.MessageHelper;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Vai liên kết của ô vùng đầu: {@code DOC_TYPE_FIELD.LINK_TYPE} (NONE = không liên kết) &gt; {@code DOC_FIELD_KEY.LINK_TYPE}
 * &gt; không liên kết. Không còn vai mặc định trong code; chỉ ghi khi chiều là IMPORT / EXPORT; giá trị sai khuôn bị bỏ.
 */
class DocFieldLinkSyncDefaultLinkTypeTest {

    private static final String DECISION = "DECISION";
    private static final Map<String, String> ATTRS = Map.of("DECISION_NO", "QD-01");

    /** Dựng 1 loại chứng từ {@code T} có ô DECISION_NO với {@code keyLink} (khoá) và {@code typeLink} (loại), tuỳ chọn là cột lưới. */
    private DocFieldLinkSync syncWith(String keyLink, String typeLink, String gridKey) {
        DocFieldKeyRepository keyRepo = mock(DocFieldKeyRepository.class);
        when(keyRepo.findByFieldKeyIn(any())).thenReturn(
                List.of(DocFieldKey.builder().fieldKey("DECISION_NO").linkType(keyLink).build()));
        DocTypeRepository typeRepo = mock(DocTypeRepository.class);
        when(typeRepo.findByCodeIgnoreCase("T")).thenReturn(Optional.of(DocType.builder().docTypeId(1L).code("T").build()));
        DocTypeFieldRepository fieldRepo = mock(DocTypeFieldRepository.class);
        when(fieldRepo.findByDocTypeId(1L)).thenReturn(List.of(DocTypeField.builder().fieldKey("DECISION_NO")
                .linkType(typeLink).gridKey(gridKey).status(1).build()));
        return new DocFieldLinkSync(keyRepo, new TestExecConfig(), typeRepo, fieldRepo, mock(DocCrossRefRepository.class),
                mock(DocHeaderRepository.class), mock(DocFieldOptionService.class), mock(MessageHelper.class));
    }

    private Map<String, String> linked(DocFieldLinkSync sync, String direction) {
        return sync.linkValues("T", direction, ATTRS, DECISION);
    }

    @Test
    void keyRoleAppliesWhenTheDocTypeDeclaresNothing() {
        assertThat(linked(syncWith("DECISION", null, null), "IMPORT")).hasSize(1);
        assertThat(linked(syncWith("DECISION", "  ", null), "EXPORT")).hasSize(1);
    }

    @Test
    void docTypeRoleBeatsTheKeyRole() {
        var sync = syncWith("PLAN", "DECISION", null);
        assertThat(linked(sync, "IMPORT")).hasSize(1);
        assertThat(sync.linkValues("T", "IMPORT", ATTRS, "PLAN")).isEmpty();
    }

    @Test
    void docTypeRoleWorksEvenWhenTheKeyHasNone() {
        assertThat(linked(syncWith(null, "DECISION", null), "EXPORT")).hasSize(1);
    }

    @Test
    void noneOnTheDocTypeTurnsTheLinkOffWhateverTheKeySays() {
        assertThat(linked(syncWith("DECISION", "NONE", null), "EXPORT")).isEmpty();
        assertThat(linked(syncWith("DECISION", "none", null), "IMPORT")).isEmpty();
    }

    @Test
    void noRoleAnywhereMeansNoLinkAndThereIsNoCodeDefault() {
        assertThat(linked(syncWith(null, null, null), "IMPORT")).isEmpty();
        assertThat(linked(syncWith("", "", null), "EXPORT")).isEmpty();
    }

    @Test
    void invalidDirectionNeverLinks() {
        var sync = syncWith("DECISION", "DECISION", null);
        assertThat(linked(sync, "OTHER")).isEmpty();
        assertThat(linked(sync, null)).isEmpty();
    }

    @Test
    void gridColumnsNeverLink() {
        assertThat(linked(syncWith("DECISION", "DECISION", "GOODS"), "IMPORT")).isEmpty();
    }

    @Test
    void malformedRoleIsIgnoredInsteadOfReachingDocCrossRef() {
        assertThat(linked(syncWith("DECISION", "BAD ROLE;--", null), "IMPORT")).isEmpty();
        assertThat(linked(syncWith("DECISION", "X".repeat(31), null), "IMPORT")).isEmpty();
        assertThat(linked(syncWith("BAD ROLE", null, null), "IMPORT")).isEmpty();
    }

    @Test
    void effectiveLinkTypeUnitRules() {
        var key = DocFieldKey.builder().fieldKey("K").linkType("DECISION").build();
        assertThat(DocFieldLinkSync.effectiveLinkType(DocTypeField.builder().build(), key)).isEqualTo("DECISION");
        assertThat(DocFieldLinkSync.effectiveLinkType(DocTypeField.builder().linkType(" ORDER ").build(), key)).isEqualTo("ORDER");
        assertThat(DocFieldLinkSync.effectiveLinkType(DocTypeField.builder().linkType("NONE").build(), key)).isNull();
        assertThat(DocFieldLinkSync.effectiveLinkType(DocTypeField.builder().build(), null)).isNull();
        assertThat(DocFieldLinkSync.effectiveLinkType(null, key)).isNull();
    }
}
