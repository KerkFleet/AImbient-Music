package com.kerkfleet.aimbientmusic.client.gui;

import java.io.IOException;
import java.net.URI;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.configuration.CredentialsFile;
import com.kerkfleet.aimbientmusic.configuration.CredentialsWriter;
import com.kerkfleet.aimbientmusic.contract.v1.AccountTier;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;
import com.kerkfleet.aimbientmusic.remote.RemoteLimits;
import com.kerkfleet.aimbientmusic.remote.hosted.DeviceFlowMessages;
import com.kerkfleet.aimbientmusic.remote.hosted.DeviceFlowSnapshot;
import com.kerkfleet.aimbientmusic.remote.hosted.HostedAccountSnapshot;
import com.kerkfleet.aimbientmusic.remote.hosted.HostedDeviceFlowClient;
import com.kerkfleet.aimbientmusic.remote.hosted.HostedTokenRevokeClient;
import com.kerkfleet.aimbientmusic.remote.hosted.SignInUrls;

/**
 * Device-flow session for the account sign-in screen. Opening makes no
 * request. HTTP, poll timing, and credential writes stay off the caller
 * thread. Cancel drops late approved results and writes nothing.
 */
public final class AccountSignInSession implements AutoCloseable {

    static final String POLL_THREAD_NAME = "aimbient-device-flow";
    static final String SIGN_OUT_THREAD_NAME = "aimbient-sign-out";
    private static final Logger LOGGER = LogManager.getLogger(AccountSignInSession.class);
    private static final long POLL_TICK_MS = 50L;
    private static final long POLL_STOP_WAIT_SECONDS = 5L;
    private static final String CLIENT_THREAD_NAME = "Render thread";
    private static final String REAPER_THREAD_NAME = "aimbient-signin-reaper";
    private static final Set<PosixFilePermission> OWNER_ONLY =
            PosixFilePermissions.fromString("rw-------");
    static final String SIGNED_OUT_NOTICE = "Signed out";
    static final String ACCOUNT_FREE = "Account: Free";
    static final String ACCOUNT_LIBRARY_PASS = "Account: Library Pass";
    static final String TOKEN_INVALID = "Saved account token is invalid";
    static final String STATUS_UNAVAILABLE = "Account status unavailable";
    static final String SUCCESS_SAVED = "Signed in — account saved";

    private final Path configDir;
    private final boolean hostedMode;
    private final boolean autoPoll;
    private final BrowserOpener browser;
    private final Consumer<String> clipboard;
    private final TokenWriter tokenWriter;
    private final Runnable afterSuccessfulSave;
    private final HostedDeviceFlowClient client;
    private final HostedTokenRevokeClient revokeClient;
    private final URI serverUrl;

    private final AtomicInteger sessionSeq = new AtomicInteger();
    private final AtomicBoolean saveStarted = new AtomicBoolean();
    private volatile AccountSignInSnapshot snapshot;
    private volatile boolean closed;
    private volatile boolean cancelled;
    private volatile boolean opened;
    private final Object pollerLock = new Object();
    private ScheduledExecutorService poller;
    private ScheduledExecutorService stoppingPoller;
    private volatile Thread pollThread;
    private volatile Thread stoppingPollThread;
    private String browserFailure = "";
    private CompletableFuture<AccountSignInSnapshot> saveFuture =
            CompletableFuture.completedFuture(null);
    private byte[] credentialsBeforeSave;
    private boolean credentialsFileExisted;
    private boolean saveCommitted;
    private Thread saverThread;
    private final AtomicBoolean signOutStarted = new AtomicBoolean();
    private volatile boolean signOutInFlight;
    private CompletableFuture<AccountSignInSnapshot> signOutFuture =
            CompletableFuture.completedFuture(null);
    private final List<Runnable> signOutFinishedCallbacks = new CopyOnWriteArrayList<>();
    private volatile Supplier<HostedAccountSnapshot> hostedAccount =
            HostedAccountSnapshot::unauthenticated;

    /**
     * @param transport HTTP transport
     * @param serverUrl hosted API base URL
     * @param nanoTime monotonic nanosecond clock
     * @param configDir Minecraft config directory
     * @param hostedMode true when connection mode is hosted
     * @param autoPoll true to run poll ticks on a daemon thread
     * @param browser opens a validated URI
     * @param clipboard copies text
     */
    public AccountSignInSession(
            RemoteHttpTransport transport,
            URI serverUrl,
            LongSupplier nanoTime,
            Path configDir,
            boolean hostedMode,
            boolean autoPoll,
            BrowserOpener browser,
            Consumer<String> clipboard) {
        this(transport, serverUrl, nanoTime, configDir, hostedMode, autoPoll, browser, clipboard,
                CredentialsWriter::writeHostedAccountToken, AccountSignInSession::noReload,
                RemoteLimits.REQUEST_TIMEOUT);
    }

