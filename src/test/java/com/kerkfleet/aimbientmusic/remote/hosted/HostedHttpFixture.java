package com.kerkfleet.aimbientmusic.remote.hosted;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Localhost hosted API mock. Tests never open a socket except to 127.0.0.1.
 */
final class HostedHttpFixture implements AutoCloseable {

    private final HttpServer server;
    private final ExecutorService executor;
    private final Map<String, Handler> handlers = new ConcurrentHashMap<>();

    final AtomicInteger statusRequests = new AtomicInteger();
    final AtomicInteger generateRequests = new AtomicInteger();
    final AtomicInteger catalogRequests = new AtomicInteger();
    final AtomicInteger downloadRequests = new AtomicInteger();
    final AtomicInteger deviceStartRequests = new AtomicInteger();
    final AtomicInteger devicePollRequests = new AtomicInteger();
    final AtomicReference<String> lastDevicePollBody = new AtomicReference<>();
    final AtomicReference<String> lastAuthorization = new AtomicReference<>();
    final AtomicReference<String> lastCatalogAuthorization = new AtomicReference<>();
    final AtomicReference<String> lastGenerateAuthorization = new AtomicReference<>();
    final AtomicReference<String> lastDownloadAuthorization = new AtomicReference<>();
    final AtomicReference<String> lastGenerateBody = new AtomicReference<>();

    private HostedHttpFixture(HttpServer server, ExecutorService executor) {
        this.server = server;
        this.executor = executor;
    }

    static HostedHttpFixture start() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
        ExecutorService executor = Executors.newCachedThreadPool();
        server.setExecutor(executor);
        HostedHttpFixture fixture = new HostedHttpFixture(server, executor);
        server.createContext("/", fixture::dispatch);
        server.start();
        return fixture;
    }

    String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    String url(String path) {
        return baseUrl() + path;
    }

    void on(String path, Handler handler) {
        handlers.put(path, handler);
    }

    void json(String path, int status, String body) {
        on(path, exchange -> write(exchange, status, "application/json", utf8(body), null));
    }

    void json(String path, int status, String body, String retryAfter) {
        on(path, exchange -> write(exchange, status, "application/json", utf8(body), retryAfter));
    }

    void bytes(String path, int status, byte[] body) {
        on(path, exchange -> write(exchange, status, "application/octet-stream", body, null));
    }

    private void dispatch(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        lastAuthorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
        byte[] requestBody = exchange.getRequestBody().readAllBytes();
        if ("/v1/account/status".equals(path)) {
            statusRequests.incrementAndGet();
        } else if ("/v1/generate".equals(path)) {
            generateRequests.incrementAndGet();
            lastGenerateAuthorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            lastGenerateBody.set(new String(requestBody, StandardCharsets.UTF_8));
        } else if (path.endsWith(".ogg")) {
            downloadRequests.incrementAndGet();
            lastDownloadAuthorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
        } else if ("/v1/auth/device/start".equals(path)) {
            deviceStartRequests.incrementAndGet();
        } else if ("/v1/auth/device/poll".equals(path)) {
            devicePollRequests.incrementAndGet();
            lastDevicePollBody.set(new String(requestBody, StandardCharsets.UTF_8));
        } else {
            catalogRequests.incrementAndGet();
            lastCatalogAuthorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
        }
        Handler handler = handlers.get(path);
        if (handler == null) {
            write(exchange, 404, "application/json", utf8("{\"error\":\"missing\"}"), null);
            return;
        }
        handler.handle(exchange);
    }

    static void write(HttpExchange exchange, int status, String type, byte[] body, String retryAfter)
            throws IOException {
        byte[] payload = body == null ? new byte[0] : body;
        exchange.getResponseHeaders().add("Content-Type", type);
        if (retryAfter != null) {
            exchange.getResponseHeaders().add("Retry-After", retryAfter);
        }
        exchange.sendResponseHeaders(status, payload.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(payload);
        }
    }

    static byte[] utf8(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    public void close() {
        server.stop(0);
        executor.shutdownNow();
    }

    @FunctionalInterface
    interface Handler {
        void handle(HttpExchange exchange) throws IOException;
    }
}
