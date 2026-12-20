pluginManagement {
    repositories {
        exclusiveContent {
            forRepository { maven { url = uri(providers.gradleProperty("pluginRepository").get()) } }
            filter {
                includeGroup("io.hndrs.publishing-info")
                includeGroup("io.hndrs.gradle")
            }
        }
        mavenCentral()
    }
    plugins {
        id("io.hndrs.publishing-info") version providers.gradleProperty("pluginVersion").get()
    }
}

plugins {
    id("io.hndrs.publishing-info")
}

rootProject.name = "example-plugins"

publishingInfo {
    name = "Example plugins"
    description = "Shared implementation"
    github("example/plugins")
    license("MIT")
    developer("Alex")
}
