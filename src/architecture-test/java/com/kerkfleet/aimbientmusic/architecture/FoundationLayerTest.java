package com.kerkfleet.aimbientmusic.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.fields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * Architecture tests for Foundation Layer compliance.
 * 
 * Ensures that:
 * - Foundation layer has no dependencies on other layers
 * - All events extend MusicEvent
 * - Event handlers implement EventHandler interface
 * - No direct Minecraft dependencies outside foundation
 */
@AnalyzeClasses(packages = "com.kerkfleet.aimbientmusic", importOptions = ImportOption.DoNotIncludeTests.class)
public class FoundationLayerTest {

    @ArchTest
    static final ArchRule foundation_layer_should_not_depend_on_other_layers = noClasses()
            .that().resideInAPackage("..foundation..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "..processing..",
                    "..state..",
                    "..strategy..",
                    "..configuration..")
            .because("Foundation layer should be independent of other layers");

    @ArchTest
    static final ArchRule all_events_should_extend_music_event = classes()
            .that().resideInAPackage("..foundation.events..")
            .and().haveSimpleNameEndingWith("Event")
            .should().beAssignableTo("com.kerkfleet.aimbientmusic.foundation.events.MusicEvent")
            .because("All events must extend MusicEvent for consistency");

    @ArchTest
    static final ArchRule events_should_be_immutable = classes()
            .that().resideInAPackage("..foundation.events..")
            .and().haveSimpleNameEndingWith("Event")
            .should().haveOnlyFinalFields()
            .because("Events should be immutable");

    @ArchTest
    static final ArchRule event_handlers_should_implement_interface = classes()
            .that()
            .resideInAnyPackage("..foundation..", "..processing..", "..state..", "..strategy..", "..configuration..")
            .and().haveSimpleNameEndingWith("Handler")
            .and().areNotMemberClasses() // Exclude inner classes like HandlerWrapper
            .and().areNotInterfaces() // Exclude the EventHandler interface itself
            .should().implement("com.kerkfleet.aimbientmusic.foundation.eventbus.EventHandler")
            .allowEmptyShould(true) // Allow the rule to pass if no handler classes exist yet
            .because("All event handlers must implement EventHandler interface");

    @ArchTest
    static final ArchRule minecraft_dependencies_only_in_foundation_and_client = noClasses()
            .that().resideInAnyPackage("..processing..", "..state..", "..strategy..", "..configuration..")
            .should().dependOnClassesThat().resideInAnyPackage("net.minecraft..", "net.minecraftforge..")
            .because("Only foundation and client packages should have Minecraft dependencies");

    @ArchTest
    static final ArchRule domain_should_stay_free_of_minecraft_forge_mojang_and_lwjgl = noClasses()
            .that().resideInAPackage("..domain..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "net.minecraft..",
                    "net.minecraftforge..",
                    "com.mojang..",
                    "org.lwjgl..")
            .because("Domain seam types must stay pure Java");

    @ArchTest
    static final ArchRule core_should_stay_free_of_minecraft_forge_mojang_and_lwjgl = noClasses()
            .that().resideInAPackage("..core..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "net.minecraft..",
                    "net.minecraftforge..",
                    "com.mojang..",
                    "org.lwjgl..")
            .because("Core trigger types must stay pure Java");

    @ArchTest
    static final ArchRule library_should_stay_free_of_minecraft_forge_mojang_and_lwjgl = noClasses()
            .that().resideInAPackage("..library..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "net.minecraft..",
                    "net.minecraftforge..",
                    "com.mojang..",
                    "org.lwjgl..")
            .because("Library index, import, and cache code must stay pure Java");

    @ArchTest
    static final ArchRule contract_should_stay_free_of_minecraft_forge_mojang_and_lwjgl = noClasses()
            .that().resideInAPackage("..contract..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "net.minecraft..",
                    "net.minecraftforge..",
                    "com.mojang..",
                    "org.lwjgl..")
            .because("Contract DTOs and codec must stay pure Java");

    @ArchTest
    static final ArchRule remote_should_stay_free_of_minecraft_forge_mojang_and_lwjgl = noClasses()
            .that().resideInAPackage("..remote..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "net.minecraft..",
                    "net.minecraftforge..",
                    "com.mojang..",
                    "org.lwjgl..")
            .because("Remote HTTP transport must stay pure Java");

    @ArchTest
    static final ArchRule prompt_should_stay_free_of_minecraft_forge_mojang_and_lwjgl = noClasses()
            .that().resideInAPackage("..prompt..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "net.minecraft..",
                    "net.minecraftforge..",
                    "com.mojang..",
                    "org.lwjgl..")
            .because("Prompt builder must stay pure Java");

    @ArchTest
    static final ArchRule generation_should_stay_free_of_minecraft_forge_mojang_and_lwjgl = noClasses()
            .that().resideInAPackage("..generation..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "net.minecraft..",
                    "net.minecraftforge..",
                    "com.mojang..",
                    "org.lwjgl..")
            .because("Generation gate and last-select signal must stay pure Java");

    @ArchTest
    static final ArchRule event_bus_interfaces_should_be_interfaces = classes()
            .that().haveSimpleNameEndingWith("EventBus")
            .and().resideInAPackage("..foundation.eventbus..")
            .and().haveSimpleNameNotContaining("Adapter") // Allow adapter implementations
            .and().haveSimpleNameNotContaining("Impl") // Allow implementation classes
            .should().beInterfaces()
            .because("Core EventBus contracts should be interfaces, but implementations like Adapters are allowed");

    @ArchTest
    static final ArchRule foundation_classes_should_have_proper_naming = classes()
            .that().resideInAPackage("..foundation..")
            .and().areNotInterfaces()
            .and().areNotEnums()
            .should().haveSimpleNameNotEndingWith("Impl")
            .because("Avoid 'Impl' suffix, use descriptive names like 'ForgeEventBusAdapter'");

    @ArchTest
    static final ArchRule events_should_have_timestamp = classes()
            .that().resideInAPackage("..foundation.events..")
            .and().haveSimpleNameEndingWith("Event")
            .should().beAssignableTo("com.kerkfleet.aimbientmusic.foundation.events.MusicEvent")
            .because("Events should extend MusicEvent which provides timestamp");

    @ArchTest
    static final ArchRule infrastructure_classes_should_be_in_correct_package = classes()
            .that().haveSimpleNameEndingWith("Connector")
            .or().haveSimpleNameEndingWith("Engine")
            .or().haveSimpleNameContaining("FileManager")
            .should().resideInAPackage("..foundation.infrastructure..")
            .allowEmptyShould(true)
            .because("Infrastructure classes should be in foundation.infrastructure package");

    @ArchTest
    static final ArchRule no_static_mutable_fields = fields()
            .that().areStatic()
            .and().areNotFinal()
            .and().areDeclaredInClassesThat().resideInAPackage("..foundation..")
            .and().areDeclaredInClassesThat().areNotMemberClasses() // Exclude inner classes
            .should().bePrivate()
            .allowEmptyShould(true) // Allow the rule to pass if no static mutable fields exist
            .because("Static mutable fields should be private to prevent global state issues");
}
