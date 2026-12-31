package com.kerkfleet.aimbientmusic;

import java.net.URI;
import java.nio.file.Path;
import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.configuration.ConnectionConfig;
import com.kerkfleet.aimbientmusic.configuration.ConnectionMode;
import com.kerkfleet.aimbientmusic.configuration.CredentialsFile;
import com.kerkfleet.aimbientmusic.configuration.FreePackDownloadConsent;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.configuration.PlayerSettings;
import com.kerkfleet.aimbientmusic.configuration.StatusModeLine;
import com.kerkfleet.aimbientmusic.contract.v1.CatalogV1;
import com.kerkfleet.aimbientmusic.domain.models.GenerationAvailability;
import com.kerkfleet.aimbientmusic.domain.models.GenerationPort;
import com.kerkfleet.aimbientmusic.domain.models.NoGeneration;
import com.kerkfleet.aimbientmusic.domain.models.SessionErrorHub;
import com.kerkfleet.aimbientmusic.domain.models.TrackLibraryPort;
import com.kerkfleet.aimbientmusic.generation.ByokHourlyGenerationCap;
import com.kerkfleet.aimbientmusic.generation.CompletingGenerationPort;
import com.kerkfleet.aimbientmusic.generation.GenerationBudgetGate;
import com.kerkfleet.aimbientmusic.generation.LastSelectLibrary;
import com.kerkfleet.aimbientmusic.library.CompositeTrackLibrary;
import com.kerkfleet.aimbientmusic.library.FreePackTrackCache;
import com.kerkfleet.aimbientmusic.library.LocalTrackLibrary;
import com.kerkfleet.aimbientmusic.library.SessionTrackCache;
import com.kerkfleet.aimbientmusic.remote.RemoteBackoff;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;
import com.kerkfleet.aimbientmusic.remote.catalog.CatalogFetchResult;
import com.kerkfleet.aimbientmusic.remote.catalog.FreePackCatalogClient;
import com.kerkfleet.aimbientmusic.remote.hosted.EffectiveGenerationClamp;
import com.kerkfleet.aimbientmusic.remote.hosted.HostedAccountSnapshot;
import com.kerkfleet.aimbientmusic.remote.hosted.HostedFlagReporter;
import com.kerkfleet.aimbientmusic.remote.hosted.HostedGeneratedIndex;
import com.kerkfleet.aimbientmusic.remote.hosted.HostedGenerationPort;
import com.kerkfleet.aimbientmusic.remote.llm.LlmDirector;
import com.kerkfleet.aimbientmusic.remote.stability.StabilityGenerationPort;
import com.kerkfleet.aimbientmusic.remote.stability.StabilityUris;

/**
 * Production connection-mode wiring for {@link MusicSystemManager}.
 *
 * {@code LOCAL_ONLY} never constructs a remote executor. Hosted and BYOK start
 * HTTP only on session start. Catalog and account retries use exponential
 * backoff. This class never imports Minecraft client types.
 */
public final class ProductionMusicRuntime implements AutoCloseable {

    private static final Logger LOGGER = LogManager.getLogger(ProductionMusicRuntime.class);

    private final Path configDirectory;
    private final IConfigurationManager configManager;
    private final Clock clock;
    private final LongSupplier nanoTime;
    private final Random libraryRandom;
    private final Random gateRandom;
    private final URI stabilityBase;
    private final RemoteBackoff catalogBackoff;
    private final SessionErrorHub sessionErrors = new SessionErrorHub();

    private ConnectionConfig connection;
    private CredentialsFile credentials;
    private LocalTrackLibrary localLibrary;
    private CompositeTrackLibrary compositeLibrary;
    private LastSelectLibrary lastSelectLibrary;
    private FreePackTrackCache freePackCache;
    private SessionTrackCache sessionCache;
    private RemoteHttpTransport transport;
    private FreePackCatalogClient catalogClient;
    private HostedGenerationPort hostedGeneration;
    private HostedGeneratedIndex hostedGenerated;
    private HostedFlagReporter hostedFlagReporter;
    private StabilityGenerationPort stabilityGeneration;
    private ByokHourlyGenerationCap byokHourlyCap;
    private GenerationBudgetGate budgetGate;
    private GenerationPort generation;
    private TrackLibraryPort library;
    private boolean sessionActive;
    private boolean catalogOffline;
    private boolean remoteClosed = true;
    private final AtomicBoolean catalogRefreshInFlight = new AtomicBoolean(false);
    private final AtomicBoolean remoteWorkQueued = new AtomicBoolean(false);
    private final AtomicBoolean catalogRefreshPending = new AtomicBoolean(false);
    private volatile boolean pendingForceRefresh;
    private volatile boolean catalogRefreshSucceeded;
    private volatile long lastCatalogSuccessNanos;
    private volatile long catalogAttemptStartNanos;

