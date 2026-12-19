pluginManagement {
    includeBuild("../")
}

plugins {
    id("io.hndrs.publishing-info")
}

rootProject.name = "sample"
include("subproject1", "subproject2")

publishingInfo {
    url = "https://github.com/hndrs/gradle-publishing-info-plugin"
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
    license {
        name = "MIT License"
        url = "https://github.com/hndrs/gradle-publishing-info-plugin/blob/main/LICENSE"
    }
    developer {
        id = "marvinschramm"
        name = "Maintainers Name"
        email = "maintainer@email.com"
    }
    contributor {
        name = "Contributor Name"
        email = "contributor@example.org"
    }
    organization {
        name = "Your Org"
        url = "https://yourdomain.com"
    }
    scm {
        connection = "scm:git:git://github.com/hndrs/gradle-publishing-info-plugin"
        url = "https://github.com/hndrs/gradle-publishing-info-plugin"
    }
}
