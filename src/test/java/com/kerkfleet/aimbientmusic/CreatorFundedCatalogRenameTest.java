package com.kerkfleet.aimbientmusic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.client.gui.AccountSignInCopy;
import com.kerkfleet.aimbientmusic.client.gui.AccountSignInLayout;
import com.kerkfleet.aimbientmusic.configuration.ConnectionMode;
import com.kerkfleet.aimbientmusic.configuration.StatusModeLine;
import com.kerkfleet.aimbientmusic.remote.hosted.HostedAccountSnapshot;

/**
 * Player-facing catalog copy uses Creator-Funded Catalog. Internal
 * {@code free_pack} identifiers stay unchanged.
 */
class CreatorFundedCatalogRenameTest {

    private static final String OLD_NAME = "Free Music Pack";
    private static final String NEW_NAME = "Creator-Funded Catalog";
    private static final Path LANG = Path.of(
            "src/main/resources/assets/aimbientmusic/lang/en_us.json");
    private static final Path README = Path.of("README.md");
    private static final Path DOCS = Path.of("docs");
    private static final Path DEFAULTS = Path.of("src/main/resources/music-config-defaults.yml");
    private static final Path CHANGELOG = Path.of("changelog.txt");
    private static final Path CONTRACTS = Path.of("contracts/v1");
    private static final List<Path> PLAYER_FACING_JAVA = List.of(
            Path.of("src/main/java/com/kerkfleet/aimbientmusic/configuration/StatusModeLine.java"),
            Path.of("src/main/java/com/kerkfleet/aimbientmusic/configuration/MusicConfigDefaults.java"),
            Path.of("src/main/java/com/kerkfleet/aimbientmusic/MusicSystemManager.java"),
            Path.of("src/main/java/com/kerkfleet/aimbientmusic/client/gui/StatusSnapshot.java"),
            Path.of("src/main/java/com/kerkfleet/aimbientmusic/client/gui/StatusScreenRefresh.java"),
            Path.of("src/main/java/com/kerkfleet/aimbientmusic/client/gui/AccountSignInSession.java"),
            Path.of("src/main/java/com/kerkfleet/aimbientmusic/client/gui/AimbientStatusScreen.java"));

    @Test
    @DisplayName("Player-facing files and string literals no longer say Free Music Pack")
    void playerFacingCopyOmitsOldCatalogName() throws Exception {
        List<String> hits = new ArrayList<>();
        scanFile(LANG, hits);
        scanFile(README, hits);
        scanTree(DOCS, hits);
        scanFile(DEFAULTS, hits);
        scanFile(CHANGELOG, hits);
        scanPlayerFacingJavaLiterals(hits);
        assertTrue(hits.isEmpty(), "player-facing old catalog name remains: " + hits);
    }

    @Test
    @DisplayName("Mode line reads Mode: Hosted (Creator-Funded Catalog)")
    void modeLineUsesCreatorFundedCatalog() throws Exception {
        assertEquals(
                "Mode: Hosted (Creator-Funded Catalog)",
                langValue("aimbientmusic.status.modeLine"));
        assertEquals(
                "Mode: Hosted (Creator-Funded Catalog)",
                StatusModeLine.format(
                        ConnectionMode.HOSTED,
                        HostedAccountSnapshot.unauthenticated(),
                        false,
                        false,
                        true,
                        false));
    }

    @Test
    @DisplayName("Consent title, body, and notice use Creator-Funded Catalog")
    void consentCopyUsesCreatorFundedCatalog() throws Exception {
        String title = langValue("aimbientmusic.consent.title");
        String body = langValue("aimbientmusic.consent.body");
        String notice = langValue("aimbientmusic.notice.freePackConsent");

        assertEquals("Download the Creator-Funded Catalog?", title);
        assertTrue(body.contains(NEW_NAME), body);
        assertTrue(body.contains("AI-generated"), body);
        assertTrue(body.contains("cdn.aimbientmusic.com"), body);
        assertEquals(
                "AImbient Music can download the Creator-Funded Catalog. Choose Accept or Decline.",
                notice);
        assertFalse(title.contains(OLD_NAME), title);
        assertFalse(body.contains(OLD_NAME), body);
        assertFalse(notice.contains(OLD_NAME), notice);
    }

    @Test
    @DisplayName("Sign-in line uses Creator-Funded Catalog and still fits the compact width")
    void signInLineUsesCreatorFundedCatalog() throws Exception {
        String byok = langValue(AccountSignInCopy.SIGNED_OUT_BYOK);
        String session = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/gui/AccountSignInSession.java"));

        assertEquals(
                "Creator-Funded Catalog, Local, and Bring Your Own Keys (BYOK)",
                byok);
        assertTrue(session.contains(
                "Creator-Funded Catalog, Local, and Bring Your Own Keys (BYOK)"));
        for (String line : AccountSignInLayout.wrap(byok)) {
            assertTrue(
                    AccountSignInLayout.asciiWidth(line)
                            <= AccountSignInLayout.COMPACT_VIEWPORT_WIDTH,
                    "wrapped sign-in line exceeds 320: " + line);
        }
        List<AccountSignInLayout.PlacedLine> lines = AccountSignInLayout.signedOutLines(
                langValue(AccountSignInCopy.SIGNED_OUT_INTRO),
                byok,
                langValue(AccountSignInCopy.SIGNED_OUT_BYOK_REST),
                "");
        for (AccountSignInLayout.PlacedLine line : lines) {
            assertTrue(
                    AccountSignInLayout.asciiWidth(line.text())
                            <= AccountSignInLayout.COMPACT_VIEWPORT_WIDTH,
                    "signed-out line exceeds 320: " + line.text());
        }
        int backBottom = AccountSignInLayout.signedOutBackY(lines)
                + AccountSignInLayout.BUTTON_HEIGHT;
        assertTrue(backBottom <= AccountSignInLayout.COMPACT_VIEWPORT_HEIGHT,
                "signed-out Back bottom " + backBottom + " exceeds 240");
    }

