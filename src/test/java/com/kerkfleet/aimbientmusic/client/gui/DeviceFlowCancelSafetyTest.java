package com.kerkfleet.aimbientmusic.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.configuration.CredentialsFile;
import com.kerkfleet.aimbientmusic.configuration.CredentialsWriter;
import com.kerkfleet.aimbientmusic.configuration.LogCapture;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;

/**
 * Cancel, back, and Esc stop polls, drop a late approved result, write nothing,
 * leave no live device-flow thread, and keep a single session.
 */
class DeviceFlowCancelSafetyTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Cancel stops polls, drops a late approved result, and writes nothing")
    void cancelDropsLateApprovedAndWritesNothing() throws Exception {
        assertCancelPath("cancel");
    }

    @Test
    @DisplayName("Back and Esc use the same cancel path as Cancel")
    void backAndEscCancelTheSession() throws Exception {
        String screen = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/gui/AccountSignInScreen.java"));
        assertTrue(screen.contains("session.cancel()"));
        assertTrue(screen.contains("leaveToParent()"));
        assertTrue(screen.contains("public void onClose()"));
        assertTrue(screen.contains("public void removed()"));
        assertCancelPath("back");
        assertCancelPath("esc");
    }

    @Test
    @DisplayName("Cancel leaves no live device-flow thread")
    void cancelStopsPollThread() throws Exception {
        try (AccountSignInTestSupport.LoopbackServer server =
                AccountSignInTestSupport.LoopbackServer.start()) {
            server.json("/v1/auth/device/start", 200, AccountSignInTestSupport.startBody(server.baseUrl()));
            server.json("/v1/auth/device/poll", 200,
                    AccountSignInTestSupport.fixture("device-poll.pending.json"));
            RemoteHttpTransport transport = new RemoteHttpTransport();
            AccountSignInTestSupport.FakeClock clock =
                    new AccountSignInTestSupport.FakeClock(1_700_000_000_000L);
            AccountSignInSession session = AccountSignInTestSupport.session(
                    transport, server.baseUrl(), clock, tempDir, true);
            try {
                session.open();
                AccountSignInTestSupport.await(session.startSignIn());
                assertTrue(session.hasLivePollThread());
                session.cancel();
                assertFalse(session.hasLivePollThread());
                assertFalse(AccountSignInTestSupport.liveDeviceFlowThread());
            } finally {
                session.close();
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Client-thread cancel returns without a long wait and leaves no live thread")
    void clientThreadCancelReturnsWithoutLongWait() throws Exception {
        CountDownLatch lockHeld = new CountDownLatch(1);
        CountDownLatch releaseLock = new CountDownLatch(1);
        try (AccountSignInTestSupport.LoopbackServer server =
                AccountSignInTestSupport.LoopbackServer.start()) {
            server.json("/v1/auth/device/start", 200, AccountSignInTestSupport.startBody(server.baseUrl()));
            server.json("/v1/auth/device/poll", 200,
                    AccountSignInTestSupport.fixture("device-poll.pending.json"));
            RemoteHttpTransport transport = new RemoteHttpTransport();
            AccountSignInTestSupport.FakeClock clock =
                    new AccountSignInTestSupport.FakeClock(1_700_000_000_000L);
            AccountSignInSession session = AccountSignInTestSupport.session(
                    transport, server.baseUrl(), clock, tempDir, true);
            Thread holder = new Thread(() -> {
                synchronized (session) {
                    lockHeld.countDown();
                    try {
                        if (!releaseLock.await(5, TimeUnit.SECONDS)) {
                            throw new IllegalStateException("session lock was not released");
                        }
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                    }
                }
            }, "session-lock-holder");
            try {
                session.open();
                AccountSignInTestSupport.await(session.startSignIn());
                assertTrue(session.hasLivePollThread());
                holder.start();
                assertTrue(lockHeld.await(5, TimeUnit.SECONDS));
                CountDownLatch cancelReturned = new CountDownLatch(1);
                AtomicInteger cancelMillis = new AtomicInteger(-1);
                Thread client = new Thread(() -> {
                    long started = System.nanoTime();
                    session.cancel();
                    cancelMillis.set((int) TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
                    cancelReturned.countDown();
                }, "Render thread");
                client.start();
                assertTrue(cancelReturned.await(1, TimeUnit.SECONDS));
                assertTrue(cancelMillis.get() >= 0 && cancelMillis.get() < 1_000);
                assertEquals(AccountSignInView.SIGNED_OUT, session.snapshot().view());
                if (AccountSignInTestSupport.liveDeviceFlowThread()) {
                    assertTrue(session.hasLivePollThread());
                }
                releaseLock.countDown();
                client.join(TimeUnit.SECONDS.toMillis(5));
                holder.join(TimeUnit.SECONDS.toMillis(5));
                awaitNoLiveDeviceFlowThread();
                assertFalse(session.hasLivePollThread());
                assertFalse(AccountSignInTestSupport.liveDeviceFlowThread());
            } finally {
                releaseLock.countDown();
                session.close();
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("A stopping poll thread is still reported live until it dies")
    void stoppingPollThreadStaysLiveUntilDead() throws Exception {
        CountDownLatch lockHeld = new CountDownLatch(1);
        CountDownLatch releaseLock = new CountDownLatch(1);
        try (AccountSignInTestSupport.LoopbackServer server =
                AccountSignInTestSupport.LoopbackServer.start()) {
            server.json("/v1/auth/device/start", 200, AccountSignInTestSupport.startBody(server.baseUrl()));
            server.json("/v1/auth/device/poll", 200,
                    AccountSignInTestSupport.fixture("device-poll.pending.json"));
            RemoteHttpTransport transport = new RemoteHttpTransport();
            AccountSignInTestSupport.FakeClock clock =
                    new AccountSignInTestSupport.FakeClock(1_700_000_000_000L);
            AccountSignInSession session = AccountSignInTestSupport.session(
                    transport, server.baseUrl(), clock, tempDir, true);
            Thread holder = new Thread(() -> {
                synchronized (session) {
                    lockHeld.countDown();
                    try {
                        if (!releaseLock.await(5, TimeUnit.SECONDS)) {
                            throw new IllegalStateException("session lock was not released");
                        }
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                    }
                }
            }, "session-lock-holder");
            try {
                session.open();
                AccountSignInTestSupport.await(session.startSignIn());
                holder.start();
                assertTrue(lockHeld.await(5, TimeUnit.SECONDS));
                awaitBlockedPollThread();
                CountDownLatch cancelReturned = new CountDownLatch(1);
                Thread client = new Thread(() -> {
                    session.cancel();
                    cancelReturned.countDown();
                }, "Render thread");
                client.start();
                assertTrue(cancelReturned.await(1, TimeUnit.SECONDS));
                assertTrue(AccountSignInTestSupport.liveDeviceFlowThread());
                assertTrue(session.hasLivePollThread());
                releaseLock.countDown();
                client.join(TimeUnit.SECONDS.toMillis(5));
                holder.join(TimeUnit.SECONDS.toMillis(5));
                awaitNoLiveDeviceFlowThread();
                assertFalse(session.hasLivePollThread());
                assertFalse(AccountSignInTestSupport.liveDeviceFlowThread());
            } finally {
                releaseLock.countDown();
                session.close();
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Only one device-flow session is active at a time")
    void onlyOneSessionIsActive() throws Exception {
        try (AccountSignInTestSupport.LoopbackServer server =
                AccountSignInTestSupport.LoopbackServer.start()) {
            AtomicInteger starts = new AtomicInteger();
            server.on("/v1/auth/device/start", exchange -> {
                starts.incrementAndGet();
                AccountSignInTestSupport.LoopbackServer.write(
                        exchange, 200, AccountSignInTestSupport.startBody(server.baseUrl()));
            });
            server.json("/v1/auth/device/poll", 200,
                    AccountSignInTestSupport.fixture("device-poll.pending.json"));
            RemoteHttpTransport transport = new RemoteHttpTransport();
            AccountSignInTestSupport.FakeClock clock =
                    new AccountSignInTestSupport.FakeClock(1_700_000_000_000L);
            AccountSignInSession session = AccountSignInTestSupport.session(
                    transport, server.baseUrl(), clock, tempDir, false);
            try {
                session.open();
                AccountSignInSnapshot first = AccountSignInTestSupport.await(session.startSignIn());
                AccountSignInSnapshot second = AccountSignInTestSupport.await(session.startSignIn());
                assertEquals(AccountSignInView.AUTHORIZING, first.view());
                assertEquals(AccountSignInView.AUTHORIZING, second.view());
                assertEquals(2, starts.get());
                clock.advanceMillis(5_000L);
                AccountSignInTestSupport.await(session.tickFuture());
                assertEquals(1, server.pollRequests.get());
                session.cancel();
                clock.advanceMillis(5_000L);
                AccountSignInTestSupport.await(session.tickFuture());
                assertEquals(1, server.pollRequests.get());
            } finally {
                session.close();
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Cancel during save after approval leaves the credentials file unchanged")
    void cancelDuringSaveDoesNotKeepToken() throws Exception {
        CountDownLatch saveStarted = new CountDownLatch(1);
        CountDownLatch releaseSave = new CountDownLatch(1);
        Path credentials = tempDir.resolve("save-cancel");
        Files.createDirectories(credentials);
        String original = """
                # Keep this file private. Never share it or include it in modpack exports.
                hosted_account_token: ""
                stability_api_key: "keep-me"
                llm_api_key: ""
                """;
        Files.writeString(credentials.resolve(CredentialsFile.FILE_NAME), original,
                StandardCharsets.UTF_8);
        try (AccountSignInTestSupport.LoopbackServer server =
                AccountSignInTestSupport.LoopbackServer.start()) {
            server.json("/v1/auth/device/start", 200, AccountSignInTestSupport.startBody(server.baseUrl()));
            server.json("/v1/auth/device/poll", 200,
                    AccountSignInTestSupport.fixture("device-poll.approved.json"));
            RemoteHttpTransport transport = new RemoteHttpTransport();
            AccountSignInTestSupport.FakeClock clock =
                    new AccountSignInTestSupport.FakeClock(1_700_000_000_000L);
            AccountSignInSession session = AccountSignInTestSupport.session(
                    transport, server.baseUrl(), clock, credentials, false,
                    (dir, token) -> {
                        saveStarted.countDown();
                        try {
                            if (!releaseSave.await(5, TimeUnit.SECONDS)) {
                                throw new IllegalStateException("save was not released");
                            }
                        } catch (InterruptedException interrupted) {
                            Thread.currentThread().interrupt();
                            throw new IllegalStateException("save wait interrupted", interrupted);
                        }
                        return CredentialsWriter.writeHostedAccountToken(dir, token);
                    });
            try {
                session.open();
                AccountSignInTestSupport.await(session.startSignIn());
                clock.advanceMillis(5_000L);
                var pendingSave = session.tickFuture();
                assertTrue(saveStarted.await(5, TimeUnit.SECONDS));
                assertEquals(AccountSignInView.AUTHORIZING, session.snapshot().view());
                session.cancel();
                releaseSave.countDown();
                AccountSignInTestSupport.await(pendingSave);
                assertEquals(AccountSignInView.SIGNED_OUT, session.snapshot().view());
                assertEquals(original, Files.readString(
                        credentials.resolve(CredentialsFile.FILE_NAME), StandardCharsets.UTF_8));
                assertFalse(CredentialsFile.load(credentials).hasHostedAccountToken());
                String visible = session.snapshot().visibleText();
                assertFalse(visible.contains(AccountSignInTestSupport.TOKEN));
                assertFalse(visible.contains(AccountSignInTestSupport.DEVICE_CODE));
            } finally {
                releaseSave.countDown();
                session.close();
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Cancel during save leaves an unreadable credentials file in place")
    void cancelDuringSaveKeepsUnreadableCredentialsFile() throws Exception {
        if (!FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            return;
        }
        CountDownLatch saveStarted = new CountDownLatch(1);
        CountDownLatch releaseSave = new CountDownLatch(1);
        Path credentials = tempDir.resolve("save-cancel-unreadable");
        Files.createDirectories(credentials);
        Path file = credentials.resolve(CredentialsFile.FILE_NAME);
        String original = """
                # Keep this file private. Never share it or include it in modpack exports.
                hosted_account_token: ""
                stability_api_key: "keep-me"
                llm_api_key: "keep-llm"
                """;
        Files.writeString(file, original, StandardCharsets.UTF_8);
        Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("---------"));
        assertFalse(Files.isReadable(file));
        try (AccountSignInTestSupport.LoopbackServer server =
                AccountSignInTestSupport.LoopbackServer.start()) {
            server.json("/v1/auth/device/start", 200, AccountSignInTestSupport.startBody(server.baseUrl()));
            server.json("/v1/auth/device/poll", 200,
                    AccountSignInTestSupport.fixture("device-poll.approved.json"));
            RemoteHttpTransport transport = new RemoteHttpTransport();
            AccountSignInTestSupport.FakeClock clock =
                    new AccountSignInTestSupport.FakeClock(1_700_000_000_000L);
            AccountSignInSession session = AccountSignInTestSupport.session(
                    transport, server.baseUrl(), clock, credentials, false,
                    (dir, token) -> {
                        saveStarted.countDown();
                        try {
                            if (!releaseSave.await(5, TimeUnit.SECONDS)) {
                                throw new IllegalStateException("save was not released");
                            }
                        } catch (InterruptedException interrupted) {
                            Thread.currentThread().interrupt();
                            throw new IllegalStateException("save wait interrupted", interrupted);
                        }
                        return CredentialsWriter.writeHostedAccountToken(dir, token);
                    });
            try {
                session.open();
                AccountSignInTestSupport.await(session.startSignIn());
                clock.advanceMillis(5_000L);
                var pendingSave = session.tickFuture();
                assertTrue(saveStarted.await(5, TimeUnit.SECONDS));
                assertEquals(AccountSignInView.AUTHORIZING, session.snapshot().view());
                session.cancel();
                releaseSave.countDown();
                AccountSignInTestSupport.await(pendingSave);
                assertEquals(AccountSignInView.SIGNED_OUT, session.snapshot().view());
                assertTrue(Files.exists(file));
                Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"));
                assertEquals(original, Files.readString(file, StandardCharsets.UTF_8));
                assertFalse(CredentialsFile.load(credentials).hasHostedAccountToken());
            } finally {
                releaseSave.countDown();
                if (Files.exists(file)) {
                    Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"));
                }
                session.close();
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Approved save writes the token and screen text never shows secrets")
    void approvedSaveOmitsSecretsFromScreenAndLogs() throws Exception {
        try (AccountSignInTestSupport.LoopbackServer server =
                AccountSignInTestSupport.LoopbackServer.start();
                LogCapture sessionLogs = LogCapture.attach(AccountSignInSession.class);
                LogCapture writerLogs = LogCapture.attach(CredentialsWriter.class)) {
            server.json("/v1/auth/device/start", 200, AccountSignInTestSupport.startBody(server.baseUrl()));
            server.json("/v1/auth/device/poll", 200,
                    AccountSignInTestSupport.fixture("device-poll.approved.json"));
            RemoteHttpTransport transport = new RemoteHttpTransport();
            AccountSignInTestSupport.FakeClock clock =
                    new AccountSignInTestSupport.FakeClock(1_700_000_000_000L);
            AccountSignInSession session = AccountSignInTestSupport.session(
                    transport, server.baseUrl(), clock, tempDir, false);
            try {
                session.open();
                AccountSignInSnapshot authorizing = AccountSignInTestSupport.await(session.startSignIn());
                clock.advanceMillis(5_000L);
                AccountSignInTestSupport.await(session.tickFuture());
                AccountSignInSnapshot saved = AccountSignInTestSupport.await(session.tickFuture());
                assertEquals(AccountSignInView.SUCCESS, saved.view());
                assertTrue(CredentialsFile.load(tempDir).hasHostedAccountToken());
                String visible = authorizing.visibleText() + "\n" + saved.visibleText()
                        + "\n" + sessionLogs.joined() + "\n" + writerLogs.joined()
                        + "\n" + saved;
                assertFalse(visible.contains(AccountSignInTestSupport.TOKEN));
                assertFalse(visible.contains(AccountSignInTestSupport.DEVICE_CODE));
            } finally {
                session.close();
                transport.close();
            }
        }
    }

    private void assertCancelPath(String path) throws Exception {
        CountDownLatch pollArrived = new CountDownLatch(1);
        CountDownLatch releasePoll = new CountDownLatch(1);
        try (AccountSignInTestSupport.LoopbackServer server =
                AccountSignInTestSupport.LoopbackServer.start()) {
            server.json("/v1/auth/device/start", 200, AccountSignInTestSupport.startBody(server.baseUrl()));
            server.on("/v1/auth/device/poll", exchange -> {
                pollArrived.countDown();
                try {
                    if (!releasePoll.await(5, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("poll was not released");
                    }
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("poll wait interrupted", interrupted);
                }
                AccountSignInTestSupport.LoopbackServer.write(
                        exchange, 200, AccountSignInTestSupport.fixture("device-poll.approved.json"));
            });
            Path credentials = tempDir.resolve(path);
            Files.createDirectories(credentials);
            String original = """
                    # Keep this file private. Never share it or include it in modpack exports.
                    hosted_account_token: ""
                    stability_api_key: "keep-me"
                    llm_api_key: ""
                    """;
            Files.writeString(credentials.resolve(CredentialsFile.FILE_NAME), original,
                    StandardCharsets.UTF_8);
            RemoteHttpTransport transport = new RemoteHttpTransport();
            AccountSignInTestSupport.FakeClock clock =
                    new AccountSignInTestSupport.FakeClock(1_700_000_000_000L);
            AccountSignInSession session = AccountSignInTestSupport.session(
                    transport, server.baseUrl(), clock, credentials, false);
            try {
                session.open();
                AccountSignInTestSupport.await(session.startSignIn());
                clock.advanceMillis(5_000L);
                var pendingPoll = session.tickFuture();
                assertTrue(pollArrived.await(5, TimeUnit.SECONDS));
                session.cancel();
                releasePoll.countDown();
                AccountSignInTestSupport.await(pendingPoll);
                clock.advanceMillis(5_000L);
                AccountSignInTestSupport.await(session.tickFuture());
                assertEquals(1, server.pollRequests.get());
                assertEquals(AccountSignInView.SIGNED_OUT, session.snapshot().view());
                assertEquals(original, Files.readString(
                        credentials.resolve(CredentialsFile.FILE_NAME), StandardCharsets.UTF_8));
                assertFalse(CredentialsFile.load(credentials).hasHostedAccountToken());
                String visible = session.snapshot().visibleText();
                assertFalse(visible.contains(AccountSignInTestSupport.TOKEN));
                assertFalse(visible.contains(AccountSignInTestSupport.DEVICE_CODE));
            } finally {
                releasePoll.countDown();
                session.close();
                transport.close();
            }
        }
    }

    private static void awaitNoLiveDeviceFlowThread() throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (AccountSignInTestSupport.liveDeviceFlowThread()) {
            if (System.nanoTime() >= deadline) {
                throw new IllegalStateException("device-flow thread still alive");
            }
            CountDownLatch pause = new CountDownLatch(1);
            if (!pause.await(10, TimeUnit.MILLISECONDS)) {
                continue;
            }
        }
    }

    private static void awaitBlockedPollThread() throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!pollThreadBlocked()) {
            if (System.nanoTime() >= deadline) {
                throw new IllegalStateException("poll thread did not block on the session lock");
            }
            CountDownLatch pause = new CountDownLatch(1);
            if (!pause.await(10, TimeUnit.MILLISECONDS)) {
                continue;
            }
        }
    }

    private static boolean pollThreadBlocked() {
        for (Thread thread : Thread.getAllStackTraces().keySet()) {
            if (thread.isAlive()
                    && AccountSignInSession.POLL_THREAD_NAME.equals(thread.getName())
                    && thread.getState() == Thread.State.BLOCKED) {
                return true;
            }
        }
        return false;
    }
}
