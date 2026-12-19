[![Maven metadata URL](https://img.shields.io/maven-metadata/v?color=green&label=GRADLE%20PLUGIN&metadataUrl=https%3A%2F%2Fplugins.gradle.org%2Fm2%2Fio%2Fhndrs%2Fpublishing-info%2Fio.hndrs.publishing-info.gradle.plugin%2Fmaven-metadata.xml&style=for-the-badge)](https://plugins.gradle.org/plugin/io.hndrs.publishing-info)
[![Coverage](https://img.shields.io/sonar/coverage/hndrs_gradle-publishing-info-plugin?server=https%3A%2F%2Fsonarcloud.io&style=for-the-badge)](https://sonarcloud.io/dashboard?id=hndrs_gradle-publishing-info-plugin)
[![Supported Java Version](https://img.shields.io/badge/Supported%20Java%20Version-17%2B-informational?style=for-the-badge)]()
[![Sponsor](https://img.shields.io/static/v1?logo=GitHub&label=Sponsor&message=%E2%9D%A4&color=ff69b4&style=for-the-badge)](https://github.com/sponsors/marvinschramm)

# Gradle Publishing Info

This is a small helper plugin to add meta information to maven publications.

## Migrating to 4.0.0 (unreleased)

For a standalone build, keep the plugin and `publishingInfo` in the same project.
Applying the plugin in a project now configures only that project.

For a multi-project build, move the plugin declaration and shared metadata from
the root build script to `settings.gradle.kts`. Gradle gives each project its own
copy of these defaults, so projects can be configured in isolation.

```kotlin
// settings.gradle.kts
plugins {
    id("io.hndrs.publishing-info") version "4.0.0"
}

include("library")

publishingInfo {
    url = "https://example.org/library"
    inceptionYear = "2021"
}
```

The root project uses settings defaults automatically. Each subproject opts in
with `applyFromRoot`. Keep publication setup in the project that owns it.

```kotlin
// library/build.gradle.kts
plugins {
    java
    `maven-publish`
}

publishing {
    publications.create<MavenPublication>("library") {
        from(components["java"])
    }
}

publishingInfo {
    applyFromRoot = true
    name = "Library"
    description = providers.gradleProperty("libraryDescription")
}
```

Remove imports of `io.hndrs.gradle.plugin.publishingInfo`. Gradle generates the
accessor. Extension fields now use `Property` and `ListProperty`. Kotlin DSL
assignment still works. Use `.get()` or `.orNull` when reading values.

Local metadata overrides settings defaults, including the license. Developer
and contributor lists combine shared entries followed by local entries.
Explicit POM name, description, URL and inception year take precedence.

## Using the Plugin (3.1.0)

Add the following dependency to your plugin block in your rootProject

```kotlin
plugins {
    id("io.hndrs.publishing-info").version("3.1.0")
}
```

The Plugin automatically registers a ```publishingInfo``` extension on all projects

#### Configuring the RootProject

```kotlin
publishingInfo {
    name = "Root Project"
    description = "Sample RootProject Description"
    inceptionYear = "2021"
    url = "https://github.com/hndrs/gradle-publishing-info-plugin"
    license = License(
        "https://github.com/hndrs/gradle-publishing-info-plugin/blob/main/LICENSE",
        "MIT License"
    )
    developers = listOf(
        Developer("maintainerid", "Maintainers Name", "maintainer@email.com")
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
```

> RootProject gradle file (build.gradle.kts)

#### Configuring SubProjects

```kotlin
publishingInfo {
    // applies all values from rootProject publishingInfo block
    applyFromRoot = true
    // overrides name
    name = "Sub Project"
    // overrides description
    description = "Sample SubProject Description"
}
```
