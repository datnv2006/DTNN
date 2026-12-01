package com.fis.configengine.service.impl;

import com.fis.configengine.dto.DocFieldOptionDto;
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
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * X2 (30/10): ô liên kết có nguồn SQL khai ô cha tuỳ chọn ({@code DIRECTION?,PROCESS_INSTANCE_ID?}) — BE kiểm "giá trị thuộc
 * danh sách chọn" phải chạy nguồn với cùng tham số FE gửi: bỏ dấu {@code ?}, lấy ở ô đầu form rồi ở ngữ cảnh lưu, chiều luôn
 * có. Trước đó khoá tra nguyên chữ "DIRECTION?" ⇒ luôn rỗng ⇒ nguồn dùng chung chỉ chạy vế nhập ⇒ BCKQ xuất không lưu được.
 */
class DocFieldLinkSyncOptionalParamsTest {
    private final TestExecConfig exec = new TestExecConfig();

    private DocFieldOptionService options;
    private DocFieldLinkSync sync;

    @BeforeEach
    void setUp() {
        DocFieldKeyRepository keyRepo = mock(DocFieldKeyRepository.class);
        when(keyRepo.findByFieldKeyIn(any())).thenReturn(
                List.of(DocFieldKey.builder().fieldKey("DECISION_NO").linkType("DECISION").sourceKind("SQL").labelVi("Số QĐ").build()));
        DocTypeRepository typeRepo = mock(DocTypeRepository.class);
        when(typeRepo.findByCodeIgnoreCase("RPT")).thenReturn(
                Optional.of(DocType.builder().docTypeId(7L).code("RPT").build()));
        DocTypeFieldRepository fieldRepo = mock(DocTypeFieldRepository.class);
        when(fieldRepo.findByDocTypeId(7L)).thenReturn(List.of(DocTypeField.builder().fieldKey("DECISION_NO")
                .sourceKind("SQL").dependsOn("DIRECTION?,PROCESS_INSTANCE_ID?").status(1).build()));
        options = mock(DocFieldOptionService.class);
        MessageHelper messages = mock(MessageHelper.class);
        when(messages.getMessage(eq("businessMinutes.validation.link.notInOptions"), any(), any()))
                .thenReturn("không có trong danh sách");
        sync = new DocFieldLinkSync(keyRepo, exec, typeRepo, fieldRepo, mock(DocCrossRefRepository.class),
                mock(DocHeaderRepository.class), options, messages);
        exec.set("doc-type-codes", "QDXH");
    }

    @SuppressWarnings("unchecked")
    private Map<String, String> paramsSent() {
        ArgumentCaptor<Map<String, String>> params = ArgumentCaptor.forClass(Map.class);
        verify(options).getOptions(eq("RPT"), eq("DECISION_NO"), isNull(), params.capture());
        return params.getValue();
    }

    @Test
    void exportSaveRunsTheSourceWithTheExportDirection() {
        when(options.getOptions(eq("RPT"), eq("DECISION_NO"), isNull(), anyMap()))
                .thenReturn(List.of(DocFieldOptionDto.builder().value("QD-CC/2026").build()));

        sync.validate("RPT", "EXPORT", Map.of("DECISION_NO", "QD-CC/2026"), null, Map.of("METHOD", "XUAT_BAN"));

        assertThat(paramsSent()).containsEntry("DIRECTION", "EXPORT").doesNotContainKey("DIRECTION?")
                .doesNotContainKey("PROCESS_INSTANCE_ID");
    }

    @Test
    void importSaveSendsImportDirectionWhichTheSharedSourceDefaultsTo() {
        when(options.getOptions(anyString(), anyString(), isNull(), anyMap()))
                .thenReturn(List.of(DocFieldOptionDto.builder().value("QD-GNV/2026").build()));

        sync.validate("RPT", "IMPORT", Map.of("DECISION_NO", "QD-GNV/2026"), null);

        assertThat(paramsSent()).containsExactlyEntriesOf(Map.of("DIRECTION", "IMPORT"));
    }

    @Test
    void optionalParentPrefersTheFormValueOverTheContext() {
        when(options.getOptions(anyString(), anyString(), isNull(), anyMap()))
                .thenReturn(List.of(DocFieldOptionDto.builder().value("QD-1").build()));

        sync.validate("RPT", "EXPORT", Map.of("DECISION_NO", "QD-1", "PROCESS_INSTANCE_ID", "P-9"), null,
                Map.of("PROCESS_INSTANCE_ID", "P-OTHER"));

        assertThat(paramsSent()).containsEntry("PROCESS_INSTANCE_ID", "P-9");
    }

    @Test
    void valueOutsideTheSourceStillFails() {
        when(options.getOptions(anyString(), anyString(), isNull(), anyMap())).thenReturn(List.of());

        Map<String, String> attrs = Map.of("DECISION_NO", "QD-X");
        Map<String, String> context = Map.of();
        assertThatThrownBy(() -> sync.validate("RPT", "EXPORT", attrs, null, context))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void parentParamsStripsTheOptionalMark() {
        DocTypeField field = DocTypeField.builder().dependsOn("CONTRACT_NO, METHOD? ,WAREHOUSE_ID?").build();

        assertThat(DocFieldLinkSync.parentParams(field, Map.of("CONTRACT_NO", "HD-1"), Map.of("METHOD", "M1")))
                .containsExactlyInAnyOrderEntriesOf(Map.of("CONTRACT_NO", "HD-1", "METHOD", "M1"));
    }
}
