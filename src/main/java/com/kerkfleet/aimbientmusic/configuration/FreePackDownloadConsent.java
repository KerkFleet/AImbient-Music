package com.kerkfleet.aimbientmusic.configuration;

import java.util.Locale;
import java.util.Optional;

import com.kerkfleet.aimbientmusic.domain.AsciiText;

/**
 * One-time Free Music Pack download choice from
 * {@code connection.free_pack_download_consent}.
 *
 * {@link #UNSET} is the first-launch default. Hosted mode must not download
 * pack files until the player accepts. {@link #DECLINED} falls back to
 * {@link ConnectionMode#LOCAL_ONLY}.
 */
public enum FreePackDownloadConsent {
    UNSET("unset"),
    ACCEPTED("accepted"),
    DECLINED("declined");

    private final String yamlValue;

    FreePackDownloadConsent(String yamlValue) {
        this.yamlValue = yamlValue;
    }

    /**
     * YAML token for this choice.
     *
     * @return lowercase consent name
     */
    public String yamlValue() {
        return yamlValue;
    }

    /**
     * Parses a YAML consent token. Unknown values yield empty.
     *
     * @param raw YAML value, or null
     * @return matching consent
     */
    public static Optional<FreePackDownloadConsent> parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String folded = AsciiText.lower(raw.trim());
        for (FreePackDownloadConsent consent : values()) {
            if (consent.yamlValue.equals(folded)) {
                return Optional.of(consent);
            }
        }
        return Optional.empty();
    }

    /**
     * Persists an accepted choice. Hosted downloads may start after this write.
     *
     * @param config configuration manager
     */
    public static void persistAccepted(IConfigurationManager config) {
        if (config == null) {
            return;
        }
        config.updateConfig(
                MusicConfigDefaults.Connection.FREE_PACK_DOWNLOAD_CONSENT, ACCEPTED.yamlValue());
    }

    /**
     * Persists a declined choice and switches {@code connection.mode} to
     * {@code local_only} so later launches stay offline.
     *
     * @param config configuration manager
     */
    public static void persistDeclined(IConfigurationManager config) {
        if (config == null) {
            return;
        }
        config.updateConfig(
                MusicConfigDefaults.Connection.FREE_PACK_DOWNLOAD_CONSENT, DECLINED.yamlValue());
        config.updateConfig(MusicConfigDefaults.Connection.MODE, ConnectionMode.LOCAL_ONLY.yamlValue());
    }

    @Override
    public String toString() {
        return yamlValue.toUpperCase(Locale.ROOT);
    }
}
