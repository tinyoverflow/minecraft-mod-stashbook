import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("net.fabricmc.fabric-loom") version "1.20.2"
    kotlin("jvm") version "2.5.0"
    id("com.modrinth.minotaur") version "2.10.0"
    `maven-publish`
}

// Version, changelog and Modrinth, the same for all mods. Uses the folder next to this one if it is there.
val common = file("../common/gradle").takeIf { it.isDirectory }?.path
    ?: "https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-common/${providers.gradleProperty("common_version").get()}/gradle"
apply(from = "$common/mod.gradle")

loom {
    splitEnvironmentSourceSets()
    mods {
        create("stashbook") {
            sourceSet(sourceSets["main"])
            sourceSet(sourceSets["client"])
        }
    }
}

fabricApi {
    configureTests {
        createSourceSet = true
        modId = "stashbook-gametest"
        enableGameTests = false
        enableClientGameTests = true
    }
}

fun prop(name: String) = providers.gradleProperty(name).get()

// Die Seiten des Buchs gehören zum Client.
sourceSets.test {
    compileClasspath += sourceSets["client"].output + sourceSets["client"].compileClasspath
    runtimeClasspath += sourceSets["client"].output + sourceSets["client"].runtimeClasspath
}

repositories {
    mavenLocal { content { includeGroup("me.tinyoverflow") } }
}

dependencies {
    minecraft("com.mojang:minecraft:${prop("minecraft_version")}")
    implementation("net.fabricmc:fabric-loader:${prop("loader_version")}")
    implementation("net.fabricmc.fabric-api:fabric-api:${prop("fabric_api_version")}")
    implementation("net.fabricmc:fabric-language-kotlin:${prop("fabric_kotlin_version")}")

    val bookbinder = "me.tinyoverflow:bookbinder:${prop("bookbinder_version")}"
    implementation(bookbinder)
    include(bookbinder)

    testImplementation(kotlin("test"))
}

kotlin {
    compilerOptions { jvmTarget = JvmTarget.JVM_25 }
}

java {
    withSourcesJar()
    sourceCompatibility = JavaVersion.VERSION_25
    targetCompatibility = JavaVersion.VERSION_25
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 25
    options.encoding = "UTF-8"
}

tasks.processResources {
    val version = project.version.toString()
    val bookbinder = prop("bookbinder_version")
    inputs.property("version", version)
    inputs.property("bookbinder", bookbinder)
    filesMatching("fabric.mod.json") { expand("version" to version, "bookbinder" to bookbinder) }
}

tasks.jar { from("COPYING", "COPYING.LESSER") }

tasks.test { useJUnitPlatform() }

// Only for other mods on this computer that use me.tinyoverflow.stashbook.api: ./gradlew publishToMavenLocal
publishing { publications { create<MavenPublication>("mod") { from(components["java"]) } } }

modrinth { dependencies { required.project("fabric-language-kotlin") } }
