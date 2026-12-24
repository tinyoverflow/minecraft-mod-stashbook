import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("net.fabricmc.fabric-loom") version "1.20.2"
    kotlin("jvm") version "2.5.0"
}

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

dependencies {
    minecraft("com.mojang:minecraft:${prop("minecraft_version")}")
    implementation("net.fabricmc:fabric-loader:${prop("loader_version")}")
    implementation("net.fabricmc.fabric-api:fabric-api:${prop("fabric_api_version")}")
    implementation("net.fabricmc:fabric-language-kotlin:${prop("fabric_kotlin_version")}")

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
    inputs.property("version", version)
    filesMatching("fabric.mod.json") { expand("version" to version) }
}

tasks.test { useJUnitPlatform() }
