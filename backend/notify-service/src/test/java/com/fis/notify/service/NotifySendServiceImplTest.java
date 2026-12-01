package com.fis.notify.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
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
 * Canh giữ 5 hành vi của engine gửi mà <b>không nhìn thấy được từ chữ ký hàm</b> và nếu vỡ thì vỡ
 * IM LẶNG:
 *
 * <ol>
 *   <li>Không tìm được template → vẫn ghi log {@code NO_TEMPLATE}, KHÔNG bỏ qua.</li>
 *   <li>Template vỡ → {@code RENDER_ERROR} và <b>không gửi cho ai</b>.</li>
 *   <li>Render đúng MỘT LẦN cho N người nhận.</li>
 *   <li>Một người nhận lỗi không làm mất lượt gửi của người còn lại.</li>
 *   <li>Bộ gửi ném exception cũng không làm mất lượt gửi của người còn lại.</li>
 * </ol>
 *
 * <p>Cả 5 đều là "gửi thiếu / không có vết" — loại lỗi mà bên phát sự kiện tin là đã gửi xong,
 * và cũng là loại không có test thì không ai phát hiện được cho tới khi có người khiếu nại.
 *
 * @since 2026-09-10
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class NotifySendServiceImplTest {

    private static final String EVENT = "IMPORT_APPROVED";
    private static final String ORG = "DEFAULT";
    private static final String MODULE = "IMPORT";

    @Mock
    private NotifyTemplateResolver resolver;
    @Mock
    private NotifySenderRegistry senderRegistry;
    @Mock
    private TemplateService templateService;
    @Mock
    private NotifySendLogRepository sendLogRepository;
    @Mock
    private NotifySender emailSender;

    private final NotifyProperties properties = new NotifyProperties();

    @InjectMocks
    private NotifySendServiceImpl service;

    /** Bản chụp tại thời điểm gọi {@code saveAll} — xem {@link #captureSavedLogs}. */
    private final List<NotifySendLog> saved = new ArrayList<>();

    @BeforeEach
    void setUp() {
        service = new NotifySendServiceImpl(resolver, senderRegistry, templateService,
                sendLogRepository, properties,
                new NotifyLinkResolver(templateService, new NotifyLinkPolicy()));
        when(resolver.orgUnitOf(anyMap(), any())).thenReturn(ORG);
        when(resolver.moduleOf(anyMap())).thenReturn(MODULE);
        captureSavedLogs();
    }

    /**
     * Chụp danh sách NGAY LÚC GỌI, không dùng {@code ArgumentCaptor} trần.
     *
     * <p>Engine dựng list mới mỗi lượt nên hiện không bị, nhưng đã trả giá đúng lỗi này ở chỗ
     * khác: caller gọi {@code saveAll(batch)} rồi {@code batch.clear()}, captor giữ THAM CHIẾU nên
     * lúc assert thấy list rỗng và không có gì chỉ ra nguyên nhân.
     */
    private void captureSavedLogs() {
        doAnswer(inv -> {
            Iterable<NotifySendLog> arg = inv.getArgument(0);
            arg.forEach(saved::add);
            return new ArrayList<>();
        }).when(sendLogRepository).saveAll(any());
    }

    // region 1. Không có template

    @Test
    @DisplayName("Không có template nào -> VẪN ghi log NO_TEMPLATE cho từng người nhận")
    void khong_co_template_van_ghi_log() {
        when(resolver.resolveAll(ORG, MODULE, EVENT)).thenReturn(List.of());

        int written = service.process(request(List.of("a@x.vn", "b@x.vn"), null));

        // Bên phát sự kiện tin là thông báo đã đi. Bỏ qua im lặng thì không có gì phản bác được.
        assertThat(written).isEqualTo(2);
        assertThat(saved).hasSize(2)
                .allSatisfy(l -> assertThat(l.getStatus()).isEqualTo(NotifySendStatus.NO_TEMPLATE.name()));
        assertThat(saved.get(0).getErrorMessage())
                .as("lý do phải đọc được ở màn tra log, không chỉ là mã trạng thái")
                .contains(ORG).contains(MODULE).contains(EVENT);
    }

    @Test
    @DisplayName("Yêu cầu kênh chưa cấu hình -> NO_TEMPLATE cho ĐÚNG kênh đó, kênh còn lại vẫn gửi")
    void kenh_chua_cau_hinh_khong_lam_mat_kenh_con_lai() {
        when(resolver.resolveAll(ORG, MODULE, EVENT)).thenReturn(List.of(template("EMAIL")));
        when(senderRegistry.find("EMAIL")).thenReturn(java.util.Optional.of(emailSender));
        when(templateService.renderStrict(anyString(), anyMap())).thenReturn("noi dung");
        when(templateService.renderHtmlStrict(anyString(), anyMap())).thenReturn("noi dung");
        when(emailSender.send(any())).thenReturn(SendOutcome.sent());

        service.process(request(List.of("a@x.vn"), List.of("EMAIL", "SMS")));

        assertThat(saved).hasSize(2).anySatisfy(l -> {
            assertThat(l.getChannelCode()).isEqualTo("SMS");
            assertThat(l.getStatus()).isEqualTo(NotifySendStatus.NO_TEMPLATE.name());
        }).anySatisfy(l -> {
            assertThat(l.getChannelCode()).isEqualTo("EMAIL");
            assertThat(l.getStatus()).isEqualTo(NotifySendStatus.SENT.name());
        });
    }

    // endregion

    // region 2. Template vỡ

    @Test
    @DisplayName("Template vỡ -> RENDER_ERROR và KHÔNG gọi bộ gửi lần nào")
    void template_vo_thi_khong_gui_cho_ai() {
        when(resolver.resolveAll(ORG, MODULE, EVENT)).thenReturn(List.of(template("EMAIL")));
        when(senderRegistry.find("EMAIL")).thenReturn(java.util.Optional.of(emailSender));
        // Template fixture là CONTENT_TYPE=HTML nên body đi qua renderHtmlStrict — phải stub cả
        // hai, không thì test xanh vì lý do sai.
        when(templateService.renderStrict(anyString(), anyMap()))
                .thenThrow(new TemplateRenderException("You have an unclosed #if", null));
        when(templateService.renderHtmlStrict(anyString(), anyMap()))
                .thenThrow(new TemplateRenderException("You have an unclosed #if", null));

        service.process(request(List.of("a@x.vn", "b@x.vn", "c@x.vn"), List.of("EMAIL")));

        // ĐIỀU QUAN TRỌNG NHẤT của test này: template vỡ mà vẫn gửi là gửi rác kèm ${...} chưa
        // thay cho người nhận THẬT. Render trước-gửi sau là để chặn được ở đây.
        verify(emailSender, never()).send(any());
        assertThat(saved).hasSize(3)
                .allSatisfy(l -> assertThat(l.getStatus()).isEqualTo(NotifySendStatus.RENDER_ERROR.name()));
        assertThat(saved.get(0).getErrorMessage())
                .as("giữ nguyên văn lỗi FreeMarker để người soạn sửa được, không phải mở log service")
                .contains("unclosed #if");
    }

    // endregion

    // region 3. Render một lần

    @Test
    @DisplayName("N người nhận -> render ĐÚNG 1 lần cho mỗi field, không phải N lần")
    void render_mot_lan_cho_moi_nguoi_nhan() {
        when(resolver.resolveAll(ORG, MODULE, EVENT)).thenReturn(List.of(template("EMAIL")));
        when(senderRegistry.find("EMAIL")).thenReturn(java.util.Optional.of(emailSender));
        when(templateService.renderStrict(anyString(), anyMap())).thenReturn("noi dung");
        when(templateService.renderHtmlStrict(anyString(), anyMap())).thenReturn("noi dung");
        when(emailSender.send(any())).thenReturn(SendOutcome.sent());

        service.process(request(List.of("a@x.vn", "b@x.vn", "c@x.vn", "d@x.vn", "e@x.vn"), List.of("EMAIL")));

        // Đúng 1 lượt cho tiêu đề + 1 lượt cho nội dung, KHÔNG phải 5 lượt mỗi thứ. Nội dung
        // giống nhau cho mọi người nhận nên render lại là vô ích; với 500 người nhận thì đó là
        // 1000 lượt parse FreeMarker thay vì 2.
        verify(templateService, times(1)).renderStrict(anyString(), anyMap());
        verify(templateService, times(1)).renderHtmlStrict(anyString(), anyMap());
        verify(emailSender, times(5)).send(any());
        assertThat(saved).hasSize(5);
    }

    // endregion

    // region 3b. Chọn đúng renderer theo CONTENT_TYPE

    @Test
    @DisplayName("CONTENT_TYPE=HTML -> body dùng renderer ESCAPE, tiêu đề thì không")
    void body_html_dung_renderer_escape() {
        when(resolver.resolveAll(ORG, MODULE, EVENT)).thenReturn(List.of(template("EMAIL")));
        when(senderRegistry.find("EMAIL")).thenReturn(java.util.Optional.of(emailSender));
        when(templateService.renderStrict(anyString(), anyMap())).thenReturn("tieu de");
        when(templateService.renderHtmlStrict(anyString(), anyMap())).thenReturn("noi dung");
        when(emailSender.send(any())).thenReturn(SendOutcome.sent());

        service.process(request(List.of("a@x.vn"), List.of("EMAIL")));

        // Biến thông báo đến từ nghiệp vụ VÀ từ body của POST /notification/send. Không escape thì
        // một giá trị chứa <script> vào email dưới dạng HTML sống, và vào renderedBody -> màn hộp
        // thư hiển thị lại.
        verify(templateService).renderHtmlStrict(eq("Noi dung ${docNo}"), anyMap());
        // Tiêu đề thành subject của email, không phải HTML — escape ở đó chỉ làm dấu & hiện ra
        // thành "&amp;" trong subject.
        verify(templateService).renderStrict(eq("Tieu de ${docNo}"), anyMap());
    }

    @Test
    @DisplayName("CONTENT_TYPE=TEXT -> cả tiêu đề và body đều dùng renderer TEXT")
    void body_text_khong_escape() {
        NtfTemplate t = template("SMS");
        t.setContentType("TEXT");
        when(resolver.resolveAll(ORG, MODULE, EVENT)).thenReturn(List.of(t));
        when(senderRegistry.find("SMS")).thenReturn(java.util.Optional.of(emailSender));
        when(templateService.renderStrict(anyString(), anyMap())).thenReturn("noi dung");
        when(emailSender.send(any())).thenReturn(SendOutcome.sent());

        service.process(request(List.of("0912345678"), List.of("SMS")));

        // SMS escape HTML là gửi "&amp;" cho người nhận đọc bằng mắt.
        verify(templateService, times(2)).renderStrict(anyString(), anyMap());
        verify(templateService, never()).renderHtmlStrict(anyString(), anyMap());
    }

    // endregion

    // region 4-5. Một người lỗi không làm mất người còn lại

    @Test
    @DisplayName("Người nhận thứ 2 lỗi -> người 1 và 3 VẪN được gửi, cả 3 đều có log")
    void mot_nguoi_loi_khong_lam_mat_nguoi_con_lai() {
        when(resolver.resolveAll(ORG, MODULE, EVENT)).thenReturn(List.of(template("EMAIL")));
        when(senderRegistry.find("EMAIL")).thenReturn(java.util.Optional.of(emailSender));
        when(templateService.renderStrict(anyString(), anyMap())).thenReturn("noi dung");
        when(templateService.renderHtmlStrict(anyString(), anyMap())).thenReturn("noi dung");
        when(emailSender.send(any())).thenAnswer(inv -> {
            SendContext ctx = inv.getArgument(0);
            return "b@x.vn".equals(ctx.getRecipient())
                    ? SendOutcome.failed("mailbox full") : SendOutcome.sent();
        });

        service.process(request(List.of("a@x.vn", "b@x.vn", "c@x.vn"), List.of("EMAIL")));

        assertThat(saved).hasSize(3);
        assertThat(saved).filteredOn(l -> NotifySendStatus.SENT.name().equals(l.getStatus())).hasSize(2);
        assertThat(saved).filteredOn(l -> NotifySendStatus.FAILED.name().equals(l.getStatus()))
                .singleElement()
                .satisfies(l -> {
                    assertThat(l.getRecipient()).isEqualTo("b@x.vn");
                    assertThat(l.getErrorMessage()).isEqualTo("mailbox full");
                });
    }

    @Test
    @DisplayName("Bộ gửi NÉM exception -> bắt lại thành FAILED, người nhận sau vẫn được gửi")
    void bo_gui_nem_exception_khong_lam_vo_ca_lo() {
        when(resolver.resolveAll(ORG, MODULE, EVENT)).thenReturn(List.of(template("EMAIL")));
        when(senderRegistry.find("EMAIL")).thenReturn(java.util.Optional.of(emailSender));
        when(templateService.renderStrict(anyString(), anyMap())).thenReturn("noi dung");
        when(templateService.renderHtmlStrict(anyString(), anyMap())).thenReturn("noi dung");
        when(emailSender.send(any())).thenAnswer(inv -> {
            SendContext ctx = inv.getArgument(0);
            if ("a@x.vn".equals(ctx.getRecipient())) {
                // Hợp đồng nói bộ gửi KHÔNG được ném (xem javadoc SendOutcome) — nhưng hợp đồng
                // không tự thi hành. Người nhận thứ 2 không được trả giá cho việc đó.
                throw new IllegalStateException("bug trong bộ gửi");
            }
            return SendOutcome.sent();
        });

        service.process(request(List.of("a@x.vn", "b@x.vn"), List.of("EMAIL")));

        assertThat(saved).hasSize(2);
        assertThat(saved).filteredOn(l -> "b@x.vn".equals(l.getRecipient()))
                .singleElement()
                .satisfies(l -> assertThat(l.getStatus()).isEqualTo(NotifySendStatus.SENT.name()));
        assertThat(saved).filteredOn(l -> "a@x.vn".equals(l.getRecipient()))
                .singleElement()
                .satisfies(l -> {
                    assertThat(l.getStatus()).isEqualTo(NotifySendStatus.FAILED.name());
                    assertThat(l.getErrorMessage()).contains("bug trong bộ gửi");
                });
    }

    // endregion

    // region Ghi log không được làm vỡ lượt gửi

    @Test
    @DisplayName("Mongo chết -> KHÔNG ném lên listener (ném lên là Rabbit requeue -> gửi trùng)")
    void mongo_chet_khong_nem_len_listener() {
        when(resolver.resolveAll(ORG, MODULE, EVENT)).thenReturn(List.of(template("EMAIL")));
        when(senderRegistry.find("EMAIL")).thenReturn(java.util.Optional.of(emailSender));
        when(templateService.renderStrict(anyString(), anyMap())).thenReturn("noi dung");
        when(templateService.renderHtmlStrict(anyString(), anyMap())).thenReturn("noi dung");
        when(emailSender.send(any())).thenReturn(SendOutcome.sent());
        doAnswer(inv -> {
            throw new org.springframework.dao.DataAccessResourceFailureException("mongo down");
        }).when(sendLogRepository).saveAll(any());

        // Email ĐÃ gửi xong ở thời điểm ghi log. Ném lên thì Rabbit trả message về queue và lượt
        // sau gửi lại -> người nhận nhận hai lần. Mất một dòng log còn đỡ hơn.
        int written = service.process(request(List.of("a@x.vn"), List.of("EMAIL")));

        assertThat(written).isEqualTo(1);
    }

    // endregion

    // region Đầu vào rác

    @Test
    @DisplayName("Thiếu eventCode hoặc recipients -> bỏ, KHÔNG ghi log (không tra cứu được theo gì)")
    void thieu_dau_vao_thi_bo() {
        NotifyRequest khongCoEvent = request(List.of("a@x.vn"), List.of("EMAIL"));
        khongCoEvent.setEventCode(null);
        assertThat(service.process(khongCoEvent)).isZero();

        NotifyRequest khongCoNguoiNhan = request(List.of(), List.of("EMAIL"));
        assertThat(service.process(khongCoNguoiNhan)).isZero();

        verify(sendLogRepository, never()).saveAll(any());
    }

    // endregion

    // region Fixture

    // region Gửi lại (2026-10-14)

    private void emailWillReturn(NtfTemplate t, SendOutcome outcome) {
        when(resolver.resolveAll(ORG, MODULE, EVENT)).thenReturn(List.of(t));
        when(senderRegistry.find("EMAIL")).thenReturn(java.util.Optional.of(emailSender));
        when(templateService.renderStrict(anyString(), anyMap())).thenReturn("tieu de");
        when(templateService.renderHtmlStrict(anyString(), anyMap())).thenReturn("noi dung");
        when(emailSender.send(any())).thenReturn(outcome);
    }

    @Test
    @DisplayName("Lỗi tạm thời + template còn lượt -> RETRYING, hẹn đúng RETRY_INTERVAL_SEC, chụp giới hạn vào log")
    void loi_tam_thoi_xep_lich_gui_lai() {
        NtfTemplate t = template("EMAIL");
        t.setRetryNumber(2);
        t.setRetryIntervalSec(90);
        emailWillReturn(t, SendOutcome.failedTransient("SMTP timeout"));

        service.process(request(List.of("a@x.vn"), List.of("EMAIL")));

        NotifySendLog row = saved.get(0);
        assertThat(row.getStatus()).isEqualTo(NotifySendStatus.RETRYING.name());
        assertThat(row.getAttemptCount()).isEqualTo(1);
        assertThat(row.getMaxAttempts()).isEqualTo(3);
        assertThat(row.getRetryIntervalSec()).isEqualTo(90);
        assertThat(row.getNextRetryAt()).isEqualTo(row.getCreatedAt().plusSeconds(90));
        assertThat(row.getErrorMessage()).isEqualTo("SMTP timeout");
        assertThat(row.getExtra()).as("MOBILE cần extra khi gửi lại").containsEntry("moduleCode", MODULE);
    }

    @Test
    @DisplayName("Lỗi KHÔNG tạm thời, hoặc RETRY_NUMBER=0 -> FAILED ngay, không hẹn gửi lại")
    void loi_khong_tam_thoi_hoac_tat_gui_lai_thi_failed() {
        emailWillReturn(template("EMAIL"), SendOutcome.failed("thiếu tiêu đề"));
        service.process(request(List.of("a@x.vn"), List.of("EMAIL")));

        NtfTemplate off = template("EMAIL");
        off.setRetryNumber(0);
        emailWillReturn(off, SendOutcome.failedTransient("SMTP timeout"));
        service.process(request(List.of("b@x.vn"), List.of("EMAIL")));

        assertThat(saved).hasSize(2).allSatisfy(l -> {
            assertThat(l.getStatus()).isEqualTo(NotifySendStatus.FAILED.name());
            assertThat(l.getNextRetryAt()).isNull();
        });
    }

    @Test
    @DisplayName("Gửi được -> SENT, attemptCount=1; template không khai RETRY_* thì lấy mặc định 3 lần / 60s")
    void gui_duoc_thi_sent_va_mac_dinh_gioi_han() {
        emailWillReturn(template("EMAIL"), SendOutcome.sent());

        service.process(request(List.of("a@x.vn"), List.of("EMAIL")));

        NotifySendLog row = saved.get(0);
        assertThat(row.getStatus()).isEqualTo(NotifySendStatus.SENT.name());
        assertThat(row.getAttemptCount()).isEqualTo(1);
        assertThat(row.getMaxAttempts()).isEqualTo(4);
        assertThat(row.getRetryIntervalSec()).isEqualTo(60);
        assertThat(row.getNextRetryAt()).isNull();
    }

    // endregion

    private NotifyRequest request(List<String> recipients, List<String> channels) {
        NotifyRequest r = new NotifyRequest();
        r.setEventCode(EVENT);
        r.setRecipients(recipients);
        r.setChannelCodes(channels);
        r.setRecipientType(NotifyRequest.RecipientType.EMAIL);
        r.setVariables(Map.of("docNo", "01/PNK"));
        r.setExtra(Map.of("orgUnitCode", ORG, "moduleCode", MODULE));
        r.setCorrelationId("corr-1");
        return r;
    }

    private NtfTemplate template(String channel) {
        NtfTemplate t = new NtfTemplate();
        t.setId(1L);
        t.setOrgUnitCode(ORG);
        t.setModuleCode(MODULE);
        t.setChannelCode(channel);
        t.setEventCode(EVENT);
        t.setTitleTemplate("Tieu de ${docNo}");
        t.setBodyTemplate("Noi dung ${docNo}");
        t.setContentType("HTML");
        t.setStatus(1);
        return t;
    }

    // endregion
}
