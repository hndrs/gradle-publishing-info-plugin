package io.hndrs.gradle.plugin

import io.kotest.assertions.assertSoftly
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.gradle.api.GradleException
import org.gradle.api.problems.Problems
import org.gradle.testfixtures.ProjectBuilder
import javax.inject.Inject

internal class PublishingInfoValidationTest : StringSpec({
    "the reporter keeps warnings nonfatal and reports all invalid property names together" {
        val project = ProjectBuilder.builder().build()
        val problems = project.objects.newInstance(ProblemServices::class.java).problems
        val info = project.objects.newInstance(PublishingInfoExtension::class.java)
        info.inceptionYear.set("invalid")
        reportMetadataProblems(info.validate(), problems)

        info.properties.put("bad key", "value")
        info.properties.put("2nd", "value")
        val failure = shouldThrow<GradleException> { reportMetadataProblems(info.validate(), problems) }
        assertSoftly(failure.message.orEmpty()) {
            this shouldContain """properties["bad key"]"""
            this shouldContain """properties["2nd"]"""
        }
    }

    "optional fields, provider values and partial entries are valid" {
        val project = ProjectBuilder.builder().build()
        val info = project.objects.newInstance(PublishingInfoExtension::class.java)
        info.validate().shouldBeEmpty()

        info.inceptionYear.set(project.provider { "2021" })
        info.url.set("https://example.org:8080/a?b=c")
        info.properties.put("project.build.sourceEncoding", "UTF-8")
        info.license { name.set("MIT") }
        info.developer { id.set("dev") }
        info.developer { roles.add("maintainer") }
        info.developer { properties.put("team", "Tools") }
        info.scm { connection.set("scm:git:git@example.org:repo.git") }
        info.validate().shouldBeEmpty()
    }

    "malformed URLs identify the field without exposing the configured value" {
        val info = newInfo().apply {
            url.set("https:/missing-host")
            organization { url.set("relative") }
            scm { url.set("invalid url") }
            issueManagement { url.set("") }
            ciManagement { url.set("https://") }
            mailingList {
                archive.set("/archive")
                otherArchives.add("relative")
            }
            developer {
                url.set("relative")
                organizationUrl.set("relative")
            }
            contributor {
                url.set("relative")
                organizationUrl.set("relative")
            }
            license { url.set("relative") }
        }

        info.validate().map { it.field }.toSet() shouldBe setOf(
            "url", "organization.url", "scm.url", "issueManagement.url", "ciManagement.url",
            "mailingList[0].archive", "mailingList[0].otherArchives[0]", "license[0].url",
            "developer[0].url", "developer[0].organizationUrl", "contributor[0].url",
            "contributor[0].organizationUrl"
        )
    }

    "inception years require exactly four ASCII digits" {
        val info = newInfo()
        for (invalid in listOf("123", "12345", "20O1", "２０２１")) {
            info.inceptionYear.set(invalid)
            info.validate().single().issue shouldBe MetadataIssue.INVALID_YEAR
        }
    }

    "empty entries and invalid years are reported without changing metadata" {
        val info = newInfo().apply {
            inceptionYear.set("21")
            license { name.set(" ") }
            developer {}
        }
        assertSoftly(info) {
            validate().map { it.issue } shouldBe listOf(
                MetadataIssue.INVALID_YEAR, MetadataIssue.EMPTY_LICENSE, MetadataIssue.EMPTY_DEVELOPER
            )
            inceptionYear.get() shouldBe "21"
        }
    }

    "custom property names must be unqualified XML element names at every level" {
        val info = newInfo().apply {
            properties.put("1invalid", "value")
            properties.put("équipe", "value")
            developer { properties.put("bad key", "value") }
            contributor { properties.put("unknown:prefix", "value") }
        }
        info.validate().map { it.field }.toSet() shouldBe setOf(
            """properties["1invalid"]""",
            """developer[0].properties["bad key"]""",
            """contributor[0].properties["unknown:prefix"]"""
        )
    }
})

private fun newInfo() = ProjectBuilder.builder().build().objects.newInstance(PublishingInfoExtension::class.java)

internal abstract class ProblemServices {
    @get:Inject
    abstract val problems: Problems
}
