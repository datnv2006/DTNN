package com.fis.notify.sender;

import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.fis.core.constants.RequestLoggingConstants;
import com.fis.integration.model.IntegrationResult;
import com.fis.integration.service.IntegrationService;
import com.fis.notify.config.properties.NotifyProperties;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Kênh SMS — đi qua {@code fis-integration}, KHÔNG có HTTP client riêng.
 *
 * <p><b>Mỗi nhà cung cấp là MỘT dòng {@code ITG_ENDPOINT}</b> (baseUrl / path / method /
 * headerTemplate / requestTemplate FreeMarker / responseExtract JsonPath / auth / credentialEnc /
 * retry). Thêm FPT hay Viettel = thêm 1 dòng DB, không sửa file này. Đó cũng là lý do không có
 * bảng provider riêng: {@code ITG_ENDPOINT} đã là bảng provider và đã có CRUD
 * {@code /integration/endpoints}.
 *
 * <p><b>Endpoint nào được dùng:</b> {@code NTF_TEMPLATE.SENDER_CODE}; để NULL thì lấy
 * {@code notify.sms.default-endpoint}.
 *
 * <p><b>Nội dung gửi vào input dưới tên {@code content}</b>, kèm {@code phone} và mọi biến của
 * template. {@code ITG_ENDPOINT.REQUEST_TEMPLATE} tham chiếu qua {@code ${input.content}} /
 * {@code ${input.phone}} — nên đổi tên hai khoá này là làm vỡ mọi dòng ITG_ENDPOINT đang có.
 *
 * <p><b>Nối log gửi ↔ log HTTP thô: phải KHAI TAY ở từng dòng ITG_ENDPOINT.</b> Lượt gọi đi ra
 * được {@code LogbookClientHttpRequestInterceptor} ghi vào {@code http_exchange_log}, và
 * {@code requestId} của dòng đó lấy từ header {@code X-Request-Id} của CHÍNH request đi ra —
 * KHÔNG có gì tự gắn header đó (thread listener Rabbit không có servlet request để kế thừa).
 * Vì vậy input có thêm khoá {@value #INPUT_REQUEST_ID}; muốn đối soát được thì
 * {@code ITG_ENDPOINT.HEADER_TEMPLATE} phải có {@code "X-Request-Id": "${input.requestId}"}.
 * Thiếu dòng đó thì hai bên vẫn ghi đủ nhưng KHÔNG join được với nhau.
 *
 * <p><b>Retry:</b> do {@code fis-integration} lo theo {@code ITG_ENDPOINT.RETRY_*} +
 * {@code integration.retry.*}. Lớp này KHÔNG tự retry — hai tầng retry lồng nhau thì số lần thử
 * thật là tích của hai con số, và gửi SMS trùng là mất tiền thật.
 *
 * @since 2026-09-10
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SmsNotifySender implements NotifySender {

    public static final String CHANNEL = "SMS";

    /** Số điện thoại VN: 0xxxxxxxxx / +84xxxxxxxxx / 84xxxxxxxxx. Chuẩn hoá là việc của endpoint. */
    private static final String PHONE_PATTERN = "^(\\+?84|0)\\d{9,10}$";

    private static final String INPUT_PHONE = "phone";
    /** Mã lỗi fis-integration cho lượt gọi không tới / timeout / HTTP lỗi — tạm thời. */
    static final String TRANSIENT_ERROR = "CALL_FAILED";
    private static final String GATEWAY_PREFIX = "Gateway SMS '";
    private static final String INPUT_CONTENT = "content";
    /** Xem javadoc lớp — chỉ có tác dụng nếu HEADER_TEMPLATE của endpoint tham chiếu tới nó. */
    private static final String INPUT_REQUEST_ID = "requestId";

    private final IntegrationService integrationService;
    private final NotifyProperties properties;

    @Override
    public String channelCode() {
        return CHANNEL;
    }

    @Override
    public SendOutcome send(SendContext ctx) {
        String phone = ctx.getRecipient() == null ? null : ctx.getRecipient().replaceAll("[\\s.-]", "");
        if (!StringUtils.hasText(phone) || !phone.matches(PHONE_PATTERN)) {
            return SendOutcome.noAddress("Không phải số điện thoại: '" + ctx.getRecipient()
                    + "' (recipientType=" + ctx.getRecipientType() + "). Bên phát sự kiện phải truyền"
                    + " recipientType=PHONE kèm số thật.");
        }

        String endpointCode = StringUtils.hasText(ctx.getTemplate().getSenderCode())
                ? ctx.getTemplate().getSenderCode()
                : properties.getSms().getDefaultEndpoint();
        if (!StringUtils.hasText(endpointCode)) {
            return SendOutcome.failed("Không xác định được gateway SMS: NTF_TEMPLATE.SENDER_CODE để NULL"
                    + " mà notify.sms.default-endpoint cũng chưa khai");
        }

        Map<String, Object> input = new LinkedHashMap<>();
        if (ctx.getVariables() != null) {
            input.putAll(ctx.getVariables());
        }
        // Đặt SAU biến template: hai khoá này là hợp đồng với ITG_ENDPOINT.REQUEST_TEMPLATE,
        // không được để một biến trùng tên của nghiệp vụ ghi đè.
        input.put(INPUT_PHONE, phone);
        input.put(INPUT_CONTENT, ctx.getBody());
        input.put(INPUT_REQUEST_ID, MDC.get(RequestLoggingConstants.REQUEST_ID_ATTRIBUTE));

        try {
            IntegrationResult result = integrationService.execute(endpointCode, input);
            if (result == null) {
                return SendOutcome.failed(GATEWAY_PREFIX + endpointCode + "' trả về null");
            }
            if (!result.isSuccess()) {
                // CALL_FAILED = gọi không tới / timeout / HTTP lỗi sau khi fis-integration đã thử nhanh
                // theo ITG_ENDPOINT.RETRY -> tạm thời. BUSINESS_ERROR, RESULT_CHECK_FAILED, CONFIG_NOT_FOUND:
                // gateway đã trả lời rõ / cấu hình sai -> gửi lại vẫn hỏng (và tốn tiền).
                if (TRANSIENT_ERROR.equals(result.getErrorCode())) {
                    return SendOutcome.failedTransientViaProvider(GATEWAY_PREFIX + endpointCode + "' báo lỗi: "
                                    + result.getErrorCode() + " - " + result.getErrorMessage(),
                            result.getRawResponse());
                }
                return SendOutcome.failedViaProvider(GATEWAY_PREFIX + endpointCode + "' báo lỗi: "
                                + result.getErrorCode() + " - " + result.getErrorMessage(),
                        result.getRawResponse());
            }
            if (result.isDuplicate()) {
                // Trùng idempotencyKey -> fis-integration trả kết quả đã cache, KHÔNG gọi lại
                // gateway. Vẫn là SENT (lần trước đã gửi thật) nhưng phải nói ra, không thì đối
                // soát với gateway sẽ lệch số lượt.
                log.info("Lượt gửi SMS tới {} trả từ cache idempotency của endpoint {}", phone, endpointCode);
            }
            // sentViaProvider, KHÔNG sent(...,1): fis-integration đã retry theo
            // ITG_ENDPOINT.RETRY_* và IntegrationResult không mang số lần thử về. Ghi 1 ở đây là
            // ghi sai vào đúng cái kênh duy nhất có retry.
            return SendOutcome.sentViaProvider(result.getRawResponse());
        } catch (RuntimeException ex) {
            log.error("Gọi gateway SMS {} lỗi: {}", endpointCode, ex.getMessage());
            return SendOutcome.failedTransient("Gọi gateway SMS '" + endpointCode + "' lỗi: " + ex.getMessage());
        }
    }
}
