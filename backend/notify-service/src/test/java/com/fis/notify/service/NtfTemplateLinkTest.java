package com.fis.notify.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.common.freemarker.TemplateRenderException;
import com.fis.core.helper.MessageHelper;
import com.fis.integration.template.TemplateService;
import com.fis.notify.dto.NtfTemplateDto;
import com.fis.notify.entity.NtfTemplate;
import com.fis.notify.model.mapper.NtfTemplateMapper;
import com.fis.notify.model.request.TemplatePreviewRequest;
import com.fis.notify.model.response.TemplatePreviewResponse;
import com.fis.notify.repository.jpa.NtfTemplateRepository;
import com.fis.notify.service.impl.NtfTemplateServiceImpl;

/**
 * {@code update} chép TỪNG field (không map cả entity) ⇒ thêm cột mà quên dòng {@code setLinkTemplate} là sửa template
 * im lặng mất link, API vẫn 200. Màn xem trước phải trả link giống engine gửi, và link vỡ không được làm hỏng
 * phần xem trước tiêu đề/nội dung.
 */
class NtfTemplateLinkTest {

    private final NtfTemplateMapper mapper = mock(NtfTemplateMapper.class);
    private final TemplateService templateService = mock(TemplateService.class);
    private final NtfTemplateRepository repo = mock(NtfTemplateRepository.class);
    private NtfTemplateServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new NtfTemplateServiceImpl(mapper, mock(MessageHelper.class), templateService,
                mock(NotifyTemplateResolver.class), new NotifyLinkResolver(templateService, new NotifyLinkPolicy()),
                new ObjectMapper());
        ReflectionTestUtils.setField(service, "repo", repo);
        when(templateService.renderStrict(anyString(), anyMap())).thenReturn("tieu de");
        when(templateService.renderHtmlStrict(anyString(), anyMap())).thenReturn("noi dung");
    }

    @Test
    @DisplayName("update lưu linkTemplate")
    void update_luu_link_template() {
        NtfTemplate e = new NtfTemplate();
        e.setId(10L);
        when(repo.findById(10L)).thenReturn(Optional.of(e));
        when(repo.findIdByBusinessKey(any(), any(), any(), any(), any())).thenReturn(Optional.empty());
        when(repo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        NtfTemplateDto dto = NtfTemplateDto.builder().orgUnitCode("DEFAULT").moduleCode("REPORT").channelCode("WEB")
                .eventCode("REPORT_SIGN_REQUEST").bodyTemplate("x").contentType("HTML")
                .linkTemplate("/report/viewer/${reportConfigCode}").build();
        service.update(10L, dto);

        ArgumentCaptor<NtfTemplate> saved = ArgumentCaptor.forClass(NtfTemplate.class);
        verify(repo).save(saved.capture());
        assertThat(saved.getValue().getLinkTemplate()).isEqualTo("/report/viewer/${reportConfigCode}");
    }

    @Test
    @DisplayName("preview: link hợp lệ -> renderedLink, không lỗi")
    void preview_link_hop_le() {
        when(templateService.renderStrict(eq("/r/${id}"), anyMap())).thenReturn("/r/5");

        TemplatePreviewResponse r = service.preview(previewRequest("/r/${id}", "WEB"));

        assertThat(r.getRenderedLink()).isEqualTo("/r/5");
        assertThat(r.getLinkError()).isNull();
        assertThat(r.getTitle()).isEqualTo("tieu de");
    }

    @Test
    @DisplayName("preview: link sai luật kênh -> linkError, tiêu đề/nội dung vẫn hiện")
    void preview_link_sai_luat() {
        when(templateService.renderStrict(eq("https://x"), anyMap())).thenReturn("https://x");

        TemplatePreviewResponse r = service.preview(previewRequest("https://x", "WEB"));

        assertThat(r.getRenderedLink()).isEqualTo("https://x");
        assertThat(r.getLinkError()).contains("WEB");
        assertThat(r.getBody()).isEqualTo("noi dung");
        assertThat(r.getError()).isNull();
    }

    @Test
    @DisplayName("preview: template link vỡ -> linkError, KHÔNG thành lỗi cả xem trước")
    void preview_link_template_vo() {
        when(templateService.renderStrict(eq("/r/${thieu}"), anyMap()))
                .thenThrow(new TemplateRenderException("thieu is undefined", null));

        TemplatePreviewResponse r = service.preview(previewRequest("/r/${thieu}", "WEB"));

        assertThat(r.getLinkError()).contains("thieu");
        assertThat(r.getError()).isNull();
        assertThat(r.getTitle()).isEqualTo("tieu de");
    }

    private static TemplatePreviewRequest previewRequest(String linkTemplate, String channel) {
        TemplatePreviewRequest req = new TemplatePreviewRequest();
        req.setTitleTemplate("Tieu de");
        req.setBodyTemplate("Noi dung");
        req.setContentType("HTML");
        req.setLinkTemplate(linkTemplate);
        req.setChannelCode(channel);
        req.setVariables(Map.of("id", "5"));
        return req;
    }
}
