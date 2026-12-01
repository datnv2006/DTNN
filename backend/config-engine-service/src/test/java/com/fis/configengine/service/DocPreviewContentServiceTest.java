package com.fis.configengine.service;

import com.fis.configengine.dto.*;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.model.request.DocPreviewContentRequest;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.repository.DocSignatureRepository;
import com.fis.configengine.service.impl.DocWorkflowSupport;
import com.fis.configengine.service.validation.DocFieldValidationService;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.*;
import org.mockito.*;

import java.time.LocalDateTime;
import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DocPreviewContentServiceTest {
    @Mock private DocHeaderRepository headers;
    @Mock private DocSignatureRepository signatures;
    @Mock private DocTypePolicyService policy;
    @Mock private DocTypeConfigService configs;
    @Mock private DocConfiguredAccessService access;
    @Mock private DocWorkflowSupport workflow;
    @Mock private DocContentService contents;
    @Mock private DocFieldValidationService validation;
    @Mock private DocTemplateRenderService renderer;
    @Mock private MessageHelper messages;
    @InjectMocks private DocPreviewContentService service;
    private AutoCloseable mocks;
    private DocHeader header;
    private final LocalDateTime revision = LocalDateTime.of(2026, 10, 21, 12, 0);
    private static final String KEY = "CUSTOM_CONTENT";

    @BeforeEach void setUp() {
        mocks = MockitoAnnotations.openMocks(this);
        header = DocHeader.builder().docHeaderId(7L).docTypeCode("CUSTOM").direction("IMPORT")
                .approvalStatus("DuThao").status(1).updatedAt(revision).note("Giữ nguyên").build();
        when(headers.findActiveById(7L)).thenReturn(Optional.of(header));
        when(headers.findByIdForUpdate(7L)).thenReturn(Optional.of(header));
        when(messages.getMessage(anyString())).thenAnswer(call -> call.getArgument(0));
        when(policy.previewFields("CUSTOM")).thenReturn(List.of(KEY));
        when(contents.contentKeys(List.of(KEY))).thenReturn(Set.of(KEY));
        when(contents.getContents(7L)).thenReturn(Map.of(KEY, "<p>Nội dung mới</p>"));
        var field = new DocTypeFieldConfigDto(); field.setFieldKey(KEY);
        var config = new DocTypeConfigDto(); config.setCode("CUSTOM"); config.setFields(List.of(field));
        config.setLabelByFieldKey(Map.of(KEY, "Nội dung"));
        when(configs.fetch("CUSTOM")).thenReturn(config);
        when(workflow.getAttrs(header)).thenReturn(Map.of());
        when(workflow.getGridAttrs(7L)).thenReturn(Map.of());
    }
    @AfterEach void close() throws Exception { mocks.close(); }
    private DocPreviewContentRequest request() { return new DocPreviewContentRequest(service.get(7L).revision(), Map.of(KEY, "<p>Nội dung mới</p>")); }

    @Test void draftSavesOnlyConfiguredContentAndLeavesApprovalAndOtherHeaderFieldsIntact() {
        var payload = request();
        var result = service.save(7L, payload);
        verify(contents).upsertContents(7L, payload.contents());
        verify(validation).validate(any(), argThat(dto -> "<p>Nội dung mới</p>".equals(dto.getAttrs().get(KEY))));
        verify(headers).save(header);
        verifyNoInteractions(renderer);
        assertThat(header.getApprovalStatus()).isEqualTo("DuThao");
        assertThat(header.getNote()).isEqualTo("Giữ nguyên");
        assertThat(result.fields()).extracting(DocPreviewContentDto.Field::html).containsExactly("<p>Nội dung mới</p>");
        assertThat(result.revision()).hasSize(64);
        assertThat(header.getUpdatedAt()).isAfter(revision);
    }

    @Test void unsignedPendingContentRefreshesTheApprovalPdfWithoutChangingTheWorkflowState() {
        header.setApprovalStatus("ChoDuyet");
        when(renderer.currentFileKey(7L, "GENERATED_DOCUMENT")).thenReturn("new-preview.pdf");
        service.save(7L, request());
        verify(renderer).refreshPendingPreview(7L);
        assertThat(header.getCurrentFileKey()).isEqualTo("new-preview.pdf");
        assertThat(header.getApprovalStatus()).isEqualTo("ChoDuyet");
    }

    @Test void approvedContentIsReadOnlyEvenWhenCallingTheApiDirectly() {
        header.setApprovalStatus("DaDuyet");
        assertThat(service.get(7L).editable()).isFalse();
        var payload = request();
        assertThatThrownBy(() -> service.save(7L, payload)).isInstanceOf(ValidationException.class)
                .hasMessage("businessMinutes.preview.approved");
        verify(contents, never()).upsertContents(anyLong(), anyMap());
    }

    @Test void signedPendingContentCanBeEditedAndTheRendererArchivesThePreviousPdf() {
        header.setApprovalStatus("ChoDuyet");
        when(renderer.currentFileKey(7L, "GENERATED_DOCUMENT")).thenReturn("edited.pdf");
        assertThat(service.get(7L).editable()).isTrue();
        service.save(7L, request());
        verify(renderer).refreshPendingPreview(7L);
        verifyNoInteractions(signatures);
        assertThat(header.getCurrentFileKey()).isEqualTo("edited.pdf");
        assertThat(header.getApprovalStatus()).isEqualTo("ChoDuyet");
    }

    @Test void cancelledContentCanBeEditedWithoutReopeningTheCancelledRecord() {
        header.setApprovalStatus("DaHuy");
        when(renderer.currentFileKey(7L, "GENERATED_DOCUMENT")).thenReturn("cancelled-edited.pdf");
        assertThat(service.get(7L).editable()).isTrue();
        service.save(7L, request());
        verify(renderer).refreshPendingPreview(7L);
        assertThat(header.getCurrentFileKey()).isEqualTo("cancelled-edited.pdf");
        assertThat(header.getApprovalStatus()).isEqualTo("DaHuy");
    }

    @Test void rejectsUnconfiguredFieldsAndAStaleRevisionWithoutSaving() {
        var unconfigured = new DocPreviewContentRequest("unused", Map.of("APPROVAL_STATUS", "DaDuyet"));
        assertThatThrownBy(() -> service.save(7L, unconfigured))
                .isInstanceOf(ValidationException.class).hasMessage("businessMinutes.preview.invalidFields");
        var stale = new DocPreviewContentRequest("stale", request().contents());
        assertThatThrownBy(() -> service.save(7L, stale))
                .isInstanceOf(ValidationException.class).hasMessage("businessMinutes.preview.stale");
        verify(contents, never()).upsertContents(anyLong(), anyMap());
    }

    @Test void revisionSurvivesDatabaseTimestampTruncationButDetectsContentChangesWithinOneSecond() {
        var stored = new HashMap<>(Map.of(KEY, "<p>Cũ</p>"));
        when(contents.getContents(7L)).thenAnswer(call -> Map.copyOf(stored));
        doAnswer(call -> { stored.putAll(call.getArgument(1)); return null; })
                .when(contents).upsertContents(eq(7L), anyMap());
        header.setUpdatedAt(revision.withNano(123456789));
        String old = service.get(7L).revision();
        header.setUpdatedAt(revision); // Oracle DATE / API formatting retains only whole seconds.
        assertThat(service.get(7L).revision()).isEqualTo(old);
        service.save(7L, new DocPreviewContentRequest(old, Map.of(KEY, "<p>Mới</p>")));
        header.setUpdatedAt(revision); // Two writers can observe the same database timestamp second.
        String current = service.get(7L).revision();
        assertThat(current).isNotEqualTo(old);
        var overwrite = new DocPreviewContentRequest(old, Map.of(KEY, "<p>Ghi đè</p>"));
        assertThatThrownBy(() -> service.save(7L, overwrite))
                .isInstanceOf(ValidationException.class).hasMessage("businessMinutes.preview.stale");
        assertThat(stored).containsEntry(KEY, "<p>Mới</p>");
        service.save(7L, new DocPreviewContentRequest(current, Map.of(KEY, "<p>Lần tiếp</p>")));
        assertThat(stored).containsEntry(KEY, "<p>Lần tiếp</p>");
    }

    @Test void writeScopeIsCheckedBeforeTheContentWrite() {
        doThrow(new ValidationException("denied")).when(access).requireRecord(eq("CUSTOM"), anyMap(), anyMap(), eq(true));
        assertThatThrownBy(() -> service.save(7L, request())).hasMessage("denied");
        verify(contents, never()).upsertContents(anyLong(), anyMap());
    }
}
