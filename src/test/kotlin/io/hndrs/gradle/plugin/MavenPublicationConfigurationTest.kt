package io.hndrs.gradle.plugin

import io.kotest.assertions.assertSoftly
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.gradle.api.Project
import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPom
import org.gradle.api.publish.maven.MavenPublication
import org.gradle.api.publish.maven.tasks.GenerateMavenPom
import org.gradle.testfixtures.ProjectBuilder
import org.w3c.dom.Document

internal class MavenPublicationConfigurationTest : StringSpec({
    "only publishing projects receive defaults, including publications created later" {
        val project = ProjectBuilder.builder().withName("library").build()
        val shared = project.objects.newInstance(PublishingInfoExtension::class.java)
        project.configurePublishingInfo(shared)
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
        val shared = project.objects.newInstance(PublishingInfoExtension::class.java)
        project.configurePublishingInfo(shared)
        val second = project.publication("second").pom
        shared.name.set("Shared name")
        shared.description.set("Shared description")
        shared.properties.put("encoding", "UTF-8")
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

    "existing POM conventions take precedence and missing fields still follow shared providers" {
        val project = ProjectBuilder.builder().build()
        project.pluginManager.apply("maven-publish")
        val pom = project.publication("library").pom
        pom.name.convention("Publication")
        pom.url.convention(project.provider { "https://example.org/library" })
        val shared = project.objects.newInstance(PublishingInfoExtension::class.java)
        shared.name.set("Shared")
        shared.url.set("https://example.org")
        project.configurePublishingInfo(shared)
        shared.inceptionYear.set("2020")

        assertSoftly(pom) {
            name.get() shouldBe "Publication"
            url.get() shouldBe "https://example.org/library"
            inceptionYear.get() shouldBe "2020"
        }
    }

    "a project can add a section absent from settings and explicitly clear shared lists" {
        val project = ProjectBuilder.builder().build()
        val shared = project.objects.newInstance(PublishingInfoExtension::class.java).apply {
            license { name.set("MIT") }
            developer { id.set("shared") }
        }
        val overrides = project.objects.newInstance(PublishingInfoExtension::class.java).apply {
            organization { name.set("Local") }
            licenses.empty()
            developers.set(emptyList())
        }
        overrides.inheritSections(shared)

        assertSoftly(overrides) {
            organization.get().name.get() shouldBe "Local"
            licenses.get().size shouldBe 0
            developers.get().size shouldBe 0
        }
        shared.organization.orNull.shouldBeNull()
    }

    "issue management keeps an explicit system and fills the URL" {
        val pom = sectionPom { metadata ->
            metadata.issueManagement {
                system.set("Shared")
                url.set("https://example.org/issues")
            }
            issueManagement { system.set("Local") }
            configureIssueManagement(metadata)
        }
        assertSoftly(pom) {
            value("issueManagement/system") shouldBe "Local"
            value("issueManagement/url") shouldBe "https://example.org/issues"
        }
    }

    "CI management allows a publication to override the shared URL" {
        val pom = sectionPom { metadata ->
            metadata.ciManagement { url.set("https://example.org/ci") }
            configureCiManagement(metadata)
            ciManagement { url.set("https://example.org/library/ci") }
        }
        pom.value("ciManagement/url") shouldBe "https://example.org/library/ci"
    }

    "mailing lists preserve archive order" {
        val pom = sectionPom { metadata ->
            metadata.mailingList {
                otherArchives.add("https://example.org/first")
                otherArchives.add("https://example.org/second")
            }
            configureMailingLists(metadata)
        }
        assertSoftly(pom) {
            value("mailingLists/mailingList/otherArchives/otherArchive[1]") shouldBe "https://example.org/first"
            value("mailingLists/mailingList/otherArchives/otherArchive[2]") shouldBe "https://example.org/second"
        }
    }

    "absent organization leaves the POM section out" {
        val pom = sectionPom { metadata -> configureOrganization(metadata) }
        pom.value("count(organization)") shouldBe "0"
    }

    "SCM keeps the publication tag alongside the shared connection" {
        val pom = sectionPom { metadata ->
            metadata.scm {
                connection.set("scm:git:https://example.org/repo")
                tag.set("HEAD")
            }
            scm { tag.set("v2") }
            configureScm(metadata)
        }
        assertSoftly(pom) {
            value("scm/tag") shouldBe "v2"
            value("scm/connection") shouldBe "scm:git:https://example.org/repo"
        }
    }

    "shared licenses are appended to existing licenses" {
        val pom = sectionPom { metadata ->
            licenses { license { name.set("Local") } }
            metadata.license { name.set("Shared") }
            configureLicenses(metadata)
        }
        assertSoftly(pom) {
            value("licenses/license[1]/name") shouldBe "Local"
            value("licenses/license[2]/name") shouldBe "Shared"
        }
    }

    "developers keep their individual roles" {
        val pom = sectionPom { metadata ->
            metadata.developer { roles.add("Maintainer") }
            metadata.developer { roles.add("Reviewer") }
            configureDevelopers(metadata)
        }
        assertSoftly(pom) {
            value("developers/developer[1]/roles/role") shouldBe "Maintainer"
            value("developers/developer[2]/roles/role") shouldBe "Reviewer"
        }
    }

    "contributors keep their individual properties" {
        val pom = sectionPom { metadata ->
            metadata.contributor { properties.put("team", "Docs") }
            metadata.contributor { properties.put("team", "Tools") }
            configureContributors(metadata)
        }
        assertSoftly(pom) {
            value("contributors/contributor[1]/properties/team") shouldBe "Docs"
            value("contributors/contributor[2]/properties/team") shouldBe "Tools"
        }
    }

    "generated POM preserves optional license details, SCM tags and individual contact details" {
        val project = ProjectBuilder.builder().build()
        val shared = project.objects.newInstance(PublishingInfoExtension::class.java).apply {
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
        project.configurePublishingInfo(shared)
        project.pluginManager.apply("maven-publish")
        project.publication("library")
        project.configurePomSections(shared, project.extensions.getByType(PublishingInfoExtension::class.java))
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

private fun sectionPom(configure: MavenPom.(PublishingInfoExtension) -> Unit): Document {
    val project = ProjectBuilder.builder().build()
    project.pluginManager.apply("maven-publish")
    val shared = project.objects.newInstance(PublishingInfoExtension::class.java)
    project.publication("library").pom.configure(shared)
    project.tasks.named("generatePomFileForLibraryPublication", GenerateMavenPom::class.java).get().doGenerate()
    return project.projectDir.pom("library")
}
