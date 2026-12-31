package com.kerkfleet.aimbientmusic.domain.models;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.kerkfleet.aimbientmusic.domain.AsciiText;

/**
 * In-memory flagged track ids and sha256 digests. Exclusion matches either
 * value so the same audio in {@code tracks/} and {@code cache/free-pack/}
 * stays skipped. Context, biome, and lane are never stored.
 */
public final class FlaggedTrackIndex {

    private final Map<String, String> shaById = new LinkedHashMap<>();

    /**
     * Records one flag. A second flag of the same id is a no-op besides
     * filling in a sha256 that was previously unknown.
     *
     * @param trackId library track id
     * @param sha256  digest when known, otherwise null or blank
     * @return true when the in-memory set changed
     */
    public synchronized boolean flag(String trackId, String sha256) {
        if (trackId == null || trackId.isBlank()) {
            return false;
        }
        String id = trackId.trim();
        String digest = normalizeSha(sha256);
        String previous = shaById.get(id);
        if (previous != null && (digest.isEmpty() || AsciiText.equalsIgnoreCase(digest, previous))) {
            return false;
        }
        shaById.put(id, digest.isEmpty() && previous != null ? previous : digest);
        return true;
    }

    /**
     * Replaces every entry. Used when loading the flagged-tracks file.
     *
     * @param entries loaded flags; null clears the index
     */
    public synchronized void replaceAll(List<FlaggedTrack> entries) {
        shaById.clear();
        if (entries == null) {
            return;
        }
        for (FlaggedTrack entry : entries) {
            if (entry != null) {
                flag(entry.id(), entry.sha256());
            }
        }
    }

    /**
     * Snapshot of flagged entries in insertion order.
     *
     * @return copy of current flags
     */
    public synchronized List<FlaggedTrack> snapshot() {
        List<FlaggedTrack> copy = new ArrayList<>();
        for (Map.Entry<String, String> row : shaById.entrySet()) {
            copy.add(new FlaggedTrack(row.getKey(), row.getValue()));
        }
        return List.copyOf(copy);
    }

    /**
     * True when {@code trackId} or {@code sha256} matches a stored flag.
     *
     * @param trackId candidate id
     * @param sha256  candidate digest, or blank
     * @return whether the candidate is excluded
     */
    public synchronized boolean excludes(String trackId, String sha256) {
        if (trackId != null && shaById.containsKey(trackId)) {
            return true;
        }
        String digest = normalizeSha(sha256);
        if (digest.isEmpty()) {
            return false;
        }
        for (String flaggedSha : shaById.values()) {
            if (!flaggedSha.isEmpty() && AsciiText.equalsIgnoreCase(digest, flaggedSha)) {
                return true;
            }
        }
        return false;
    }

    /**
     * True when this library track matches a flag by id or digest.
     *
     * @param track  candidate
     * @param sha256 digest of {@code track}, or blank
     * @return whether the track is excluded
     */
    public synchronized boolean excludes(LibraryTrack track, String sha256) {
        if (track == null) {
            return false;
        }
        return excludes(track.id(), sha256);
    }

    /**
     * Whether any flag is stored.
     *
     * @return true when at least one id is flagged
     */
    public synchronized boolean isEmpty() {
        return shaById.isEmpty();
    }

    private static String normalizeSha(String sha256) {
        return sha256 == null ? "" : sha256.trim();
    }

    /**
     * One flagged track. {@code sha256} is empty when the digest was unknown.
     *
     * @param id     library track id
     * @param sha256 digest or empty
     */
    public record FlaggedTrack(String id, String sha256) {
        public FlaggedTrack {
            Objects.requireNonNull(id, "id");
            sha256 = sha256 == null ? "" : sha256;
        }
    }
}
