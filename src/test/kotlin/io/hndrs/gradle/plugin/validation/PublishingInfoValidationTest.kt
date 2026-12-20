package io.hndrs.gradle.plugin.validation

import io.hndrs.gradle.plugin.PublishingInfoExtension
import io.kotest.assertions.assertSoftly
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.gradle.api.GradleException
import org.gradle.api.problems.Problem
import org.gradle.api.problems.ProblemReporter
import org.gradle.api.problems.Problems
import org.gradle.testfixtures.ProjectBuilder
import javax.inject.Inject

internal class PublishingInfoValidationTest : StringSpec({
    val project = ProjectBuilder.builder().build()

    fun newCollector() = project.objects.newInstance(MetadataProblemCollector::class.java, "settings")

    fun newInfo() = project.objects.newInstance(PublishingInfoExtension::class.java)

    fun PublishingInfoExtension.reportedWarnings(): List<Problem> {
        val problems = project.objects.newInstance(ProblemServices::class.java).problems
        val warnings = mutableListOf<Problem>()
        val reporter = object : ProblemReporter by problems.reporter {
            override fun report(problems: Collection<Problem>) {
                warnings.addAll(problems)
            }
        }
        val recording = object : Problems by problems {
            override fun getReporter(): ProblemReporter = reporter
        }
        validate(project.objects.newInstance(MetadataProblemCollector::class.java, "settings", recording))
        return warnings
    }

    "the reporter keeps warnings nonfatal and reports all invalid property names together" {
        val info = newInfo()
        info.inceptionYear.set("invalid")
        info.validate(newCollector())

        info.properties.put("bad key", "value")
        info.properties.put("2nd", "value")
        val failure = shouldThrow<GradleException> { info.validate(newCollector()) }
        assertSoftly(failure.message.orEmpty()) {
            this shouldContain "bad key"
            this shouldContain "2nd"
        }
    }

    "optional fields, provider values and partial entries are valid" {
        val info = newInfo()
        info.reportedWarnings().shouldBeEmpty()

        info.inceptionYear.set(project.provider { "2021" })
        info.url.set("https://example.org:8080/a?b=c")
        info.properties.put("project.build.sourceEncoding", "UTF-8")
        info.license { name.set("MIT") }
        info.developer { id.set("dev") }
        info.developer { roles.add("maintainer") }
        info.contributor { roles.add("reviewer") }
        info.contributor { properties.put("team", "Tools") }
        info.mailingList { otherArchives.add("https://example.org/archive") }
        info.developer { properties.put("team", "Tools") }
        info.scm { connection.set("scm:git:git@example.org:repo.git") }
        info.reportedWarnings().shouldBeEmpty()
    }

    "each malformed URL produces a warning" {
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

        info.reportedWarnings().size shouldBe 12
    }

    "inception years require exactly four ASCII digits" {
        val info = newInfo()
        for (invalid in listOf("123", "12345", "20O1", "２０２１")) {
            info.inceptionYear.set(invalid)
            info.reportedWarnings().size shouldBe 1
        }
    }

    "empty entries and invalid years are reported without changing metadata" {
        val info = newInfo().apply {
            inceptionYear.set("21")
            license { name.set(" ") }
            developer {}
            contributor(" ")
            mailingList {}
        }
        assertSoftly(info) {
            reportedWarnings().size shouldBe 5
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
        val failure = shouldThrow<GradleException> { info.validate(newCollector()) }
        failure.message shouldBe """
            Invalid XML property name (settings: 1invalid)
            Invalid XML property name (settings: bad key)
            Invalid XML property name (settings: unknown:prefix)
        """.trimIndent()
    }
})

internal abstract class ProblemServices {
    @get:Inject
    abstract val problems: Problems
}
