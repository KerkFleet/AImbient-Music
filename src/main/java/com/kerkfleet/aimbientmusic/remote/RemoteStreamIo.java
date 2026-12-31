package com.kerkfleet.aimbientmusic.remote;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.zip.GZIPInputStream;

/**
 * Bounded-buffer file copies, gzip decode, and SHA-256 for streamed downloads.
 *
 * Peak extra in-memory copy stays at {@link #BUFFER_BYTES}. Tests read
 * {@link #peakHeldBytes()} to prove a large body is not assembled in heap.
 */
final class RemoteStreamIo {

    static final int BUFFER_BYTES = 8192;

    private static final AtomicLong PEAK_HELD_BYTES = new AtomicLong();

    private RemoteStreamIo() {
    }

    static void resetPeakHeldBytes() {
        PEAK_HELD_BYTES.set(0L);
    }

    static long peakHeldBytes() {
        return PEAK_HELD_BYTES.get();
    }

    static void observeHeld(long held) {
        if (held <= 0L) {
            return;
        }
        PEAK_HELD_BYTES.accumulateAndGet(held, Math::max);
    }

    static void copyCapped(InputStream in, OutputStream out, int maxBytes) throws IOException {
        byte[] buffer = new byte[BUFFER_BYTES];
        observeHeld(buffer.length);
        long total = 0L;
        while (true) {
            if (Thread.currentThread().isInterrupted()) {
                throw new CancellationException("Remote request cancelled");
            }
            long room = (long) maxBytes + 1L - total;
            if (room <= 0L) {
                throw sizeCap();
            }
            int read = in.read(buffer, 0, (int) Math.min(buffer.length, room));
            if (read < 0) {
                return;
            }
            if (read == 0) {
                continue;
            }
            total += read;
            if (total > maxBytes) {
                throw sizeCap();
            }
            out.write(buffer, 0, read);
        }
    }

    static void decodeGzipFile(Path file, int maxBytes) throws IOException {
        Path fileName = file.getFileName();
        if (fileName == null) {
            throw new IOException("Remote download temp file has no file name");
        }
        Path decoded = file.resolveSibling(fileName.toString() + ".gunzip");
        try (InputStream raw = Files.newInputStream(file);
                InputStream gzip = new GZIPInputStream(raw);
                OutputStream out = Files.newOutputStream(decoded)) {
            copyCapped(gzip, out, maxBytes);
        } catch (IOException | RuntimeException ex) {
            deleteQuietly(decoded);
            throw ex;
        }
        try {
            Files.move(decoded, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            deleteQuietly(decoded);
            throw ex;
        }
    }

    static String sha256Hex(Path file) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream in = Files.newInputStream(file)) {
                byte[] buffer = new byte[BUFFER_BYTES];
                observeHeld(buffer.length);
                while (true) {
                    int read = in.read(buffer);
                    if (read < 0) {
                        break;
                    }
                    if (read > 0) {
                        digest.update(buffer, 0, read);
                    }
                }
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is required", ex);
        }
    }

    static IllegalStateException sizeCap() {
        return new IllegalStateException("Remote response exceeded size cap");
    }

    static void deleteQuietly(Path path) {
        if (path == null) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
            return;
        }
    }
}