    ProductionMusicRuntime(
            Path configDirectory,
            IConfigurationManager configManager,
            Clock clock,
            Random libraryRandom,
            Random gateRandom,
            URI stabilityBase) {
        this.configDirectory = Objects.requireNonNull(configDirectory, "configDirectory");
        this.configManager = configManager;
        this.clock = clock == null ? Clock.systemUTC() : clock;
        this.nanoTime = () -> TimeUnit.MILLISECONDS.toNanos(this.clock.millis());
        this.libraryRandom = libraryRandom == null ? new Random() : libraryRandom;
        this.gateRandom = gateRandom == null ? new Random() : gateRandom;
        this.stabilityBase = stabilityBase == null ? StabilityUris.PRODUCTION_ORIGIN : stabilityBase;
        this.catalogBackoff = new RemoteBackoff(nanoTime);
        wireFromConfig();
    }

    ConnectionMode mode() {
        return connection.mode();
    }

    boolean sessionActive() {
        return sessionActive;
    }

    /**
     * Reloads the credentials snapshot. An idle runtime also rewires ports so
     * the next session start uses the saved token. An active BYOK or Local Only
     * session keeps its current ports and makes no hosted call.
     */
    void reloadHostedCredentialsSnapshot() {
        if (sessionActive) {
            credentials = CredentialsFile.load(configDirectory);
            return;
        }
        applyPendingModeIfIdle();
    }

    TrackLibraryPort library() {
        return library;
    }

    GenerationPort generation() {
        return generation;
    }

    HostedGenerationPort hostedGeneration() {
        return hostedGeneration;
    }

    /**
     * Queues a hosted flag report after a local flag. Never blocks the caller.
     *
     * @param trackId flagged track id
     */
    void reportHostedFlag(String trackId) {
        HostedFlagReporter reporter = hostedFlagReporter;
        if (reporter != null) {
            reporter.reportAfterLocalFlag(trackId);
        }
    }

    /**
     * True when no hosted flag report is queued or in flight.
     *
     * @return idle state
     */
    boolean hostedFlagReportsIdle() {
        HostedFlagReporter reporter = hostedFlagReporter;
        return reporter == null || reporter.idle();
    }

    /**
     * Reloads hosted-generated origin ids off the caller thread.
     */
    private void queueHostedGeneratedLoad() {
        HostedGeneratedIndex index = hostedGenerated;
        RemoteHttpTransport current = transport;
        if (index == null || current == null) {
            return;
        }
        try {
            current.execute(index::load);
        } catch (RuntimeException ex) {
            LOGGER.debug("Could not queue hosted-generated origin load: {}", ex.getMessage());
        }
    }

    GenerationBudgetGate budgetGate() {
        return budgetGate;
    }

    LocalTrackLibrary localLibrary() {
        return localLibrary;
    }

    CompositeTrackLibrary compositeLibrary() {
        return compositeLibrary;
    }

    RemoteHttpTransport transport() {
        return transport;
    }

    boolean hasPlayableMusic() {
        if (connection.mode() == ConnectionMode.LOCAL_ONLY) {
            return localLibrary != null && !localLibrary.indexedTracks().isEmpty();
        }
        if (compositeLibrary != null && compositeLibrary.hasOnDiskPlayable()) {
            return true;
        }
        return compositeLibrary != null && compositeLibrary.hasCatalogCandidates() && !catalogOffline;
    }

