package com.kerkfleet.aimbientmusic.remote.stability;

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
 * Localhost Stability mock. Tests never open a socket except to 127.0.0.1.
 */
public final class StabilityHttpFixture implements AutoCloseable {

    static final String PATH = StabilityUris.TEXT_TO_AUDIO_PATH;

    private final HttpServer server;
    private final ExecutorService executor;
    private final Map<String, Handler> handlers = new ConcurrentHashMap<>();

    final AtomicInteger requests = new AtomicInteger();
    final AtomicInteger otherRequests = new AtomicInteger();
    final AtomicReference<String> lastAuthorization = new AtomicReference<>();
    final AtomicReference<String> lastAccept = new AtomicReference<>();
    final AtomicReference<String> lastContentType = new AtomicReference<>();
    final AtomicReference<String> lastBody = new AtomicReference<>();
    final AtomicReference<String> lastThread = new AtomicReference<>();

    private StabilityHttpFixture(HttpServer server, ExecutorService executor) {
        this.server = server;
        this.executor = executor;
    }

    public static StabilityHttpFixture start() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
        ExecutorService executor = Executors.newCachedThreadPool();
        server.setExecutor(executor);
        StabilityHttpFixture fixture = new StabilityHttpFixture(server, executor);
        server.createContext("/", fixture::dispatch);
        server.start();
        return fixture;
    }

    public String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    void on(String path, Handler handler) {
        handlers.put(path, handler);
    }

    public void wav(int status, byte[] body) {
        on(PATH, exchange -> write(exchange, status, "audio/wav", body));
    }

    void status(int status) {
        on(PATH, exchange -> write(exchange, status, "application/json", utf8("{\"error\":\"denied\"}")));
    }

    private void dispatch(HttpExchange exchange) throws IOException {
        lastThread.set(Thread.currentThread().getName());
        String path = exchange.getRequestURI().getPath();
        lastAuthorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
        lastAccept.set(exchange.getRequestHeaders().getFirst("Accept"));
        lastContentType.set(exchange.getRequestHeaders().getFirst("Content-Type"));
        byte[] requestBody = exchange.getRequestBody().readAllBytes();
        lastBody.set(new String(requestBody, StandardCharsets.UTF_8));
        if (PATH.equals(path)) {
            requests.incrementAndGet();
        } else {
            otherRequests.incrementAndGet();
        }
        Handler handler = handlers.get(path);
        if (handler == null) {
            write(exchange, 404, "application/json", utf8("{\"error\":\"missing\"}"));
            return;
        }
        handler.handle(exchange);
    }

    static void write(HttpExchange exchange, int status, String type, byte[] body) throws IOException {
        byte[] payload = body == null ? new byte[0] : body;
        exchange.getResponseHeaders().add("Content-Type", type);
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