    @Test
    @DisplayName("Internal free_pack identifiers and contracts/v1 stay unchanged")
    void internalIdentifiersStayUnchanged() throws Exception {
        String defaults = Files.readString(DEFAULTS);
        String cache = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/library/FreePackTrackCache.java"));
        String catalog = Files.readString(CONTRACTS.resolve("examples/catalog.free-pack.valid.json"));
        String lang = Files.readString(LANG);

        assertTrue(defaults.contains("free_pack_catalog_url:"));
        assertTrue(defaults.contains("free_pack_download_consent:"));
        assertTrue(defaults.contains("free_pack_cache_mb:"));
        assertTrue(defaults.contains("https://cdn.aimbientmusic.com/free-pack/catalog.json"));
        assertTrue(cache.contains("cache/free-pack"));
        assertTrue(cache.contains("\"free-pack\""));
        assertTrue(Files.exists(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/library/FreePackTrackCache.java")));
        assertTrue(Files.exists(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/gui/FreePackConsentScreen.java")));
        assertTrue(lang.contains("\"aimbientmusic.notice.freePackConsent\""));
        assertTrue(catalog.contains("\"tier\": \"free_pack\""));
        assertTrue(catalog.contains("https://cdn.aimbientmusic.com/free-pack/free-0001.ogg"));
        try (Stream<Path> files = Files.walk(CONTRACTS)) {
            List<Path> contractFiles = files.filter(Files::isRegularFile).toList();
            assertFalse(contractFiles.isEmpty(), "contracts/v1 must stay present");
            for (Path file : contractFiles) {
                String text = Files.readString(file, StandardCharsets.UTF_8);
                assertFalse(text.contains(NEW_NAME), file + " must keep contract identifiers");
                assertFalse(text.contains(OLD_NAME), file + " must keep contract identifiers");
            }
        }
        String schema = Files.readString(CONTRACTS.resolve("catalog.schema.json"));
        assertTrue(schema.contains("\"tier\": { \"type\": \"string\" }"));
        assertTrue(catalog.contains("\"tier\": \"free_pack\""));
    }

    private static void scanTree(Path root, List<String> hits) throws IOException {
        try (Stream<Path> files = Files.walk(root)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                scanFile(file, hits);
            }
        }
    }

    private static void scanFile(Path file, List<String> hits) throws IOException {
        String text = Files.readString(file, StandardCharsets.UTF_8);
        if (text.contains(OLD_NAME)) {
            hits.add(file.toString());
        }
    }

    private static void scanPlayerFacingJavaLiterals(List<String> hits) throws IOException {
        for (Path file : PLAYER_FACING_JAVA) {
            String source = Files.readString(file, StandardCharsets.UTF_8);
            for (String literal : stringLiterals(source)) {
                if (literal.contains(OLD_NAME)) {
                    hits.add(file + ": " + literal);
                }
            }
        }
    }

    private static List<String> stringLiterals(String source) {
        List<String> literals = new ArrayList<>();
        int i = 0;
        while (i < source.length()) {
            char ch = source.charAt(i);
            if (ch == '/' && i + 1 < source.length() && source.charAt(i + 1) == '/') {
                i = skipLine(source, i);
                continue;
            }
            if (ch == '/' && i + 1 < source.length() && source.charAt(i + 1) == '*') {
                i = skipBlock(source, i + 2);
                continue;
            }
            if (ch == '"') {
                StringBuilder literal = new StringBuilder();
                i++;
                while (i < source.length()) {
                    char current = source.charAt(i);
                    if (current == '\\' && i + 1 < source.length()) {
                        literal.append(source.charAt(i + 1));
                        i += 2;
                        continue;
                    }
                    if (current == '"') {
                        i++;
                        break;
                    }
                    literal.append(current);
                    i++;
                }
                literals.add(literal.toString());
                continue;
            }
            i++;
        }
        return literals;
    }

    private static int skipLine(String source, int start) {
        int newline = source.indexOf('\n', start);
        return newline < 0 ? source.length() : newline + 1;
    }

    private static int skipBlock(String source, int start) {
        int end = source.indexOf("*/", start);
        return end < 0 ? source.length() : end + 2;
    }

    private static String langValue(String key) throws Exception {
        String json = Files.readString(LANG);
        Matcher matcher = Pattern.compile("\"" + Pattern.quote(key) + "\": \"([^\"]+)\"").matcher(json);
        assertTrue(matcher.find(), "missing lang key " + key);
        return matcher.group(1);
    }
}
