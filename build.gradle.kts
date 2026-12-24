import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("net.fabricmc.fabric-loom") version "1.20.2"
    kotlin("jvm") version "2.5.0"
    id("com.modrinth.minotaur") version "2.10.0"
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

tasks.jar { from("COPYING", "COPYING.LESSER") }

tasks.test { useJUnitPlatform() }

/** Abschnitt der aktuellen Version aus CHANGELOG.md, Überschrift `## 0.1.0` oder `## [0.2.0](…) (Datum)`. */
fun changelog(): String {
    val heading = Regex("""(?m)^## \[?${Regex.escape(version.toString())}(?![\w.+-]).*$""")
    val text = file("CHANGELOG.md").readText()
    val section = heading.find(text)?.let { text.substring(it.range.last + 1).substringBefore("\n## ").trim() }.orEmpty()
    check(section.isNotEmpty()) { "CHANGELOG.md hat keinen Abschnitt für $version" }
    return section
}

modrinth {
    // Das Plugin verlangt beide Angaben auch im Probelauf.
    val dryRunValue = providers.gradleProperty("modrinthDebug").map { "dry-run" }
    token = providers.environmentVariable("MODRINTH_TOKEN").orElse(dryRunValue)
    projectId = providers.environmentVariable("MODRINTH_PROJECT_ID").orElse(dryRunValue)
    versionNumber = project.version.toString()
    versionName = "Stashbook ${project.version}"
    // 0.x und Vorabversionen wie 1.0.0-RC oder 1.0.0-rc.2 sind Beta.
    versionType = version.toString().let {
        if (it.startsWith("0.") || Regex("""-rc[.\d]*$""", RegexOption.IGNORE_CASE).containsMatchIn(it)) "beta" else "release"
    }
    changelog = provider { changelog() }
    uploadFile.set(tasks.jar)
    gameVersions.add(prop("minecraft_version"))
    loaders.add("fabric")
    environment = "client_only"
    // Was nach der Marke steht, betrifft nur Entwickler.
    syncBodyFrom = provider { file("README.md").readText().substringBefore("<!-- modrinth:end -->").trim() }
    // Probelauf ohne Hochladen: ./gradlew modrinth -PmodrinthDebug
    debugMode = providers.gradleProperty("modrinthDebug").isPresent
    dependencies {
        required.project("fabric-api")
        required.project("fabric-language-kotlin")
    }
}

apply(from = "gradle/modrinth-page.gradle")
