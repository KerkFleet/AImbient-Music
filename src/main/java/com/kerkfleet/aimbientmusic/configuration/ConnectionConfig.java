package com.kerkfleet.aimbientmusic.configuration;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Validated snapshot of {@code connection.*} keys.
 *
 * Unknown or missing modes fall back to {@link ConnectionMode#HOSTED} with one
 * WARN. Production endpoints come from {@link HostAllowlist}. YAML endpoint
 * keys are ignored except loopback URLs in unit tests. Legacy
 * {@code music_system.server.*} keys are ignored; a non-empty {@code auth.api_key}
 * logs one WARN without the value. Secrets never belong in {@code aimbient-music.yml}.
 */
public final class ConnectionConfig {

    private static final Logger LOGGER = LogManager.getLogger(ConnectionConfig.class);

    static final int DEFAULT_FREE_PACK_CACHE_MB = 0;
    static final int LEGACY_DEFAULT_FREE_PACK_CACHE_MB = 250;
    static final int DEFAULT_SESSION_CACHE_MB = 200;
    static final URI DEFAULT_SERVER_URL = HostAllowlist.DEFAULT_SERVER_URL;
    static final URI DEFAULT_FREE_PACK_CATALOG_URL = HostAllowlist.DEFAULT_FREE_PACK_CATALOG_URL;
    static final URI DEFAULT_LLM_BASE_URL = HostAllowlist.DEFAULT_LLM_BASE_URL;
    static final String DEFAULT_LLM_MODEL = "gpt-6-luna";
    static final String DEFAULT_STABILITY_MODEL = "stable-audio-3";
    static final String STABLE_AUDIO_2_5_MODEL = "stable-audio-2.5";

    private static final AtomicBoolean LEGACY_KEY_WARNED = new AtomicBoolean(false);
    private static final AtomicBoolean LEGACY_SERVER_LOGGED = new AtomicBoolean(false);

    private final ConnectionMode mode;
    private final URI serverUrl;
    private final URI freePackCatalogUrl;
    private final int freePackCacheMb;
    private final int sessionCacheMb;
    private final URI llmBaseUrl;
    private final String llmModel;
    private final String stabilityModel;
    private final FreePackDownloadConsent freePackDownloadConsent;

    private ConnectionConfig(
            ConnectionMode mode,
            URI serverUrl,
            URI freePackCatalogUrl,
            int freePackCacheMb,
            int sessionCacheMb,
            URI llmBaseUrl,
            String llmModel,
            String stabilityModel,
            FreePackDownloadConsent freePackDownloadConsent) {
        this.mode = mode;
        this.serverUrl = serverUrl;
        this.freePackCatalogUrl = freePackCatalogUrl;
        this.freePackCacheMb = freePackCacheMb;
        this.sessionCacheMb = sessionCacheMb;
        this.llmBaseUrl = llmBaseUrl == null ? DEFAULT_LLM_BASE_URL : llmBaseUrl;
        this.llmModel = llmModel == null || llmModel.isBlank() ? DEFAULT_LLM_MODEL : llmModel;
        this.stabilityModel = canonicalStabilityModel(stabilityModel, true);
        this.freePackDownloadConsent = freePackDownloadConsent == null
                ? FreePackDownloadConsent.UNSET
                : freePackDownloadConsent;
    }

    /**
     * Spec defaults: hosted mode, hardcoded production URLs, unlimited
     * catalog cache, 200 MB session cache.
     *
     * @return default connection settings
     */
    public static ConnectionConfig defaults() {
        return new ConnectionConfig(
                ConnectionMode.HOSTED,
                DEFAULT_SERVER_URL,
                DEFAULT_FREE_PACK_CATALOG_URL,
                DEFAULT_FREE_PACK_CACHE_MB,
                DEFAULT_SESSION_CACHE_MB,
                DEFAULT_LLM_BASE_URL,
                DEFAULT_LLM_MODEL,
                DEFAULT_STABILITY_MODEL,
                FreePackDownloadConsent.UNSET);
    }

    /**
     * Loads connection settings from YAML.
     *
     * @param config configuration manager, may be null
     * @return validated connection settings
     */
    public static ConnectionConfig load(IConfigurationManager config) {
        if (config == null) {
            return defaults();
        }
        ignoreLegacyServerKeys(config);
        int freePackCacheMb = migrateAndReadFreePackCacheMb(config);
        return new ConnectionConfig(
                readMode(config),
                readEndpoint(config, MusicConfigDefaults.Connection.SERVER_URL, DEFAULT_SERVER_URL),
                readEndpoint(
                        config,
                        MusicConfigDefaults.Connection.FREE_PACK_CATALOG_URL,
                        DEFAULT_FREE_PACK_CATALOG_URL),
                freePackCacheMb,
                readCacheMb(config, MusicConfigDefaults.Connection.SESSION_CACHE_MB, DEFAULT_SESSION_CACHE_MB),
                readLlmBaseUrl(config),
                readLlmModel(config),
                readStabilityModel(config),
                readFreePackDownloadConsent(config));
    }

    public ConnectionMode mode() {
        return mode;
    }

    /**
     * Hosted API URL. Production uses the hardcoded default. Unit tests may
     * substitute a loopback URL.
     *
     * @return server URL
     */
    public Optional<URI> serverUrl() {
        return Optional.ofNullable(serverUrl);
    }

    /**
     * Free Music Pack catalog URL. Production uses the hardcoded default. Unit
     * tests may substitute a loopback URL.
     *
     * @return catalog URL
     */
    public Optional<URI> freePackCatalogUrl() {
        return Optional.ofNullable(freePackCatalogUrl);
    }

    public int freePackCacheMb() {
        return freePackCacheMb;
    }

    public int sessionCacheMb() {
        return sessionCacheMb;
    }

    /**
     * Accepted LLM chat-completions URL. Blank or rejected values use the default.
     *
     * @return LLM URL
     */
    public URI llmBaseUrl() {
        return llmBaseUrl;
    }

    /**
     * Configured LLM model, or {@code gpt-6-luna} when blank.
     *
     * @return model name
     */
    public String llmModel() {
        return llmModel;
    }

    /**
     * BYOK Stable Audio model. Blank, missing, and unknown values use
     * {@code stable-audio-3}. {@code stable-audio-2.5} keeps that model.
     *
     * @return model id
     */
    public String stabilityModel() {
        return stabilityModel;
    }

    /**
     * Persisted Free Music Pack download choice. Missing or unknown values
     * stay {@link FreePackDownloadConsent#UNSET}.
     *
     * @return consent choice
     */
    public FreePackDownloadConsent freePackDownloadConsent() {
        return freePackDownloadConsent;
    }

    /**
     * True when Hosted mode still needs the one-time download consent.
     *
     * @return whether the first-run consent gate is open
     */
    public boolean needsFreePackDownloadConsent() {
        return mode == ConnectionMode.HOSTED
                && freePackDownloadConsent == FreePackDownloadConsent.UNSET;
    }

    /**
     * True when Hosted mode may fetch the Free Music Pack catalog and tracks.
     *
     * @return whether informed consent has been accepted
     */
    public boolean allowsFreePackDownload() {
        return mode == ConnectionMode.HOSTED
                && freePackDownloadConsent == FreePackDownloadConsent.ACCEPTED;
    }

    /**
     * True when this snapshot has no usable remote URL for the current mode.
     *
     * @return whether remote HTTP should stay offline
     */
    public boolean treatedAsOffline() {
        if (mode == ConnectionMode.LOCAL_ONLY) {
            return true;
        }
        if (mode == ConnectionMode.BYOK_STABILITY) {
            return false;
        }
        return serverUrl == null && freePackCatalogUrl == null;
    }

    static void resetWarnFlagsForTests() {
        LEGACY_KEY_WARNED.set(false);
        LEGACY_SERVER_LOGGED.set(false);
    }

    private static FreePackDownloadConsent readFreePackDownloadConsent(IConfigurationManager config) {
        String raw = null;
        try {
            raw = config.getConfig(MusicConfigDefaults.Connection.FREE_PACK_DOWNLOAD_CONSENT);
        } catch (RuntimeException failure) {
            LOGGER.warn("Could not read connection.free_pack_download_consent: {}", failure.getMessage());
        }
        if (raw == null || raw.isBlank()) {
            return FreePackDownloadConsent.UNSET;
        }
        Optional<FreePackDownloadConsent> parsed = FreePackDownloadConsent.parse(raw);
        if (parsed.isPresent()) {
            return parsed.get();
        }
        LOGGER.warn("Unknown connection.free_pack_download_consent '{}'; treating as unset", raw);
        return FreePackDownloadConsent.UNSET;
    }

    private static ConnectionMode readMode(IConfigurationManager config) {
        boolean present = false;
        String raw = null;
        try {
            present = config.hasConfig(MusicConfigDefaults.Connection.MODE);
            raw = config.getConfig(MusicConfigDefaults.Connection.MODE);
        } catch (RuntimeException failure) {
            LOGGER.warn("Could not read connection.mode: {}", failure.getMessage());
        }
        if (!present || raw == null || raw.isBlank()) {
            LOGGER.warn("connection.mode is missing; falling back to hosted");
            return ConnectionMode.HOSTED;
        }
        Optional<ConnectionMode> parsed = ConnectionMode.parse(raw);
        if (parsed.isPresent()) {
            return parsed.get();
        }
        LOGGER.warn("Unknown connection.mode '{}'; falling back to hosted", raw);
        return ConnectionMode.HOSTED;
    }

    private static URI readLlmBaseUrl(IConfigurationManager config) {
        return readEndpoint(config, MusicConfigDefaults.Connection.LLM_BASE_URL, DEFAULT_LLM_BASE_URL);
    }

    private static URI readEndpoint(IConfigurationManager config, ConfigPath<String> path, URI productionDefault) {
        URI parsed = readUrl(config, path);
        if (parsed != null
                && HostAllowlist.loopbackAllowed()
                && HostAllowlist.isLoopbackHost(parsed.getHost())) {
            return parsed;
        }
        if (parsed != null && !productionDefault.equals(parsed)) {
            LOGGER.warn("Ignoring {} value; production endpoints are hardcoded", path.getPath());
        }
        return productionDefault;
    }

    private static String readLlmModel(IConfigurationManager config) {
        try {
            String raw = config.getConfig(MusicConfigDefaults.Connection.LLM_MODEL);
            if (raw != null && !raw.isBlank()) {
                return raw.trim();
            }
        } catch (RuntimeException failure) {
            LOGGER.warn("Could not read {}: {}",
                    MusicConfigDefaults.Connection.LLM_MODEL.getPath(), failure.getMessage());
        }
        return DEFAULT_LLM_MODEL;
    }

    private static String readStabilityModel(IConfigurationManager config) {
        try {
            String raw = config.getConfig(MusicConfigDefaults.Connection.STABILITY_MODEL);
            return canonicalStabilityModel(raw, false);
        } catch (RuntimeException failure) {
            LOGGER.warn("Could not read {}: {}",
                    MusicConfigDefaults.Connection.STABILITY_MODEL.getPath(), failure.getMessage());
            return DEFAULT_STABILITY_MODEL;
        }
    }

    private static String canonicalStabilityModel(String raw, boolean silent) {
        if (raw == null || raw.isBlank()) {
            return DEFAULT_STABILITY_MODEL;
        }
        String trimmed = raw.trim();
        if (DEFAULT_STABILITY_MODEL.equals(trimmed) || STABLE_AUDIO_2_5_MODEL.equals(trimmed)) {
            return trimmed;
        }
        if (!silent) {
            LOGGER.warn("Unknown {} '{}'; falling back to {}",
                    MusicConfigDefaults.Connection.STABILITY_MODEL.getPath(), trimmed, DEFAULT_STABILITY_MODEL);
        }
        return DEFAULT_STABILITY_MODEL;
    }

    private static URI readUrl(IConfigurationManager config, ConfigPath<String> path) {
        String raw;
        try {
            raw = config.getConfig(path);
        } catch (RuntimeException failure) {
            LOGGER.warn("Could not read {}: {}", path.getPath(), failure.getMessage());
            return null;
        }
        if (raw == null || raw.isBlank()) {
            return null;
        }
        Optional<URI> parsed = ConnectionUrls.parse(raw);
        if (parsed.isPresent()) {
            return parsed.get();
        }
        LOGGER.warn("Rejected {} value; URL must be https on an allowlisted host. Using the hardcoded default",
                path.getPath());
        return null;
    }

    /**
     * One-time migration of the old 250 MB catalog-cache default, then read
     * {@code connection.free_pack_cache_mb}. {@code 0} is unlimited.
     */
    private static int migrateAndReadFreePackCacheMb(IConfigurationManager config) {
        boolean migrated = isCacheLimitMigrated(config);
        boolean userHasCacheKey = hasUserPath(
                config, MusicConfigDefaults.Connection.FREE_PACK_CACHE_MB.getPath());
        Object raw = readRaw(config, MusicConfigDefaults.Connection.FREE_PACK_CACHE_MB.getPath());
        Integer parsed = asCacheMbAllowingZero(raw);
        int resolved;
        boolean rewriteCache = false;
        if (!migrated) {
            if (!userHasCacheKey || isLegacyDefaultCacheMb(raw)) {
                resolved = DEFAULT_FREE_PACK_CACHE_MB;
                rewriteCache = true;
            } else if (parsed != null) {
                resolved = parsed.intValue();
            } else {
                resolved = warnInvalidFreePackCacheMb(raw);
            }
            persistCacheLimitMigration(config, rewriteCache, resolved);
        } else if (!userHasCacheKey) {
            resolved = DEFAULT_FREE_PACK_CACHE_MB;
        } else if (parsed != null) {
            resolved = parsed.intValue();
        } else {
            resolved = warnInvalidFreePackCacheMb(raw);
        }
        return resolved;
    }

    private static boolean isCacheLimitMigrated(IConfigurationManager config) {
        Object raw = readRaw(config, MusicConfigDefaults.Connection.FREE_PACK_CACHE_LIMIT_MIGRATED.getPath());
        if (raw instanceof Boolean flag) {
            return flag.booleanValue();
        }
        if (raw == null) {
            return false;
        }
        return Boolean.parseBoolean(raw.toString().trim());
    }

    private static boolean isLegacyDefaultCacheMb(Object raw) {
        Integer parsed = asCacheMbAllowingZero(raw);
        return parsed != null && parsed.intValue() == LEGACY_DEFAULT_FREE_PACK_CACHE_MB;
    }

    private static int warnInvalidFreePackCacheMb(Object raw) {
        LOGGER.warn("Invalid {} value '{}'; using unlimited catalog cache",
                MusicConfigDefaults.Connection.FREE_PACK_CACHE_MB.getPath(), raw);
        return DEFAULT_FREE_PACK_CACHE_MB;
    }

    private static void persistCacheLimitMigration(
            IConfigurationManager config, boolean rewriteCache, int cacheMb) {
        if (!(config instanceof YamlConfigurationManager yaml)) {
            return;
        }
        Map<String, Object> values = new LinkedHashMap<>();
        if (rewriteCache) {
            values.put(MusicConfigDefaults.Connection.FREE_PACK_CACHE_MB.getPath(), Integer.valueOf(cacheMb));
        }
        values.put(
                MusicConfigDefaults.Connection.FREE_PACK_CACHE_LIMIT_MIGRATED.getPath(),
                Boolean.TRUE);
        try {
            yaml.persistLoadedValues(values);
        } catch (RuntimeException failure) {
            LOGGER.warn(
                    "Could not save {}; using the migrated catalog cache limit for this session",
                    MusicConfigDefaults.Connection.FREE_PACK_CACHE_LIMIT_MIGRATED.getPath());
        }
    }

    private static boolean hasUserPath(IConfigurationManager config, String path) {
        if (config instanceof YamlConfigurationManager yaml) {
            return yaml.hasLoadedPath(path);
        }
        try {
            return config.getSource() != null && config.getSource().getAllPaths().contains(path);
        } catch (RuntimeException failure) {
            LOGGER.debug("Could not inspect {}: {}", path, failure.getMessage());
            return false;
        }
    }

    private static Object readRaw(IConfigurationManager config, String path) {
        try {
            if (config instanceof YamlConfigurationManager yaml) {
                return yaml.rawValue(path);
            }
            if (config.getSource() != null) {
                return config.getSource().getValue(ConfigPath.of(path, Object.class));
            }
        } catch (RuntimeException failure) {
            LOGGER.warn("Could not read {}: {}", path, failure.getMessage());
        }
        return null;
    }

    private static Integer asCacheMbAllowingZero(Object raw) {
        if (raw instanceof Number number) {
            double value = number.doubleValue();
            if (value == Math.rint(value) && value >= 0 && value <= Integer.MAX_VALUE) {
                return Integer.valueOf((int) value);
            }
            return null;
        }
        if (raw == null) {
            return null;
        }
        try {
            int parsed = Integer.parseInt(raw.toString().trim());
            return parsed >= 0 ? Integer.valueOf(parsed) : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static int readCacheMb(IConfigurationManager config, ConfigPath<Integer> path, int fallback) {
        try {
            Object raw = config.getConfig(path);
            Integer value = asPositiveInt(raw);
            if (value != null) {
                return value;
            }
        } catch (RuntimeException failure) {
            LOGGER.warn("Could not read {}: {}", path.getPath(), failure.getMessage());
        }
        LOGGER.warn("Invalid {} value; falling back to {}", path.getPath(), Integer.valueOf(fallback));
        return fallback;
    }

    private static Integer asPositiveInt(Object raw) {
        if (raw instanceof Number number) {
            double value = number.doubleValue();
            if (value == Math.rint(value) && value >= 1 && value <= Integer.MAX_VALUE) {
                return Integer.valueOf((int) value);
            }
            return null;
        }
        if (raw == null) {
            return null;
        }
        try {
            int parsed = Integer.parseInt(raw.toString().trim());
            return parsed >= 1 ? Integer.valueOf(parsed) : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static void ignoreLegacyServerKeys(IConfigurationManager config) {
        boolean legacyPresent = false;
        try {
            for (String path : config.getSource().getAllPaths()) {
                if (path.startsWith("music_system.server.")) {
                    legacyPresent = true;
                    break;
                }
            }
        } catch (RuntimeException failure) {
            LOGGER.debug("Could not inspect legacy server keys: {}", failure.getMessage());
        }
        if (legacyPresent && LEGACY_SERVER_LOGGED.compareAndSet(false, true)) {
            LOGGER.debug("Legacy music_system.server.* keys are ignored");
        }
        String apiKey = "";
        try {
            if (config.hasConfig(MusicConfigDefaults.Server.AUTH_API_KEY)) {
                String raw = config.getConfig(MusicConfigDefaults.Server.AUTH_API_KEY);
                apiKey = raw == null ? "" : raw.trim();
            }
        } catch (RuntimeException failure) {
            LOGGER.debug("Could not inspect legacy auth.api_key: {}", failure.getMessage());
        }
        if (!apiKey.isEmpty() && LEGACY_KEY_WARNED.compareAndSet(false, true)) {
            LOGGER.warn("Legacy music_system.server.auth.api_key is ignored. "
                    + "Move keys to config/aimbient-music-credentials.yml");
        }
    }
}
