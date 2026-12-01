package com.fis.notify.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.business.common.model.request.NotifyRequest;
import com.fis.common.freemarker.TemplateRenderException;
import com.fis.integration.template.TemplateService;
import com.fis.notify.config.properties.NotifyProperties;
import com.fis.notify.document.NotifySendLog;
import com.fis.notify.entity.NtfTemplate;
import com.fis.notify.model.enums.NotifySendStatus;
import com.fis.notify.repository.mongo.NotifySendLogRepository;
import com.fis.notify.sender.NotifySender;
import com.fis.notify.sender.NotifySenderRegistry;
import com.fis.notify.sender.SendContext;
import com.fis.notify.sender.SendOutcome;
import com.fis.notify.service.impl.NotifySendServiceImpl;

/**
 * Đường dẫn mở màn theo kênh: {@code links[kênh]} thắng template, template render theo biến, link sai
 * luật bị bỏ — và <b>link hỏng KHÔNG bao giờ làm hỏng việc gửi</b> (link là phụ, nội dung là chính).
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class NotifySendServiceLinkTest {

    private static final String EVENT = "DOC_SIGN_REQUEST";
    private static final String ORG = "DEFAULT";
    private static final String MODULE = "IMPORT";
    private static final String LINK_TPL = "/document-dynamic/${direction}/${docHeaderId}";

    @Mock
    private NotifyTemplateResolver resolver;
    @Mock
    private NotifySenderRegistry senderRegistry;
    @Mock
    private TemplateService templateService;
    @Mock
    private NotifySendLogRepository sendLogRepository;
    @Mock
    private NotifySender webSender;

    private final List<NotifySendLog> saved = new ArrayList<>();
    private NotifySendServiceImpl service;

    @BeforeEach
    void setUp() {
        NotifyProperties properties = new NotifyProperties();
        service = new NotifySendServiceImpl(resolver, senderRegistry, templateService, sendLogRepository,
                properties, new NotifyLinkResolver(templateService, new NotifyLinkPolicy()));
        when(resolver.orgUnitOf(anyMap(), any())).thenReturn(ORG);
        when(resolver.moduleOf(anyMap())).thenReturn(MODULE);
        when(senderRegistry.find(anyString())).thenReturn(Optional.of(webSender));
        when(webSender.send(any())).thenReturn(SendOutcome.sent());
        when(templateService.renderStrict(anyString(), anyMap())).thenReturn("tieu de");
        when(templateService.renderHtmlStrict(anyString(), anyMap())).thenReturn("noi dung");
        doAnswer(inv -> {
            Iterable<NotifySendLog> arg = inv.getArgument(0);
            arg.forEach(saved::add);
            return new ArrayList<>();
        }).when(sendLogRepository).saveAll(any());
    }

    @Test
    @DisplayName("Template có LINK_TEMPLATE -> link render được lưu Mongo VÀ đưa vào SendContext")
    void link_tu_template() {
        when(resolver.resolveAll(ORG, MODULE, EVENT)).thenReturn(List.of(template("WEB", LINK_TPL)));
        when(templateService.renderStrict(eq(LINK_TPL), anyMap())).thenReturn("/document-dynamic/import/12");

        service.process(request(null));

        assertThat(saved).singleElement()
                .satisfies(l -> assertThat(l.getLink()).isEqualTo("/document-dynamic/import/12"));
        ArgumentCaptor<SendContext> ctx = ArgumentCaptor.forClass(SendContext.class);
        verify(webSender).send(ctx.capture());
        assertThat(ctx.getValue().getLink()).isEqualTo("/document-dynamic/import/12");
    }

    @Test
    @DisplayName("links[WEB] trong request THẮNG template")
    void request_thang_template() {
        when(resolver.resolveAll(ORG, MODULE, EVENT)).thenReturn(List.of(template("WEB", LINK_TPL)));

        service.process(request(Map.<String, Object>of("WEB", "/report/viewer/BC1?instanceId=5")));

        assertThat(saved.get(0).getLink()).isEqualTo("/report/viewer/BC1?instanceId=5");
    }

    @Test
    @DisplayName("Link sai luật -> bỏ link nhưng VẪN gửi (SENT)")
    void link_sai_luat_van_gui() {
        when(resolver.resolveAll(ORG, MODULE, EVENT)).thenReturn(List.of(template("WEB", null)));

        service.process(request(Map.<String, Object>of("WEB", "//evil.com")));

        assertThat(saved).singleElement().satisfies(l -> {
            assertThat(l.getStatus()).isEqualTo(NotifySendStatus.SENT.name());
            assertThat(l.getLink()).isNull();
        });
    }

    @Test
    @DisplayName("LINK_TEMPLATE vỡ (thiếu biến) -> vẫn SENT, không RENDER_ERROR, link null")
    void link_template_vo_van_gui() {
        when(resolver.resolveAll(ORG, MODULE, EVENT)).thenReturn(List.of(template("WEB", LINK_TPL)));
        when(templateService.renderStrict(eq(LINK_TPL), anyMap()))
                .thenThrow(new TemplateRenderException("docHeaderId is undefined", null));

        service.process(request(null));

        assertThat(saved).singleElement().satisfies(l -> {
            assertThat(l.getStatus()).isEqualTo(NotifySendStatus.SENT.name());
            assertThat(l.getLink()).isNull();
        });
    }

    @Test
    @DisplayName("Theo kênh: cả WEB và MOBILE chỉ nhận đường dẫn tương đối; link tuyệt đối của MOBILE bị bỏ")
    void moi_kenh_mot_link() {
        when(resolver.resolveAll(ORG, MODULE, EVENT))
                .thenReturn(List.of(template("WEB", null), template("MOBILE", null)));

        NotifyRequest r = request(Map.<String, Object>of("WEB", "/document-dynamic/import/12", "MOBILE", "/doc/12"));
        r.setChannelCodes(List.of("WEB", "MOBILE"));
        service.process(r);

        assertThat(saved).extracting(NotifySendLog::getChannelCode, NotifySendLog::getLink)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple("WEB", "/document-dynamic/import/12"),
                        org.assertj.core.groups.Tuple.tuple("MOBILE", "/doc/12"));
    }

    @Test
    @DisplayName("Mọi kênh lưu link TƯƠNG ĐỐI — WEB ghép địa chỉ gốc theo từng app lúc đọc, MOBILE theo từng máy")
    void luu_link_tuong_doi() {
        when(resolver.resolveAll(ORG, MODULE, EVENT)).thenReturn(List.of(template("WEB", null)));

        service.process(request(Map.<String, Object>of("WEB", "/report/viewer/A")));

        assertThat(saved.get(0).getLink()).isEqualTo("/report/viewer/A");
        ArgumentCaptor<SendContext> ctx = ArgumentCaptor.forClass(SendContext.class);
        verify(webSender).send(ctx.capture());
        assertThat(ctx.getValue().getLink()).isEqualTo("/report/viewer/A");
    }

    private NotifyRequest request(Map<String, Object> links) {
        NotifyRequest r = new NotifyRequest();
        r.setEventCode(EVENT);
        r.setRecipients(List.of("hanx4"));
        r.setChannelCodes(List.of("WEB"));
        r.setVariables(Map.of("direction", "import", "docHeaderId", "12"));
        r.setExtra(Map.of("orgUnitCode", ORG, "moduleCode", MODULE));
        r.setLinks(links);
        return r;
    }

    private NtfTemplate template(String channel, String linkTemplate) {
        NtfTemplate t = new NtfTemplate();
        t.setId("WEB".equals(channel) ? 1L : 2L);
        t.setOrgUnitCode(ORG);
        t.setModuleCode(MODULE);
        t.setChannelCode(channel);
        t.setEventCode(EVENT);
        t.setTitleTemplate("Tieu de");
        t.setBodyTemplate("Noi dung");
        t.setLinkTemplate(linkTemplate);
        t.setContentType("HTML");
        t.setStatus(1);
        return t;
    }

    @Test
    @DisplayName("Khoá links không phân biệt hoa thường; giá trị không phải chuỗi bị bỏ, KHÔNG làm hỏng gửi")
    void khoa_thuong_va_gia_tri_sai_kieu() {
        when(resolver.resolveAll(ORG, MODULE, EVENT)).thenReturn(List.of(template("WEB", null)));

        service.process(request(Map.<String, Object>of("web", "/report/viewer/A")));
        service.process(request(Map.<String, Object>of("WEB", Map.of("x", 1))));

        assertThat(saved).extracting(NotifySendLog::getLink).containsExactly("/report/viewer/A", null);
        assertThat(saved).allSatisfy(l -> assertThat(l.getStatus()).isEqualTo(NotifySendStatus.SENT.name()));
    }
}
