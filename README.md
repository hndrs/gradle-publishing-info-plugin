# Gradle Publishing Info

[![Gradle Plugin Portal](https://img.shields.io/gradle-plugin-portal/v/io.hndrs.publishing-info?style=flat&logo=gradle&logoColor=white&label=Plugin%20Portal&color=087E83)](https://plugins.gradle.org/plugin/io.hndrs.publishing-info)
[![CI](https://img.shields.io/github/actions/workflow/status/hndrs/gradle-publishing-info-plugin/test.yml?branch=main&style=flat&logo=githubactions&logoColor=white&label=CI)](https://github.com/hndrs/gradle-publishing-info-plugin/actions/workflows/test.yml)
[![Coverage](https://img.shields.io/sonar/coverage/hndrs_gradle-publishing-info-plugin?server=https%3A%2F%2Fsonarcloud.io&style=flat&logo=sonar&logoColor=white&label=Coverage)](https://sonarcloud.io/dashboard?id=hndrs_gradle-publishing-info-plugin)
[![MIT license](https://img.shields.io/badge/License-MIT-087E83?style=flat)](LICENSE)

**Define your Maven POM metadata once and share it across every publication in your Gradle build.**

Publishing a new module? It can inherit your licenses, developers and repository
details as soon as you apply `maven-publish`. When your project moves or a new
maintainer joins, update one block in Gradle settings.

| 4.0 compatibility | Support |
| --- | --- |
| Gradle | Tested on 8.14.9, 9.0.0 and [9.9.4](gradle/wrapper/gradle-wrapper.properties) |
| Java | 17 or newer |
| Configuration Cache | Supported |
| Build Cache | Supported |

## What you can do

- **Write less configuration.** `github("example/library")` fills in the homepage
  and SCM connections. `license("MIT")` adds the official license name and SPDX URL.
- **Customize each module.** [Override individual fields](#defaults-and-overrides)
  for a project or publication. Change the organization name and keep its shared URL.
- **Reuse existing metadata.** [Import JSON or YAML](docs/imports.md) from a file
  or HTTPS endpoint. Unrelated tasks can run without fetching remote metadata.
- **Preview before publishing.** Run [`./gradlew publishingInfo`](#inspect-your-metadata)
  to inspect the generated POMs and see validation status without uploading anything.

> **4.0.0 is unreleased.** [Try the sample](#try-the-sample) locally, read the
> [migration guide](#migrating-from-3x) or use the
> [published 3.1.0 guide](https://github.com/hndrs/gradle-publishing-info-plugin/blob/v3.1.0/README.md).

## Quick start

Apply the plugin once in `settings.gradle.kts`. If you already publish with
`maven-publish`, this is all you need. Each included build has its own settings.

```kotlin
plugins {
    id("io.hndrs.publishing-info") version "4.0.0"
}

publishingInfo {
    github("example/library")
    organization("Example", "https://example.org")
    license("MIT")
    developer("Alex Smith", "alex@example.org", id = "alex")
}
```

If you're setting up your first Maven publication for a Java library, add
this to `build.gradle.kts`.

```kotlin
plugins {
    `java-library`
    `maven-publish`
}

group = "org.example"
version = "1.0.0"
description = "Example library"

publishing.publications.create<MavenPublication>("library") {
    from(components["java"])
}
```

## Inspect your metadata

Run `./gradlew publishingInfo` to see the Maven publications in all publishing
projects, or `./gradlew :core:publishingInfo` to inspect just the `core` module.
The task appears in Gradle's **Publishing** group.

The report reads the generated POMs, including publication overrides and XML
customizations. It may download remote metadata. It does not publish artifacts.
The validation summary covers the plugin DSL and imports only.

**Review the output before sharing it.** It includes email addresses, SCM
connections and custom property values.

To inspect the XML for the example above, open
`build/publications/library/pom-default.xml` after running the task.

## Defaults and overrides

Use `publishingInfo` in a module's `build.gradle.kts` to override settings for
all its publications. The module must apply `maven-publish`.

```kotlin
publishingInfo {
    organization("Core team")   // Keeps the shared organization URL
    license("Apache-2.0")       // Replaces the shared MIT license
    mailingLists.empty()        // Clears inherited mailing lists
}

publishing.publications.named<MavenPublication>("library") {
    pom { name = "Example Core" }
}
```

For each scalar field, the first source with a value wins.

| Priority | Source |
| --- | --- |
| 1 | Publication-specific `pom { }` |
| 2 | Project `publishingInfo { }` DSL |
| 3 | Project JSON or YAML imports |
| 4 | Settings `publishingInfo { }` DSL |
| 5 | Settings JSON or YAML imports |
| 6 | Gradle project name and description |

Later imports win within each scope. Custom properties merge by key. Each list
replaces the lower-priority list in full. Repeated entries are preserved, and
entries added directly in `pom { }` apply only to that publication.

- [Shortcuts, nested blocks and inheritance](docs/configuration.md)
- [JSON and YAML files, remote URLs, caching and credentials](docs/imports.md)
- [Metadata schema](schema/publishing-info.schema.json)

## Migrating from 3.x

1. Move the plugin from the root `build.gradle.kts` to `settings.gradle.kts`.
   Move shared metadata there too. Remove `applyFromRoot` and the old data class imports.
2. Keep module-specific overrides in projects that apply `maven-publish`.
   Check modules that previously opted out of shared metadata. They now inherit it automatically.
3. Replace constructors with shortcuts or nested blocks. Repeat a block for each list entry.

| 3.x | 4.0 |
| --- | --- |
| `organization = Organization("Example", "https://example.org")` | `organization("Example", "https://example.org")` |
| `license = License(licenseUrl, "Custom")` | `license { name = "Custom"; url = licenseUrl }` |
| `developers = listOf(Developer("alex", "Alex"))` | `developer("Alex", id = "alex")` |
| `contributers = listOf(Contributor("Sam"))` | `contributor("Sam")` |
| `scm = Scm(gitConnection, repoUrl)` | `scm { connection = gitConnection; url = repoUrl }` |

## Compatibility

The [compatibility suite](.github/workflows/test.yml) runs on Java 17 with
both Kotlin and Groovy builds. Gradle can reuse the configuration cache between
runs. Changes to imported metadata invalidate the affected configuration.
Cacheable tasks that consume a generated POM can reuse their outputs from the
build cache, even in a different checkout.

The plugin also works with Maven publications created by other plugins.
We verified Gradle plugin markers, Kotlin Multiplatform root, JVM and JS
publications, and an Android library release AAR. Android libraries must
[configure their publishing variants](https://developer.android.com/build/publish-library/upload-library).
These checks cover POM metadata. Full Kotlin Multiplatform publishing with
Isolated Projects failed in our Kotlin 2.4.21 and Gradle 9.9.4 test even
without publishing-info.

## Troubleshooting

See [validation](docs/configuration.md#validation) for errors and warnings.
Use `--info` to see which publications were configured and `--debug` to inspect
shared metadata. Review debug logs for sensitive values before sharing them.

## Try the sample

The [multi-project sample](sample/settings.gradle.kts) loads the plugin from
this checkout. Run this command from the repository root.

```shell
./gradlew -p sample :generatePomFileForSamplePublication
```

Inspect `sample/build/publications/sample/pom-default.xml` or run
`./gradlew -p sample tasks --all` to find the subprojects' POM tasks.

---

[Support development on GitHub Sponsors](https://github.com/sponsors/marvinschramm)
