package com.fis.logging.logbook;

import java.io.IOException;

import org.zalando.logbook.Correlation;
import org.zalando.logbook.HttpRequest;
import org.zalando.logbook.HttpResponse;
import org.zalando.logbook.Precorrelation;
import org.zalando.logbook.Sink;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Bọc một {@link Sink} để lỗi ghi log KHÔNG BAO GIỜ phá luồng HTTP đang chạy.
 *
 * <p>Vì sao cần: Logbook gọi {@code sink.write(...)} <b>đồng bộ, ngay trong</b>
 * servlet filter (inbound) và trong {@code LogbookClientHttpRequestInterceptor}
 * (outbound). Sink ném exception nghĩa là request nghiệp vụ chết theo — chỉ vì
 * ghi log thất bại. Riêng đường ra bên thứ 3 thì hậu quả nặng hơn: văn bản có
 * thể đã gửi đi rồi mà phía mình báo lỗi.
 *
 * <p>Chặn cả {@link VirtualMachineError} và {@link LinkageError} chứ không chỉ {@link Exception}:
 * body quá lớn có thể ném {@code OutOfMemoryError} khi materialize, serialize vòng lặp ném
 * {@code StackOverflowError}, thiếu class ở classpath ném {@code NoClassDefFoundError}. Không bắt
 * {@link Throwable}/{@link Error} chung chung để các lỗi điều khiển luồng (vd {@code ThreadDeath},
 * {@code AssertionError}) vẫn đi tiếp.
 *
 * <p>Phần ghi xuống DB vốn đã bất đồng bộ ở tầng dưới
 * ({@code SpringLogEventBus} dùng {@code ArrayBlockingQueue.offer()} non-blocking,
 * đầy thì bỏ event; consumer chạy thread riêng). Lớp này bịt nốt phần
 * <b>đồng bộ</b> còn lại: trích header/body và đẩy vào queue.
 *
 * @author system
 * @since 2026-08-11
 */
@Slf4j
@RequiredArgsConstructor
public final class FailSafeSink implements Sink {

    private final Sink delegate;

    @Override
    public boolean isActive() {
        try {
            return delegate.isActive();
        } catch (Exception | VirtualMachineError | LinkageError t) {
            log.warn("Sink.isActive() failed, tắt log cho lần này: {}", t.toString());
            return false;
        }
    }

    @Override
    public void write(@NonNull Precorrelation precorrelation, @NonNull HttpRequest request) throws IOException {
        try {
            delegate.write(precorrelation, request);
        } catch (Exception | VirtualMachineError | LinkageError t) {
            warn("request", precorrelation.getId(), t);
        }
    }

    @Override
    public void write(@NonNull Correlation correlation, @NonNull HttpRequest request,
                      @NonNull HttpResponse response) throws IOException {
        try {
            delegate.write(correlation, request, response);
        } catch (Exception | VirtualMachineError | LinkageError t) {
            warn("response", correlation.getId(), t);
        }
    }

    @Override
    public void writeBoth(@NonNull Correlation correlation, @NonNull HttpRequest request,
                          @NonNull HttpResponse response) throws IOException {
        try {
            delegate.writeBoth(correlation, request, response);
        } catch (Exception | VirtualMachineError | LinkageError t) {
            warn("both", correlation.getId(), t);
        }
    }

    /** Chỉ log ở mức WARN — không rethrow, không log stacktrace để tránh bão log khi sink chết hẳn. */
    private void warn(String phase, String correlationId, Throwable t) {
        log.warn("Bỏ qua lỗi ghi log HTTP [{}] correlationId={}: {}", phase, correlationId, t.toString());
    }
}
