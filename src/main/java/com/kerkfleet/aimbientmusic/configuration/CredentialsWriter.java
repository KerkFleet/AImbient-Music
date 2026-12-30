package com.kerkfleet.aimbientmusic.configuration;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

/**
 * Updates only the top-level {@code hosted_account_token} line in
 * {@code config/aimbient-music-credentials.yml}.
 *
 * Comments, Bring Your Own Keys values, unknown keys, and line endings stay
 * byte-for-byte. Missing files get the standard template first. Unreadable,
 * malformed, or non-mapping files are left unchanged. Writes go through a
 * sibling temp file and an atomic replace. Log lines never include file
 * contents or secret values.
 */
public final class CredentialsWriter {

    private static final Logger LOGGER = LogManager.getLogger(CredentialsWriter.class);

    private static final Set<PosixFilePermission> OWNER_ONLY = PosixFilePermissions.fromString("rw-------");

    private static final Pattern TOP_LEVEL_TOKEN_LINE = Pattern.compile(
            "^(?:\"hosted_account_token\"|'hosted_account_token'|hosted_account_token)\\s*:");

    private static final CredentialsWriter DEFAULT = new CredentialsWriter(CredentialsWriter::moveAtomically);

    private final FileMover mover;

    CredentialsWriter(FileMover mover) {
        this.mover = Objects.requireNonNull(mover, "mover cannot be null");
    }

    /**
     * Writes {@code hosted_account_token} and leaves every other line unchanged.
     *
     * @param configDir Minecraft {@code config} directory
     * @param token hosted account token, or empty to clear it
     * @return success, or a failure that left the original file unchanged
     */
    public static Result writeHostedAccountToken(Path configDir, String token) {
        return DEFAULT.write(configDir, token);
    }

    /**
     * Clears the hosted account token the same way a save writes it.
     *
     * @param configDir Minecraft {@code config} directory
     * @return success, or a failure that left the original file unchanged
     */
    public static Result clearHostedAccountToken(Path configDir) {
        return writeHostedAccountToken(configDir, "");
    }

    Result write(Path configDir, String token) {
        Objects.requireNonNull(configDir, "configDir cannot be null");
        if (token == null || !isSafeToken(token)) {
            LOGGER.warn("Hosted account token was rejected; credentials file was not changed");
            return Result.failure("invalid token");
        }
        Path file = configDir.resolve(CredentialsFile.FILE_NAME);
        if (!Files.exists(file) && !CredentialsFile.createTemplateIfMissing(file)) {
            LOGGER.warn("Could not create credentials template; credentials file was not changed");
            return Result.failure("not writable");
        }
        return replaceToken(file, token);
    }

    private Result replaceToken(Path file, String token) {
        if (!Files.isRegularFile(file) || !Files.isReadable(file)) {
            LOGGER.warn("Credentials file is unreadable; credentials file was not changed");
            return Result.failure("unreadable");
        }
        byte[] original;
        try {
            original = Files.readAllBytes(file);
        } catch (IOException | RuntimeException failure) {
            LOGGER.warn("Credentials file is unreadable; credentials file was not changed");
            return Result.failure("unreadable");
        }
        String text;
        try {
            text = decodeUtf8(original);
        } catch (CharacterCodingException malformedUtf8) {
            LOGGER.warn("Credentials file is malformed; credentials file was not changed");
            return Result.failure("malformed");
        }
        Result validation = validateYamlMapping(text);
        if (!validation.success()) {
            return validation;
        }
        String updated = rewriteTokenLine(text, token);
        return writeAtomically(file, updated.getBytes(StandardCharsets.UTF_8));
    }

    private static Result validateYamlMapping(String text) {
        try {
            Yaml yaml = new Yaml(new SafeConstructor(new LoaderOptions()));
            Object loaded = yaml.load(text);
            if (!(loaded instanceof Map<?, ?>)) {
                LOGGER.warn("Credentials file is not a mapping; credentials file was not changed");
                return Result.failure("not a mapping");
            }
            return Result.ok();
        } catch (RuntimeException malformed) {
            LOGGER.warn("Credentials file is malformed; credentials file was not changed");
            return Result.failure("malformed");
        }
    }

    private Result writeAtomically(Path file, byte[] contents) {
        Path parent = file.getParent();
        if (parent == null) {
            LOGGER.warn("Credentials path has no parent directory; credentials file was not changed");
            return Result.failure("not writable");
        }
        Path temp = null;
        try {
            temp = Files.createTempFile(parent, "aimbient-music-credentials", ".tmp");
            if (!restrictOwnerOnly(temp)) {
                return Result.failure("not writable");
            }
            Files.write(temp, contents);
            mover.move(temp, file);
            temp = null;
            restrictOwnerOnly(file);
            return Result.ok();
        } catch (IOException | RuntimeException failure) {
            LOGGER.warn("Could not write credentials file; credentials file was not changed");
            return Result.failure("not writable");
        } finally {
            deleteQuietly(temp);
        }
    }

