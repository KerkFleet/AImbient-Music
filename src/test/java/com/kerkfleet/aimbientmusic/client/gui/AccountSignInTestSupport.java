package com.kerkfleet.aimbientmusic.client.gui;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.LongSupplier;

import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Loopback HTTP, fake clock, and fixtures for account sign-in tests.
 */
final class AccountSignInTestSupport {

    static final String DEVICE_CODE = "device-code-fixture-value";
    static final String TOKEN = "hosted-device-flow-token-value";
    static final String USER_CODE = "BCDF-GHJK";
    static final AtomicReference<String> copied = new AtomicReference<>();

    private AccountSignInTestSupport() {
    }

    static String fixture(String name) throws IOException {
        String path = "/device-flow/" + name;
        try (InputStream in = AccountSignInTestSupport.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IOException("Missing fixture " + path);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    static String startBody(String baseUrl) throws IOException {
        return fixture("device-start.valid.json")
                .replace("https://api.aimbientmusic.com/link?code=BCDF-GHJK",
                        baseUrl + "/link?code=BCDF-GHJK")
                .replace("https://api.aimbientmusic.com/link", baseUrl + "/link");
    }

    static AccountSignInSession session(
            RemoteHttpTransport transport,
            String baseUrl,
            LongSupplier clock,
            Path configDir,
            boolean autoPoll) {
        return session(transport, baseUrl, clock, configDir, autoPoll,
                com.kerkfleet.aimbientmusic.configuration.CredentialsWriter::writeHostedAccountToken);
    }

    static AccountSignInSession session(
            RemoteHttpTransport transport,
            String baseUrl,
            LongSupplier clock,
            Path configDir,
            boolean autoPoll,
            AccountSignInSession.TokenWriter tokenWriter) {
        return new AccountSignInSession(
                transport,
                URI.create(baseUrl),
                clock,
                configDir,
                true,
                autoPoll,
                uri -> true,
                text -> copied.set(text),
                tokenWriter);
    }

    static <T> T await(java.util.concurrent.CompletableFuture<T> future) {
        return future.orTimeout(5, TimeUnit.SECONDS).join();
    }

    static boolean liveDeviceFlowThread() {
        for (Thread thread : Thread.getAllStackTraces().keySet()) {
            if (thread.isAlive() && thread.getName().startsWith(AccountSignInSession.POLL_THREAD_NAME)) {
                return true;
            }
        }
        return false;
    }

    static final class FakeClock implements LongSupplier {
        private long nanos;

        FakeClock(long startEpochMillis) {
            this.nanos = TimeUnit.MILLISECONDS.toNanos(startEpochMillis);
        }

        void advanceMillis(long deltaMillis) {
            nanos += TimeUnit.MILLISECONDS.toNanos(deltaMillis);
        }

        @Override
        public long getAsLong() {
            return nanos;
        }
    }

    static final class LoopbackServer implements AutoCloseable {
        private final HttpServer server;
        private final ExecutorService executor;
        private final Map<String, Handler> handlers = new ConcurrentHashMap<>();
        final AtomicInteger startRequests = new AtomicInteger();
        final AtomicInteger pollRequests = new AtomicInteger();
        final AtomicInteger otherRequests = new AtomicInteger();

        private LoopbackServer(HttpServer server, ExecutorService executor) {
            this.server = server;
            this.executor = executor;
        }

        static LoopbackServer start() throws IOException {
            HttpServer server = HttpServer.create(
                    new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
            ExecutorService executor = Executors.newCachedThreadPool();
            server.setExecutor(executor);
            LoopbackServer fixture = new LoopbackServer(server, executor);
            server.createContext("/", fixture::dispatch);
            server.start();
            return fixture;
        }

        String baseUrl() {
            return "http://127.0.0.1:" + server.getAddress().getPort();
        }

        int totalRequests() {
            return startRequests.get() + pollRequests.get() + otherRequests.get();
        }

        void json(String path, int status, String body) {
            handlers.put(path, exchange -> write(exchange, status, body));
        }

        void on(String path, Handler handler) {
            handlers.put(path, handler);
        }

        private void dispatch(HttpExchange exchange) throws IOException {
            String path = exchange.getRequestURI().getPath();
            exchange.getRequestBody().readAllBytes();
            if ("/v1/auth/device/start".equals(path)) {
                startRequests.incrementAndGet();
            } else if ("/v1/auth/device/poll".equals(path)) {
                pollRequests.incrementAndGet();
            } else {
                otherRequests.incrementAndGet();
            }
            Handler handler = handlers.get(path);
            if (handler == null) {
                write(exchange, 404, "{\"error\":\"missing\"}");
                return;
            }
            handler.handle(exchange);
        }

        static void write(HttpExchange exchange, int status, String body) throws IOException {
            byte[] payload = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, payload.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(payload);
            }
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
}
