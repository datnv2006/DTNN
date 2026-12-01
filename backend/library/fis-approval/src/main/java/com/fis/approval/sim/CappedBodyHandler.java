package com.fis.approval.sim;

import java.io.IOException;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Flow;

/**
 * Đọc thân phản hồi vào {@code byte[]} nhưng HUỶ luồng ngay khi vượt {@code max} byte (ném {@link IOException}) — JDK 21
 * chưa có {@code BodyHandlers.limiting}, mà sign-service không được phép làm phình bộ nhớ của service.
 */
final class CappedBodyHandler implements HttpResponse.BodyHandler<byte[]> {

    /** Thân phản hồi vượt giới hạn. */
    static final class TooLargeException extends IOException {
        private static final long serialVersionUID = 1L;

        TooLargeException() {
            super("response too large");
        }
    }

    private final long max;

    CappedBodyHandler(long max) {
        this.max = max;
    }

    @Override
    public HttpResponse.BodySubscriber<byte[]> apply(HttpResponse.ResponseInfo info) {
        long declared = info.headers().firstValueAsLong("Content-Length").orElse(-1);
        return new Capped(HttpResponse.BodySubscribers.ofByteArray(), max, declared > max);
    }

    private static final class Capped implements HttpResponse.BodySubscriber<byte[]> {
        private final HttpResponse.BodySubscriber<byte[]> inner;
        private final long max;
        private final boolean tooLargeUpFront;
        private Flow.Subscription subscription;
        private long received;
        private boolean failed;

        Capped(HttpResponse.BodySubscriber<byte[]> inner, long max, boolean tooLargeUpFront) {
            this.inner = inner;
            this.max = max;
            this.tooLargeUpFront = tooLargeUpFront;
        }

        @Override
        public CompletionStage<byte[]> getBody() {
            return inner.getBody();
        }

        @Override
        public void onSubscribe(Flow.Subscription s) {
            this.subscription = s;
            inner.onSubscribe(s);
            if (tooLargeUpFront) {
                fail();
            }
        }

        @Override
        public void onNext(List<ByteBuffer> item) {
            if (failed) {
                return;
            }
            for (ByteBuffer b : item) {
                received += b.remaining();
            }
            if (received > max) {
                fail();
                return;
            }
            inner.onNext(item);
        }

        @Override
        public void onError(Throwable t) {
            if (!failed) {
                inner.onError(t);
            }
        }

        @Override
        public void onComplete() {
            if (!failed) {
                inner.onComplete();
            }
        }

        private void fail() {
            failed = true;
            subscription.cancel();
            inner.onError(new TooLargeException());
        }
    }
}
