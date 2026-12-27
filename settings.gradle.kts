pluginManagement {
    repositories {
        maven("https://maven.fabricmc.net/") { name = "Fabric" }
        mavenCentral()
        gradlePluginPortal()
    }
}

rootProject.name = "stashbook"

// Uses the Bookbinder in the folder next to this one instead of a released version: ./gradlew build -PlocalBookbinder
if (providers.gradleProperty("localBookbinder").isPresent) includeBuild("../bookbinder")
