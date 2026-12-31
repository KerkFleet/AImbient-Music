package com.kerkfleet.aimbientmusic;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

/**
 * Public docs list only working settings. Retired and removed keys stay out of
 * {@code README.md}, {@code docs/}, and source package {@code README.md} files.
 */
class PublicDocsSettingsTest {

    private static final Path README = Path.of("README.md");
    private static final Path DOCS = Path.of("docs");
    private static final Path SOURCE = Path.of("src/main/java");
    private static final String MUSIC_SYSTEM_PREFIX = "music_system";
    private static final List<String> RETIRED_OR_REMOVED = List.of(
            "new_generation_probability",
            "relative_to_minecraft",
            "frequency_setting",
            "interruption_style",
            "disable_vanilla_music",
            "failure_cooldown_seconds",
            "window_seconds",
            "debounce_enabled",
            "temperature_threshold",
            "enable_temperature_fallback",
            "nether_category_override",
            "end_category_override",
            "log_categorization_decisions");
    private static final Set<String> LOG_COMPONENTS = Set.of(
            "music_system.debug.log_components.context_gathering",
            "music_system.debug.log_components.trigger_detection",
            "music_system.debug.log_components.state_machine",
            "music_system.debug.log_components.pipeline_execution",
            "music_system.debug.log_components.event_flow",
            "music_system.debug.log_components.audio_system");
    private static final List<String> REPLACEMENT_README_ENTRIES = List.of(
            "music_system.audio.volume.master",
            "music_system.audio.playback.fade_in_duration",
            "auto",
            "music_system.player_settings.generation_frequency",
            "music_system.player_settings.combat_intensity",
            "music_system.player_settings.music_frequency",
            "sparse",
            "balanced",
            "frequent",
            "continuous",
            "music_system.player_settings.track_length",
            "short",
            "dynamic",
            "long",
            "music_system.player_settings.enabled",
            "connection.free_pack_cache_mb",
            "F6",
            "F7",
            "F8",
            "Open Config Screen",
            "flagged-tracks.yml",
            "Docs",
            "Creator-Funded Catalog",
            "music_system.algorithm.biome_categorization.forest_tags",
            "music_system.algorithm.biome_categorization.plains_tags",
            "music_system.algorithm.biome_categorization.mountain_tags",
            "music_system.algorithm.biome_categorization.desert_tags",
            "music_system.algorithm.biome_categorization.jungle_tags",
            "music_system.algorithm.biome_categorization.savanna_tags",
            "music_system.algorithm.biome_categorization.water_tags",
            "music_system.algorithm.biome_categorization.frozen_tags",
            "music_system.algorithm.biome_categorization.swamp_tags",
            "music_system.algorithm.biome_categorization.cave_tags");

    @Test
    @DisplayName("Public docs omit retired and removed config keys")
    void publicDocsOmitRetiredAndRemovedKeys() throws IOException {
        List<String> hits = new ArrayList<>();
        for (Path file : publicDocFiles()) {
            String text = Files.readString(file, StandardCharsets.UTF_8);
            for (String key : RETIRED_OR_REMOVED) {
                if (text.contains(key)) {
                    hits.add(file + " contains " + key);
                }
            }
        }
        assertTrue(hits.isEmpty(), "retired or removed keys remain in public docs: " + hits);
    }

    @Test
    @DisplayName("Fully written music_system keys in public docs exist in defaults or log_components")
    void documentedMusicSystemKeysExist() throws IOException {
        Set<String> allowed = allowedMusicSystemKeys();
        List<String> unknown = new ArrayList<>();
        for (Path file : publicDocFiles()) {
            String text = Files.readString(file, StandardCharsets.UTF_8);
            for (String key : fullyWrittenMusicSystemKeys(text)) {
                if (!allowed.contains(key)) {
                    unknown.add(file + " documents " + key);
                }
            }
        }
        assertTrue(unknown.isEmpty(), "unknown music_system keys in public docs: " + unknown);
    }

