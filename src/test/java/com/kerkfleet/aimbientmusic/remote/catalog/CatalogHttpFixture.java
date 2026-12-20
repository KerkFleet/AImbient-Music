package com.kerkfleet.aimbientmusic.remote.catalog;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.GZIPOutputStream;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Localhost catalog {@link HttpServer}. Tests never open a socket except to 127.0.0.1.
 */
final class CatalogHttpFixture implements AutoCloseable {

    private final HttpServer server;
    private final ExecutorService executor;
    final AtomicInteger requests = new AtomicInteger();
    final AtomicReference<String> lastIfNoneMatch = new AtomicReference<>();

    private CatalogHttpFixture(HttpServer server, ExecutorService executor) {
        this.server = server;
        this.executor = executor;
    }

    static CatalogHttpFixture start() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
        ExecutorService executor = Executors.newCachedThreadPool();
        server.setExecutor(executor);
        server.start();
        return new CatalogHttpFixture(server, executor);
    }

    String url(String path) {
        return "http://127.0.0.1:" + server.getAddress().getPort() + path;
    }

    void gzipCatalog(String path, String etag, byte[] json) {
        server.createContext(path, exchange -> {
            record(exchange);
            String incoming = exchange.getRequestHeaders().getFirst("If-None-Match");
            if (etag != null && etag.equals(incoming)) {
                exchange.getResponseHeaders().add("ETag", etag);
                exchange.sendResponseHeaders(304, -1);
                exchange.close();
                return;
            }
            write(exchange, 200, json, true, etag);
        });
    }

    void json(String path, int status, byte[] body, String etag) {
        server.createContext(path, exchange -> {
            record(exchange);
            write(exchange, status, body, false, etag);
        });
    }

    void gzipBytes(String path, byte[] decoded) {
        server.createContext(path, exchange -> {
            record(exchange);
            write(exchange, 200, decoded, true, "\"oversize\"");
        });
    }

    void stopServing() {
        server.stop(0);
    }

    private void record(HttpExchange exchange) throws IOException {
        requests.incrementAndGet();
        lastIfNoneMatch.set(exchange.getRequestHeaders().getFirst("If-None-Match"));
        exchange.getRequestBody().readAllBytes();
    }

    private static void write(HttpExchange exchange, int status, byte[] body, boolean gzip, String etag)
            throws IOException {
        byte[] payload = body == null ? new byte[0] : body;
        if (gzip) {
            payload = gzip(payload);
            exchange.getResponseHeaders().add("Content-Encoding", "gzip");
        }
        if (etag != null) {
            exchange.getResponseHeaders().add("ETag", etag);
        }
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, payload.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(payload);
        }
    }

    static byte[] gzip(byte[] body) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(buffer)) {
            gzip.write(body);
        }
        return buffer.toByteArray();
    }

    static byte[] utf8(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    public void close() {
        server.stop(0);
        executor.shutdownNow();
    }
}
