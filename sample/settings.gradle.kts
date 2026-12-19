import io.hndrs.gradle.plugin.Contributor
import io.hndrs.gradle.plugin.Developer
import io.hndrs.gradle.plugin.License
import io.hndrs.gradle.plugin.Organization
import io.hndrs.gradle.plugin.Scm

pluginManagement {
    includeBuild("../")
}

plugins {
    id("io.hndrs.publishing-info")
}

rootProject.name = "sample"
include("subproject1", "subproject2")

publishingInfo {
    name = "Root Project"
    description = "Sample Project to test Publishing Info Plugin"
    inceptionYear = "2021"
    url = "https://github.com/hndrs/gradle-publishing-info-plugin"
    license = License(
        "https://github.com/hndrs/gradle-publishing-info-plugin/blob/main/LICENSE",
        "MIT License"
    )
    developers = listOf(
        Developer("marvinschramm", "Maintainers Name", "maintainer@email.com")
    )
    contributers = listOf(
        Contributor("Contributer Name", "contributers email")
    )
    organization = Organization("Your Org", "https://yourdomain.com")
    scm = Scm(
        "scm:git:git://github.com/hndrs/gradle-publishing-info-plugin",
        "https://github.com/hndrs/gradle-publishing-info-plugin"
    )
}