    static String rewriteTokenLine(String text, String token) {
        String replacement = "hosted_account_token: \"" + escapeYaml(token) + "\"";
        List<RawLine> lines = splitLines(text);
        boolean replaced = false;
        StringBuilder out = new StringBuilder(text.length() + replacement.length() + 2);
        for (RawLine line : lines) {
            if (isTopLevelTokenLine(line.content())) {
                out.append(replacement).append(line.ending());
                replaced = true;
            } else {
                out.append(line.content()).append(line.ending());
            }
        }
        if (!replaced) {
            appendMissingKey(out, lines, replacement);
        }
        return out.toString();
    }

    private static void appendMissingKey(StringBuilder out, List<RawLine> lines, String replacement) {
        String ending = preferredEnding(lines);
        if (out.length() > 0 && !endsWithLineBreak(out)) {
            out.append(ending);
        }
        out.append(replacement).append(ending);
    }

    private static boolean isTopLevelTokenLine(String content) {
        String trimmedStart = stripBom(content);
        if (trimmedStart.startsWith("#")) {
            return false;
        }
        return TOP_LEVEL_TOKEN_LINE.matcher(trimmedStart).find();
    }

    private static String stripBom(String content) {
        if (!content.isEmpty() && content.charAt(0) == '\uFEFF') {
            return content.substring(1);
        }
        return content;
    }

    static boolean isSafeToken(String token) {
        if (token.isEmpty()) {
            return true;
        }
        for (int i = 0; i < token.length(); i++) {
            char character = token.charAt(i);
            if (character < 0x21 || character > 0x7E || character == '"' || character == '\\') {
                return false;
            }
        }
        return true;
    }

    private static String escapeYaml(String token) {
        return token.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static String decodeUtf8(byte[] bytes) throws CharacterCodingException {
        return StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString();
    }

    static List<RawLine> splitLines(String text) {
        List<RawLine> lines = new ArrayList<>();
        int start = 0;
        int index = 0;
        while (index < text.length()) {
            char character = text.charAt(index);
            if (character == '\r') {
                boolean crlf = index + 1 < text.length() && text.charAt(index + 1) == '\n';
                lines.add(new RawLine(text.substring(start, index), crlf ? "\r\n" : "\r"));
                index += crlf ? 2 : 1;
                start = index;
            } else if (character == '\n') {
                lines.add(new RawLine(text.substring(start, index), "\n"));
                index++;
                start = index;
            } else {
                index++;
            }
        }
        if (start < text.length()) {
            lines.add(new RawLine(text.substring(start), ""));
        }
        return lines;
    }

    private static String preferredEnding(List<RawLine> lines) {
        for (int i = lines.size() - 1; i >= 0; i--) {
            String ending = lines.get(i).ending();
            if (!ending.isEmpty()) {
                return ending;
            }
        }
        return "\n";
    }

    private static boolean endsWithLineBreak(StringBuilder out) {
        char last = out.charAt(out.length() - 1);
        return last == '\n' || last == '\r';
    }

    private static boolean restrictOwnerOnly(Path file) {
        if (!FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            return true;
        }
        try {
            Files.setPosixFilePermissions(file, OWNER_ONLY);
            return true;
        } catch (IOException | RuntimeException failure) {
            LOGGER.warn("Could not set owner-only permissions on credentials file: {}", failure.getMessage());
            return false;
        }
    }

    private static void moveAtomically(Path temp, Path destination) throws IOException {
        try {
            Files.move(temp, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException unsupported) {
            Files.move(temp, destination, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void deleteQuietly(Path path) {
        if (path == null) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (IOException failure) {
            LOGGER.debug("Could not delete credentials temp file");
        }
    }

    @FunctionalInterface
    interface FileMover {
        void move(Path temp, Path destination) throws IOException;
    }

    record RawLine(String content, String ending) {
    }

    /**
     * Outcome of a credentials write. Failure reasons never include secrets.
     */
    public static final class Result {
        private final boolean success;
        private final String reason;

        private Result(boolean success, String reason) {
            this.success = success;
            this.reason = reason;
        }

        static Result ok() {
            return new Result(true, "");
        }

        static Result failure(String reason) {
            return new Result(false, reason);
        }

        public boolean success() {
            return success;
        }

        public String reason() {
            return reason;
        }
    }
}