    /**
     * @param transport HTTP transport
     * @param serverUrl hosted API base URL
     * @param nanoTime monotonic nanosecond clock
     * @param configDir Minecraft config directory
     * @param hostedMode true when connection mode is hosted
     * @param autoPoll true to run poll ticks on a daemon thread
     * @param browser opens a validated URI
     * @param clipboard copies text
     * @param afterSuccessfulSave runs off the caller thread after a committed save
     */
    public AccountSignInSession(
            RemoteHttpTransport transport,
            URI serverUrl,
            LongSupplier nanoTime,
            Path configDir,
            boolean hostedMode,
            boolean autoPoll,
            BrowserOpener browser,
            Consumer<String> clipboard,
            Runnable afterSuccessfulSave) {
        this(transport, serverUrl, nanoTime, configDir, hostedMode, autoPoll, browser, clipboard,
                CredentialsWriter::writeHostedAccountToken, afterSuccessfulSave,
                RemoteLimits.REQUEST_TIMEOUT);
    }

    /**
     * @param transport HTTP transport
     * @param serverUrl hosted API base URL
     * @param nanoTime monotonic nanosecond clock
     * @param configDir Minecraft config directory
     * @param hostedMode true when connection mode is hosted
     * @param autoPoll true to run poll ticks on a daemon thread
     * @param browser opens a validated URI
     * @param clipboard copies text
     * @param afterSuccessfulSave runs off the caller thread after a committed save or clear
     * @param revokeTimeout best-effort revoke timeout
     */
    public AccountSignInSession(
            RemoteHttpTransport transport,
            URI serverUrl,
            LongSupplier nanoTime,
            Path configDir,
            boolean hostedMode,
            boolean autoPoll,
            BrowserOpener browser,
            Consumer<String> clipboard,
            Runnable afterSuccessfulSave,
            Duration revokeTimeout) {
        this(transport, serverUrl, nanoTime, configDir, hostedMode, autoPoll, browser, clipboard,
                CredentialsWriter::writeHostedAccountToken, afterSuccessfulSave, revokeTimeout);
    }

    AccountSignInSession(
            RemoteHttpTransport transport,
            URI serverUrl,
            LongSupplier nanoTime,
            Path configDir,
            boolean hostedMode,
            boolean autoPoll,
            BrowserOpener browser,
            Consumer<String> clipboard,
            TokenWriter tokenWriter) {
        this(transport, serverUrl, nanoTime, configDir, hostedMode, autoPoll, browser, clipboard,
                tokenWriter, AccountSignInSession::noReload, RemoteLimits.REQUEST_TIMEOUT);
    }

    AccountSignInSession(
            RemoteHttpTransport transport,
            URI serverUrl,
            LongSupplier nanoTime,
            Path configDir,
            boolean hostedMode,
            boolean autoPoll,
            BrowserOpener browser,
            Consumer<String> clipboard,
            TokenWriter tokenWriter,
            Runnable afterSuccessfulSave) {
        this(transport, serverUrl, nanoTime, configDir, hostedMode, autoPoll, browser, clipboard,
                tokenWriter, afterSuccessfulSave, RemoteLimits.REQUEST_TIMEOUT);
    }

    AccountSignInSession(
            RemoteHttpTransport transport,
            URI serverUrl,
            LongSupplier nanoTime,
            Path configDir,
            boolean hostedMode,
            boolean autoPoll,
            BrowserOpener browser,
            Consumer<String> clipboard,
            TokenWriter tokenWriter,
            Runnable afterSuccessfulSave,
            Duration revokeTimeout) {
        Objects.requireNonNull(transport, "transport cannot be null");
        this.serverUrl = Objects.requireNonNull(serverUrl, "serverUrl cannot be null");
        Objects.requireNonNull(nanoTime, "nanoTime cannot be null");
        this.configDir = Objects.requireNonNull(configDir, "configDir cannot be null");
        this.hostedMode = hostedMode;
        this.autoPoll = autoPoll;
        this.browser = Objects.requireNonNull(browser, "browser cannot be null");
        this.clipboard = Objects.requireNonNull(clipboard, "clipboard cannot be null");
        this.tokenWriter = Objects.requireNonNull(tokenWriter, "tokenWriter cannot be null");
        this.afterSuccessfulSave = Objects.requireNonNull(
                afterSuccessfulSave, "afterSuccessfulSave cannot be null");
        this.client = new HostedDeviceFlowClient(transport, serverUrl, nanoTime);
        this.revokeClient = new HostedTokenRevokeClient(transport, serverUrl, revokeTimeout);
        this.snapshot = signedOutSnapshot();
    }

