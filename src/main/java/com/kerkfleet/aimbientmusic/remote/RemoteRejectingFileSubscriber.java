package com.kerkfleet.aimbientmusic.remote;

import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Flow;

/**
 * Fails a file download whose Content-Length is already over the cap.
 */
final class RemoteRejectingFileSubscriber implements java.net.http.HttpResponse.BodySubscriber<Path> {

    private final CompletableFuture<Path> future = new CompletableFuture<>();

    @Override
    public void onSubscribe(Flow.Subscription subscription) {
        future.completeExceptionally(RemoteStreamIo.sizeCap());
        subscription.cancel();
    }

    @Override
    public void onNext(List<ByteBuffer> item) {
        future.completeExceptionally(RemoteStreamIo.sizeCap());
    }

    @Override
    public void onError(Throwable throwable) {
        future.completeExceptionally(
                new IllegalStateException("Remote response exceeded size cap", throwable));
    }

    @Override
    public void onComplete() {
        future.completeExceptionally(RemoteStreamIo.sizeCap());
    }

    @Override
    public CompletableFuture<Path> getBody() {
        return future;
    }
}
