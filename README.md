[![Maven metadata URL](https://img.shields.io/maven-metadata/v?color=green&label=GRADLE%20PLUGIN&metadataUrl=https%3A%2F%2Fplugins.gradle.org%2Fm2%2Fio%2Fhndrs%2Fpublishing-info%2Fio.hndrs.publishing-info.gradle.plugin%2Fmaven-metadata.xml&style=for-the-badge)](https://plugins.gradle.org/plugin/io.hndrs.publishing-info)
[![Coverage](https://img.shields.io/sonar/coverage/hndrs_gradle-publishing-info-plugin?server=https%3A%2F%2Fsonarcloud.io&style=for-the-badge)](https://sonarcloud.io/dashboard?id=hndrs_gradle-publishing-info-plugin)
[![Sponsor](https://img.shields.io/static/v1?logo=GitHub&label=Sponsor&message=%E2%9D%A4&color=ff69b4&style=for-the-badge)](https://github.com/sponsors/marvinschramm)

# Gradle Publishing Info

Declare Maven POM metadata once in Gradle settings. Every Maven publication in
the build gets the same defaults, including publications created by other plugins.
Each module can override just the fields it needs.

> **4.0.0 is unreleased.** For the published version, see the
> [3.1.0 guide](https://github.com/hndrs/gradle-publishing-info-plugin/blob/v3.1.0/README.md).
> To try 4.0 locally, run the [sample build](#try-the-sample).

## Quick start

Apply the plugin once in `settings.gradle.kts`. Each included build has its own settings.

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

Keep your existing Maven publications. If you need one for a Java library,
add this to `build.gradle.kts`.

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

Use Java 17 or newer. CI tests Gradle 8.14.9, 9.0.0 and the
[repository wrapper](gradle/wrapper/gradle-wrapper.properties).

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
