package com.kerkfleet.aimbientmusic.configuration;

import com.kerkfleet.aimbientmusic.contract.v1.AccountTier;
import com.kerkfleet.aimbientmusic.remote.hosted.HostedAccountSnapshot;

/**
 * Compact player-facing mode/status line for the status screen.
 *
 * Debug logging stays in YAML. This line replaces the old debug-logging row.
 * Kept out of {@code client/**} so production wiring can build it without
 * loading client packages.
 */
public final class StatusModeLine {

    private StatusModeLine() {
    }

    /**
     * Builds the mode line for the current connection state.
     *
     * @param mode                  YAML connection mode
     * @param hosted                hosted account snapshot, may be null
     * @param byokKeyMissing        BYOK mode with an empty Stability key
     * @param offline               network down or remote URLs unusable
     * @param hasOnDiskPlayable     local or persisted free-pack tracks exist
     * @param generationUnavailable generation is clamped or unavailable
     * @return one compact status line
     */
    public static String format(
            ConnectionMode mode,
            HostedAccountSnapshot hosted,
            boolean byokKeyMissing,
            boolean offline,
            boolean hasOnDiskPlayable,
            boolean generationUnavailable) {
        ConnectionMode resolved = mode == null ? ConnectionMode.HOSTED : mode;
        String line = switch (resolved) {
            case LOCAL_ONLY -> localOnlyLine(hasOnDiskPlayable);
            case BYOK_STABILITY -> byokLine(byokKeyMissing);
            case HOSTED -> hostedLine(hosted, offline, hasOnDiskPlayable);
        };
        if (generationUnavailable && resolved != ConnectionMode.LOCAL_ONLY) {
            return line + " (generation unavailable)";
        }
        return line;
    }

    private static String hostedLine(
            HostedAccountSnapshot hosted, boolean offline, boolean hasOnDiskPlayable) {
        if (offline) {
            return hasOnDiskPlayable
                    ? "Mode: Hosted (offline — local/free-pack tracks)"
                    : "Mode: Hosted (offline — vanilla music active)";
        }
        if (hosted != null && hosted.tokenInvalid()) {
            return "Mode: Hosted (account token invalid)";
        }
        if (hosted != null
                && hosted.authenticated()
                && hosted.tier() == AccountTier.LIBRARY_PASS) {
            return "Mode: Hosted (Library Pass)";
        }
        return "Mode: Hosted (Creator-Funded Catalog)";
    }

    private static String byokLine(boolean byokKeyMissing) {
        if (byokKeyMissing) {
            return "Mode: BYOK (Stability key missing)";
        }
        return "Mode: BYOK (Stability)";
    }

    private static String localOnlyLine(boolean hasOnDiskPlayable) {
        if (!hasOnDiskPlayable) {
            return "Mode: Local Only (no tracks — vanilla music active)";
        }
        return "Mode: Local Only";
    }
}