    boolean generationUnavailable() {
        if (connection.mode() == ConnectionMode.LOCAL_ONLY) {
            return false;
        }
        int saved = PlayerSettings.load(configManager).generationFrequency();
        if (saved <= 0) {
            return false;
        }
        if (connection.mode() == ConnectionMode.BYOK_STABILITY) {
            if (credentials.stabilityApiKey().isBlank()) {
                return false;
            }
            return generation == null
                    || generation.availability() != GenerationAvailability.AVAILABLE;
        }
        if (credentials.hostedAccountToken().isBlank() || connection.serverUrl().isEmpty()) {
            return false;
        }
        HostedAccountSnapshot snapshot = hostedSnapshot();
        return EffectiveGenerationClamp.mustClamp(snapshot)
                || EffectiveGenerationClamp.effectiveFrequency(saved, snapshot) <= 0;
    }

    String modeLine() {
        boolean onDisk = hasOnDiskPlayable();
        boolean offline = connection.mode() != ConnectionMode.LOCAL_ONLY
                && (connection.treatedAsOffline() || catalogOffline);
        return StatusModeLine.format(
                connection.mode(),
                hostedSnapshot(),
                connection.mode() == ConnectionMode.BYOK_STABILITY
                        && credentials.stabilityApiKey().isBlank(),
                offline,
                onDisk,
                generationUnavailable());
    }

    void startSession() {
        if (sessionActive) {
            return;
        }
        reloadConnection();
        if (remoteClosed || library == null) {
            disposePorts();
            wireFromConfig();
        }
        sessionActive = true;
        catalogOffline = connection.treatedAsOffline();
        catalogRefreshSucceeded = false;
        queueHostedGeneratedLoad();
        if (hostedFlagReporter != null) {
            hostedFlagReporter.endSession();
        }
        logByokLlmDirectorStatus();
        ensureLibraryScanners();
        if (compositeLibrary != null) {
            compositeLibrary.startSession();
        }
        if (connection.mode() == ConnectionMode.LOCAL_ONLY) {
            return;
        }
        if (!connection.allowsFreePackDownload()
                && connection.mode() == ConnectionMode.HOSTED) {
            return;
        }
        ensureRemote();
        scheduleRemoteRefresh(true);
    }

    void endSession() {
        if (!sessionActive) {
            return;
        }
        sessionActive = false;
        cancelGeneration();
        if (hostedFlagReporter != null) {
            hostedFlagReporter.endSession();
        }
        hostedGeneration = null;
        persistCaches();
        closeRemote();
        catalogRefreshInFlight.set(false);
        remoteWorkQueued.set(false);
        catalogRefreshPending.set(false);
        pendingForceRefresh = false;
        catalogRefreshSucceeded = false;
    }

    boolean remoteRefreshSettled() {
        return !remoteWorkQueued.get()
                && !catalogRefreshInFlight.get()
                && !catalogRefreshPending.get()
                && !pendingForceRefresh;
    }

    void tickRemote() {
        if (!sessionActive) {
            return;
        }
        releaseRefusedByokGenerations();
        ensureLibraryScanners();
        if (connection.mode() == ConnectionMode.LOCAL_ONLY) {
            return;
        }
        if (!connection.allowsFreePackDownload()
                && connection.mode() == ConnectionMode.HOSTED) {
            return;
        }
        scheduleRemoteRefresh(false);
    }

    void applyPendingModeIfIdle() {
        if (sessionActive) {
            return;
        }
        ConnectionConfig next = ConnectionConfig.load(configManager);
        CredentialsFile nextCredentials = CredentialsFile.load(configDirectory);
        if (next.mode() == connection.mode()
                && next.freePackDownloadConsent() == connection.freePackDownloadConsent()
                && nextCredentials.hostedAccountToken().equals(credentials.hostedAccountToken())
                && nextCredentials.stabilityApiKey().equals(credentials.stabilityApiKey())
                && nextCredentials.llmApiKey().equals(credentials.llmApiKey())
                && next.llmBaseUrl().equals(connection.llmBaseUrl())
                && next.llmModel().equals(connection.llmModel())
                && next.stabilityModel().equals(connection.stabilityModel())) {
            connection = next;
            credentials = nextCredentials;
            return;
        }
        disposePorts();
        wireFromConfig();
    }