    @Test
    @DisplayName("README lists the replacement working settings")
    void replacementReadmeEntriesArePresent() throws IOException {
        String readme = Files.readString(README, StandardCharsets.UTF_8);
        List<String> missing = new ArrayList<>();
        for (String entry : REPLACEMENT_README_ENTRIES) {
            if (!readme.contains(entry)) {
                missing.add(entry);
            }
        }
        assertTrue(missing.isEmpty(), "README is missing replacement entries: " + missing);
        assertFalse(readme.contains("relative_to_minecraft"));
        assertFalse(readme.contains("new_generation_probability"));
        assertFalse(readme.contains("frequency_setting"));
    }

    private static List<Path> publicDocFiles() throws IOException {
        List<Path> files = new ArrayList<>();
        files.add(README);
        try (Stream<Path> docs = Files.walk(DOCS)) {
            docs.filter(Files::isRegularFile).forEach(files::add);
        }
        try (Stream<Path> source = Files.walk(SOURCE)) {
            source.filter(Files::isRegularFile)
                    .filter(PublicDocsSettingsTest::isReadme)
                    .forEach(files::add);
        }
        return files;
    }

    private static boolean isReadme(Path path) {
        Path fileName = path.getFileName();
        return fileName != null && "README.md".equals(fileName.toString());
    }

    private static Set<String> fullyWrittenMusicSystemKeys(String text) {
        Set<String> keys = new LinkedHashSet<>();
        int index = 0;
        while (index < text.length()) {
            int start = text.indexOf(MUSIC_SYSTEM_PREFIX, index);
            if (start < 0) {
                break;
            }
            int end = start + MUSIC_SYSTEM_PREFIX.length();
            boolean wroteSegment = false;
            while (end < text.length() && text.charAt(end) == '.') {
                int segmentStart = end + 1;
                int segmentEnd = segmentStart;
                while (segmentEnd < text.length() && isKeyChar(text.charAt(segmentEnd))) {
                    segmentEnd++;
                }
                if (segmentEnd == segmentStart) {
                    break;
                }
                wroteSegment = true;
                end = segmentEnd;
            }
            if (wroteSegment && !isWildcardSuffix(text, end)) {
                keys.add(text.substring(start, end));
            }
            index = start + MUSIC_SYSTEM_PREFIX.length();
        }
        return keys;
    }

    private static boolean isKeyChar(char value) {
        return (value >= 'A' && value <= 'Z')
                || (value >= 'a' && value <= 'z')
                || (value >= '0' && value <= '9')
                || value == '_';
    }

    private static boolean isWildcardSuffix(String text, int end) {
        if (end < text.length() && text.charAt(end) == '*') {
            return true;
        }
        return end + 1 < text.length()
                && text.charAt(end) == '.'
                && text.charAt(end + 1) == '*';
    }

    private static Set<String> allowedMusicSystemKeys() throws IOException {
        Set<String> leaves = leafKeys(bundledDefaults());
        Set<String> allowed = new LinkedHashSet<>(leaves);
        allowed.addAll(LOG_COMPONENTS);
        for (String leaf : leaves) {
            String prefix = leaf;
            while (prefix.contains(".")) {
                prefix = prefix.substring(0, prefix.lastIndexOf('.'));
                allowed.add(prefix);
            }
        }
        return allowed;
    }

    private static Set<String> leafKeys(String yaml) {
        Object loaded = new Yaml().load(yaml);
        Set<String> leaves = new LinkedHashSet<>();
        collectLeaves("", loaded, leaves);
        return leaves;
    }

    private static void collectLeaves(String prefix, Object node, Set<String> leaves) {
        if (node instanceof java.util.Map<?, ?> map) {
            for (java.util.Map.Entry<?, ?> entry : map.entrySet()) {
                String key = String.valueOf(entry.getKey());
                String path = prefix.isEmpty() ? key : prefix + "." + key;
                collectLeaves(path, entry.getValue(), leaves);
            }
            return;
        }
        leaves.add(prefix);
    }

    private static String bundledDefaults() throws IOException {
        try (InputStream input = PublicDocsSettingsTest.class.getResourceAsStream(
                "/music-config-defaults.yml")) {
            if (input == null) {
                throw new IOException("Bundled defaults resource is missing");
            }
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
