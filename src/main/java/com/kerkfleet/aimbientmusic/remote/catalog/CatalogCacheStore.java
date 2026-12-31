package com.kerkfleet.aimbientmusic.remote.catalog;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.contract.v1.CatalogV1;
import com.kerkfleet.aimbientmusic.contract.v1.ContractJson;
import com.kerkfleet.aimbientmusic.contract.v1.ContractV1Codec;

/**
 * Last-good Free Music Pack catalog metadata on disk.
 *
 * The file is metadata only. A read-only directory disables writes after one
 * WARN. Corrupt files are ignored.
 */
final class CatalogCacheStore {

    private static final Logger LOGGER = LogManager.getLogger(CatalogCacheStore.class);

    static final String ETAG_KEY = "etag";
    static final String FETCHED_AT_KEY = "fetched_at_epoch_ms";

    private final Path cacheFile;
    private final AtomicBoolean warnedReadOnly = new AtomicBoolean(false);
    private volatile boolean writable = true;

    CatalogCacheStore(Path cacheFile) {
        this.cacheFile = Objects.requireNonNull(cacheFile, "cacheFile cannot be null");
        probeWritable();
    }

    boolean writable() {
        return writable;
    }

    Optional<CachedCatalog> load() {
        if (!Files.isRegularFile(cacheFile)) {
            return Optional.empty();
        }
        try {
            String json = Files.readString(cacheFile, StandardCharsets.UTF_8);
            Optional<CatalogV1> catalog = CatalogParse.parse(json);
            if (catalog.isEmpty()) {
                LOGGER.debug("Ignoring unreadable Creator-Funded Catalog catalog cache");
                return Optional.empty();
            }
            String etag = null;
            long fetchedAt = 0L;
            Object parsed = ContractJson.parse(json);
            if (parsed instanceof Map<?, ?> object) {
                Object rawEtag = object.get(ETAG_KEY);
                if (rawEtag != null) {
                    String value = String.valueOf(rawEtag);
                    etag = value.isBlank() ? null : value;
                }
                fetchedAt = asLong(object.get(FETCHED_AT_KEY), 0L);
            }
            return Optional.of(new CachedCatalog(catalog.get(), etag, fetchedAt));
        } catch (IOException | RuntimeException ex) {
            LOGGER.debug("Could not read Creator-Funded Catalog catalog cache: {}", ex.getMessage());
            return Optional.empty();
        }
    }

    void save(CatalogV1 catalog, String etag, long fetchedAtEpochMs) {
        if (!writable || catalog == null) {
            return;
        }
        Path parent = cacheFile.getParent();
        Path temp = cacheFile.resolveSibling(fileName() + ".tmp");
        try {
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(temp, encode(catalog, etag, fetchedAtEpochMs), StandardCharsets.UTF_8);
            moveAtomically(temp, cacheFile);
        } catch (IOException | RuntimeException ex) {
            writable = false;
            deleteQuietly(temp);
            warnReadOnly();
        }
    }

    private void probeWritable() {
        Path parent = cacheFile.getParent();
        if (parent == null) {
            return;
        }
        try {
            Files.createDirectories(parent);
            if (!Files.isWritable(parent) || (Files.exists(cacheFile) && !Files.isWritable(cacheFile))) {
                writable = false;
                warnReadOnly();
            }
        } catch (IOException ex) {
            writable = false;
            warnReadOnly();
        }
    }

    private void warnReadOnly() {
        if (warnedReadOnly.compareAndSet(false, true)) {
            LOGGER.warn("Creator-Funded Catalog catalog caching disabled; config directory is not writable");
        }
    }

    private String fileName() {
        Path name = cacheFile.getFileName();
        return name == null ? "free-pack-catalog.json" : name.toString();
    }

    private static String encode(CatalogV1 catalog, String etag, long fetchedAtEpochMs) {
        Object parsed = ContractJson.parse(ContractV1Codec.writeCatalog(catalog));
        Map<String, Object> stored = new LinkedHashMap<>();
        if (parsed instanceof Map<?, ?> object) {
            for (Map.Entry<?, ?> entry : object.entrySet()) {
                stored.put(String.valueOf(entry.getKey()), entry.getValue());
            }
        }
        if (etag != null && !etag.isBlank()) {
            stored.put(ETAG_KEY, etag);
        }
        stored.put(FETCHED_AT_KEY, Long.valueOf(fetchedAtEpochMs));
        return ContractJson.stringify(stored);
    }

    private static long asLong(Object value, long fallback) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        return fallback;
    }

    private static void moveAtomically(Path temp, Path destination) throws IOException {
        try {
            Files.move(temp, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException ex) {
            Files.move(temp, destination, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
            LOGGER.debug("Could not delete catalog cache temp file");
        }
    }

    record CachedCatalog(CatalogV1 catalog, String etag, long fetchedAtEpochMs) {
    }
}
