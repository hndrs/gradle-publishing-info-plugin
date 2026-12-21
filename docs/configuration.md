# Configure Maven POM metadata

[Shared defaults](#share-metadata-across-modules) · [Overrides](#override-one-module-or-publication) · [Repositories](#repositories-and-scm) · [Licenses](#licenses) · [People](#developers-and-contributors) · [Mailing lists](#mailing-lists) · [Validation](#validation)

Apply the plugin once in [settings](../README.md#quick-start). Then choose where a value belongs.

| I want to configure… | Where to put it |
| --- | --- |
| Every Maven publication in the build | `publishingInfo { }` in `settings.gradle.kts` |
| All publications in one module | `publishingInfo { }` in that module's `build.gradle.kts` |
| One publication | `pom { }` on that `MavenPublication` |

## Share metadata across modules

Suppose you publish `core` and `cli` from the same repository. Both modules share
a license, a maintainer and an organization. Add the following block after
`plugins { }` in **`settings.gradle.kts`**.

```kotlin
publishingInfo {
    github("example/library")
    organization("Example", "https://example.org")
    license("MIT")
    developer("Alex Smith", id = "alex")
    inceptionYear = "2021"
    properties.put("project.build.sourceEncoding", "UTF-8")
}
```

All fields are optional. Leaving out `name` and `description` lets each module
use its own Gradle project name and description. If another tool already produces
your metadata, you can [import JSON or YAML](imports.md).

## Override one module or publication

The `core` team publishes under a different license. In **`core/build.gradle.kts`**,
set only the fields that change. The module must apply `maven-publish`.

```kotlin
publishingInfo {
    organization("Core team")
    license("Apache-2.0")
    properties.put("team", "Core")
}
```

If the module has a [publication named `library`](../README.md#create-a-maven-publication),
give just that publication a display name in the same file.

```kotlin
publishing.publications.named<MavenPublication>("library") {
    pom { name = "Example Core" }
}
```

Run `./gradlew :core:publishingInfo :cli:publishingInfo` to compare the
[generated metadata](../README.md#inspect-your-metadata) before publishing.

| POM field | `core` → `library` | `cli` → `library` |
| --- | --- | --- |
| Name | Example Core | cli |
| Organization | Core team | Example |
| Organization URL | https://example.org | https://example.org |
| License | Apache License 2.0 | MIT License |
| Developer | Alex Smith | Alex Smith |
| Custom properties | `project.build.sourceEncoding`, `team` | `project.build.sourceEncoding` |

### How fields combine

- **Nested sections inherit field by field.** Changing the organization name keeps
  its URL. The same rule applies to SCM, issue management and CI management.
- **Missing providers inherit defaults.** If `organization { name.set(providers.gradleProperty("company")) }`
  has no `company` value, the shared organization name still applies. A missing
  list or properties map also leaves inherited values in place.
- **Lists replace the inherited list.** Declaring one license in `core` replaces
  MIT. To publish both licenses, call `license("MIT")` and `license("Apache-2.0")`
  in `core`. The same rule applies to developers, contributors and mailing lists.
- **An empty list clears inherited entries.** Use `licenses.empty()` in the DSL
  or `"licenses": []` in JSON. Omitting the list keeps inherited entries.
- **Publication lists are additive.** Entries in a publication's `pom { }` are
  added to the resolved list. Repeated entries are preserved, including duplicates.
- **Custom properties merge by key.** Use `properties.put("team", "Core")` in
  `publishingInfo` or `pom.properties.put("team", "Core")` on a publication.

See the [priority table](../README.md#defaults-and-overrides) when mixing imports
and DSL values. Existing Gradle string conventions survive inheritance. A nonempty
list convention takes precedence over imports in its scope and inherited lists.
Checking for an existing value can evaluate its provider during configuration.

## Repositories and SCM

The remaining examples work in either settings or a publishing module.
Choose one repository shortcut and pass the path without a host or `.git` suffix.

| Host | Kotlin DSL |
| --- | --- |
| GitHub | `github("owner/repository")` |
| GitLab | `gitlab("group/subgroup/project")` |
| Bitbucket Cloud | `bitbucket("workspace/repository")` |

Each shortcut sets the homepage, SCM URL, HTTPS connection and SSH developer
connection. You can override any of them before or after the shortcut. For
example, give users a separate homepage and link to your issue tracker and CI.

```kotlin
publishingInfo {
    github("example/library")
    url = "https://example.org/library"
    issueManagement {
        system = "GitHub"
        url = "https://github.com/example/library/issues"
    }
    ciManagement {
        system = "GitHub Actions"
        url = "https://github.com/example/library/actions"
    }
}
```

For another host, set the homepage and SCM fields directly.

```kotlin
publishingInfo {
    url = "https://example.org/library"
    scm {
        url = "https://git.example.org/team/library"
        connection = "scm:git:https://git.example.org/team/library.git"
        developerConnection = "scm:git:ssh://git@git.example.org/team/library.git"
        tag = "v1.0.0"
    }
}
```

## Licenses

Use one active SPDX ID per call. The plugin looks up the official name and URL
offline in the bundled [SPDX License List 3.29.0](https://github.com/spdx/license-list-data/blob/v3.29.0/json/licenses.json).
A trailing block customizes that same entry.

```kotlin
publishingInfo {
    license("MIT") {
        distribution = "repo"
        url = "https://example.org/library/LICENSE"
    }
}
```

For custom terms or a license outside the bundled list, supply the fields yourself.

```kotlin
publishingInfo {
    license {
        name = "Example Community License"
        url = "https://example.org/license"
        comments = "Applies to the community edition"
    }
}
```

## Developers and contributors

The first argument is the person's name. Email is optional. A developer can
also have an `id`, such as a username. Use `developer("Alex Smith", id = "alex")`
to omit the email. Contributor entries support the same fields except `id`.

```kotlin
publishingInfo {
    developer("Alex Smith", "alex@example.org", id = "alex") {
        roles.add("maintainer")
        organization = "Example"
        organizationUrl = "https://example.org"
        timezone = "Europe/Berlin"
        properties.put("team", "Libraries")
    }
    contributor("Sam Lee") {
        url = "https://example.org/sam"
    }
}
```

Each call adds one person. For an entry without a name, use a block such as
`developer { id = "alex" }`. Only include contact details you intend to publish.

## Mailing lists

Use one `mailingList` block per list. Add extra archive URLs with `otherArchives.add(...)`.

```kotlin
publishingInfo {
    mailingList {
        name = "Developers"
        subscribe = "developers-subscribe@example.org"
        unsubscribe = "developers-unsubscribe@example.org"
        post = "developers@example.org"
        archive = "https://example.org/archive"
        otherArchives.add("https://example.org/older")
    }
}
```

## Validation

| What Gradle reports | How to fix it |
| --- | --- |
| Error — invalid repository path | Pass a path such as `example/library` to the shortcut. For a full URL, use `scm { }`. |
| Error — invalid SPDX ID | Use one active identifier or a custom `license { }` block. |
| Error — invalid XML property name | Use an unqualified XML name such as `team.name`. Keys like `bad key` and `1st` cannot become XML elements. |
| Warning — invalid URL or inception year | Supply an absolute URL and a four-digit year such as `"2021"`. |
| Warning — empty list entry | Fill in or remove the empty license, developer, contributor or mailing list block. |

The XML name rule also applies to developer and contributor properties.
Gradle groups errors in the same settings or project scope. Fix them first to
see warnings in the [Gradle Problems report](https://docs.gradle.org/current/userguide/reporting_problems.html).
Warnings leave your metadata unchanged.

The plugin validates the DSL and local-only imports during configuration,
including for `help`. It validates [deferred imports](imports.md#remote-sources)
when it resolves them. URL checks are local. Publication-specific `pom { }`
edits and repository-specific requirements are outside these checks.
