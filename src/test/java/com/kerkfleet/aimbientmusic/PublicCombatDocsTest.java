package com.kerkfleet.aimbientmusic;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Public README and docs describe current aggro combat timing, Combat Intensity,
 * quiet-wait cancel rules, and one-time session error notices.
 */
class PublicCombatDocsTest {

    private static final Path README = Path.of("README.md");
    private static final Path DOCS = Path.of("docs");
    private static final Path SOURCE = Path.of("src/main/java");
    private static final Path PLAYER_DOCS = Path.of("docs/RELEASE_CHECKLIST.md");
    private static final Path CONFIG_README = Path.of(
            "src/main/java/com/kerkfleet/aimbientmusic/configuration/README.md");

    private static final List<String> INTENSITY_TABLE = List.of(
            "4+",
            "3+",
            "2+",
            "12 s",
            "10 s",
            "8 s",
            "6 s",
            "8 HP",
            "6 HP",
            "4 HP");

    private static final List<String> CANCEL_EVENTS = List.of(
            "counting aggro returning",
            "aggro mob hitting the player",
            "player hitting a hostile or angry neutral",
            "hostile or aggro mob trading damage");

    private static final List<String> NON_CANCEL_EVENTS = List.of(
            "Nearby mobs that are not counting",
            "hits on passives or unprovoked neutrals",
            "fall, lava, fire, or drowning");

    private static final List<String> SESSION_NOTICE_FACTS = List.of(
            "[AImbient]",
            "once per game session",
            "Prompt enhancement is off because the OpenAI key was rejected",
            "Stability key was rejected",
            "Hosted service can't be reached");

    private static final Pattern OLD_FLOOR_DEFAULT = Pattern.compile(
            "(?i)(default\\s*`?25\\.0`?|uses\\s+25\\s*s|default\\s+25\\s*s)");
    private static final Pattern OLD_QUIET_WAIT = Pattern.compile(
            "(?i)(8\\s*s(?:econds?)?\\s+quiet\\s+wait|quiet\\s+wait.{0,40}8\\s*s)");

    @Test
    @DisplayName("README and player docs state the 15 s default and 5 s quiet wait")
    void readmeAndPlayerDocsStateFifteenSecondFloorAndFiveSecondQuietWait() throws IOException {
        assertTimingCopy(Files.readString(README, StandardCharsets.UTF_8), "README.md");
        assertTimingCopy(Files.readString(PLAYER_DOCS, StandardCharsets.UTF_8),
                PLAYER_DOCS.toString());
        String configReadme = Files.readString(CONFIG_README, StandardCharsets.UTF_8);
        assertTrue(configReadme.contains("15.0") || configReadme.contains("15 s"),
                CONFIG_README + " is missing the 15 s combat play floor");
        assertTrue(configReadme.contains("5 s quiet wait"),
                CONFIG_README + " is missing the 5 s quiet wait");
    }

    @Test
    @DisplayName("README and player docs list quiet-wait cancel and non-cancel events")
    void readmeAndPlayerDocsListQuietWaitCancelRules() throws IOException {
        assertCancelCopy(Files.readString(README, StandardCharsets.UTF_8), "README.md");
        assertCancelCopy(Files.readString(PLAYER_DOCS, StandardCharsets.UTF_8),
                PLAYER_DOCS.toString());
    }

    @Test
    @DisplayName("README and docs show the Combat Intensity table")
    void readmeAndDocsShowCombatIntensityTable() throws IOException {
        assertIntensityTable(Files.readString(README, StandardCharsets.UTF_8), "README.md");
        assertIntensityTable(Files.readString(PLAYER_DOCS, StandardCharsets.UTF_8),
                PLAYER_DOCS.toString());
        String configReadme = Files.readString(CONFIG_README, StandardCharsets.UTF_8);
        assertTrue(configReadme.contains("4+/3+/2+"), CONFIG_README.toString());
        assertTrue(configReadme.contains("12/10/8 s"), CONFIG_README.toString());
        assertTrue(configReadme.contains("6 s"), CONFIG_README.toString());
        assertTrue(configReadme.contains("8/6/4 HP"), CONFIG_README.toString());
    }

    @Test
    @DisplayName("README and player docs describe one-time session error notices")
    void readmeAndPlayerDocsDescribeSessionErrorNotices() throws IOException {
        assertSessionNotices(Files.readString(README, StandardCharsets.UTF_8), "README.md");
        assertSessionNotices(Files.readString(PLAYER_DOCS, StandardCharsets.UTF_8),
                PLAYER_DOCS.toString());
    }

    @Test
    @DisplayName("Public docs do not keep the old 25 s floor or 8 s combat quiet wait as defaults")
    void publicDocsOmitOldCombatDefaults() throws IOException {
        List<String> hits = new ArrayList<>();
        for (Path file : publicDocFiles()) {
            String text = Files.readString(file, StandardCharsets.UTF_8);
            if (OLD_FLOOR_DEFAULT.matcher(text).find()) {
                hits.add(file + " documents the old 25 s combat play floor as a current default");
            }
            if (OLD_QUIET_WAIT.matcher(text).find()) {
                hits.add(file + " documents the old 8 s combat quiet wait as a current default");
            }
        }
        assertTrue(hits.isEmpty(), "old combat defaults remain in public docs: " + hits);
        String readme = Files.readString(README, StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);
        assertFalse(readme.contains("default `25.0`"));
        assertFalse(readme.contains("uses 25 s"));
    }

    private static void assertTimingCopy(String text, String file) {
        assertTrue(text.contains("min_play_seconds"), file + " is missing min_play_seconds");
        assertTrue(text.contains("default `15.0`") || text.contains("default 15"),
                file + " is missing the 15 s default");
        assertTrue(text.contains("Missing or unset uses 15 s"),
                file + " is missing the missing-or-unset 15 s rule");
        assertTrue(text.contains("5 s quiet wait"), file + " is missing the 5 s quiet wait");
    }

    private static void assertCancelCopy(String text, String file) {
        for (String event : CANCEL_EVENTS) {
            assertTrue(text.contains(event), file + " is missing cancel event: " + event);
        }
        for (String event : NON_CANCEL_EVENTS) {
            assertTrue(text.contains(event), file + " is missing non-cancel event: " + event);
        }
    }

    private static void assertIntensityTable(String text, String file) {
        assertTrue(text.contains("music_system.player_settings.combat_intensity"), file);
        for (String cell : INTENSITY_TABLE) {
            assertTrue(text.contains(cell), file + " is missing intensity table value: " + cell);
        }
        assertTrue(text.toLowerCase(Locale.ROOT).contains("tough"), file);
    }

    private static void assertSessionNotices(String text, String file) {
        for (String fact : SESSION_NOTICE_FACTS) {
            assertTrue(text.contains(fact), file + " is missing session notice copy: " + fact);
        }
    }

    private static List<Path> publicDocFiles() throws IOException {
        List<Path> files = new ArrayList<>();
        files.add(README);
        try (Stream<Path> docs = Files.walk(DOCS)) {
            docs.filter(Files::isRegularFile).forEach(files::add);
        }
        try (Stream<Path> source = Files.walk(SOURCE)) {
            source.filter(Files::isRegularFile)
                    .filter(PublicCombatDocsTest::isReadme)
                    .forEach(files::add);
        }
        return files;
    }

    private static boolean isReadme(Path path) {
        Path fileName = path.getFileName();
        return fileName != null && "README.md".equals(fileName.toString());
    }
}
