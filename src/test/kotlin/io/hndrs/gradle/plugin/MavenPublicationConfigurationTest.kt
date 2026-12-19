package io.hndrs.gradle.plugin

import io.kotest.assertions.assertSoftly
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.gradle.api.Project
import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPublication
import org.gradle.api.publish.maven.tasks.GenerateMavenPom
import org.gradle.testfixtures.ProjectBuilder

internal class MavenPublicationConfigurationTest : StringSpec({
    "only publishing projects receive defaults, including publications created later" {
        val project = ProjectBuilder.builder().withName("library").build()
        val defaults = project.objects.newInstance(PublishingInfoExtension::class.java)
        project.configurePublishingInfo(defaults)
        project.extensions.findByType(PublishingExtension::class.java).shouldBeNull()

        project.pluginManager.apply("maven-publish")
        val pom = project.publication("library").pom
        project.description = "Late project description"

        assertSoftly(pom) {
            name.get() shouldBe "library"
            description.get() shouldBe "Late project description"
            url.orNull.shouldBeNull()
            inceptionYear.orNull.shouldBeNull()
        }
    }

    "existing publications retain explicit values and resolve shared providers lazily" {
        val project = ProjectBuilder.builder().build()
        project.pluginManager.apply("maven-publish")
        val first = project.publication("first").pom
        first.name.set("Explicit name")
        val defaults = project.objects.newInstance(PublishingInfoExtension::class.java)
        project.configurePublishingInfo(defaults)
        val second = project.publication("second").pom
        defaults.name.set("Shared name")
        defaults.description.set("Shared description")
        defaults.properties.put("encoding", "UTF-8")
        first.properties.put("encoding", "ASCII")

        assertSoftly(first) {
            name.get() shouldBe "Explicit name"
            description.get() shouldBe "Shared description"
            properties.get()["encoding"] shouldBe "ASCII"
        }
        assertSoftly(second) {
            name.get() shouldBe "Shared name"
            properties.get()["encoding"] shouldBe "UTF-8"
        }
    }

    "generated POM preserves optional license details, SCM tags and individual contact details" {
        val project = ProjectBuilder.builder().build()
        val defaults = project.objects.newInstance(PublishingInfoExtension::class.java).apply {
            organization { name.set("Example") }
            scm { tag.set("v1") }
            issueManagement { system.set("Issues") }
            ciManagement { system.set("CI") }
            mailingList { name.set("Users") }
            license {
                name.set("MIT")
                distribution.set("repo")
                comments.set("Terms & conditions")
            }
            developer {
                id.set("dev")
                url.set("https://example.org/dev")
                organization.set("Engineering")
                organizationUrl.set("https://example.org/engineering")
                timezone.set("Europe/Berlin")
                properties.put("team", "Tools")
            }
            contributor {
                name.set("Reviewer")
                url.set("https://example.org/reviewer")
                organization.set("Community")
                organizationUrl.set("https://example.org/community")
                roles.add("Review")
                timezone.set("UTC")
                properties.put("team", "Docs")
            }
        }
        project.configurePublishingInfo(defaults)
        project.pluginManager.apply("maven-publish")
        project.publication("library")
        project.tasks.named("generatePomFileForLibraryPublication", GenerateMavenPom::class.java).get().doGenerate()

        assertSoftly(project.projectDir.pom("library")) {
            value("organization/name") shouldBe "Example"
            value("scm/tag") shouldBe "v1"
            value("issueManagement/system") shouldBe "Issues"
            value("ciManagement/system") shouldBe "CI"
            value("mailingLists/mailingList/name") shouldBe "Users"
            value("licenses/license/distribution") shouldBe "repo"
            value("licenses/license/comments") shouldBe "Terms & conditions"
            value("developers/developer/url") shouldBe "https://example.org/dev"
            value("developers/developer/organization") shouldBe "Engineering"
            value("developers/developer/organizationUrl") shouldBe "https://example.org/engineering"
            value("developers/developer/timezone") shouldBe "Europe/Berlin"
            value("developers/developer/properties/team") shouldBe "Tools"
            value("contributors/contributor/url") shouldBe "https://example.org/reviewer"
            value("contributors/contributor/organization") shouldBe "Community"
            value("contributors/contributor/organizationUrl") shouldBe "https://example.org/community"
            value("contributors/contributor/roles/role") shouldBe "Review"
            value("contributors/contributor/timezone") shouldBe "UTC"
            value("contributors/contributor/properties/team") shouldBe "Docs"
        }
    }
})

private fun Project.publication(name: String): MavenPublication =
    extensions.getByType(PublishingExtension::class.java).publications.create(name, MavenPublication::class.java)
