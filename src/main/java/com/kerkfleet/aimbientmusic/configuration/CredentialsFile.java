package com.kerkfleet.aimbientmusic.configuration;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Collection;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

/**
 * Loads {@code config/aimbient-music-credentials.yml}.
 *
 * First run writes a commented empty template. POSIX systems set owner-only
 * permissions. Unreadable or malformed files are treated as empty. Log lines
 * never include file contents or secret values.
 */
public final class CredentialsFile {

    private static final Logger LOGGER = LogManager.getLogger(CredentialsFile.class);

    public static final String FILE_NAME = "aimbient-music-credentials.yml";

    static final String TEMPLATE = """
            # Keep this file private. Never share it or include it in modpack exports.
            hosted_account_token: ""
            stability_api_key: ""
            llm_api_key: ""
            """;

    private static final Set<PosixFilePermission> OWNER_ONLY = PosixFilePermissions.fromString("rw-------");

    private final String hostedAccountToken;
    private final String stabilityApiKey;
    private final String llmApiKey;

    private CredentialsFile(String hostedAccountToken, String stabilityApiKey, String llmApiKey) {
        this.hostedAccountToken = hostedAccountToken;
        this.stabilityApiKey = stabilityApiKey;
        this.llmApiKey = llmApiKey;
    }

    /**
     * Empty credentials.
     *
     * @return empty snapshot
     */
    public static CredentialsFile empty() {
        return new CredentialsFile("", "", "");
    }

    /**
     * Creates the template when missing, then loads tokens.
     *
     * @param configDir Minecraft {@code config} directory
     * @return loaded credentials, or empty on failure
     */
    public static CredentialsFile load(Path configDir) {
        Objects.requireNonNull(configDir, "configDir cannot be null");
        Path file = configDir.resolve(FILE_NAME);
        if (!Files.exists(file) && !createTemplate(file)) {
            return empty();
        }
        return readExisting(file);
    }

    /**
     * Writes the empty credentials template when the file is missing.
     *
     * @param file credentials path
     * @return true when the file exists afterward
     */
    static boolean createTemplateIfMissing(Path file) {
        Objects.requireNonNull(file, "file cannot be null");
        if (Files.exists(file)) {
            return true;
        }
        return createTemplate(file);
    }

    public String hostedAccountToken() {
        return hostedAccountToken;
    }

    public String stabilityApiKey() {
        return stabilityApiKey;
    }

    public String llmApiKey() {
        return llmApiKey;
    }

    public boolean hasHostedAccountToken() {
        return !hostedAccountToken.isEmpty();
    }

    public boolean hasStabilityApiKey() {
        return !stabilityApiKey.isEmpty();
    }

    public boolean hasLlmApiKey() {
        return !llmApiKey.isEmpty();
    }

    private static boolean createTemplate(Path file) {
        try {
            Path parent = file.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(file, TEMPLATE, StandardCharsets.UTF_8);
            restrictPermissions(file);
            return true;
        } catch (IOException | RuntimeException failure) {
            LOGGER.warn("Could not create credentials template: {}", failure.getMessage());
            return false;
        }
    }

    private static CredentialsFile readExisting(Path file) {
        if (!Files.isReadable(file)) {
            LOGGER.warn("Credentials file is unreadable; treating as empty");
            return empty();
        }
        try (InputStream input = Files.newInputStream(file)) {
            Yaml yaml = new Yaml(new SafeConstructor(new LoaderOptions()));
            Object loaded = yaml.load(input);
            if (loaded == null) {
                return empty();
            }
            if (!(loaded instanceof Map<?, ?> map)) {
                LOGGER.warn("Credentials file is malformed; treating as empty");
                return empty();
            }
            restrictPermissions(file);
            return new CredentialsFile(
                    readSecret(map, "hosted_account_token"),
                    readSecret(map, "stability_api_key"),
                    readSecret(map, "llm_api_key"));
        } catch (IOException | RuntimeException failure) {
            LOGGER.warn("Credentials file is unreadable or malformed; treating as empty");
            return empty();
        }
    }

    private static String readSecret(Map<?, ?> map, String key) {
        Object value = map.get(key);
        if (value == null) {
            return "";
        }
        if (value instanceof Map<?, ?> || value instanceof Collection<?>) {
            return "";
        }
        return value.toString().trim();
    }

    private static void restrictPermissions(Path file) {
        if (!FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            return;
        }
        try {
            Files.setPosixFilePermissions(file, OWNER_ONLY);
        } catch (IOException | RuntimeException failure) {
            LOGGER.warn("Could not set owner-only permissions on credentials file: {}", failure.getMessage());
        }
    }
}