    /**
     * Seeds signed-in and success views from the live hosted account snapshot.
     * Reading the snapshot makes no network request.
     *
     * @param hostedAccount live hosted account snapshot supplier
     */
    public void useHostedAccount(Supplier<HostedAccountSnapshot> hostedAccount) {
        this.hostedAccount = Objects.requireNonNull(hostedAccount, "hostedAccount cannot be null");
    }

    /**
     * Opens the screen state from saved credentials. Makes no network request.
     *
     * @return snapshot after open
     */
    public synchronized AccountSignInSnapshot open() {
        opened = true;
        cancelled = false;
        signOutStarted.set(false);
        browserFailure = "";
        CredentialsFile credentials = CredentialsFile.load(configDir);
        if (credentials.hasHostedAccountToken()) {
            snapshot = signedInSnapshot(currentHostedAccount());
        } else {
            snapshot = signedOutSnapshot();
        }
        LOGGER.debug("Account sign-in view {}", snapshot.view());
        return snapshot;
    }

    /**
     * Current immutable view.
     *
     * @return snapshot
     */
    public AccountSignInSnapshot snapshot() {
        return snapshot;
    }

    /**
     * Starts one device-flow session. A previous active session is cancelled.
     *
     * @return future completed when start finishes
     */
    public CompletableFuture<AccountSignInSnapshot> startSignIn() {
        final int seq;
        final StoppedPoller stopped;
        synchronized (this) {
            if (closed) {
                return CompletableFuture.completedFuture(snapshot);
            }
            cancelled = false;
            saveStarted.set(false);
            signOutStarted.set(false);
            saveCommitted = false;
            browserFailure = "";
            seq = sessionSeq.incrementAndGet();
            snapshot = startingSnapshot();
            stopped = detachPoller();
            LOGGER.debug("Account sign-in view {}", AccountSignInView.STARTING);
        }
        finishPollerStop(stopped);
        return client.start().handle((flow, error) -> finishStart(seq, flow, error));
    }

    /**
     * Advances polls and save using the injected clock.
     *
     * @return snapshot after this tick
     */
    public synchronized AccountSignInSnapshot tick() {
        refreshHostedDisplayLocked();
        tickFuture();
        return snapshot;
    }

    /**
     * Starts a poll tick and completes when that tick's HTTP work finishes.
     *
     * @return snapshot future
     */
    public synchronized CompletableFuture<AccountSignInSnapshot> tickFuture() {
        if (closed || cancelled) {
            return CompletableFuture.completedFuture(snapshot);
        }
        AccountSignInView view = snapshot.view();
        if (view != AccountSignInView.STARTING && view != AccountSignInView.AUTHORIZING) {
            return CompletableFuture.completedFuture(snapshot);
        }
        int seq = sessionSeq.get();
        return client.tick().handle((flow, error) -> {
            synchronized (AccountSignInSession.this) {
                applyFlowLocked(seq, flow == null ? client.snapshot() : flow);
                return snapshot;
            }
        }).thenCompose(ignored -> {
            synchronized (AccountSignInSession.this) {
                if (!saveFuture.isDone()) {
                    return saveFuture;
                }
                return CompletableFuture.completedFuture(snapshot);
            }
        });
    }

    /**
     * Cancels an in-flight session. Late approved results are dropped.
     * Minecraft client-thread callers return without waiting for the poll
     * thread to die. Other callers wait until that thread has stopped.
     */
    public void cancel() {
        cancelled = true;
        sessionSeq.incrementAndGet();
        saveStarted.set(false);
        client.cancel();
        StoppedPoller stopped = detachPoller();
        if (!signOutInFlight) {
            snapshot = signedOutSnapshot();
        }
        LOGGER.debug("Account sign-in cancelled");
        finishPollerStop(stopped);
    }

    /**
     * Copies the user code when authorizing.
     *
     * @return true when a code was copied
     */
    public synchronized boolean copyCode() {
        String code = snapshot.userCode();
        if (snapshot.view() != AccountSignInView.AUTHORIZING || code == null || code.isBlank()) {
            return false;
        }
        clipboard.accept(code);
        return true;
    }

    /**
     * Copies the complete verification link when URLs are valid.
     *
     * @return true when a link was copied
     */
    public synchronized boolean copyLink() {
        if (snapshot.view() != AccountSignInView.AUTHORIZING || !snapshot.verificationUrlsValid()) {
            return false;
        }
        String link = client.snapshot().verificationUriComplete();
        if (link == null || link.isBlank()) {
            return false;
        }
        clipboard.accept(link);
        return true;
    }