    @Override
    public void close() {
        endSession();
        disposePorts();
        library = null;
        generation = new NoGeneration();
        budgetGate = null;
        byokHourlyCap = null;
    }

    /**
     * True when Hosted mode is waiting for the one-time Free Music Pack consent.
     *
     * @return whether downloads stay blocked until the player chooses
     */
    boolean needsFreePackDownloadConsent() {
        return connection != null && connection.needsFreePackDownloadConsent();
    }

    /**
     * Records accepted consent and starts Hosted catalog work when a session
     * is already running.
     */
    void acceptFreePackDownload() {
        FreePackDownloadConsent.persistAccepted(configManager);
        reloadConnectionSnapshot();
        if (!sessionActive || connection.mode() == ConnectionMode.LOCAL_ONLY) {
            return;
        }
        if (!connection.allowsFreePackDownload()) {
            return;
        }
        if (library == null || remoteClosed) {
            disposePorts();
            wireFromConfig();
        }
        catalogOffline = connection.treatedAsOffline();
        ensureRemote();
        if (compositeLibrary != null) {
            compositeLibrary.startSession();
        }
        scheduleRemoteRefresh(true);
    }

    /**
     * Records declined consent, switches to {@code LOCAL_ONLY}, and stops any
     * Hosted download work.
     */
    void declineFreePackDownload() {
        FreePackDownloadConsent.persistDeclined(configManager);
        boolean restartSession = sessionActive;
        sessionActive = false;
        cancelGeneration();
        persistCaches();
        disposePorts();
        wireFromConfig();
        if (restartSession) {
            sessionActive = true;
            catalogOffline = true;
            ensureLibraryScanners();
        }
    }

    private void wireFromConfig() {
        connection = ConnectionConfig.load(configManager);
        if (connection.mode() == ConnectionMode.HOSTED
                && connection.freePackDownloadConsent() == FreePackDownloadConsent.DECLINED) {
            FreePackDownloadConsent.persistDeclined(configManager);
            connection = ConnectionConfig.load(configManager);
        }
        credentials = CredentialsFile.load(configDirectory);
        Path tracks = configDirectory.resolve("aimbient-music").resolve("tracks");
        localLibrary = MusicSystemManager.startProductionLibrary(configManager, tracks);
        hostedGenerated = new HostedGeneratedIndex(configDirectory, tracks);
        catalogOffline = connection.treatedAsOffline();
        if (connection.mode() == ConnectionMode.LOCAL_ONLY) {
            lastSelectLibrary = new LastSelectLibrary(localLibrary);
            library = lastSelectLibrary;
            generation = new NoGeneration();
            budgetGate = null;
            hostedFlagReporter = null;
            return;
        }
        freePackCache = new FreePackTrackCache(
                FreePackTrackCache.cacheDirectory(configDirectory),
                connection.freePackCacheMb(),
                clock,
                System::nanoTime);
        sessionCache = new SessionTrackCache(
                SessionTrackCache.cacheDirectory(configDirectory),
                connection.sessionCacheMb(),
                clock,
                System::nanoTime,
                () -> credentials.hostedAccountToken(),
                connection.serverUrl().map(URI::getHost).orElse(null));
        ensureRemote();
        compositeLibrary = new CompositeTrackLibrary(
                localLibrary, freePackCache, sessionCache, transport, libraryRandom);
        compositeLibrary.start();
        lastSelectLibrary = new LastSelectLibrary(compositeLibrary);
        library = lastSelectLibrary;
        generation = wireGeneration();
        if (budgetGate != null) {
            lastSelectLibrary.setTrackStartedListener(budgetGate::noteTrackStarted);
        }
        hostedFlagReporter = new HostedFlagReporter(
                transport,
                hostedGenerated,
                () -> connection.mode(),
                () -> credentials.hostedAccountToken(),
                () -> connection.serverUrl().orElse(null),
                new HostedFlagReporter.OriginProbe() {
                    @Override
                    public boolean savedInTracks(String trackId) {
                        return localLibrary != null && localLibrary.findTrack(trackId).isPresent();
                    }

                    @Override
                    public boolean catalogOrCacheOwns(String trackId) {
                        return compositeLibrary != null && compositeLibrary.catalogOrCacheOwns(trackId);
                    }
                });
    }

