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
    github("example/library")
    organization("Example", "https://example.org")
    license("MIT")
    developer("Alex Smith", "alex@example.org", id = "alex")
    contributor("Sam Lee")
}
```

Keep your existing publication setup. The plugin reacts to `maven-publish` in
each project. It does not create publications, configure repositories or publish
artifacts. Each included build has its own settings.

### Shortcuts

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

### Detailed configuration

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

### Importing JSON and YAML

Use `fromJson` or `fromYaml` in settings or in a project's `publishingInfo` block.
Both accept files and URLs and use the same [metadata schema](schema/publishing-info.schema.json).
The method selects the format, so URLs can omit the file extension.

```kotlin
publishingInfo {
    fromJson(file("company.json"))
    fromYaml(file("library.yml"))
    name = "My library"
}
```

For example, `company.json` can provide the organization and license.

```json
{
  "organization": { "name": "Example", "url": "https://example.org" },
  "licenses": [{ "name": "MIT" }]
}
```

Then `library.yml` can add the project's inception year and developers.

```yaml
inceptionYear: "2021"
developers:
  - id: alex
    roles: [maintainer]
```

Use a single YAML document with unique keys. Aliases for lists and maps are unsupported.
Use UTF-8 and quote string values, including years. A field set to `null` behaves
like an omitted field and preserves inherited values. List entries and custom
property values cannot be `null`.
See [Defaults and overrides](#defaults-and-overrides) for how imports combine with the DSL.

```kotlin
publishingInfo {
    fromYaml(uri("https://example.org/publishing-info")) {
        cacheFor = java.time.Duration.ofHours(12)
        credentials(PasswordCredentials::class, "company") // Optional
    }
}
```

Remote metadata is resolved only for projects scheduled to generate a Maven POM.
Tasks such as `help`, `tasks` and `assemble` can run without a cached copy or
credentials unless they depend on POM generation. The plugin still checks URL
and cache settings during configuration.

Imports in the same settings or project block are resolved together to preserve
their order. If a block mixes files and URLs, its file imports are deferred too.
Local-only imports are read during configuration.

Remote imports are cached in Gradle User Home for 24 hours by default.
Use `--refresh-dependencies` to fetch again or `--offline` to use an existing copy.
For HTTP Basic authentication, set `companyUsername` and `companyPassword` in
`~/.gradle/gradle.properties`. For a Bearer token or custom header, use
`credentials(HttpHeaderCredentials::class, "company")` instead and set the following properties.

```properties
companyAuthHeaderName=Authorization
companyAuthHeaderValue=Bearer YOUR_TOKEN
```

For an API key, set the header name to the one your service expects, such as
`PRIVATE-TOKEN`, and the value to the key. Keep secrets out of the metadata itself.
Metadata is cached as plain text and may appear in published POMs.

Use a direct HTTPS URL without embedded credentials,
query parameters or fragments. Redirects are rejected. Plain HTTP requires
`allowInsecureProtocol = true` and cannot be used with credentials.

### Defaults and overrides

Settings supply defaults for the whole build. In a project that applies
`maven-publish`, use `publishingInfo` in `build.gradle.kts` to override those defaults
for all its Maven publications. Apply the publishing info plugin only in settings.

For each field, the highest-priority source that supplies a value wins.

| Priority | Source |
| --- | --- |
| 1 | Publication-specific `pom { }` |
| 2 | Project `publishingInfo { }` DSL |
| 3 | Project JSON or YAML imports |
| 4 | Settings `publishingInfo { }` DSL |
| 5 | Settings JSON or YAML imports |
| 6 | Gradle project name and description |

Within each scope, later imports override earlier ones, whether local or remote.
Explicit DSL values win regardless of declaration order.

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

### Metadata validation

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
