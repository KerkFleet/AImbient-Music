package com.kerkfleet.aimbientmusic.remote;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.GZIPOutputStream;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Localhost {@link HttpServer} helper. Tests never open a socket except to 127.0.0.1.
 */
final class LocalHttpFixture implements AutoCloseable {

    private final HttpServer server;
    private final ExecutorService executor;
    private final String host;
    final AtomicInteger requests = new AtomicInteger();
    final AtomicReference<String> lastAuthorization = new AtomicReference<>();

    private LocalHttpFixture(HttpServer server, ExecutorService executor, String host) {
        this.server = server;
        this.executor = executor;
        this.host = host;
    }

    static LocalHttpFixture start() throws IOException {
        return startOn("127.0.0.1");
    }

    static LocalHttpFixture startOn(String host) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getByName(host), 0), 0);
        ExecutorService executor = Executors.newCachedThreadPool();
        server.setExecutor(executor);
        server.start();
        return new LocalHttpFixture(server, executor, host);
    }

    String url(String path) {
        return "http://" + host + ":" + server.getAddress().getPort() + path;
    }

    void json(String path, int status, byte[] body) {
        server.createContext(path, exchange -> respond(exchange, status, "application/json", body, false));
    }

    void gzipJson(String path, byte[] body) {
        server.createContext(path, exchange -> respond(exchange, 200, "application/json", body, true));
    }

    void bytes(String path, int status, byte[] body) {
        server.createContext(path, exchange -> respond(exchange, status, "application/octet-stream", body, false));
    }

    /**
     * Sends {@code body} with chunked encoding and no Content-Length.
     *
     * When {@code releaseAfterFlush} is set, the handler flushes the body and
     * waits before closing the stream.
     *
     * @param path path to serve
     * @param body response bytes
     * @param releaseAfterFlush latch released by the test after the client finishes, or null
     */
    void chunked(String path, byte[] body, CountDownLatch releaseAfterFlush) {
        server.createContext(path, exchange -> respondChunked(exchange, body, releaseAfterFlush));
    }

    /**
     * Writes {@code first} and waits on {@code release} before sending {@code rest}.
     *
     * @param path         path to serve
     * @param first        bytes flushed before the hold
     * @param rest         bytes sent after the hold
     * @param firstFlushed counted down after {@code first} is flushed
     * @param release      test latch that lets the rest of the body through
     */
    void partialThenHold(
            String path,
            byte[] first,
            byte[] rest,
            CountDownLatch firstFlushed,
            CountDownLatch release) {
        server.createContext(path, exchange -> respondPartial(exchange, first, rest, firstFlushed, release));
    }

    void slow(String path, long sleepMs, byte[] body) {
        server.createContext(path, exchange -> {
            requests.incrementAndGet();
            exchange.getRequestBody().readAllBytes();
            try {
                Thread.sleep(sleepMs);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
            write(exchange, 200, "application/octet-stream", body, false);
        });
    }

    void hang(String path) {
        slow(path, 60_000L, new byte[] {1});
    }

    /**
     * Responds with HTTP 302 and the given {@code Location} header.
     *
     * @param path     request path
     * @param location redirect target
     */
    void redirect(String path, String location) {
        server.createContext(path, exchange -> {
            requests.incrementAndGet();
            lastAuthorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            exchange.getRequestBody().readAllBytes();
            exchange.getResponseHeaders().add("Location", location);
            exchange.sendResponseHeaders(302, -1);
            exchange.getResponseBody().close();
        });
    }

    void recordAuth(String path, byte[] body, java.util.concurrent.atomic.AtomicReference<String> authorization) {
        server.createContext(path, exchange -> {
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            respond(exchange, 200, "application/json", body, false);
        });
    }

    private void respond(HttpExchange exchange, int status, String type, byte[] body, boolean gzip)
            throws IOException {
        requests.incrementAndGet();
        lastAuthorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
        exchange.getRequestBody().readAllBytes();
        write(exchange, status, type, body, gzip);
    }

    private static void write(HttpExchange exchange, int status, String type, byte[] body, boolean gzip)
            throws IOException {
        byte[] payload = body == null ? new byte[0] : body;
        if (gzip) {
            payload = gzip(payload);
            exchange.getResponseHeaders().add("Content-Encoding", "gzip");
        }
        exchange.getResponseHeaders().add("Content-Type", type);
        exchange.sendResponseHeaders(status, payload.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(payload);
        }
    }

    private void respondPartial(
            HttpExchange exchange,
            byte[] first,
            byte[] rest,
            CountDownLatch firstFlushed,
            CountDownLatch release)
            throws IOException {
        requests.incrementAndGet();
        exchange.getRequestBody().readAllBytes();
        byte[] head = first == null ? new byte[0] : first;
        byte[] tail = rest == null ? new byte[0] : rest;
        exchange.getResponseHeaders().set("Content-Type", "application/octet-stream");
        exchange.sendResponseHeaders(200, head.length + tail.length);
        OutputStream out = exchange.getResponseBody();
        try {
            out.write(head);
            out.flush();
            if (firstFlushed != null) {
                firstFlushed.countDown();
            }
            if (release != null && !release.await(30, TimeUnit.SECONDS)) {
                throw new IOException("Timed out waiting to finish the partial response");
            }
            out.write(tail);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } finally {
            out.close();
        }
    }

    private void respondChunked(HttpExchange exchange, byte[] body, CountDownLatch releaseAfterFlush)
            throws IOException {
        requests.incrementAndGet();
        exchange.getRequestBody().readAllBytes();
        byte[] payload = body == null ? new byte[0] : body;
        exchange.getResponseHeaders().set("Content-Type", "application/octet-stream");
        exchange.sendResponseHeaders(200, 0);
        OutputStream out = exchange.getResponseBody();
        try {
            out.write(payload);
            out.flush();
            if (releaseAfterFlush != null && !releaseAfterFlush.await(30, TimeUnit.SECONDS)) {
                throw new IOException("Timed out waiting to finish the chunked response");
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } finally {
            out.close();
        }
    }

    private static byte[] gzip(byte[] body) throws IOException {
        java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(buffer)) {
            gzip.write(body);
        }
        return buffer.toByteArray();
    }

    @Override
    public void close() {
        server.stop(0);
        executor.shutdownNow();
    }
}