    /**
     * One non-secret BYOK session line: enabled with the model name, or
     * disabled when {@code llm_api_key} is blank. Never logs key material.
     */
    private void logByokLlmDirectorStatus() {
        if (connection.mode() != ConnectionMode.BYOK_STABILITY) {
            return;
        }
        if (credentials.llmApiKey().isBlank()) {
            LOGGER.info(
                    "BYOK LLM director: disabled (no llm_api_key in config/aimbient-music-credentials.yml)");
            return;
        }
        LOGGER.info("BYOK LLM director: enabled (model={})", connection.llmModel());
    }

    private GenerationPort wireGeneration() {
        GenerationPort inner;
        if (connection.mode() == ConnectionMode.BYOK_STABILITY) {
            LlmDirector director = credentials.llmApiKey().isBlank()
                    ? null
                    : new LlmDirector(
                            transport,
                            connection.llmBaseUrl(),
                            connection.llmModel(),
                            credentials.llmApiKey());
            if (director != null) {
                director.setSessionErrors(sessionErrors);
            }
            stabilityGeneration = new StabilityGenerationPort(
                    transport,
                    stabilityBase,
                    credentials.stabilityApiKey(),
                    localLibraryTracks(),
                    localLibrary,
                    director,
                    connection.stabilityModel(),
                    configManager);
            stabilityGeneration.setSessionErrors(sessionErrors);
            inner = byokCap(stabilityGeneration);
        } else if (connection.serverUrl().isPresent()) {
            hostedGeneration = new HostedGenerationPort(
                    transport,
                    connection.serverUrl().get(),
                    credentials.hostedAccountToken(),
                    localLibraryTracks(),
                    localLibrary,
                    nanoTime,
                    clock);
            hostedGeneration.setGeneratedIndex(hostedGenerated);
            hostedGeneration.setSessionErrors(sessionErrors);
            inner = hostedGeneration;
        } else {
            inner = new NoGeneration();
        }
        GenerationBudgetGate[] holder = new GenerationBudgetGate[1];
        Consumer<String> finished = requestId -> {
            GenerationBudgetGate gate = holder[0];
            if (gate != null) {
                gate.complete(requestId);
            }
        };
        if (stabilityGeneration != null) {
            // The hourly cap sits in front of this port, so the completing
            // wrapper cannot see the Stability type to attach the listener.
            stabilityGeneration.setFinishedListener(finished);
        }
        CompletingGenerationPort completing = new CompletingGenerationPort(inner, finished);
        IntSupplier frequency = this::effectiveFrequency;
        holder[0] = new GenerationBudgetGate(completing, gateRandom, frequency, lastSelectLibrary);
        budgetGate = holder[0];
        return budgetGate;
    }

    private GenerationPort byokCap(StabilityGenerationPort port) {
        if (byokHourlyCap == null) {
            byokHourlyCap = new ByokHourlyGenerationCap(port, clock, this::byokHourlyGenerationCap);
        } else {
            byokHourlyCap.rebind(port);
        }
        return byokHourlyCap;
    }

    private int byokHourlyGenerationCap() {
        try {
            if (configManager == null) {
                return ByokHourlyGenerationCap.DEFAULT_LIMIT;
            }
            Integer configured = configManager.getConfig(MusicConfigDefaults.Connection.HOURLY_GENERATION_CAP);
            if (configured == null || configured.intValue() < 0) {
                return ByokHourlyGenerationCap.DEFAULT_LIMIT;
            }
            return configured.intValue();
        } catch (RuntimeException ex) {
            LOGGER.debug("Could not read BYOK hourly generation cap: {}", ex.getMessage());
            return ByokHourlyGenerationCap.DEFAULT_LIMIT;
        }
    }

    /**
     * Whether BYOK generation is currently at the rolling-hour cap.
     *
     * Hosted and local-only modes stay false. The client notice reads this flag.
     *
     * @return true when another BYOK request now would be refused
     */
    boolean byokGenerationCapped() {
        return connection != null
                && connection.mode() == ConnectionMode.BYOK_STABILITY
                && byokHourlyCap != null
                && byokHourlyCap.capped();
    }

