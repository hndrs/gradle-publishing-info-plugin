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