    /**
     * Opens the complete verification link in the system browser.
     *
     * @return true when the browser accepted the URI
     */
    public synchronized boolean openBrowser() {
        if (snapshot.view() != AccountSignInView.AUTHORIZING || !snapshot.verificationUrlsValid()) {
            return false;
        }
        Optional<URI> uri = SignInUrls.parseLink(client.snapshot().verificationUriComplete(), serverUrl);
        if (uri.isEmpty()) {
            snapshot = authorizingSnapshot(client.snapshot(), DeviceFlowMessages.LINK_UNVERIFIED);
            return false;
        }
        boolean openedBrowser = openUri(uri.get());
        if (!openedBrowser) {
            browserFailure = "Could not open a browser. Use Copy Link instead.";
            snapshot = authorizingSnapshot(client.snapshot(), browserFailure);
        }
        return openedBrowser;
    }

    /**
     * Opens the hosted account page after origin validation.
     *
     * @return true when the browser accepted the URI
     */
    public synchronized boolean openAccountPage() {
        Optional<URI> uri = SignInUrls.accountPage(serverUrl);
        if (uri.isEmpty()) {
            return false;
        }
        return openUri(uri.get());
    }

    /**
     * Best-effort revoke, then always clear the local hosted token. HTTP, disk
     * I/O, and the revoke wait stay off the caller thread. Minecraft client
     * thread callers return immediately.
     *
     * @return future completed after the local token is cleared
     */
    public CompletableFuture<AccountSignInSnapshot> signOut() {
        CompletableFuture<AccountSignInSnapshot> future = new CompletableFuture<>();
        synchronized (this) {
            if (closed || snapshot.view() != AccountSignInView.SIGNED_IN) {
                future.complete(snapshot);
                return future;
            }
            if (!signOutStarted.compareAndSet(false, true)) {
                return signOutFuture.thenApply(current -> current);
            }
            signOutFuture = future;
            signOutInFlight = true;
            LOGGER.debug("Account sign-out started");
        }
        Thread worker = new Thread(() -> finishSignOut(future), SIGN_OUT_THREAD_NAME);
        worker.setDaemon(true);
        worker.start();
        return future;
    }

    /**
     * True while revoke, local clear, or credential reload is still running.
     *
     * @return whether sign-out work is in flight
     */
    public boolean signOutInFlight() {
        return signOutInFlight;
    }

    /**
     * Runs {@code callback} after in-flight sign-out finishes. If none is
     * running, the callback runs immediately.
     *
     * @param callback work that must wait for sign-out, such as closing HTTP
     */
    public void whenSignOutFinished(Runnable callback) {
        Objects.requireNonNull(callback, "callback cannot be null");
        synchronized (this) {
            if (!signOutInFlight) {
                callback.run();
                return;
            }
            signOutFinishedCallbacks.add(callback);
        }
    }

    /**
     * True when a poll thread is alive.
     *
     * @return whether the device-flow poll thread is running
     */
    public boolean hasLivePollThread() {
        Thread current = pollThread;
        if (current != null && current.isAlive()) {
            return true;
        }
        Thread stopping = stoppingPollThread;
        if (stopping != null && stopping.isAlive()) {
            return true;
        }
        synchronized (pollerLock) {
            if (poller != null && !poller.isShutdown()) {
                return true;
            }
            return stoppingPoller != null && !stoppingPoller.isTerminated();
        }
    }

    /**
     * True after {@link #open()} and before close.
     *
     * @return open state
     */
    public boolean isOpen() {
        return opened && !closed;
    }

    @Override
    public void close() {
        synchronized (this) {
            if (closed) {
                return;
            }
        }
        cancel();
        synchronized (this) {
            if (closed) {
                return;
            }
            closed = true;
            opened = false;
            client.close();
        }
    }

    private AccountSignInSnapshot finishStart(int seq, DeviceFlowSnapshot flow, Throwable error) {
        StoppedPoller leftover;
        boolean startPoller;
        synchronized (this) {
            if (!isCurrent(seq)) {
                return snapshot;
            }
            if (error != null || flow == null) {
                snapshot = failureSnapshot("Could not reach the hosted service.");
                leftover = detachPoller();
                startPoller = false;
            } else {
                applyFlowLocked(seq, flow);
                startPoller = snapshot.view() == AccountSignInView.AUTHORIZING;
                leftover = startPoller ? currentStoppingPoller() : detachPoller();
            }
        }
        if (startPoller) {
            awaitPollerUntilStopped(leftover);
            synchronized (this) {
                if (isCurrent(seq) && snapshot.view() == AccountSignInView.AUTHORIZING) {
                    startPollerLocked();
                }
                return snapshot;
            }
        }
        finishPollerStop(leftover);
        synchronized (this) {
            return snapshot;
        }
    }

