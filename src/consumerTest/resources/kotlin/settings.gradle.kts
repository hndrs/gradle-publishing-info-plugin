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
    github("example/library")
    scm { tag = "shared-tag" }
    issueManagement {
        system = "Shared tracker"
        url = "https://example.org/issues"
    }
    ciManagement {
        system = "Shared CI"
        url = "https://example.org/ci"
    }
    fromJson(file("company.json"))
    fromYaml(file("library.yml"))
}
