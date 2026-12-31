package com.kerkfleet.aimbientmusic.remote;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Flow;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Writes a response body to {@code destination} in {@link RemoteStreamIo#BUFFER_BYTES}
 * slices. The full body is never assembled in memory.
 */
final class RemoteFileBodySubscriber implements java.net.http.HttpResponse.BodySubscriber<Path> {

    private final int maxBytes;
    private final Path destination;
    private final CompletableFuture<Path> future = new CompletableFuture<>();
    private final AtomicBoolean done = new AtomicBoolean();
    private final byte[] scratch = new byte[RemoteStreamIo.BUFFER_BYTES];
    private volatile Flow.Subscription subscription;
    private OutputStream out;
    private long received;

    RemoteFileBodySubscriber(int maxBytes, Path destination) {
        this.maxBytes = maxBytes;
        this.destination = Objects.requireNonNull(destination, "destination cannot be null");
        RemoteStreamIo.observeHeld(scratch.length);
    }

    @Override
    public void onSubscribe(Flow.Subscription subscription) {
        Objects.requireNonNull(subscription, "subscription cannot be null");
        if (done.get()) {
            subscription.cancel();
            return;
        }
        this.subscription = subscription;
        try {
            Path parent = destination.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            out = Files.newOutputStream(destination);
        } catch (IOException ex) {
            fail(new IllegalStateException("Remote download temp file could not be opened", ex));
            return;
        }
        subscription.request(Long.MAX_VALUE);
    }

    @Override
    public void onNext(List<ByteBuffer> item) {
        if (item == null || done.get()) {
            return;
        }
        for (ByteBuffer buffer : item) {
            if (buffer == null || done.get()) {
                continue;
            }
            accept(buffer);
            if (done.get()) {
                return;
            }
        }
    }

    @Override
    public void onError(Throwable throwable) {
        if (!done.compareAndSet(false, true)) {
            return;
        }
        closeOut();
        RemoteStreamIo.deleteQuietly(destination);
        future.completeExceptionally(throwable);
    }

    @Override
    public void onComplete() {
        if (!done.compareAndSet(false, true)) {
            return;
        }
        try {
            closeOut();
            future.complete(destination);
        } catch (RuntimeException ex) {
            RemoteStreamIo.deleteQuietly(destination);
            future.completeExceptionally(ex);
        }
    }

    @Override
    public CompletableFuture<Path> getBody() {
        return future;
    }

    private void accept(ByteBuffer buffer) {
        int remaining = buffer.remaining();
        if (remaining <= 0) {
            return;
        }
        try {
            while (buffer.hasRemaining()) {
                long room = (long) maxBytes + 1L - received;
                if (room <= 0L) {
                    fail(RemoteStreamIo.sizeCap());
                    return;
                }
                int take = (int) Math.min(buffer.remaining(), Math.min(scratch.length, room));
                buffer.get(scratch, 0, take);
                received += take;
                if (received > maxBytes) {
                    fail(RemoteStreamIo.sizeCap());
                    return;
                }
                out.write(scratch, 0, take);
            }
        } catch (IOException ex) {
            fail(new IllegalStateException("Remote download could not be written", ex));
        }
    }

    private void fail(RuntimeException error) {
        if (!done.compareAndSet(false, true)) {
            return;
        }
        closeOut();
        RemoteStreamIo.deleteQuietly(destination);
        future.completeExceptionally(error);
        Flow.Subscription current = subscription;
        if (current != null) {
            current.cancel();
        }
    }

    private void closeOut() {
        OutputStream current = out;
        out = null;
        if (current == null) {
            return;
        }
        try {
            current.close();
        } catch (IOException ex) {
            throw new IllegalStateException("Remote download temp file could not be closed", ex);
        }
    }
}