    private void applyFlowLocked(int seq, DeviceFlowSnapshot flow) {
        if (!isCurrent(seq) || flow == null) {
            return;
        }
        switch (flow.state()) {
            case STARTING -> snapshot = startingSnapshot();
            case AUTHORIZING -> snapshot = authorizingSnapshot(flow, statusFor(flow));
            case SAVING -> beginSaveLocked(seq, flow);
            case EXPIRED -> {
                snapshot = failureSnapshot("The code expired. Start sign-in again.");
                detachPoller();
            }
            case DENIED -> {
                snapshot = failureSnapshot("Sign-in was denied in the browser.");
                detachPoller();
            }
            case ERROR -> {
                snapshot = failureSnapshot(failureText(flow.statusText()));
                detachPoller();
            }
            case CANCELLED, IDLE -> {
                if (!cancelled) {
                    snapshot = signedOutSnapshot();
                }
            }
        }
    }

    private void beginSaveLocked(int seq, DeviceFlowSnapshot flow) {
        if (!saveStarted.compareAndSet(false, true)) {
            return;
        }
        String token = flow.token();
        detachPoller();
        snapshot = authorizingSnapshot(flow, "Waiting for approval in browser...");
        CompletableFuture<AccountSignInSnapshot> future = new CompletableFuture<>();
        saveFuture = future;
        Thread previous = saverThread;
        Thread saver = new Thread(
                () -> finishSave(seq, token, future, previous), POLL_THREAD_NAME + "-save");
        saver.setDaemon(true);
        saverThread = saver;
        saver.start();
    }

    private void finishSave(
            int seq,
            String token,
            CompletableFuture<AccountSignInSnapshot> future,
            Thread previous) {
        joinPreviousSave(previous);
        try {
            if (token == null) {
                synchronized (this) {
                    if (isCurrent(seq) && !cancelled) {
                        snapshot = saveFailedSnapshot("invalid token");
                    }
                }
                return;
            }
            synchronized (this) {
                if (!isCurrent(seq) || cancelled) {
                    return;
                }
            }
            captureCredentialsBeforeSave();
            synchronized (this) {
                if (!isCurrent(seq) || cancelled) {
                    return;
                }
            }
            CredentialsWriter.Result result = tokenWriter.write(configDir, token);
            boolean restore;
            synchronized (this) {
                restore = !isCurrent(seq) || cancelled;
                if (!restore) {
                    if (result.success()) {
                        snapshot = successSnapshot();
                        saveCommitted = true;
                    } else {
                        snapshot = saveFailedSnapshot(result.reason());
                    }
                    LOGGER.debug("Account sign-in view {}", snapshot.view());
                }
            }
            if (restore) {
                restoreCredentialsAfterCancelledSave();
            } else if (result.success()) {
                applySavedCredentials();
                synchronized (this) {
                    if (isCurrent(seq) && !cancelled
                            && snapshot.view() == AccountSignInView.SUCCESS
                            && snapshot.saveFailureReason().isBlank()) {
                        snapshot = successSnapshot();
                    }
                }
            }
        } catch (RuntimeException failure) {
            LOGGER.debug("Account sign-in save failed");
            synchronized (this) {
                if (isCurrent(seq) && !cancelled) {
                    snapshot = saveFailedSnapshot("not writable");
                }
            }
            restoreCredentialsAfterCancelledSave();
        } finally {
            future.complete(snapshot);
        }
    }

    private void finishSignOut(CompletableFuture<AccountSignInSnapshot> future) {
        try {
            String token = CredentialsFile.load(configDir).hostedAccountToken();
            if (token != null && !token.isBlank()) {
                awaitRevoke(token);
            }
            CredentialsWriter.Result cleared = CredentialsWriter.clearHostedAccountToken(configDir);
            if (cleared.success()) {
                synchronized (this) {
                    snapshot = signedOutAfterSignOutSnapshot();
                    LOGGER.debug("Account sign-in view {}", snapshot.view());
                }
                applySavedCredentials();
            } else {
                LOGGER.debug("Account sign-out could not clear the local token");
            }
        } catch (RuntimeException failure) {
            LOGGER.debug("Account sign-out failed");
        } finally {
            List<Runnable> callbacks;
            synchronized (this) {
                signOutInFlight = false;
                callbacks = List.copyOf(signOutFinishedCallbacks);
                signOutFinishedCallbacks.clear();
            }
            future.complete(snapshot);
            for (Runnable callback : callbacks) {
                try {
                    callback.run();
                } catch (RuntimeException failure) {
                    LOGGER.debug("Account sign-out completion callback failed");
                }
            }
        }
    }

