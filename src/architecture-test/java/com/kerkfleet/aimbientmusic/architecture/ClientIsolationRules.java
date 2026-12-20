package com.kerkfleet.aimbientmusic.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.lang.ArchRule;

/**
 * Shared ArchUnit rules that keep client-only APIs inside client-gated classes.
 */
final class ClientIsolationRules {

    private ClientIsolationRules() {
    }

    static final ArchRule client_minecraft_imports_stay_in_client_gated_classes = noClasses()
            .that(ClientGating.notClientGated())
            .should().dependOnClassesThat().resideInAPackage("net.minecraft.client..")
            .because("net.minecraft.client imports must stay in client-gated packages "
                    + "so a dedicated server never loads client classes");

    static final ArchRule client_only_audio_imports_stay_in_client_gated_classes = noClasses()
            .that(ClientGating.notClientGated())
            .should().dependOnClassesThat().resideInAnyPackage(
                    "net.minecraft.client.sounds..",
                    "com.mojang.blaze3d.audio..")
            .because("Client-only audio imports must stay in client-gated packages");

    static final ArchRule client_rendering_and_forge_client_imports_stay_gated = noClasses()
            .that(ClientGating.notClientGated())
            .should().dependOnClassesThat().resideInAnyPackage(
                    "com.mojang.blaze3d..",
                    "net.minecraftforge.client..")
            .because("Client rendering and Forge client APIs must stay in client-gated packages");

    static final ArchRule client_package_is_only_reached_from_client_gated_or_mod_entry = noClasses()
            .that(ClientGating.notClientGated())
            .and().doNotHaveFullyQualifiedName(ClientGating.MOD_CLASS)
            .should().dependOnClassesThat().resideInAnyPackage(
                    "com.kerkfleet.aimbientmusic.client",
                    "com.kerkfleet.aimbientmusic.client..")
            .because("Only client-gated classes and the DistExecutor mod entry may depend on the client package");
}
