package com.fis.notify.service.impl;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import org.slf4j.MDC;

import com.business.common.model.request.NotifyRequest;
import com.fis.common.freemarker.TemplateRenderException;
import com.fis.integration.template.TemplateService;
import com.fis.core.constants.RequestLoggingConstants;
import com.fis.notify.config.properties.NotifyProperties;
import com.fis.notify.document.NotifySendLog;
import com.fis.notify.entity.NtfTemplate;
import com.fis.notify.model.enums.NotifySendStatus;
import com.fis.notify.repository.mongo.NotifySendLogRepository;
import com.fis.notify.sender.NotifySender;
import com.fis.notify.sender.NotifySenderRegistry;
import com.fis.notify.sender.SendContext;
import com.fis.notify.sender.SendOutcome;
import com.fis.notify.service.NotifyLinkResolver;
import com.fis.notify.service.NotifyRetryPolicy;
import com.fis.notify.service.NotifySendService;
import com.fis.notify.service.NotifyTemplateResolver;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Engine gửi. Luồng: tra template → render MỘT LẦN cho mỗi kênh → gửi từng người nhận → ghi log.
 *
 * <h2>Ba quyết định định hình lớp này</h2>
 * <ol>
 *   <li><b>Render trước, gửi sau.</b> Render một lần cho mỗi kênh, không phải mỗi người nhận:
 *       nội dung giống nhau. Quan trọng hơn: template vỡ thì phát hiện TRƯỚC khi có lượt gửi nào
 *       đi ra — không để người nhận đầu tiên nhận rác rồi mới biết.</li>
 *   <li><b>Dùng {@code renderStrict}, không dùng {@code render}.</b> Bản thường nuốt lỗi và trả
 *       lại NGUYÊN VĂN template, nên gửi thật sẽ đi ra kèm {@code ${...}} chưa thay mà không ai
 *       biết. Xem {@code FreeMarkerRendererStrictTest}.</li>
 *   <li><b>Không có nhánh nào im lặng.</b> Mọi (người nhận × kênh) đều sinh đúng một dòng
 *       {@code notify_send_log}, kể cả khi không gửi được. Bên phát sự kiện tin là thông báo đã
 *       đi; chỗ duy nhất phản bác được điều đó là log này.</li>
 * </ol>
 *
 * <p><b>KHÔNG {@code @Transactional}.</b> Ghi Mongo, không có transaction để tham gia; và
 * {@code @Transactional} ở đây từng làm sập service khác (try/catch trong method transactional
 * không nuốt được lỗi vì commit chạy ở proxy SAU catch).
 *
 * @since 2026-09-10
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotifySendServiceImpl implements NotifySendService {

    private static final String CONTENT_TYPE_HTML = "HTML";

    /**
     * Số người nhận tối đa xử lý trong MỘT message. Xem {@link #normalizeRecipients}.
     *
     * <p>500 chọn theo thứ chặn thật: kênh EMAIL gửi đồng bộ qua Microsoft Graph, mỗi lượt cỡ
     * vài trăm ms — 500 người là quãng vài phút, còn xa {@code max.poll.interval.ms} 30 phút
     * của consumer Kafka (messaging.kafka.notify). Nâng con số này thì phải nâng cả nó (và max-poll-records) và xem lại
     * concurrency của listener, không thì đổi một chỗ là mở đường cho gửi trùng.
     */
    private static final int MAX_RECIPIENTS_PER_MESSAGE = 500;

    private final NotifyTemplateResolver resolver;
    private final NotifySenderRegistry senderRegistry;
    private final TemplateService templateService;
    private final NotifySendLogRepository sendLogRepository;
    private final NotifyProperties properties;
    private final NotifyLinkResolver linkResolver;

    @Override
    public int process(NotifyRequest request) {
        List<String> all = normalizeRecipients(request.getRecipients());
        List<String> recipients = all.size() > MAX_RECIPIENTS_PER_MESSAGE
                ? all.subList(0, MAX_RECIPIENTS_PER_MESSAGE) : all;
        List<String> overflow = all.size() > MAX_RECIPIENTS_PER_MESSAGE
                ? all.subList(MAX_RECIPIENTS_PER_MESSAGE, all.size()) : List.of();

        if (recipients.isEmpty() || !StringUtils.hasText(request.getEventCode())) {
            // Producer đã validate 2 điều kiện này; tới đây mà vẫn thiếu thì message không phải do
            // NotificationServiceImpl phát ra. Bỏ, không ghi log gửi — chưa xác định được người nhận
            // hay sự kiện thì dòng log cũng không tra cứu được theo gì.
            log.warn("Bỏ qua message thiếu eventCode hoặc recipients dùng được: eventCode='{}', recipients={}",
                    request.getEventCode(), request.getRecipients());
            return 0;
        }

        String orgUnit = resolver.orgUnitOf(request.getExtra(), request.getTenantId());
        String module = resolver.moduleOf(request.getExtra());
        int written = writeOverflow(request, orgUnit, module, overflow, all.size());

        List<NtfTemplate> available;
        try {
            available = resolver.resolveAll(orgUnit, module, request.getEventCode());
        } catch (RuntimeException ex) {
            // Oracle chết, hoặc cache trả về thứ không cast được. KHÔNG để bay lên listener: nó
            // catch Throwable rồi ack, message MẤT mà KHÔNG có dòng log nào — đúng thứ mà cả
            // engine này được dựng để không xảy ra. Ghi FAILED rồi trả về.
            log.error("Không tra được template cho sự kiện {} (đơn vị {}, module {}): {}",
                    request.getEventCode(), orgUnit, module, ex.getMessage(), ex);
            return written + writeAll(request, new LogScope(orgUnit, module, null, null), recipients,
                    SendOutcome.failed("Không tra được cấu hình template: " + ex.getMessage()));
        }

        Set<String> channels = channelsToSend(request, available);

        if (channels.isEmpty()) {
            log.warn("Sự kiện {} (đơn vị {}, module {}) không có kênh nào để gửi", request.getEventCode(),
                    orgUnit, module);
            return written + writeNoTemplate(request, orgUnit, module, null, recipients);
        }

        for (String channel : channels) {
            Optional<NtfTemplate> template = available.stream()
                    .filter(t -> channel.equalsIgnoreCase(t.getChannelCode()))
                    .findFirst();
            if (template.isEmpty()) {
                // Bên phát sự kiện yêu cầu kênh này nhưng chưa có ai cấu hình template cho nó.
                written += writeNoTemplate(request, orgUnit, module, channel, recipients);
                continue;
            }
            written += sendOnChannel(request, orgUnit, module, template.get(), recipients);
        }
        return written;
    }

    /**
     * Bỏ định danh rỗng, bỏ trùng, và CHẶN TRÊN số người nhận của một message.
     *
     * <p><b>Bỏ rỗng</b> vì một dòng log có {@code recipient} rỗng/null không tra cứu được theo
     * người nhận, mà lại KHỚP với query {@code {recipient: null}} — Mongo coi {@code null} là
     * khớp cả document thiếu field. Tức là nó thành dòng ai cũng đọc được.
     *
     * <p><b>Bỏ trùng</b> vì bên phát sự kiện gộp danh sách từ nhiều nguồn thì rất dễ lặp, và lặp
     * ở đây là người nhận nhận đúng nội dung đó hai lần.
     *
     * <p><b>Chặn trên {@value #MAX_RECIPIENTS_PER_MESSAGE}</b>: cả lô chạy trên MỘT thread
     * listener và kênh EMAIL gửi đồng bộ. Lô quá lớn vừa chặn mọi thông báo khác vừa có nguy cơ
     * vượt {@code max.poll.interval.ms} của Kafka — lúc đó consumer bị đuổi khỏi group và bản tin được giao lại,
     * và những người đã nhận email sẽ nhận bản thứ hai. Phần vượt hạn KHÔNG bị bỏ im lặng: nó
     * thành dòng {@code FAILED} ở {@link #writeOverflow}.
     */
    private static List<String> normalizeRecipients(List<String> raw) {
        if (CollectionUtils.isEmpty(raw)) {
            return List.of();
        }
        Set<String> unique = new LinkedHashSet<>();
        for (String r : raw) {
            if (StringUtils.hasText(r)) {
                unique.add(r.trim());
            }
        }
        return List.copyOf(unique);
    }

    /**
     * Ghi {@code FAILED} cho phần người nhận vượt hạn — <b>không bỏ im lặng</b>.
     *
     * <p>Bên phát sự kiện tin là đã gửi cho cả danh sách. Nếu chỉ cắt bớt rồi ghi log ứng dụng
     * thì phần bị cắt biến mất khỏi mọi thứ người vận hành nhìn thấy.
     *
     * @return số dòng đã ghi (0 nếu không có ai vượt hạn)
     */
    private int writeOverflow(NotifyRequest request, String orgUnit, String module,
                              List<String> overflow, int total) {
        if (overflow.isEmpty()) {
            return 0;
        }
        log.error("Sự kiện {} có {} người nhận, vượt hạn {}/message — {} người KHÔNG được gửi",
                request.getEventCode(), total, MAX_RECIPIENTS_PER_MESSAGE, overflow.size());
        return writeAll(request, new LogScope(orgUnit, module, null, null), overflow,
                SendOutcome.failed("Message có " + total + " người nhận, vượt hạn "
                        + MAX_RECIPIENTS_PER_MESSAGE + "/message. Người nhận này KHÔNG được gửi —"
                        + " bên phát sự kiện phải chia thành nhiều message nhỏ hơn."));
    }

    // region Quyết định kênh

    /**
     * Kênh nào sẽ gửi: {@code channelCodes} do bên phát sự kiện chỉ định; rỗng thì tuỳ
     * {@code notify.resolve.fan-out-when-no-channel} — bật thì gửi mọi kênh CÓ template.
     */
    private Set<String> channelsToSend(NotifyRequest request, List<NtfTemplate> available) {
        if (!CollectionUtils.isEmpty(request.getChannelCodes())) {
            Set<String> requested = new LinkedHashSet<>();
            for (String c : request.getChannelCodes()) {
                if (StringUtils.hasText(c)) {
                    requested.add(c.trim().toUpperCase());
                }
            }
            return requested;
        }
        if (!properties.getResolve().isFanOutWhenNoChannel()) {
            return Set.of();
        }
        Set<String> fromConfig = new LinkedHashSet<>();
        available.forEach(t -> fromConfig.add(t.getChannelCode()));
        return fromConfig;
    }

    // endregion

    // region Gửi một kênh

    private int sendOnChannel(NotifyRequest request, String orgUnit, String module,
                              NtfTemplate template, List<String> recipients) {
        String channel = template.getChannelCode();
        Optional<NotifySender> sender = senderRegistry.find(channel);
        if (sender.isEmpty()) {
            // Có template nhưng mã kênh không khớp bộ gửi nào -> CHANNEL_CODE sai (gõ tay, hoặc
            // AP_DOMAIN có mã mà code chưa cài). Phân biệt với MOBILE: MOBILE CÓ bộ gửi, chỉ trả
            // UNSUPPORTED_CHANNEL — nên hai chuyện đọc ra khác nhau ở màn tra log.
            return writeAll(request, new LogScope(orgUnit, module, channel, template), recipients,
                    SendOutcome.failed("Mã kênh '" + channel + "' của template #" + template.getId()
                            + " không có bộ gửi nào — kiểm tra NTF_TEMPLATE.CHANNEL_CODE"));
        }

        Map<String, Object> model = renderModel(request);
        String contentType = StringUtils.hasText(template.getContentType())
                ? template.getContentType() : CONTENT_TYPE_HTML;
        boolean html = CONTENT_TYPE_HTML.equalsIgnoreCase(contentType);
        String title;
        String body;
        try {
            // Tiêu đề LUÔN render dạng text: nó thành subject của email / tiêu đề thông báo, không
            // phải HTML. Escape ở đây chỉ làm dấu & trong tiêu đề hiện ra thành "&amp;".
            title = templateService.renderStrict(template.getTitleTemplate(), model);
            // Nội dung HTML thì PHẢI dùng bản escape: biến đến từ nghiệp vụ và từ body của
            // POST /notification/send, một giá trị chứa <script> sẽ vào email dưới dạng HTML sống
            // và vào renderedBody -> màn hộp thư hiển thị lại.
            body = html
                    ? templateService.renderHtmlStrict(template.getBodyTemplate(), model)
                    : templateService.renderStrict(template.getBodyTemplate(), model);
        } catch (TemplateRenderException ex) {
            // Cố ý KHÔNG gửi: template vỡ mà vẫn gửi là gửi rác cho người nhận thật. Giữ nguyên
            // văn lỗi FreeMarker để người soạn template sửa được mà không phải mở log service.
            log.error("Template #{} (kênh {}) vỡ khi render, KHÔNG gửi: {}", template.getId(), channel,
                    ex.getMessage());
            return writeAll(request, new LogScope(orgUnit, module, channel, template), recipients,
                    SendOutcome.builder()
                            .status(NotifySendStatus.RENDER_ERROR)
                            .errorMessage(ex.getMessage())
                            .build());
        }

        // Link theo kênh, tính 1 lần như tiêu đề/nội dung. Lỗi link KHÔNG chặn gửi — xem NotifyLinkResolver.
        NotifyLinkResolver.Result linkResult = linkResolver.resolve(channel, request.getLinks(),
                template.getLinkTemplate(), model);
        if (linkResult.error() != null) {
            log.warn("Sự kiện {} kênh {} (template #{}) gửi KHÔNG kèm link: {}", request.getEventCode(), channel,
                    template.getId(), linkResult.error());
        }
        // Lưu link TƯƠNG ĐỐI cho mọi kênh: WEB ghép địa chỉ gốc theo TỪNG app lúc đẩy SSE / lúc đọc hộp thư
        // (14/10/2026: một phân hệ có thể hiện ở nhiều web), MOBILE ghép theo app của từng máy.
        String link = linkResult.link();

        int written = 0;
        for (String recipient : recipients) {
            SendContext ctx = SendContext.builder()
                    .recipient(recipient)
                    .recipientType(recipientType(request))
                    .title(title)
                    .body(body)
                    .contentType(contentType)
                    .template(template)
                    .variables(request.getVariables())
                    .extra(request.getExtra())
                    .link(link)
                    .correlationId(request.getCorrelationId())
                    .build();

            SendOutcome outcome;
            try {
                outcome = sender.get().send(ctx);
            } catch (RuntimeException ex) {
                // Bộ gửi KHÔNG được ném exception (xem javadoc SendOutcome) nhưng nếu có thì một
                // người nhận lỗi không được làm mất lượt gửi của những người còn lại.
                log.error("Bộ gửi kênh {} ném exception cho người nhận {}: {}", channel, recipient,
                        ex.getMessage(), ex);
                outcome = SendOutcome.failed("Bộ gửi lỗi không mong đợi: " + ex.getMessage());
            }
            NotifySendLog row = build(request, new LogScope(orgUnit, module, channel, template), recipient,
                    new Rendered(title, body, contentType, link), outcome);
            // Lỗi tạm thời + template còn lượt ⇒ RETRYING, job NotifyRetryJob gửi lại (cùng luật với nút Gửi lại).
            NotifyRetryPolicy.firstAttempt(row, template, outcome, row.getCreatedAt());
            save(List.of(row));
            written++;
        }
        return written;
    }

    /**
     * Model FreeMarker. Biến nghiệp vụ đặt ở TẦNG GỐC ({@code ${ten}}) chứ không bọc trong
     * {@code input} — khác {@code ITG_ENDPOINT} là có chủ đích: người soạn template thông báo là
     * người nghiệp vụ, không nên phải viết {@code ${input.ten}}. Màn xem trước
     * ({@code /notify-template/preview}) cũng dùng đúng hình dạng model này, nên soạn xong xem
     * trước thấy đúng thì gửi thật cũng đúng.
     */
    private Map<String, Object> renderModel(NotifyRequest request) {
        Map<String, Object> model = new LinkedHashMap<>();
        if (request.getVariables() != null) {
            model.putAll(request.getVariables());
        }
        return model;
    }

    private static String recipientType(NotifyRequest request) {
        return request.getRecipientType() == null ? null : request.getRecipientType().name();
    }

    // endregion

    // region Ghi log

    private int writeNoTemplate(NotifyRequest request, String orgUnit, String module, String channel,
                                List<String> recipients) {
        String reason = "Chưa cấu hình template cho đơn vị '" + orgUnit + "', module '" + module
                + "', sự kiện '" + request.getEventCode() + "'"
                + (channel == null ? " trên bất kỳ kênh nào" : ", kênh '" + channel + "'");
        return writeAll(request, new LogScope(orgUnit, module, channel, null), recipients,
                SendOutcome.builder().status(NotifySendStatus.NO_TEMPLATE).errorMessage(reason).build());
    }

    /** Bốn thành phần xác định "log này thuộc đơn vị/module/kênh/template nào". */
    private record LogScope(String orgUnit, String module, String channel, NtfTemplate template) {
    }

    /** Thứ đã render cho một kênh. {@link #NONE} cho các nhánh không render được gì (lỗi/thiếu template). */
    private record Rendered(String title, String body, String contentType, String link) {
        static final Rendered NONE = new Rendered(null, null, null, null);
    }

    private int writeAll(NotifyRequest request, LogScope scope, List<String> recipients, SendOutcome outcome) {
        List<NotifySendLog> logs = new ArrayList<>(recipients.size());
        for (String recipient : recipients) {
            logs.add(build(request, scope, recipient, Rendered.NONE, outcome));
        }
        save(logs);
        return logs.size();
    }

    private NotifySendLog build(NotifyRequest request, LogScope scope, String recipient, Rendered rendered,
                                SendOutcome outcome) {
        NtfTemplate template = scope.template();
        return NotifySendLog.builder()
                .eventCode(request.getEventCode())
                .orgUnitCode(scope.orgUnit())
                .moduleCode(scope.module())
                .channelCode(scope.channel())
                .templateId(template == null ? null : template.getId())
                .senderCode(template == null ? null : template.getSenderCode())
                .recipient(recipient)
                .recipientType(recipientType(request))
                .renderedTitle(rendered.title())
                .renderedBody(rendered.body())
                .contentType(rendered.contentType())
                .link(rendered.link())
                .variables(request.getVariables())
                .extra(request.getExtra())
                .status(outcome.getStatus().name())
                .errorMessage(outcome.getErrorMessage())
                .providerResponse(outcome.getProviderResponse())
                .attemptCount(outcome.getAttemptCount())
                // Do OutboundNotifyKafkaListener đặt vào MDC. KHÔNG dùng CoreUtils.getRequestId(): hàm đó
                // đọc ATTRIBUTE của servlet request, mà luồng này chạy trên thread listener Kafka —
                // không có request nào, luôn trả null.
                .requestId(MDC.get(RequestLoggingConstants.REQUEST_ID_ATTRIBUTE))
                .correlationId(request.getCorrelationId())
                .createdAt(Instant.now())
                .build();
    }

    /**
     * Ghi log gửi KHÔNG được làm vỡ lượt gửi.
     *
     * <p>Nghe ngược, nhưng: nếu Mongo chết thì thông báo VẪN nên được gửi (email/SMS đã đi rồi ở
     * thời điểm này), và ném lỗi lên listener chỉ khiến Kafka giao lại bản tin để gửi LẠI
     * — người nhận nhận hai lần. Mất một dòng log còn đỡ hơn gửi trùng.
     */
    private void save(List<NotifySendLog> logs) {
        try {
            sendLogRepository.saveAll(logs);
        } catch (RuntimeException ex) {
            log.error("KHÔNG ghi được {} dòng notify_send_log — thông báo đã gửi nhưng không có vết."
                    + " Lý do: {}", logs.size(), ex.getMessage(), ex);
        }
    }

    // endregion
}
