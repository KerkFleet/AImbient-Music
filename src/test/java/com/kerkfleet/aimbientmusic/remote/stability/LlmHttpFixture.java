package com.kerkfleet.aimbientmusic.remote.stability;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Localhost LLM mock. Tests never open a socket except to 127.0.0.1.
 */
public final class LlmHttpFixture implements AutoCloseable {

    static final String PATH = "/v1/chat/completions";

    private final HttpServer server;
    private final ExecutorService executor;

    final AtomicInteger requests = new AtomicInteger();
    final AtomicReference<String> lastAuthorization = new AtomicReference<>();
    final AtomicReference<String> lastBody = new AtomicReference<>();
    final AtomicReference<String> lastPath = new AtomicReference<>();

    private volatile int status = 200;
    private final AtomicReference<byte[]> responseBody =
            new AtomicReference<>(utf8(chatJson("Calm forest ambience")));
    private volatile long delayMs;

    private LlmHttpFixture(HttpServer server, ExecutorService executor) {
        this.server = server;
        this.executor = executor;
    }

    public static LlmHttpFixture start() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
        ExecutorService executor = Executors.newCachedThreadPool();
        server.setExecutor(executor);
        LlmHttpFixture fixture = new LlmHttpFixture(server, executor);
        server.createContext("/", fixture::dispatch);
        server.start();
        return fixture;
    }

    public String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + PATH;
    }

    void chat(String content) {
        status = 200;
        delayMs = 0L;
        responseBody.set(utf8(chatJson(content)));
    }

    void raw(int statusCode, String body) {
        status = statusCode;
        delayMs = 0L;
        responseBody.set(utf8(body == null ? "" : body));
    }

    void hang() {
        status = 200;
        delayMs = 60_000L;
        responseBody.set(utf8(chatJson("late")));
    }

    static String chatJson(String content) {
        String escaped = content == null ? "" : content.replace("\\", "\\\\").replace("\"", "\\\"");
        return "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"" + escaped + "\"}}]}";
    }

    private void dispatch(HttpExchange exchange) throws IOException {
        lastPath.set(exchange.getRequestURI().getPath());
        lastAuthorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
        byte[] requestBody = exchange.getRequestBody().readAllBytes();
        lastBody.set(new String(requestBody, StandardCharsets.UTF_8));
        requests.incrementAndGet();
        if (delayMs > 0L) {
            try {
                Thread.sleep(delayMs);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        }
        byte[] payload = responseBody.get();
        if (payload == null) {
            payload = new byte[0];
        }
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, payload.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(payload);
        }
    }

    private static byte[] utf8(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    public void close() {
        server.stop(0);
        executor.shutdownNow();
    }
}
