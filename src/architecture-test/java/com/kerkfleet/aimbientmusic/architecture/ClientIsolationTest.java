package com.kerkfleet.aimbientmusic.architecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * Keeps {@code net.minecraft.client.*} and client-only audio imports inside
 * client-gated packages. {@code checkArchitecture} runs this class.
 */
@AnalyzeClasses(packages = "com.kerkfleet.aimbientmusic", importOptions = ImportOption.DoNotIncludeTests.class)
public class ClientIsolationTest {

    @ArchTest
    static final ArchRule client_minecraft_imports_stay_in_client_gated_classes =
            ClientIsolationRules.client_minecraft_imports_stay_in_client_gated_classes;

    @ArchTest
    static final ArchRule client_only_audio_imports_stay_in_client_gated_classes =
            ClientIsolationRules.client_only_audio_imports_stay_in_client_gated_classes;

    @ArchTest
    static final ArchRule client_rendering_and_forge_client_imports_stay_gated =
            ClientIsolationRules.client_rendering_and_forge_client_imports_stay_gated;

    @ArchTest
    static final ArchRule client_package_is_only_reached_from_client_gated_or_mod_entry =
            ClientIsolationRules.client_package_is_only_reached_from_client_gated_or_mod_entry;
}
