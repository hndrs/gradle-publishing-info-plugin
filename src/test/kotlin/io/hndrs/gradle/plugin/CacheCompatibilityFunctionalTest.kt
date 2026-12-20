package io.hndrs.gradle.plugin

import com.sun.net.httpserver.HttpServer
import io.kotest.assertions.assertSoftly
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import org.gradle.testkit.runner.GradleRunner
import org.gradle.testkit.runner.TaskOutcome
import java.io.File
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicReference
import java.util.zip.ZipFile

internal class CacheCompatibilityFunctionalTest : StringSpec({
    "the build cache restores a POM archive after cleaning and relocating the project" {
        withProject {
            val original = resolve("original")
            val relocated = resolve("relocated")
            for (project in listOf(original, relocated)) {
                project.archiveProject("""from(file("info.json"))""")
                project.resolve("info.json").writeText("""{"name":"Original"}""")
            }

            fun File.archivePom(expected: String) =
                runner("archivePom", buildCache = true, configurationCache = false).checkArchive(expected)

            original.archivePom("Original") shouldBe TaskOutcome.SUCCESS
            original.archivePom("Original") shouldBe TaskOutcome.FROM_CACHE
            relocated.archivePom("Original") shouldBe TaskOutcome.FROM_CACHE

            relocated.resolve("info.json").writeText("""{"name":"Changed"}""")
            relocated.archivePom("Changed") shouldBe TaskOutcome.SUCCESS
        }
    }

    "the configuration cache tracks settings DSL, project DSL and local JSON independently" {
        withProject {
            importProject(
                shared = """from(file("info.json"))""",
                local = "description = \"Project\""
            )
            val json = resolve("info.json")
            json.writeText("""{"name":"First"}""")
            fun generate() = runner(
                "generatePomFileForLibraryPublication",
                buildCache = false,
                configurationCache = true
            ).build().output

            generate()
            generate() shouldContain "Reusing configuration cache"
            assertSoftly(pom("library")) {
                value("name") shouldBe "First"
                value("description") shouldBe "Project"
            }

            json.writeText("""{"name":"Second"}""")
            generate() shouldNotContain "Reusing configuration cache"
            pom("library").value("name") shouldBe "Second"

            resolve("settings.gradle.kts").appendText("\npublishingInfo { name = \"Settings\" }")
            generate() shouldNotContain "Reusing configuration cache"
            pom("library").value("name") shouldBe "Settings"

            resolve("build.gradle.kts").appendText("\npublishingInfo { description = \"Changed\" }")
            generate()
            assertSoftly(pom("library")) {
                value("name") shouldBe "Settings"
                value("description") shouldBe "Changed"
            }
            generate() shouldContain "Reusing configuration cache"
        }
    }

    "both caches follow changes to expired remote metadata and preserve the latest POM offline" {
        withProject {
            val project = resolve("project")
            fun archivePom(expected: String, vararg options: String) =
                project.runner("archivePom", *options, buildCache = true, configurationCache = true).checkArchive(expected)

            val remoteName = AtomicReference("First")
            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            server.createContext("/metadata") { exchange ->
                val body = """{"name":"${remoteName.get()}"}""".toByteArray()
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
            server.start()
            try {
                project.archiveProject(
                    """
                    from(uri("http://127.0.0.1:${server.address.port}/metadata/${this.name}")) {
                        allowInsecureProtocol = true
                        cacheFor = java.time.Duration.ZERO
                    }
                    """.trimIndent()
                )
                archivePom("First") shouldBe TaskOutcome.SUCCESS
                archivePom("First") shouldBe TaskOutcome.FROM_CACHE
                remoteName.set("Second")
                archivePom("Second") shouldBe TaskOutcome.SUCCESS
            } finally {
                server.stop(0)
            }
            archivePom("Second", "--offline") shouldBe TaskOutcome.FROM_CACHE
        }
    }
})

// GenerateMavenPom is not cached by default. Opt a downstream archive into caching for this fixture only.
private fun File.archiveProject(shared: String) {
    mkdirs()
    importProject(shared)
    resolve("settings.gradle.kts").appendText("\nbuildCache { local { directory = file(\"../build-cache\") } }")
    resolve("build.gradle.kts").appendText(
        """

        tasks.register<Zip>("archivePom") {
            from(tasks.named("generatePomFileForLibraryPublication"))
            destinationDirectory.set(layout.buildDirectory.dir("archives"))
            archiveFileName.set("publication.zip")
            outputs.cacheIf { true }
        }
        """.trimIndent()
    )
}

private fun GradleRunner.checkArchive(expected: String): TaskOutcome {
    val project = requireNotNull(projectDir)
    project.resolve("build").deleteRecursively() shouldBe true
    val result = build()
    project.pom("library").value("name") shouldBe expected
    ZipFile(project.resolve("build/archives/publication.zip")).use { archive ->
        val entry = archive.getEntry("pom-default.xml")
        archive.getInputStream(entry).bufferedReader().use { it.readText() } shouldBe
            project.resolve("build/publications/library/pom-default.xml").readText()
    }
    return requireNotNull(result.task(":archivePom")).outcome
}
