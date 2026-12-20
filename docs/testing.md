# Testing the 4.0 publishing plugin

**Proposal.** A release candidate should pass two independent checks. Its metadata
rules must produce the expected POMs, and an external build must be able to resolve
the packaged plugin by ID and version and publish those POMs.

## What we cover today

The [test workflow](../.github/workflows/test.yml) runs functional tests on Gradle
9.0.0 and the full suite on the wrapper. The [release workflow](../.github/workflows/publish.yml)
calls the same workflow before publishing.

[Gradle TestKit](https://docs.gradle.org/current/userguide/test_kit.html) runs real builds.
Our runner uses `withPluginClasspath()`, and the sample test replaces its included
build with the injected plugin. This exercises the implementation but bypasses
plugin marker resolution, the published JAR and runtime dependency resolution.
A broken publication can therefore pass the current checks.

## Which test should own a regression?

| Test | What to exercise | What to assert |
| --- | --- | --- |
| Kotlin unit | Parsing, credential formatting, redaction and other pure rules | Explicit expected values and safe diagnostics for each named case |
| Gradle model | Provider conventions, missing values, list replacement and per-key merges using `ProjectBuilder` | Effective property values, including changes made after registration |
| TestKit functional | Settings and project lifecycle, eager and lazy publications, validation, logging, imports and cache interaction | Generated POM XML, build failures, scoped warnings and observable cache outcomes |
| Published plugin | Plugin marker, implementation artifact, runtime dependencies and consumer DSLs | Files and POM content in a separate consumer publication repository |

Put each new case at the narrowest level that can reproduce the failure. Keep one
end-to-end example of each supported consumer path. For example, test malformed
YAML variants in the parser suite and one representative failure through Gradle
to verify project scope and redaction.

## CI matrix

Build the plugin **once** with the repository wrapper and Java 17. Run the exact
same publication against each consumer version. Changing the consumer version
must never rebuild the plugin with a different compiler.

| Consumer Gradle | Why keep this row? | Required checks |
| --- | --- | --- |
| Latest supported 8.14 patch, initially 8.14.9 | Compatibility for existing 8.x builds | TestKit, Kotlin DSL consumer, Groovy DSL consumer |
| 9.0.0 | First 9.x release and older Problems API | TestKit, both consumers |
| Repository wrapper | Current development target and newer Problems API | TestKit, both consumers |

Run unit and model tests, plugin validation, JaCoCo and Sonar analysis once on the
wrapper. Keep the existing secret check for Sonar. Reuse the wrapper functional
run for coverage. Give each version distinct test reports so one run cannot
overwrite another. Pin the [8.14 patch](https://gradle.org/releases/) and update it
in a reviewed change. A passing row covers that version only.

Run these checks on PRs and main, and require the same checks before release.
Use full commit SHAs for any new workflow actions. Add a scheduled latest-release
check only if wrapper upgrades start to lag. Keep moving versions out of release
gates.

## Published plugin check

1. Publish the plugin marker, implementation JAR, POM and Gradle module metadata
   into a fresh, job-local Maven directory. Derive the version from the build.
   Share the complete repository with the consumer jobs.
2. Run standalone builds outside the checkout with the selected Gradle distribution.
   Use `pluginManagement` to resolve the plugin marker and implementation groups
   exclusively from that directory. Allow Maven Central for runtime dependencies.
   Exclude `includeBuild`, TestKit classpath injection, `mavenLocal()` and Plugin
   Portal fallback. No publishing secrets or external uploads are needed.
3. Publish each consumer to a second, empty file repository. Verify the exact
   coordinates, one POM per expected publication and the compiled class in each
   Java artifact. Inspect the published XML by element and count, ignoring
   whitespace and element order where order is immaterial.
4. Repeat the Kotlin build with the configuration cache enabled and fail on cache
   problems. Require reuse on unchanged inputs. On failure retain the relevant
   test reports, generated POMs and sanitized build logs. Use only synthetic data.

| Consumer | Minimum assertions |
| --- | --- |
| Kotlin DSL multi-project | Publish the root and two libraries. Import JSON and YAML, override one module, and verify inherited metadata, the override and its absence from the sibling. |
| Groovy DSL single project | Apply the settings plugin by ID and version, configure a nested block and verify an explicit publication value wins. |

Reuse the Java sources and module builds from [the sample](../sample) where practical.
Give the published consumer its own settings entry point. Keep the developer
sample runnable via its included build. Avoid rewriting scripts by string replacement.

During setup, remove the marker and then the implementation artifact in separate
trial runs. Both must fail resolution. This checks that the fixture cannot
silently load another copy of the plugin.

## TestKit and maintenance

- Keep the existing cache suite. Verify a real `FROM_CACHE` outcome on the downstream
  archive after cleaning and relocation. Check the restored contents. Gradle leaves
  POM generation out of the build cache by default.
- Cover configuration cache reuse and invalidation for DSL, file and remote changes.
  Retain isolated projects, a conventional project build, offline use, failed
  refreshes and the regression for repeated requests after a forced refresh.
- Use loopback servers for remote metadata. Automate the manual HTTPS checks for
  Basic, Bearer and custom headers with test-only credentials and trust material.
  Exercise missing credentials, redirect refusal and diagnostic redaction.
- Split the large functional spec by user behavior into publications, imports
  and diagnostics. Keep shared runner defaults in one place. Prefer POM values
  and problem labels over matching Gradle's entire HTML report.
- Replace the CI class-name filter with a dedicated functional test task once
  TestKit classpath injection and JaCoCo coverage are verified for that task.
  Fail CI when a required suite discovers no tests.

## Rollout

1. Add the published consumer checks and the Gradle 8.14 compatibility row.
   Leave the existing suite intact to establish a baseline.
2. Separate and reorganize the suites. Compare discovered scenarios and coverage
   before removing duplicates. Keep the published checks independent of TestKit.
3. Close the remaining gaps in HTTPS and failure-path coverage. Document the
   tested Gradle versions for users once the matrix is green.
