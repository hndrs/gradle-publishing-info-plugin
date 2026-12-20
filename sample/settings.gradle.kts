pluginManagement {
    includeBuild("../")
}

plugins {
    id("io.hndrs.publishing-info")
}

rootProject.name = "sample"
include("subproject1", "subproject2")

publishingInfo {
    github("hndrs/gradle-publishing-info-plugin")
    inceptionYear = "2021"
    properties.put("project.build.sourceEncoding", "UTF-8")
    issueManagement {
        system = "GitHub"
        url = "https://github.com/hndrs/gradle-publishing-info-plugin/issues"
    }
    ciManagement {
        system = "GitHub Actions"
        url = "https://github.com/hndrs/gradle-publishing-info-plugin/actions"
    }
    mailingList {
        name = "Developers"
        subscribe = "developers-subscribe@example.org"
        unsubscribe = "developers-unsubscribe@example.org"
        post = "developers@example.org"
        archive = "https://example.org/archive"
        otherArchives.add("https://example.org/older")
    }
    license("MIT") {
        url = "https://github.com/hndrs/gradle-publishing-info-plugin/blob/main/LICENSE"
    }
    developer("Alex Smith", "alex@example.org", id = "alex")
    contributor("Sam Lee", "sam@example.org")
    organization("Example", "https://example.org")
}
