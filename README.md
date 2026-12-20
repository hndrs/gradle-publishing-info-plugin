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

### Importing JSON

Use `from` in settings or in a project's `publishingInfo` block. Local files and
remote URLs use the same [JSON schema](schema/publishing-info.schema.json).

```kotlin
publishingInfo {
    from(file("publishing-info.json"))
    name = "My library"
}
```

```json
{
  "organization": { "name": "Example", "url": "https://example.org" },
  "inceptionYear": "2021",
  "licenses": [{ "name": "MIT" }],
  "developers": [{ "id": "alex", "roles": ["maintainer"] }]
}
```

Use UTF-8 and quote string values, including years. A field set to `null` behaves
like an omitted field and preserves inherited values. List entries and custom
property values cannot be `null`.
Later imports override earlier ones. Explicit DSL values win within the same
block regardless of order. Lists replace entire lists, including `[]` to clear one.
Project imports override settings.

```kotlin
publishingInfo {
    from(uri("https://example.org/publishing-info.json")) {
        cacheFor = java.time.Duration.ofHours(12)
        // Optional HTTP Basic authentication using companyUsername and companyPassword
        credentials = "company"
    }
}
```

Remote imports are cached in Gradle User Home for 24 hours by default.
Use `--refresh-dependencies` to fetch again or `--offline` to use an existing copy.
For reproducible builds, set `sha256` to the expected 64-digit hexadecimal digest.
Keep credentials in user-level Gradle properties. Metadata itself is cached as
plain text and may appear in published POMs.

Imports are limited to 1 MiB. Use a direct HTTPS URL without embedded credentials,
query parameters or fragments. Redirects are rejected. Plain HTTP requires
`allowInsecureProtocol = true` and cannot be used with credentials.

### Defaults and overrides

Settings supply defaults for the whole build. In a project that applies
`maven-publish`, use `publishingInfo` in `build.gradle.kts` to override those defaults
for all its Maven publications. Apply the publishing info plugin only in settings.

```kotlin
plugins {
    java
    `maven-publish`
}

publishingInfo {
    organization { name = "Core team" } // Keeps the shared organization URL
    license { name = "Apache-2.0" }     // Replaces the shared licenses
    mailingLists.empty()                // Clears the shared mailing lists
    properties.put("module", "core")
}

publishing {
    publications.create<MavenPublication>("library") {
        from(components["java"])
        pom { name = "Example Core" }
    }
}
```

- Explicit POM fields take precedence over project values, then settings.
  When neither supplies a name or description, Gradle uses the project's own.
- Organization, SCM, issue management and CI management inherit individual fields.
  Custom properties merge by key. Use `pom.properties.put(key, value)` for one publication.
- Licenses, developers, contributors and mailing lists each inherit their shared list
  until you declare a local entry. Repeated local blocks build the replacement list.
  Use `licenses.empty()`, `developers.empty()`, `contributors.empty()` or `mailingLists.empty()`
  to clear a list. Entries declared directly in a publication's POM are additional.

### Metadata validation

The plugin checks settings once and validates local overrides when each publishing
project finishes configuration. Malformed URLs, inception
years other than four digits, and empty `license` or `developer` blocks produce
warnings in the [Gradle Problems report](https://docs.gradle.org/current/userguide/reporting_problems.html).
The plugin checks URL syntax locally and leaves your metadata unchanged.

Custom property keys become XML element names. Invalid keys such as `bad key`
or `1st` fail configuration, even for non-publishing tasks. Use an
unqualified XML name such as `project.build.sourceEncoding`. This also applies
to developer and contributor properties. Gradle reports all invalid keys together.
Resolve these errors first to see any remaining warnings.

Omitted fields are allowed. The plugin does not enforce repository-specific rules
or validate overrides made directly in a publication.

### Logging

- `--info` shows which Maven publications the plugin configures.
- `--debug` also shows shared metadata values and list entries.

Review debug logs before sharing them. They may contain sensitive information.

### Migrating from 3.x

- Move the plugin declaration and shared `publishingInfo` block to settings.
- Remove the old DSL imports and `applyFromRoot`. Keep module-specific overrides
  in `publishingInfo` blocks in projects that apply `maven-publish`.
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
