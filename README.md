[![Maven metadata URL](https://img.shields.io/maven-metadata/v?color=green&label=GRADLE%20PLUGIN&metadataUrl=https%3A%2F%2Fplugins.gradle.org%2Fm2%2Fio%2Fhndrs%2Fpublishing-info%2Fio.hndrs.publishing-info.gradle.plugin%2Fmaven-metadata.xml&style=for-the-badge)](https://plugins.gradle.org/plugin/io.hndrs.publishing-info)
[![Coverage](https://img.shields.io/sonar/coverage/hndrs_gradle-publishing-info-plugin?server=https%3A%2F%2Fsonarcloud.io&style=for-the-badge)](https://sonarcloud.io/dashboard?id=hndrs_gradle-publishing-info-plugin)
[![Supported Java Version](https://img.shields.io/badge/Supported%20Java%20Version-17%2B-informational?style=for-the-badge)]()
[![Sponsor](https://img.shields.io/static/v1?logo=GitHub&label=Sponsor&message=%E2%9D%A4&color=ff69b4&style=for-the-badge)](https://github.com/sponsors/marvinschramm)

# Gradle Publishing Info

Declare shared metadata once in settings. Gradle Publishing Info applies it to every
Maven publication in the build, including publications registered by other plugins.

## 4.0.0 (unreleased)

Apply the plugin in `settings.gradle.kts` for both single-project and multi-project
builds. Only include the fields you want to share.

```kotlin
plugins {
    id("io.hndrs.publishing-info") version "4.0.0"
}

publishingInfo {
    url = "https://github.com/example/library"
    inceptionYear = "2021"
    properties.put("project.build.sourceEncoding", "UTF-8")
    issueManagement {
        system = "GitHub"
        url = "https://github.com/example/library/issues"
    }
    ciManagement {
        system = "GitHub Actions"
        url = "https://github.com/example/library/actions"
    }
    mailingList {
        name = "Developers"
        subscribe = "developers-subscribe@example.org"
        unsubscribe = "developers-unsubscribe@example.org"
        post = "developers@example.org"
        archive = "https://example.org/archive"
        otherArchives.add("https://example.org/older")
    }
    organization {
        name = "Example"
        url = "https://example.org"
    }
    license {
        name = "MIT License"
        url = "https://opensource.org/licenses/MIT"
    }
    developer {
        id = "maintainer"
        name = "Project Maintainer"
    }
    contributor {
        name = "Project Contributor"
    }
    scm {
        url = "https://github.com/example/library"
        connection = "scm:git:https://github.com/example/library.git"
        developerConnection = "scm:git:ssh://git@github.com/example/library.git"
    }
}
```

Keep your existing publication setup. The plugin reacts to `maven-publish` in
each project. It does not create publications, configure repositories or publish
artifacts. Each included build has its own settings.

### Defaults and overrides

By default, the POM name and description come from the project. Set `name` or
`description` in settings to share a value across publications. Explicit values
on a publication take precedence. For example, in a module's `build.gradle.kts`:

```kotlin
plugins {
    java
    `maven-publish`
}

description = "Core library"

publishing {
    publications.create<MavenPublication>("library") {
        from(components["java"])
        pom {
            name = "Example Core"
        }
    }
}
```

Use `pom.properties.put(key, value)` to add or override a single shared property.

Repeat `license`, `developer`, `contributor` or `mailingList` to add entries. Gradle combines
these lists with entries added in individual publications. Declare each entry
only once to avoid duplicates. Only share licenses that apply to every module.

### Metadata validation

Gradle checks shared settings once during configuration. Malformed URLs, inception
years other than four digits, and empty `license` or `developer` blocks produce
warnings in the [Gradle Problems report](https://docs.gradle.org/current/userguide/reporting_problems.html).
The plugin checks URL syntax locally and leaves your metadata unchanged.

Custom property keys become XML element names. Invalid keys such as `bad key`
or `1st` fail settings evaluation, even for non-publishing tasks. Use an
unqualified XML name such as `project.build.sourceEncoding`. This also applies
to developer and contributor properties. Gradle reports all invalid keys together.
Resolve these errors first to see any remaining warnings.

Omitted fields are allowed. The plugin does not enforce repository-specific rules
or validate overrides made directly in a publication.

### Logging

Run `./gradlew publishToMavenLocal --info` to see which Maven publications the plugin
configures. Look for lines prefixed with `[publishing-info]`. These messages appear
during configuration and are skipped when Gradle reuses the configuration cache.

With `--debug`, the plugin prints the shared settings before publication overrides.
The summary shows missing fields as `<unset>` and lists licenses, developer IDs
(or names), contributors, mailing lists and custom property keys. Generating the
summary reads these settings during configuration, including provider-backed values.

The summary omits email fields, SCM connection strings and custom property values.
HTTP(S) URLs omit credentials, queries and fragments. Other URLs are redacted.
Names, descriptions, URL paths and other free text may still contain sensitive
information. Review debug logs before sharing them.

### Migrating from 3.x

- Move the plugin declaration and shared `publishingInfo` block to settings.
- Remove project-level `publishingInfo` blocks, imports and `applyFromRoot`.
  Move module-specific values into the project's description or a publication's POM.
- Replace data class constructors and lists with nested blocks as shown above.
  The old `contributers` list becomes one `contributor` block per person.

See the [sample build](sample/settings.gradle.kts) for a working multi-project example.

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
