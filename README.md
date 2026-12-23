<h1 align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/publishing-info-dark.svg">
    <img src="docs/publishing-info-light.svg" width="220" alt="Gradle Publishing Info">
  </picture>
</h1>

<p align="center">Maven metadata, configured once.<br>Everywhere you publish.</p>

<p align="center">
  <a href="https://plugins.gradle.org/plugin/io.hndrs.publishing-info">Plugin Portal</a> ·
  <a href="#quick-start">Quick start</a> ·
  <a href="docs/configuration.md">Configuration</a> ·
  <a href="#try-the-sample">Sample</a> ·
  <a href="docs/migration.md">Migration</a> ·
  <a href="CHANGELOG.md">Changelog</a>
</p>

Share licenses, developers and repository details across every Maven publication
in your Gradle build. When a new maintainer joins, update one block in settings.
When you add a module, it inherits those defaults automatically.

| 4.0 compatibility | Support |
| --- | --- |
| Gradle | Tested on 8.14.9, 9.0.0 and [9.9.4](gradle/wrapper/gradle-wrapper.properties) |
| Java | 17 minimum. See [tested combinations](#compatibility) |
| Configuration Cache | Supported |
| Build Cache | Supported |

## Quick start

Suppose your Markdown library has two modules, `core` and `html`. Both use
`maven-publish` and share a GitHub repository and an MIT license.

Apply the plugin once in `settings.gradle.kts`.

```kotlin
plugins {
    id("io.hndrs.publishing-info") version "4.0.0"
}
```

**Configure the fields directly** in the same file.

```kotlin
publishingInfo {
    url = "https://github.com/example/markdown"

    scm {
        url = "https://github.com/example/markdown"
        connection = "scm:git:https://github.com/example/markdown.git"
        developerConnection = "scm:git:ssh://git@github.com/example/markdown.git"
    }

    license {
        name = "MIT License"
        url = "https://spdx.org/licenses/MIT.html"
    }
}
```

**Or use two shortcuts** to replace the entire `publishingInfo` block.

```kotlin
publishingInfo {
    github("example/markdown")
    license("MIT")
}
```

Both versions generate the same POM metadata for `core` and `html`. Each
module keeps its own name and description.

## What you can do

- **Customize each module.** [Override individual fields](#defaults-and-overrides)
  for one module or publication while keeping the shared repository and license.
- **Credit your team.** Add [developers and contributors](docs/configuration.md#developers-and-contributors)
  once for the whole build.
- **Reuse existing metadata.** [Import JSON or YAML](docs/imports.md) from a file
  or HTTPS endpoint. Unrelated tasks can run without fetching remote metadata.
- **Preview before publishing.** Run [`./gradlew publishingInfo`](#inspect-your-metadata)
  to inspect the generated POMs and see validation status without uploading anything.

## Create a Maven publication

If you're setting up your first Maven publication for a Java library, add
this to `build.gradle.kts`.

```kotlin
plugins {
    `java-library`
    `maven-publish`
}

group = "org.example"
version = "1.0.0"
description = "A Markdown parser"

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

Give the parser a more specific description in `core/build.gradle.kts`.
The description applies to every publication in `core`. The display name
applies only to its `library` publication.

```kotlin
publishingInfo {
    description = "Parse Markdown into a syntax tree"
}

publishing.publications.named<MavenPublication>("library") {
    pom { name = "Markdown Core" }
}
```

The `html` module keeps its own metadata. Both modules still inherit the GitHub
repository and MIT license from settings. Each included build has its own settings.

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

## Compatibility

[![Gradle Plugin Portal](https://img.shields.io/gradle-plugin-portal/v/io.hndrs.publishing-info?style=flat&logo=gradle&logoColor=white&label=Plugin%20Portal)](https://plugins.gradle.org/plugin/io.hndrs.publishing-info)
[![CI](https://img.shields.io/github/actions/workflow/status/hndrs/gradle-publishing-info-plugin/test.yml?branch=main&style=flat&logo=githubactions&logoColor=white&label=CI)](https://github.com/hndrs/gradle-publishing-info-plugin/actions/workflows/test.yml)
[![Coverage](https://img.shields.io/sonar/coverage/hndrs_gradle-publishing-info-plugin?server=https%3A%2F%2Fsonarcloud.io&style=flat&logo=sonar&logoColor=white&label=Coverage)](https://sonarcloud.io/dashboard?id=hndrs_gradle-publishing-info-plugin)

The plugin targets Java 17. The [compatibility suite](.github/workflows/test.yml)
tests Kotlin and Groovy builds with these combinations.

| Gradle | Java running Gradle |
| --- | --- |
| 8.14.9 | 17, 21 |
| 9.0.0 | 17, 21 |
| 9.9.4 (wrapper) | 17, 21, 25 |

Gradle can reuse the configuration cache between runs. Changes to imported
metadata invalidate the affected configuration.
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
