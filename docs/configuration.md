# Configuring Maven POM metadata

Start with the [setup guide](../README.md#quick-start). All fields are optional.
Use `name` and `description` to override the Gradle project defaults.
See [importing JSON and YAML](imports.md) to load the same fields from a file or URL.

## Shortcuts

Use one of `github("owner/repo")`, `gitlab("group/subgroup/project")` or
`bitbucket("workspace/repo")` in settings or a project. Pass the path without
a host or `.git` suffix. The plugin fills in the homepage, SCM URL, HTTPS
connection and SSH developer connection. Explicit `url` and `scm { }` values
win in either order. Configure issue tracking and CI separately.

`license("Apache-2.0")` adds the official name and SPDX URL offline. Use one
active ID per call from the bundled [SPDX License List 3.29.0](https://github.com/spdx/license-list-data/blob/v3.29.0/json/licenses.json).
For a custom license, use a `license { }` block.

Use `organization("Example", "https://example.org")` to set both fields.
A project can use `organization("Module team")` to change the name while
keeping the shared URL.

Both `developer("Alex Smith")` and `contributor("Sam Lee")` accept an optional
email as the second argument. Developers also accept an optional ID, which
you can supply on its own in Kotlin with `developer("Alex Smith", id = "alex")`.

Add a block to a shortcut to customize the same entry. The block runs after
the shortcut sets its fields, so you can also override them.

```kotlin
publishingInfo {
    license("MIT") { distribution = "repo" }
    developer("Alex Smith", id = "alex") {
        roles.add("maintainer")
        organization = "Example"
    }
    contributor("Sam Lee") { url = "https://example.org/sam" }
}
```

## Nested blocks

Use these blocks when you need more control over individual POM fields.
The same DSL works in settings and in projects that apply `maven-publish`.

```kotlin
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
        email = "alex@example.org"
        url = "https://example.org/alex"
        organization = "Example"
        organizationUrl = "https://example.org"
        roles.add("maintainer")
        timezone = "Europe/Berlin"
        properties.put("team", "Libraries")
    }
    contributor {
        name = "Project Contributor"
    }
    scm {
        url = "https://github.com/example/library"
        tag = "HEAD"
        connection = "scm:git:https://github.com/example/library.git"
        developerConnection = "scm:git:ssh://git@github.com/example/library.git"
    }
}
```

Contributors support the same fields as developers except `id`.
Licenses also support `distribution` and `comments`.

## How fields combine

See the [priority table](../README.md#defaults-and-overrides) for the order of sources.

- Organization, SCM, issue management and CI management inherit individual fields.
  Custom properties merge by key. Use `pom.properties.put(key, value)` for one publication.
- String fields keep existing Gradle conventions when inheriting defaults.
  Checking whether a value is present can evaluate its provider during configuration.
- Licenses, developers, contributors and mailing lists each replace the entire
  lower-priority list. Repeated DSL blocks build the replacement list.
  Use `[]` in an import or `licenses.empty()` in the DSL to clear a list.
  A nonempty list supplied via `convention(...)` takes precedence over imports
  in that scope and over lists inherited from settings.
- The plugin preserves list order and duplicates. For example, calling
  `license("MIT")` twice produces two license entries. Entries declared in
  a publication's `pom { }` are added only to that publication, even if they
  match entries from `publishingInfo`.

## Validation

The plugin validates the settings and project DSL during configuration.
Deferred imports are validated when resolved. Malformed URLs, inception
years other than four digits, and empty license, developer, contributor or mailing list entries produce
warnings in the [Gradle Problems report](https://docs.gradle.org/current/userguide/reporting_problems.html).
The plugin checks URL syntax locally and leaves your metadata unchanged.

Invalid repository paths and unknown or deprecated SPDX IDs fail validation.
Gradle reports these alongside other errors in the same settings or project block.
Use `license { }` to describe a custom license.

Custom property keys become XML element names. Invalid keys such as `bad key`
or `1st` fail validation, even for non-publishing tasks when declared directly
in the DSL or in local-only imports. Use an
unqualified XML name such as `project.build.sourceEncoding`. This also applies
to developer and contributor properties. Gradle reports all invalid keys together.
Resolve these errors first to see any remaining warnings.

Omitted fields are allowed. The plugin does not enforce repository-specific rules
or validate overrides made directly in a publication.
