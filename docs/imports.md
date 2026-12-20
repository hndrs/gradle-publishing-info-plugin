# Importing JSON and YAML

Use `fromJson` or `fromYaml` in settings or in a project's `publishingInfo` block.
Both accept files and URLs and use the same [metadata schema](../schema/publishing-info.schema.json).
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
  "licenses": [{ "name": "MIT License", "url": "https://spdx.org/licenses/MIT.html" }]
}
```

Then `library.yml` can add the project's inception year and developers.

```yaml
inceptionYear: "2021"
developers:
  - id: alex
    roles: [maintainer]
```

Imports use the field values as written. The DSL shortcut `license("MIT")` expands
an SPDX ID, so supply the full name and URL yourself in a file if you want both.

Use a single YAML document with unique keys. Aliases for lists and maps are unsupported.
Use UTF-8 and quote string values, including years. A field set to `null` behaves
like an omitted field and preserves inherited values. List entries and custom
property values cannot be `null`.
See [Defaults and overrides](../README.md#defaults-and-overrides) for how imports combine with the DSL.

## Remote sources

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
With `cacheFor = java.time.Duration.ZERO`, each publishing project may fetch its
own copy. Multiple publications in one project share the download.

## Authentication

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
