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

rootProject.name = "sample"
include("subproject1", "subproject2")

publishingInfo {
    fromJson(file("company.json"))
    fromYaml(file("library.yml"))
}
