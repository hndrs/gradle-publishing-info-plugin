# Migrating from 3.x to 4.0

Version 4.0 moves shared metadata into Gradle settings. Your existing Maven
publications and repositories stay in their project build scripts.

## Move the plugin and convert your metadata

1. Move the plugin from the root `build.gradle.kts` to `settings.gradle.kts`.
   Move shared metadata there too. Remove `applyFromRoot` and the old data class imports.
2. Keep module-specific overrides in projects that apply `maven-publish`.
   Check modules that previously opted out of shared metadata. They now inherit it automatically.
3. Replace constructors with [shortcuts or nested blocks](configuration.md).
   Repeat a block for each list entry. In the developer shortcut, the first
   argument is now the name. Use the named `id` argument for the developer ID.

| 3.x | 4.0 |
| --- | --- |
| `organization = Organization("Example", "https://example.org")` | `organization("Example", "https://example.org")` |
| `license = License(licenseUrl, "Custom")` | `license { name = "Custom"; url = licenseUrl }` |
| `developers = listOf(Developer("alex", "Alex"))` | `developer("Alex", id = "alex")` |
| `contributers = listOf(Contributor("Sam"))` | `contributor("Sam")` |
| `scm = Scm(gitConnection, repoUrl)` | `scm { connection = gitConnection; url = repoUrl }` |

## Check for a task name conflict

Version 4.0 registers a `publishingInfo` task in every project that applies
`maven-publish`. Rename any existing task with that name and update references
to it before applying the plugin.

## Check the generated metadata

Run `./gradlew publishingInfo` before your first release with 4.0. Compare
the report with the POMs from your last release, especially in modules that
previously left `applyFromRoot` disabled.

- To keep the shared organization URL and change its name, use `organization("Core team")`.
- To replace the shared licenses, declare the module's licenses in its own
  `publishingInfo` block. Use `licenses.empty()` to clear the list.
- Check for duplicate entries if you also add licenses or developers directly in
  `pom { }`. Gradle keeps those entries alongside the ones from `publishingInfo`.

See the [4.0 quick start](../README.md#quick-start) for a complete example and
[defaults and overrides](../README.md#defaults-and-overrides) for the order of precedence.
