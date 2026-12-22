package com.kerkfleet.aimbientmusic.remote.stability;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Localhost Stability mock. Tests never open a socket except to 127.0.0.1.
 *
 * {@link #wav(int, byte[])} serves the default Stable Audio 3 flow: HTTP 202
 * with an id, then {@code GET /v2beta/audio/results/gen-test}. {@link #stableAudio25(byte[])}
 * serves the synchronous Stable Audio 2.5 contract.
 */
public final class StabilityHttpFixture implements AutoCloseable {

    static final String PATH = StabilityUris.STABLE_AUDIO_3_TEXT_TO_AUDIO_PATH;
    static final String RESULT_PATH = StabilityUris.AUDIO_RESULTS_PREFIX + "gen-test";
    private static final String GENERATION_ID_JSON = "{\"id\":\"gen-test\"}";

    private final HttpServer server;
    private final ExecutorService executor;
    private final Map<String, Handler> handlers = new ConcurrentHashMap<>();
    private final ConcurrentLinkedQueue<Integer> pollPlan = new ConcurrentLinkedQueue<>();

    final AtomicInteger requests = new AtomicInteger();
    final AtomicInteger otherRequests = new AtomicInteger();
    final AtomicInteger polls = new AtomicInteger();
    final AtomicReference<String> lastAuthorization = new AtomicReference<>();
    final AtomicReference<String> lastAccept = new AtomicReference<>();
    final AtomicReference<String> lastContentType = new AtomicReference<>();
    final AtomicReference<String> lastBody = new AtomicReference<>();
    final AtomicReference<String> lastThread = new AtomicReference<>();
    final AtomicReference<String> lastPostPath = new AtomicReference<>();
    final AtomicReference<String> lastPollPath = new AtomicReference<>();
    final AtomicReference<String> pollAuthorization = new AtomicReference<>();
    final AtomicReference<String> pollAccept = new AtomicReference<>();
    final AtomicReference<String> pollThread = new AtomicReference<>();
    final List<String> calls = Collections.synchronizedList(new ArrayList<>());

    private volatile boolean asyncEnabled;
    private volatile boolean pollForever;
    private volatile int asyncFinalStatus = 200;
    private volatile String asyncType = "audio/wav";
    private final AtomicReference<byte[]> asyncAudio = new AtomicReference<>(new byte[0]);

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

    public int requestCount() {
        return requests.get();
    }

    public int pollCount() {
        return polls.get();
    }

    public String lastRequestBody() {
        return lastBody.get();
    }

    public String postedPath() {
        return lastPostPath.get();
    }

    void on(String path, Handler handler) {
        handlers.put(path, handler);
    }

    /**
     * Stable Audio 3 success path. The post returns 202. Polls return
     * {@code status} and {@code body} after any queued leading statuses.
     *
     * @param status final poll status
     * @param body   final poll body
     */
    public void wav(int status, byte[] body) {
        asyncEnabled = true;
        pollForever = false;
        asyncFinalStatus = status;
        asyncType = "audio/wav";
        asyncAudio.set(body == null ? new byte[0] : body);
        pollPlan.clear();
        handlers.remove(PATH);
        handlers.remove(RESULT_PATH);
    }

    /**
     * Queues poll statuses that are returned before the final {@link #wav(int, byte[])} body.
     * Each value is one poll response. {@code 202} is in progress. Any other value is a
     * terminal error body.
     *
     * @param statuses leading poll statuses
     */
    public void leadingPollStatuses(int... statuses) {
        pollPlan.clear();
        if (statuses == null) {
            return;
        }
        for (int status : statuses) {
            pollPlan.add(Integer.valueOf(status));
        }
    }

    /**
     * Every poll stays HTTP 202. Used with a fake clock to hit the poll timeout.
     */
    public void pollInProgressForever() {
        pollForever = true;
        pollPlan.clear();
    }

    /**
     * Synchronous Stable Audio 2.5 response on the Stable Audio 2 path.
     *
     * @param body WAV bytes
     */
    public void stableAudio25(byte[] body) {
        asyncEnabled = false;
        pollForever = false;
        pollPlan.clear();
        byte[] payload = body == null ? new byte[0] : body;
        on(StabilityUris.TEXT_TO_AUDIO_PATH, exchange -> write(exchange, 200, "audio/wav", payload));
    }

    void status(int status) {
        asyncEnabled = false;
        pollForever = false;
        pollPlan.clear();
        on(PATH, exchange -> write(exchange, status, "application/json", utf8("{\"error\":\"denied\"}")));
    }

    private void dispatch(HttpExchange exchange) throws IOException {
        lastThread.set(Thread.currentThread().getName());
        String path = exchange.getRequestURI().getPath();
        String method = exchange.getRequestMethod();
        calls.add(method + " " + path);
        byte[] requestBody = exchange.getRequestBody().readAllBytes();
        if ("POST".equals(method)) {
            lastAuthorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            lastAccept.set(exchange.getRequestHeaders().getFirst("Accept"));
            lastContentType.set(exchange.getRequestHeaders().getFirst("Content-Type"));
            lastBody.set(new String(requestBody, StandardCharsets.UTF_8));
            lastPostPath.set(path);
        } else if (path != null && path.startsWith(StabilityUris.AUDIO_RESULTS_PREFIX)) {
            pollAuthorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            pollAccept.set(exchange.getRequestHeaders().getFirst("Accept"));
            pollThread.set(Thread.currentThread().getName());
            lastPollPath.set(path);
        }
        if (PATH.equals(path) || StabilityUris.TEXT_TO_AUDIO_PATH.equals(path)) {
            requests.incrementAndGet();
        } else {
            otherRequests.incrementAndGet();
        }
        if (path != null && path.startsWith(StabilityUris.AUDIO_RESULTS_PREFIX)) {
            polls.incrementAndGet();
        }
        if (asyncEnabled && PATH.equals(path) && "POST".equals(method)) {
            write(exchange, 202, "application/json", utf8(GENERATION_ID_JSON));
            return;
        }
        if (asyncEnabled && RESULT_PATH.equals(path)) {
            writePoll(exchange);
            return;
        }
        Handler handler = handlers.get(path);
        if (handler == null) {
            write(exchange, 404, "application/json", utf8("{\"error\":\"missing\"}"));
            return;
        }
        handler.handle(exchange);
    }

    private void writePoll(HttpExchange exchange) throws IOException {
        if (pollForever) {
            write(exchange, 202, "application/json", utf8(GENERATION_ID_JSON));
            return;
        }
        Integer planned = pollPlan.poll();
        if (planned != null) {
            int status = planned.intValue();
            if (status == 202) {
                write(exchange, 202, "application/json", utf8(GENERATION_ID_JSON));
                return;
            }
            write(exchange, status, "application/json", utf8("{\"error\":\"poll-failed\"}"));
            return;
        }
        write(exchange, asyncFinalStatus, asyncType, asyncAudio.get());
    }

    static void write(HttpExchange exchange, int status, String type, byte[] body) throws IOException {
        byte[] payload = body == null ? new byte[0] : body;
        exchange.getResponseHeaders().add("Content-Type", type);
        exchange.sendResponseHeaders(status, payload.length);
        try (OutputStream out = exchange.getResponseBody()) {
            // Write in small chunks so the HTTP server does not allocate a
            // second buffer the size of a 64 MB WAV body.
            int offset = 0;
            while (offset < payload.length) {
                int chunk = Math.min(8192, payload.length - offset);
                out.write(payload, offset, chunk);
                offset += chunk;
            }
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
