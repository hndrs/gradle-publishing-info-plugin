package io.hndrs.gradle.plugin

import io.kotest.assertions.assertSoftly
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPublication
import org.gradle.testfixtures.ProjectBuilder

internal class PublishingInfoPluginTest : StringSpec({
    "applying the project plugin leaves other projects and publishing plugins alone" {
        val root = ProjectBuilder.builder().build()
        val child = ProjectBuilder.builder().withParent(root).build()
        child.pluginManager.apply(PublishingInfoPlugin::class.java)

        root.extensions.findByType(PublishingInfoExtension::class.java).shouldBeNull()
        child.extensions.findByType(PublishingExtension::class.java).shouldBeNull()
        assertSoftly(child.extensions.getByType(PublishingInfoExtension::class.java)) {
            applyFromRoot.get() shouldBe false
            inceptionYear.orNull.shouldBeNull()
            description.orNull.shouldBeNull()
            license.orNull.shouldBeNull()
            name.orNull.shouldBeNull()
            scm.orNull.shouldBeNull()
            url.orNull.shouldBeNull()
            organization.orNull.shouldBeNull()
            developers.get().shouldBeEmpty()
            contributers.get().shouldBeEmpty()
        }
    }

    "publication values take priority over lazy local and shared defaults" {
        val project = ProjectBuilder.builder().build()
        project.pluginManager.apply("maven-publish")
        val pom = project.extensions.getByType(PublishingExtension::class.java)
            .publications.create("library", MavenPublication::class.java).pom
        val local = project.objects.newInstance(PublishingInfoExtension::class.java)
        val shared = project.objects.newInstance(PublishingInfoExtension::class.java)
        pom.name.set("Publication")
        pom.configureMetadata(local, shared)

        shared.description.set("Shared description")
        shared.url.set("https://example.org")
        local.name.set("Local name")
        local.description.set("Local description")
        assertSoftly(pom) {
            name.get() shouldBe "Publication"
            description.get() shouldBe "Local description"
            url.get() shouldBe "https://example.org"
            inceptionYear.orNull.shouldBeNull()
        }
    }
})
