package io.hndrs.gradle.plugin

import io.hndrs.gradle.plugin.validation.MetadataProblemCollector
import io.hndrs.gradle.plugin.validation.validate
import io.kotest.assertions.assertSoftly
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.gradle.api.GradleException
import org.gradle.testfixtures.ProjectBuilder

internal class PublishingShortcutsTest : StringSpec({
    "GitHub supplies the homepage and Git connections without assuming an issue tracker or CI" {
        val info = publishingInfo()
        info.github("example/library")
        assertSoftly(info) {
            url.get() shouldBe "https://github.com/example/library"
            issueManagement.orNull.shouldBeNull()
            ciManagement.orNull.shouldBeNull()
        }
        assertSoftly(info.scm.get()) {
            url.get() shouldBe "https://github.com/example/library"
            connection.get() shouldBe "scm:git:https://github.com/example/library.git"
            developerConnection.get() shouldBe "scm:git:ssh://git@github.com/example/library.git"
        }
    }

    "explicit homepage and SCM values win on either side of the shortcut" {
        val info = publishingInfo()
        info.url.set("https://example.org")
        info.scm { connection.set("custom") }
        info.gitlab("team/subgroup/project")
        info.scm { url.set("https://example.org/source") }
        info.url.get() shouldBe "https://example.org"
        assertSoftly(info.scm.get()) {
            url.get() shouldBe "https://example.org/source"
            connection.get() shouldBe "custom"
            developerConnection.get() shouldBe "scm:git:ssh://git@gitlab.com/team/subgroup/project.git"
        }
    }

    "a project repository replaces shared SCM defaults and inherits the tag" {
        val shared = publishingInfo()
        shared.github("example/library")
        shared.scm { tag.set("release") }
        val project = publishingInfo()
        project.bitbucket("team/project")
        project.inheritSections(shared)
        assertSoftly(project.scm.get()) {
            url.get() shouldBe "https://bitbucket.org/team/project"
            connection.get() shouldBe "scm:git:https://bitbucket.org/team/project.git"
            developerConnection.get() shouldBe "scm:git:ssh://git@bitbucket.org/team/project.git"
            tag.get() shouldBe "release"
        }
    }

    fun validationFailure(configure: PublishingInfoExtension.() -> Unit): String {
        val objects = ProjectBuilder.builder().build().objects
        val info = objects.newInstance(PublishingInfoExtension::class.java).apply(configure)
        val collector = objects.newInstance(MetadataProblemCollector::class.java, "settings")
        return shouldThrow<GradleException> { info.validate(collector) }.message.orEmpty()
    }

    "rejects URLs, invalid segments and clone paths" {
        for (path in listOf("team", "team/", "team//lib", "team/../lib", "team/.", "a/b.git", "a/b?c", "https://a/b")) {
            validationFailure { gitlab(path) } shouldContain "Invalid repository path (settings: gitlab)"
        }
        validationFailure { github("team/subgroup/project") } shouldContain "Invalid repository path (settings: github)"
        validationFailure { bitbucket("team/subgroup/project") } shouldContain "Invalid repository path (settings: bitbucket)"
    }

    "SPDX and custom licenses can be combined in declaration order" {
        val info = publishingInfo()
        info.license("Apache-2.0")
        info.license { name.set("Custom") }
        info.license("BSD-3-Clause")
        assertSoftly(info.licenses.get()) {
            map { it.name.get() } shouldBe listOf("Apache License 2.0", "Custom", """BSD 3-Clause "New" or "Revised" License""")
            first().url.get() shouldBe "https://spdx.org/licenses/Apache-2.0.html"
        }
    }

    "rejects unknown or deprecated IDs and compound expressions" {
        for (id in listOf("unknown", "GPL-2.0", "MIT OR Apache-2.0")) {
            validationFailure { license(id) } shouldContain "Invalid SPDX license ID (settings: license)"
        }
    }

    "the name-only shortcut keeps a URL supplied by an earlier organization block" {
        val info = publishingInfo()
        info.organization { url.set("https://example.org") }
        info.organization("Example")

        assertSoftly(info.organization.get()) {
            name.get() shouldBe "Example"
            url.get() shouldBe "https://example.org"
        }
    }

    "the organization block can override the shortcut URL" {
        val info = publishingInfo()
        info.organization("Example", "https://example.org") {
            url.set("https://example.org/team")
        }

        assertSoftly(info.organization.get()) {
            name.get() shouldBe "Example"
            url.get() shouldBe "https://example.org/team"
        }
    }

    "a developer block can use the shortcut fields to fill in an omitted ID" {
        val info = publishingInfo()
        info.developer("Alex", "alex@example.org") {
            id.set(email.get().substringBefore('@'))
        }

        assertSoftly(info.developers.get().single()) {
            id.get() shouldBe "alex"
            name.get() shouldBe "Alex"
            email.get() shouldBe "alex@example.org"
        }
    }

    "people shortcuts support optional email and mix with full blocks" {
        val info = publishingInfo()
        info.developer("Lee")
        info.developer("Jordan", "jordan@example.org")
        info.developer("Alex", id = "alex")
        info.developer { name.set("Pat") }
        info.contributor("Lee")
        info.contributor("Jordan", "jordan@example.org")
        assertSoftly(info.developers.get()) {
            map { it.name.get() } shouldBe listOf("Lee", "Jordan", "Alex", "Pat")
            map { it.id.orNull } shouldBe listOf(null, null, "alex", null)
            map { it.email.orNull } shouldBe listOf(null, "jordan@example.org", null, null)
        }
        assertSoftly(info.contributors.get()) {
            first().name.get() shouldBe "Lee"
            first().email.orNull.shouldBeNull()
            last().email.get() shouldBe "jordan@example.org"
        }
    }
})

private fun publishingInfo(): PublishingInfoExtension =
    ProjectBuilder.builder().build().objects.newInstance(PublishingInfoExtension::class.java)
