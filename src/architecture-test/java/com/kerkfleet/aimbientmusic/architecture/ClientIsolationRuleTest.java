package com.kerkfleet.aimbientmusic.architecture;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.EvaluationResult;

import architecturefixtures.UngatedClientAudioImport;
import architecturefixtures.UngatedClientImport;
import architecturefixtures.UngatedClientPackageDependency;

/**
 * Proves the client-isolation ArchUnit rules fail on ungated fixtures.
 */
public class ClientIsolationRuleTest {

    @Test
    @DisplayName("Client Minecraft rule fails when an ungated class imports net.minecraft.client")
    void clientMinecraftRuleFailsOnUngatedImport() {
        EvaluationResult result = evaluate(
                ClientIsolationRules.client_minecraft_imports_stay_in_client_gated_classes,
                UngatedClientImport.class);
        assertTrue(result.hasViolation(), result.getFailureReport().toString());
        assertTrue(result.getFailureReport().toString().contains("UngatedClientImport"));
    }

    @Test
    @DisplayName("Client audio rule fails when an ungated class imports client sounds")
    void clientAudioRuleFailsOnUngatedImport() {
        EvaluationResult result = evaluate(
                ClientIsolationRules.client_only_audio_imports_stay_in_client_gated_classes,
                UngatedClientAudioImport.class);
        assertTrue(result.hasViolation(), result.getFailureReport().toString());
        assertTrue(result.getFailureReport().toString().contains("UngatedClientAudioImport"));
    }

    @Test
    @DisplayName("Client package rule fails when an ungated class depends on the client package")
    void clientPackageRuleFailsOnUngatedDependency() {
        EvaluationResult result = evaluate(
                ClientIsolationRules.client_package_is_only_reached_from_client_gated_or_mod_entry,
                UngatedClientPackageDependency.class);
        assertTrue(result.hasViolation(), result.getFailureReport().toString());
        assertTrue(result.getFailureReport().toString().contains("UngatedClientPackageDependency"));
    }

    @Test
    @DisplayName("Client Minecraft rule allows a class that lives in the client package")
    void clientMinecraftRuleAllowsClientPackage() {
        JavaClasses classes = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("com.kerkfleet.aimbientmusic");
        EvaluationResult result = ClientIsolationRules.client_minecraft_imports_stay_in_client_gated_classes
                .evaluate(classes);
        assertFalse(result.hasViolation(), result.getFailureReport().toString());
        assertTrue(classes.contain("com.kerkfleet.aimbientmusic.client.shell.ClientModLifecycle"));
    }

    private static EvaluationResult evaluate(
            com.tngtech.archunit.lang.ArchRule rule, Class<?> fixture) {
        JavaClasses classes = new ClassFileImporter().importClasses(fixture);
        return rule.evaluate(classes);
    }
}