    /**
     * Whether BYOK generation is paused for the rest of this session.
     *
     * Hosted and local-only modes stay false. The client notice reads this flag.
     *
     * @return true when the consecutive-failure breaker or an auth pause tripped
     */
    boolean byokGenerationPaused() {
        return connection != null
                && connection.mode() == ConnectionMode.BYOK_STABILITY
                && stabilityGeneration != null
                && stabilityGeneration.paused();
    }

    /**
     * Whether Hosted generation is currently inside a {@code 429 Retry-After}
     * window. BYOK and local-only modes stay false. The client notice reads
     * this flag.
     *
     * @return true when Hosted generate is rate limited
     */
    boolean hostedRateLimited() {
        return connection != null
                && connection.mode() == ConnectionMode.HOSTED
                && hostedGeneration != null
                && hostedGeneration.rateLimited();
    }

    /**
     * Whether Hosted generation is currently refused by the monthly spend cap.
     * BYOK and local-only modes stay false. The client notice reads this flag.
     *
     * @return true when Hosted generate returned {@code 402 spend_cap_reached}
     */
    boolean hostedSpendCapReached() {
        return connection != null
                && connection.mode() == ConnectionMode.HOSTED
                && hostedGeneration != null
                && hostedGeneration.spendCapReached();
    }

    /**
     * Game-session error memory. Survives world leave and rejoin.
     *
     * @return hub
     */
    SessionErrorHub sessionErrors() {
        return sessionErrors;
    }

    /**
     * Observes Library Pass catalog use so a later tier drop can raise a notice.
     */
    void observeLibraryPassNotice() {
        if (connection == null || connection.mode() != ConnectionMode.HOSTED) {
            return;
        }
        HostedAccountSnapshot snapshot = hostedSnapshot();
        sessionErrors.observeLibraryPass(snapshot.usesLibraryPassCatalog(), snapshot.tokenInvalid());
    }

    private void releaseRefusedByokGenerations() {
        if (connection.mode() != ConnectionMode.BYOK_STABILITY
                || byokHourlyCap == null
                || budgetGate == null) {
            return;
        }
        for (String requestId : byokHourlyCap.drainRefusedRequestIds()) {
            budgetGate.complete(requestId);
        }
    }

    private int effectiveFrequency() {
        int saved = 0;
        try {
            Integer configured = configManager == null
                    ? null
                    : configManager.getConfig(MusicConfigDefaults.Player.GENERATION_FREQUENCY);
            saved = configured == null
                    ? PlayerSettings.defaults().generationFrequency()
                    : configured.intValue();
        } catch (RuntimeException ex) {
            saved = PlayerSettings.load(configManager).generationFrequency();
        }
        if (connection.mode() == ConnectionMode.HOSTED) {
            if (credentials.hostedAccountToken().isBlank() || connection.serverUrl().isEmpty()) {
                return 0;
            }
            return EffectiveGenerationClamp.effectiveFrequency(saved, hostedSnapshot());
        }
        if (connection.mode() == ConnectionMode.BYOK_STABILITY
                && credentials.stabilityApiKey().isBlank()) {
            return 0;
        }
        return saved;
    }

    private void ensureRemote() {
        if (transport != null) {
            return;
        }
        transport = new RemoteHttpTransport();
        remoteClosed = false;
        catalogClient = new FreePackCatalogClient(
                transport, FreePackCatalogClient.cacheFile(configDirectory), nanoTime, clock);
        if (connection.allowsFreePackDownload()) {
            catalogClient.lastGoodCatalog().ifPresent(this::installFreePackCatalog);
        }
    }

    private void scheduleRemoteRefresh(boolean force) {
        RemoteHttpTransport current = transport;
        if (current == null) {
            return;
        }
        if (force) {
            pendingForceRefresh = true;
        }
        if (!remoteWorkQueued.compareAndSet(false, true)) {
            catalogRefreshPending.set(true);
            return;
        }
        try {
            current.execute(() -> {
                try {
                    boolean runForce = pendingForceRefresh;
                    pendingForceRefresh = false;
                    refreshRemote(runForce);
                } finally {
                    remoteWorkQueued.set(false);
                    drainPendingRefresh();
                }
            });
        } catch (RuntimeException ex) {
            remoteWorkQueued.set(false);
            catalogRefreshPending.set(false);
            LOGGER.debug("Could not schedule remote refresh: {}", ex.getMessage());
        }
    }

