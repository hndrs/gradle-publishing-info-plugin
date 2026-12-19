package io.hndrs.gradle.plugin

import io.kotest.core.spec.style.FunSpec
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.gradle.api.Project
import org.gradle.api.invocation.Gradle
import org.gradle.api.plugins.ExtensionContainer

internal class PublishingInfoPluginTest : FunSpec({
    test("applying to the root registers extensions and the publication callback") {
        val plugin = PublishingInfoPlugin()

        val rootProjectExtensions = mockk<ExtensionContainer>(relaxed = true)
        val subProjectExtensions = mockk<ExtensionContainer>(relaxed = true)

        val gradleMockk = mockk<Gradle>(relaxed = true) {
            every { rootProject } returns mockk() {
                every { extensions } returns rootProjectExtensions
                every { subprojects } returns setOf(
                    mockk() {
                        every { extensions } returns subProjectExtensions
                    })
            }
        }

        val project = mockk<Project>() {
            every { rootProject } returns this
            every { gradle } returns gradleMockk
        }

        plugin.apply(project)

        verify(exactly = 1) { gradleMockk.projectsEvaluated(any<MavenPublicationConfiguration>()) }
        verify(exactly = 1) { rootProjectExtensions.create("publishingInfo", PublishingInfoExtension::class.java) }
        verify(exactly = 1) { subProjectExtensions.create("publishingInfo", PublishingInfoExtension::class.java) }
    }

    test("applying to a subproject skips publication callback registration") {
        val plugin = PublishingInfoPlugin()

        val gradleMockk = mockk<Gradle>()

        val project = mockk<Project>() {
            every { rootProject } returns mockk()
            every { name } returns "TestSubProject"
            every { gradle } returns gradleMockk
        }

        plugin.apply(project)

        verify(exactly = 0) { gradleMockk.projectsEvaluated(any<MavenPublicationConfiguration>()) }
    }
})