    private void awaitRevoke(String token) {
        try {
            revokeClient.revoke(token).join();
        } catch (RuntimeException failure) {
            LOGGER.debug("Hosted token revoke did not complete");
        }
    }

    private void applySavedCredentials() {
        try {
            afterSuccessfulSave.run();
        } catch (RuntimeException failure) {
            LOGGER.debug("Could not apply saved hosted credentials");
        }
    }

    private static void noReload() {
    }

    private static void joinPreviousSave(Thread previous) {
        if (previous == null || previous == Thread.currentThread()) {
            return;
        }
        try {
            previous.join();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private void captureCredentialsBeforeSave() {
        Path file = configDir.resolve(CredentialsFile.FILE_NAME);
        boolean existed = Files.isRegularFile(file);
        byte[] previous = null;
        if (existed) {
            try {
                previous = Files.readAllBytes(file);
            } catch (IOException | RuntimeException failure) {
                LOGGER.debug("Could not snapshot credentials before save");
            }
        }
        synchronized (this) {
            credentialsFileExisted = existed;
            credentialsBeforeSave = previous;
        }
    }

    private void restoreCredentialsAfterCancelledSave() {
        final boolean existed;
        final byte[] previous;
        synchronized (this) {
            if (saveCommitted) {
                return;
            }
            existed = credentialsFileExisted;
            previous = credentialsBeforeSave;
        }
        Path file = configDir.resolve(CredentialsFile.FILE_NAME);
        try {
            if (!existed) {
                Files.deleteIfExists(file);
                return;
            }
            if (previous == null) {
                return;
            }
            Files.write(file, previous);
            restrictOwnerOnly(file);
        } catch (IOException | RuntimeException failure) {
            LOGGER.warn("Could not restore credentials after a cancelled sign-in save");
        }
    }

    private static void restrictOwnerOnly(Path file) {
        if (!FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            return;
        }
        try {
            Files.setPosixFilePermissions(file, OWNER_ONLY);
        } catch (IOException | RuntimeException failure) {
            LOGGER.debug("Could not restore owner-only credentials permissions");
        }
    }

    private boolean openUri(URI uri) {
        try {
            return browser.open(uri);
        } catch (RuntimeException failure) {
            LOGGER.debug("Could not open a browser");
            return false;
        }
    }

    private boolean isCurrent(int seq) {
        return !closed && !cancelled && seq == sessionSeq.get();
    }

    private void startPollerLocked() {
        if (!autoPoll) {
            return;
        }
        synchronized (pollerLock) {
            if (poller != null) {
                return;
            }
            if (stoppingPollThread != null && stoppingPollThread.isAlive()) {
                return;
            }
            poller = Executors.newSingleThreadScheduledExecutor(this::newPollThread);
            poller.scheduleAtFixedRate(this::pollTick, POLL_TICK_MS, POLL_TICK_MS, TimeUnit.MILLISECONDS);
        }
    }

    private void pollTick() {
        try {
            tick();
        } catch (RuntimeException failure) {
            LOGGER.debug("Account sign-in poll tick failed");
        }
    }

    private void stopPollerLocked() {
        if (poller == null) {
            return;
        }
        poller.shutdownNow();
        stoppingPoller = poller;
        stoppingPollThread = pollThread;
        poller = null;
        pollThread = null;
    }

    private StoppedPoller detachPoller() {
        synchronized (pollerLock) {
            stopPollerLocked();
            clearStoppedPollerIfDeadLocked();
            return currentStoppingPollerLocked();
        }
    }

    private StoppedPoller currentStoppingPoller() {
        synchronized (pollerLock) {
            clearStoppedPollerIfDeadLocked();
            return currentStoppingPollerLocked();
        }
    }

    private StoppedPoller currentStoppingPollerLocked() {
        return new StoppedPoller(stoppingPoller, stoppingPollThread);
    }

    private void finishPollerStop(StoppedPoller stopped) {
        if (stopped == null || stopped.executor == null) {
            return;
        }
        if (minecraftClientThread() || Thread.currentThread() == stopped.thread) {
            reapPollerAsync(stopped);
            return;
        }
        awaitPollerUntilStopped(stopped);
    }

    private void reapPollerAsync(StoppedPoller stopped) {
        Thread reaper = new Thread(() -> awaitPollerUntilStopped(stopped), REAPER_THREAD_NAME);
        reaper.setDaemon(true);
        reaper.start();
    }

    private void awaitPollerUntilStopped(StoppedPoller stopped) {
        if (stopped == null || stopped.executor == null) {
            return;
        }
        try {
            if (!stopped.executor.awaitTermination(POLL_STOP_WAIT_SECONDS, TimeUnit.SECONDS)) {
                LOGGER.debug("Account sign-in poll thread did not stop");
            }
            Thread thread = stopped.thread;
            if (thread != null && thread != Thread.currentThread()) {
                thread.join(TimeUnit.SECONDS.toMillis(POLL_STOP_WAIT_SECONDS));
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
        synchronized (pollerLock) {
            clearStoppedPollerIfDeadLocked();
        }
    }

    private void clearStoppedPollerIfDeadLocked() {
        Thread stopping = stoppingPollThread;
        if (stopping != null && stopping.isAlive()) {
            return;
        }
        if (stoppingPoller != null && !stoppingPoller.isTerminated()) {
            return;
        }
        stoppingPoller = null;
        stoppingPollThread = null;
    }

    private Thread newPollThread(Runnable runnable) {
        Thread thread = new Thread(runnable, POLL_THREAD_NAME);
        thread.setDaemon(true);
        pollThread = thread;
        return thread;
    }

    private static boolean minecraftClientThread() {
        return CLIENT_THREAD_NAME.equals(Thread.currentThread().getName());
    }

    private AccountSignInSnapshot signedOutSnapshot() {
        return signedOutSnapshot("");
    }

    private AccountSignInSnapshot signedOutAfterSignOutSnapshot() {
        return signedOutSnapshot(SIGNED_OUT_NOTICE);
    }

    private AccountSignInSnapshot signedOutSnapshot(String notice) {
        List<String> lines = new ArrayList<>();
        lines.add("AImbient Music Account");
        if (notice != null && !notice.isBlank()) {
            lines.add(notice);
        }
        lines.add("Sign in through your browser to link your optional hosted account.");
        lines.add("Creator-Funded Catalog, Local, and Bring Your Own Keys (BYOK)");
        lines.add("work without an account.");
        if (!hostedMode) {
            lines.add("This account is only used in Hosted mode.");
        }
        return new AccountSignInSnapshot(
                AccountSignInView.SIGNED_OUT,
                hostedMode,
                false,
                false,
                null,
                "",
                notice == null ? "" : notice,
                "",
                "",
                lines,
                List.of("Start Sign In", "Back"));
    }

    private AccountSignInSnapshot startingSnapshot() {
        return new AccountSignInSnapshot(
                AccountSignInView.STARTING,
                hostedMode,
                false,
                false,
                null,
                "",
                "Contacting the hosted service...",
                "",
                "",
                List.of("AImbient Music Account", "Contacting the hosted service..."),
                List.of("Cancel"));
    }

    private AccountSignInSnapshot authorizingSnapshot(DeviceFlowSnapshot flow, String status) {
        String expires = formatExpires(flow.remainingMillis());
        List<String> lines = new ArrayList<>();
        lines.add("Enter this code in your browser:");
        if (flow.userCode() != null) {
            lines.add(flow.userCode());
        }
        lines.add("Code expires in " + expires);
        lines.add(status);
        return new AccountSignInSnapshot(
                AccountSignInView.AUTHORIZING,
                hostedMode,
                false,
                flow.verificationUrlsValid(),
                flow.userCode(),
                expires,
                status,
                "",
                "",
                lines,
                List.of("Open Browser", "Copy Code", "Copy Link", "Cancel"));
    }

    private AccountSignInSnapshot successSnapshot() {
        String tier = successTierLine(currentHostedAccount());
        List<String> lines = new ArrayList<>();
        lines.add(SUCCESS_SAVED);
        if (!tier.isBlank()) {
            lines.add(tier);
        }
        return new AccountSignInSnapshot(
                AccountSignInView.SUCCESS,
                hostedMode,
                TOKEN_INVALID.equals(tier),
                false,
                null,
                "",
                tier,
                "",
                "",
                lines,
                List.of("Done"));
    }

    private AccountSignInSnapshot saveFailedSnapshot(String reason) {
        String mapped = saveReasonText(reason);
        return new AccountSignInSnapshot(
                AccountSignInView.SUCCESS,
                hostedMode,
                false,
                false,
                null,
                "",
                "",
                "",
                mapped,
                List.of(
                        "Could not save the account token. Your credentials file was not changed.",
                        mapped),
                List.of("Done"));
    }

    private AccountSignInSnapshot failureSnapshot(String text) {
        return new AccountSignInSnapshot(
                AccountSignInView.FAILURE,
                hostedMode,
                false,
                false,
                null,
                "",
                "",
                text,
                "",
                List.of(text),
                List.of("Start Sign In", "Back"));
    }

    private AccountSignInSnapshot signedInSnapshot(HostedAccountSnapshot hosted) {
        boolean tokenInvalid = hosted != null && hosted.tokenInvalid();
        String status = accountStatusLine(hosted);
        List<String> lines = new ArrayList<>();
        lines.add("Account linked");
        lines.add(status);
        if (!hostedMode) {
            lines.add("This account is only used in Hosted mode.");
        }
        lines.add("Opens in your browser. If the page is unavailable, "
                + "manage your account on the AImbient Music website.");
        List<String> buttons = new ArrayList<>();
        buttons.add("Open Account Page");
        if (tokenInvalid) {
            buttons.add("Sign In Again");
        }
        buttons.add("Sign Out");
        buttons.add("Back");
        return new AccountSignInSnapshot(
                AccountSignInView.SIGNED_IN,
                hostedMode,
                tokenInvalid,
                false,
                null,
                "",
                status,
                "",
                "",
                lines,
                buttons);
    }

    private void refreshHostedDisplayLocked() {
        if (closed || cancelled || snapshot == null) {
            return;
        }
        AccountSignInView view = snapshot.view();
        if (view == AccountSignInView.SIGNED_IN) {
            snapshot = signedInSnapshot(currentHostedAccount());
            return;
        }
        if (view == AccountSignInView.SUCCESS && snapshot.saveFailureReason().isBlank()) {
            snapshot = successSnapshot();
        }
    }

    private HostedAccountSnapshot currentHostedAccount() {
        try {
            HostedAccountSnapshot hosted = hostedAccount.get();
            return hosted == null ? HostedAccountSnapshot.unauthenticated() : hosted;
        } catch (RuntimeException failure) {
            LOGGER.debug("Could not read the live hosted account snapshot");
            return HostedAccountSnapshot.unauthenticated();
        }
    }

    static String accountStatusLine(HostedAccountSnapshot hosted) {
        String tier = successTierLine(hosted);
        return tier.isBlank() ? STATUS_UNAVAILABLE : tier;
    }

    static String successTierLine(HostedAccountSnapshot hosted) {
        if (hosted == null) {
            return "";
        }
        if (hosted.tokenInvalid()) {
            return TOKEN_INVALID;
        }
        if (!hosted.authenticated()) {
            return "";
        }
        if (hosted.tier() == AccountTier.LIBRARY_PASS) {
            return ACCOUNT_LIBRARY_PASS;
        }
        return ACCOUNT_FREE;
    }

    private static String statusFor(DeviceFlowSnapshot flow) {
        if (!flow.verificationUrlsValid()) {
            return "The sign-in link could not be verified.";
        }
        String status = flow.statusText();
        if (DeviceFlowMessages.SLOWING_DOWN.equals(status)) {
            return status;
        }
        if (DeviceFlowMessages.POLL_RATE_LIMITED.equals(status)) {
            return status;
        }
        if (DeviceFlowMessages.LINK_UNVERIFIED.equals(status)) {
            return status;
        }
        return "Waiting for approval in browser...";
    }

    private static String failureText(String status) {
        if (DeviceFlowMessages.START_RATE_LIMITED.equals(status)) {
            return status;
        }
        if (DeviceFlowMessages.EXPIRED.equals(status) || DeviceFlowMessages.DENIED.equals(status)) {
            return status;
        }
        return "Could not reach the hosted service.";
    }

    private static String saveReasonText(String reason) {
        if ("unreadable".equals(reason)) {
            return "The credentials file is unreadable.";
        }
        if ("malformed".equals(reason) || "not a mapping".equals(reason)) {
            return "The credentials file is malformed.";
        }
        return "The credentials file is not writable.";
    }

    static String formatExpires(long remainingMillis) {
        long totalSeconds = Math.max(0L, remainingMillis / 1000L);
        long minutes = totalSeconds / 60L;
        long seconds = totalSeconds % 60L;
        return minutes + ":" + (seconds < 10 ? "0" : "") + seconds;
    }

    /**
     * Opens a validated browser URI.
     */
    @FunctionalInterface
    public interface BrowserOpener {
        /**
         * @param uri validated URI
         * @return true when the platform accepted the open request
         */
        boolean open(URI uri);
    }

    /**
     * Writes the approved hosted account token.
     */
    @FunctionalInterface
    interface TokenWriter {
        /**
         * @param configDir Minecraft config directory
         * @param token approved account token
         * @return write result
         */
        CredentialsWriter.Result write(Path configDir, String token);
    }

    private record StoppedPoller(ScheduledExecutorService executor, Thread thread) {
    }
}