    private void refreshRemote(boolean force) {
        if (transport == null) {
            return;
        }
        if (!catalogRefreshInFlight.compareAndSet(false, true)) {
            rememberPendingRefresh(force);
            return;
        }
        if (!force && !remoteRefreshDue()) {
            completeRefreshCycle();
            return;
        }
        catalogAttemptStartNanos = nanoTime.getAsLong();
        if (connection.mode() == ConnectionMode.BYOK_STABILITY) {
            catalogBackoff.reset();
            catalogOffline = false;
            catalogRefreshSucceeded = true;
            lastCatalogSuccessNanos = nanoTime.getAsLong();
            completeRefreshCycle();
            return;
        }
        Optional<URI> catalogUrl = connection.freePackCatalogUrl();
        if (hostedGeneration != null && !credentials.hostedAccountToken().isBlank()) {
            boolean refreshCatalog = force || catalogRefreshDue();
            java.util.concurrent.CompletableFuture<HostedAccountSnapshot> statusFuture = force
                    ? hostedGeneration.startSession()
                    : hostedGeneration.accounts().refreshIfStale();
            statusFuture.whenComplete((snapshot, error) -> {
                if (refreshCatalog) {
                    fetchHostedCatalog(catalogUrl.orElse(null));
                } else {
                    completeRefreshCycle();
                }
            });
            return;
        }
        if (catalogUrl.isEmpty()) {
            catalogOffline = !hasOnDiskPlayable();
            completeRefreshCycle();
            return;
        }
        catalogClient.refresh(catalogUrl.get()).whenComplete(this::finishCatalogRefresh);
    }

    private void rememberPendingRefresh(boolean force) {
        if (force || remoteRefreshDue()) {
            if (force) {
                pendingForceRefresh = true;
            }
            catalogRefreshPending.set(true);
        }
    }

    private void completeRefreshCycle() {
        catalogRefreshInFlight.set(false);
        drainPendingRefresh();
    }

    private void drainPendingRefresh() {
        if (!sessionActive || transport == null) {
            catalogRefreshPending.set(false);
            pendingForceRefresh = false;
            return;
        }
        if (catalogRefreshInFlight.get() || remoteWorkQueued.get()) {
            return;
        }
        boolean pending = catalogRefreshPending.getAndSet(false);
        boolean force = pendingForceRefresh;
        if (pending || force) {
            scheduleRemoteRefresh(force);
        }
    }

    private boolean remoteRefreshDue() {
        if (!catalogRefreshSucceeded) {
            return catalogBackoff.isReady();
        }
        return accountRefreshDue() || catalogRefreshDue();
    }

    private boolean accountRefreshDue() {
        if (hostedGeneration == null || credentials.hostedAccountToken().isBlank()) {
            return false;
        }
        return true;
    }

    private boolean catalogRefreshDue() {
        if (!catalogRefreshSucceeded) {
            return catalogBackoff.isReady();
        }
        long elapsedMs = TimeUnit.NANOSECONDS.toMillis(nanoTime.getAsLong() - lastCatalogSuccessNanos);
        return elapsedMs >= TimeUnit.HOURS.toMillis(24);
    }

    private void fetchHostedCatalog(URI freePackCatalogUrl) {
        if (hostedGeneration == null) {
            completeRefreshCycle();
            return;
        }
        hostedGeneration.accounts()
                .fetchActiveCatalog(freePackCatalogUrl)
                .whenComplete((catalog, error) -> {
                    if (error != null || catalog == null || catalog.isEmpty()) {
                        catalogBackoff.recordFailureAt(catalogAttemptStartNanos);
                        catalogOffline = catalogClient.lastGoodCatalog().isEmpty() && !hasOnDiskPlayable();
                        catalogClient.lastGoodCatalog().ifPresent(this::installFreePackCatalog);
                        completeRefreshCycle();
                        return;
                    }
                    catalogBackoff.reset();
                    catalogOffline = false;
                    catalogRefreshSucceeded = true;
                    lastCatalogSuccessNanos = nanoTime.getAsLong();
                    CatalogV1 loaded = catalog.get();
                    boolean libraryPass = hostedSnapshot().usesLibraryPassCatalog();
                    compositeLibrary.replaceCatalog(
                            libraryPass
                                    ? com.kerkfleet.aimbientmusic.library.CatalogSource.LIBRARY_PASS
                                    : com.kerkfleet.aimbientmusic.library.CatalogSource.FREE_PACK,
                            loaded.tracks());
                    completeRefreshCycle();
                });
    }

