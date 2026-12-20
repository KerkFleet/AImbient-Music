package com.kerkfleet.aimbientmusic.domain.models;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;

/**
 * Contract tests for {@link GenerationPort} and the Phase 1a {@link NoGeneration} port.
 *
 * @author KerkFleet
 */
class GenerationPortContractTest {

    @Test
    @DisplayName("NoGeneration reports UNAVAILABLE")
    void noGenerationReportsUnavailable() {
        GenerationPort port = new NoGeneration();

        assertInstanceOf(GenerationPort.class, port);
        assertEquals(GenerationAvailability.UNAVAILABLE, port.availability());
    }

    @Test
    @DisplayName("NoGeneration requestAsync and cancel stay UNAVAILABLE and do not throw")
    void noGenerationRequestAndCancelAreNoOps() {
        GenerationPort port = new NoGeneration();
        TrackRequest request = sampleRequest();

        port.requestAsync(request, "req-1");
        port.cancel("req-1");
        port.requestAsync(null, null);
        port.cancel(null);

        assertEquals(GenerationAvailability.UNAVAILABLE, port.availability());
        assertSame(GenerationAvailability.UNAVAILABLE, port.availability());
    }

    @Test
    @DisplayName("NoGeneration has no network or HTTP dependencies")
    void noGenerationMakesNoNetworkCall() {
        JavaClasses classes = new ClassFileImporter().importClasses(NoGeneration.class);

        noClasses()
                .should().dependOnClassesThat().resideInAnyPackage(
                        "java.net..",
                        "javax.net..",
                        "jdk.internal.net..",
                        "okhttp3..",
                        "org.apache.http..",
                        "org.apache.hc..")
                .because("NoGeneration must never open a network connection or spend generation credits")
                .check(classes);
    }

    private static TrackRequest sampleRequest() {
        ContextFingerprint context = new ContextFingerprint(
                "overworld",
                "minecraft:plains",
                Set.of("minecraft:is_overworld"),
                false,
                "day",
                "clear",
                "exploring",
                false,
                false,
                null);
        return new TrackRequest(context, TrackLengthBucket.MEDIUM, PlaybackPriority.AMBIENT, false);
    }
}
