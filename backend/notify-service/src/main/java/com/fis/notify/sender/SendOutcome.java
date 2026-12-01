package com.fis.notify.sender;

import com.fis.notify.model.enums.NotifySendStatus;

import lombok.Builder;
import lombok.Getter;

/**
 * Kết quả một lượt gửi tới MỘT người nhận.
 *
 * <p><b>Bộ gửi trả về kết quả, KHÔNG ném exception</b> cho lỗi gửi. Lý do: một
 * {@code NotifyRequest} có nhiều người nhận, và một người bị lỗi không được làm mất lượt gửi của
 * những người còn lại — mà đó chính là điều xảy ra nếu để exception bay lên vòng lặp. Exception
 * chỉ dành cho lỗi lập trình.
 *
 * @since 2026-09-10
 */
@Getter
@Builder
public class SendOutcome {

    private final NotifySendStatus status;

    /** Lý do đọc được của người vận hành. Bắt buộc có khi status khác {@code SENT}. */
    private final String errorMessage;

    /** Response thô của bên thứ 3, để đối soát. {@code null} với kênh không gọi ra ngoài. */
    private final String providerResponse;

    /**
     * Số lần đã thử, hoặc {@code null} nếu KHÔNG BIẾT.
     *
     * <p>Cố ý là {@code Integer} chứ không phải {@code int}: kênh SMS retry ở tầng
     * {@code fis-integration} và {@code IntegrationResult} không mang số lần thử về, nên ghi
     * {@code 1} ở đó là ghi một con số sai vào đúng cái kênh DUY NHẤT có retry. {@code null} đọc
     * ra là "không biết", còn {@code 1} đọc ra là "được ngay lần đầu" — hai điều khác nhau.
     */
    private final Integer attemptCount;

    /**
     * Lỗi TẠM THỜI (mạng, timeout, 5xx, 429) — gửi lại có thể được. Chỉ có nghĩa khi status = FAILED.
     * Lỗi cấu hình / dữ liệu (thiếu tiêu đề, gateway báo sai số, token chết) là {@code false}: gửi lại
     * vẫn hỏng, SMS còn mất tiền.
     */
    private final boolean retryable;

    /** Gửi được, KHÔNG qua tầng retry nào -> chắc chắn 1 lần. */
    public static SendOutcome sent() {
        return SendOutcome.builder().status(NotifySendStatus.SENT).attemptCount(1).build();
    }

    /** Gửi được qua bên thứ 3 có retry riêng -> số lần thử KHÔNG biết được từ đây. */
    public static SendOutcome sentViaProvider(String providerResponse) {
        return SendOutcome.builder()
                .status(NotifySendStatus.SENT)
                .providerResponse(providerResponse)
                .build();
    }

    public static SendOutcome failed(String errorMessage) {
        return SendOutcome.builder().status(NotifySendStatus.FAILED).errorMessage(errorMessage).build();
    }

    /** Lỗi tạm thời — {@code NotifyRetryPolicy} xếp lịch gửi lại nếu template cho phép. */
    public static SendOutcome failedTransient(String errorMessage) {
        return SendOutcome.builder().status(NotifySendStatus.FAILED).errorMessage(errorMessage).retryable(true)
                .build();
    }

    public static SendOutcome failedTransientViaProvider(String errorMessage, String providerResponse) {
        return SendOutcome.builder()
                .status(NotifySendStatus.FAILED)
                .errorMessage(errorMessage)
                .providerResponse(providerResponse)
                .retryable(true)
                .build();
    }

    /** Bên thứ 3 báo lỗi — số lần thử do tầng retry của nó quyết định, không biết được từ đây. */
    public static SendOutcome failedViaProvider(String errorMessage, String providerResponse) {
        return SendOutcome.builder()
                .status(NotifySendStatus.FAILED)
                .errorMessage(errorMessage)
                .providerResponse(providerResponse)
                .build();
    }

    public static SendOutcome noAddress(String errorMessage) {
        return SendOutcome.builder().status(NotifySendStatus.NO_ADDRESS).errorMessage(errorMessage).build();
    }

    public static SendOutcome unsupported(String errorMessage) {
        return SendOutcome.builder().status(NotifySendStatus.UNSUPPORTED_CHANNEL).errorMessage(errorMessage).build();
    }
}
