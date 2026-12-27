package io.venus.execution.engine;

import java.io.ByteArrayOutputStream;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Flow;

/** 边收边计数的响应体订阅者：超过上限立即取消订阅，避免大响应耗尽内存。 */
final class LimitedBodySubscriber implements HttpResponse.BodySubscriber<byte[]> {

    private final long maxBytes;
    private final ByteArrayOutputStream out = new ByteArrayOutputStream();
    private final CompletableFuture<byte[]> body = new CompletableFuture<>();
    private Flow.Subscription subscription;
    private long received;
    private boolean failed;
    /** 订阅者自己判定出的失败原因。取消订阅后 HttpClient 会用“Stream cancelled”覆盖响应异常，需要靠它找回真实原因。 */
    private volatile Throwable failure;

    LimitedBodySubscriber(long maxBytes) {
        this.maxBytes = maxBytes;
    }

    @Override
    public CompletionStage<byte[]> getBody() {
        return body;
    }

    @Override
    public void onSubscribe(Flow.Subscription subscription) {
        this.subscription = subscription;
        subscription.request(Long.MAX_VALUE);
    }

    @Override
    public void onNext(List<ByteBuffer> buffers) {
        if (failed) {
            return;
        }
        for (ByteBuffer buffer : buffers) {
            received += buffer.remaining();
            if (received > maxBytes) {
                failed = true;
                failure = new ResponseTooLargeException(maxBytes);
                subscription.cancel();
                body.completeExceptionally(failure);
                return;
            }
            byte[] chunk = new byte[buffer.remaining()];
            buffer.get(chunk);
            out.writeBytes(chunk);
        }
    }

    @Override
    public void onError(Throwable throwable) {
        // 订阅者已判定失败（如响应超限）时，保留最先确定的原因
        if (!failed) {
            failure = throwable;
        }
        body.completeExceptionally(throwable);
    }

    @Override
    public void onComplete() {
        body.complete(out.toByteArray());
    }

    Throwable failure() {
        return failure;
    }
}