    private void finishCatalogRefresh(CatalogFetchResult result, Throwable error) {
        if (error != null || result == null || result.isOffline()) {
            catalogBackoff.recordFailureAt(catalogAttemptStartNanos);
            Optional<CatalogV1> cached = catalogClient.lastGoodCatalog();
            if (cached.isPresent()) {
                installFreePackCatalog(cached.get());
                catalogOffline = false;
                completeRefreshCycle();
                return;
            }
            catalogOffline = true;
            completeRefreshCycle();
            return;
        }
        catalogBackoff.reset();
        catalogOffline = false;
        catalogRefreshSucceeded = true;
        lastCatalogSuccessNanos = nanoTime.getAsLong();
        result.catalog().ifPresent(this::installFreePackCatalog);
        completeRefreshCycle();
    }

    private void installFreePackCatalog(CatalogV1 catalog) {
        if (!connection.allowsFreePackDownload()) {
            return;
        }
        if (compositeLibrary != null && catalog != null) {
            compositeLibrary.replaceCatalog(
                    com.kerkfleet.aimbientmusic.library.CatalogSource.FREE_PACK, catalog.tracks());
        }
    }

    private void cancelGeneration() {
        if (hostedGeneration != null) {
            hostedGeneration.close();
        }
        if (stabilityGeneration != null) {
            stabilityGeneration.close();
        }
    }

    private void persistCaches() {
        if (compositeLibrary != null) {
            compositeLibrary.endSession();
            return;
        }
        persistLocalOnly();
    }

    private void persistLocalOnly() {
        if (localLibrary != null) {
            localLibrary.endSession();
        }
    }

    private void closeRemote() {
        if (transport != null) {
            transport.endSession();
            transport = null;
        }
        catalogClient = null;
        remoteClosed = true;
    }

    private void disposePorts() {
        if (hostedGeneration != null) {
            hostedGeneration.close();
            hostedGeneration = null;
        }
        hostedFlagReporter = null;
        if (stabilityGeneration != null) {
            stabilityGeneration.close();
            stabilityGeneration = null;
        }
        if (compositeLibrary != null) {
            compositeLibrary.close();
            compositeLibrary = null;
        } else if (localLibrary != null) {
            localLibrary.close();
        }
        localLibrary = null;
        closeRemote();
    }

    private void reloadConnection() {
        reloadConnectionSnapshot();
        applyPendingModeIfIdle();
    }

    private void reloadConnectionSnapshot() {
        if (configManager instanceof com.kerkfleet.aimbientmusic.configuration.YamlConfigurationManager yaml) {
            try {
                yaml.reload();
            } catch (RuntimeException ex) {
                LOGGER.debug("Could not reload YAML before session start: {}", ex.getMessage());
            }
        }
        connection = ConnectionConfig.load(configManager);
        credentials = CredentialsFile.load(configDirectory);
    }

    private void ensureLibraryScanners() {
        if (localLibrary != null && !localLibrary.scannersRunning()) {
            localLibrary.start();
        }
    }

    private boolean hasOnDiskPlayable() {
        if (compositeLibrary != null) {
            return compositeLibrary.hasOnDiskPlayable();
        }
        return localLibrary != null && !localLibrary.indexedTracks().isEmpty();
    }

    HostedAccountSnapshot hostedAccountSnapshot() {
        return hostedSnapshot();
    }

    private HostedAccountSnapshot hostedSnapshot() {
        if (hostedGeneration == null) {
            return HostedAccountSnapshot.unauthenticated();
        }
        return hostedGeneration.accounts().snapshot();
    }

    private Path localLibraryTracks() {
        return configDirectory.resolve("aimbient-music").resolve("tracks");
    }
}
