# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/), and this project adheres
to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [4.0.0] - 2026-12-21

See the [3.x migration guide](docs/migration.md) before upgrading. Java 17
remains the minimum. Check the [tested Gradle and Java combinations](README.md#compatibility).

### Breaking changes

- Apply `io.hndrs.publishing-info` in `settings.gradle.kts` or `settings.gradle`.
  Shared metadata applies to every Maven publication in that build, including
  projects that previously opted out.
- Replace the 3.x data classes and `applyFromRoot` with the Gradle property DSL.
  The plugin registers a `publishingInfo` task in projects using `maven-publish`.
  Rename any existing task with that name.

### Added

- Override individual fields or replace lists per project. Missing providers
  inherit defaults, while an explicit empty list clears inherited entries.
  Entries added directly in a publication's `pom { }` are preserved.
- Configure multiple licenses, contributors, mailing lists, issue tracking,
  CI management and custom POM properties with [nested blocks](docs/configuration.md).
- Set repository details from GitHub, GitLab or Bitbucket paths. Use shortcuts
  for SPDX licenses, organizations, developers and contributors.
- [Import JSON or YAML](docs/imports.md) from local files or remote URLs with
  optional authentication, caching and offline access.
- Run `./gradlew publishingInfo` to inspect the effective metadata of each Maven publication.
- Inspect validation findings in the Gradle Problems report and view publication
  configuration with `--info` or shared metadata with `--debug`.

## [3.1.0]

- adds gradle `configuration-cache` support by replacing BuildListener

## [3.0.0]

### Changed

- dependency upgrade kotlin 1.8.10
- dependency upgrade gradle 8.0.2
- dependency upgrade java 17
- dependency upgrade com.gradle.plugin-publish

## [2.0.0]

### Changed

- plugin only has to be applied on rootproject
- changed Contributer Email to be optional
- changed Developer Email to be optional

### Added

- added inceptionYear information
- added warn log when plugin is applied to sub projects
- added applyFromRoot property allows applying all infos defined in the rootProject

## 1.0.0

### Added

- Allow adding POM Meta info via ```publishingInfo```

[4.0.0]: https://github.com/hndrs/gradle-publishing-info-plugin/compare/v3.1.0...v4.0.0

[3.1.0]: https://github.com/hndrs/gradle-publishing-info-plugin/compare/v3.0.0...v3.1.0

[3.0.0]: https://github.com/hndrs/gradle-publishing-info-plugin/compare/v2.0.0...v3.0.0

[2.0.0]: https://github.com/hndrs/gradle-publishing-info-plugin/tree/v2.0.0
