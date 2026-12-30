package com.kerkfleet.aimbientmusic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * CI retries only transient Forge, plugin, and dependency resolution failures.
 */
class CiGradleResolutionRetryTest {

    private static final Path RETRY_SCRIPT = Path.of("scripts/ci-gradle-retry.sh");
    private static final Path CI_WORKFLOW = Path.of(".github/workflows/ci.yml");

    @TempDir
    Path tempDir;

    private Path fakeGradle;

    @Test
    @DisplayName("Retry script succeeds after a transient Forge dependency resolution failure")
    void retriesTransientDependencyResolutionThenSucceeds() throws Exception {
        writeFakeGradle(
                "Could not resolve net.minecraftforge:forge:1.20.1-47.2.0.",
                2);

        CommandResult result = runRetryDependencies();

        assertEquals(0, result.exitCode, result.output);
        assertEquals(2, readAttemptCount());
        assertTrue(result.output.contains("retrying"), result.output);
    }

    @Test
    @DisplayName("Retry script succeeds after a transient Gradle plugin resolution failure")
    void retriesTransientPluginResolutionThenSucceeds() throws Exception {
        writeFakeGradle(
                "Plugin [id: 'net.minecraftforge.gradle'] was not found in any of the following sources.",
                2);

        CommandResult result = runRetryHelp();

        assertEquals(0, result.exitCode, result.output);
        assertEquals(2, readAttemptCount());
    }

    @Test
    @DisplayName("Retry script does not retry a unit test failure")
    void doesNotRetryUnitTestFailure() throws Exception {
        writeFakeGradle("There were failing tests. See the report at: file:///tmp", 99);

        CommandResult result = runRetryTest();

        assertEquals(1, result.exitCode, result.output);
        assertEquals(1, readAttemptCount());
        assertFalse(result.output.contains("retrying"), result.output);
    }

    @Test
    @DisplayName("Retry script stops after the configured attempt limit")
    void stopsAfterMaxAttemptsOnPersistentResolutionFailure() throws Exception {
        writeFakeGradle("Could not GET 'https://maven.minecraftforge.net/'. Received status code 503",
                99);

        CommandResult result = runRetryDependencies();

        assertEquals(1, result.exitCode, result.output);
        assertEquals(3, readAttemptCount());
    }

    @Test
    @DisplayName("CI workflow caches Gradle, retries resolution, and keeps test check build and mod-jar")
    void ciWorkflowCachesGradleRetriesResolutionAndKeepsRequiredSteps() throws Exception {
        String workflow = Files.readString(CI_WORKFLOW);

        assertTrue(workflow.contains("runs-on: ubuntu-latest"), workflow);
        assertTrue(workflow.contains("cache: gradle"), workflow);
        assertTrue(workflow.contains("~/.gradle/caches"), workflow);
        assertTrue(workflow.contains("~/.gradle/wrapper"), workflow);
        assertTrue(workflow.contains("./scripts/ci-gradle-retry.sh --no-daemon dependencies"), workflow);
        assertTrue(workflow.contains("./scripts/ci-gradle-retry.sh test"), workflow);
        assertTrue(workflow.contains("./scripts/ci-gradle-retry.sh check"), workflow);
        assertTrue(workflow.contains("./scripts/ci-gradle-retry.sh build"), workflow);
        assertTrue(workflow.contains("name: mod-jar"), workflow);
        assertTrue(workflow.contains("path: build/libs/*.jar"), workflow);
        assertFalse(workflow.contains("runServer"), workflow);
        assertFalse(workflow.contains("dedicated server"), workflow);
        assertTrue(Files.isRegularFile(RETRY_SCRIPT), RETRY_SCRIPT.toString());
        assertTrue(Files.isExecutable(RETRY_SCRIPT), RETRY_SCRIPT + " must be executable");
    }

    private void writeFakeGradle(String failureMessage, int succeedOnAttempt) throws Exception {
        Path countFile = tempDir.resolve("attempts.txt");
        Files.writeString(countFile, "0", StandardCharsets.UTF_8);
        fakeGradle = tempDir.resolve("fake-gradlew");
        String script = "#!/usr/bin/env bash\n"
                + "set -euo pipefail\n"
                + "count_file='" + countFile.toAbsolutePath() + "'\n"
                + "count=$(cat \"${count_file}\")\n"
                + "count=$((count + 1))\n"
                + "printf '%s\\n' \"${count}\" > \"${count_file}\"\n"
                + "if (( count < " + succeedOnAttempt + " )); then\n"
                + "  echo " + shellQuote(failureMessage) + "\n"
                + "  exit 1\n"
                + "fi\n"
                + "echo resolved\n"
                + "exit 0\n";
        Files.writeString(fakeGradle, script, StandardCharsets.UTF_8);
        Files.setPosixFilePermissions(fakeGradle, Set.of(
                PosixFilePermission.OWNER_READ,
                PosixFilePermission.OWNER_WRITE,
                PosixFilePermission.OWNER_EXECUTE));
    }

    private CommandResult runRetryDependencies() throws Exception {
        return runProcess(new ProcessBuilder("bash", "scripts/ci-gradle-retry.sh", "dependencies"));
    }

    private CommandResult runRetryHelp() throws Exception {
        return runProcess(new ProcessBuilder("bash", "scripts/ci-gradle-retry.sh", "help"));
    }

    private CommandResult runRetryTest() throws Exception {
        return runProcess(new ProcessBuilder("bash", "scripts/ci-gradle-retry.sh", "test"));
    }

    private CommandResult runProcess(ProcessBuilder builder) throws Exception {
        builder.directory(Path.of("").toAbsolutePath().toFile());
        builder.redirectErrorStream(true);
        Map<String, String> env = builder.environment();
        env.put("GRADLEW", fakeGradle.toAbsolutePath().toString());
        env.put("GRADLE_RETRY_MAX_ATTEMPTS", "3");
        env.put("GRADLE_RETRY_DELAY_SECONDS", "0");

        Process process = builder.start();
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        boolean finished = process.waitFor(15, TimeUnit.SECONDS);
        assertTrue(finished, "retry script timed out: " + output);
        return new CommandResult(process.exitValue(), output);
    }

    private int readAttemptCount() throws Exception {
        return Integer.parseInt(Files.readString(tempDir.resolve("attempts.txt")).trim());
    }

    private static String shellQuote(String value) {
        return "'" + value.replace("'", "'\\''") + "'";
    }

    private static final class CommandResult {
        private final int exitCode;
        private final String output;

        private CommandResult(int exitCode, String output) {
            this.exitCode = exitCode;
            this.output = output;
        }
    }
}
