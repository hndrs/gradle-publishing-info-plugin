import io.github.gmazzo.gradle.testkit.jacoco.JacocoAgentPropertiesTask

plugins {
    `kotlin-dsl`
    embeddedKotlin("plugin.serialization")
    jacoco
    alias(libs.plugins.testkit.jacoco)
    alias(libs.plugins.plugin.publish)
    alias(libs.plugins.sonarqube)
}

group = "io.hndrs.gradle"
version = "4.0.0"

kotlin {
    jvmToolchain(17)
    compilerOptions {
        freeCompilerArgs.add("-Xjsr305=strict")
    }
}

repositories {
    mavenCentral()
}

val tagList = listOf("maven", "publish", "repository", "library", "pom", "pom.xml", "kotlin")

gradlePlugin {
    website.set("https://github.com/hndrs/gradle-publishing-info-plugin")
    vcsUrl.set("https://github.com/hndrs/gradle-publishing-info-plugin.git")

    plugins {
        create("publishingInfoPlugin") {
            id = "io.hndrs.publishing-info"
            displayName = "Gradle Publishing Info plugin"
            implementationClass = "io.hndrs.gradle.plugin.PublishingInfoPlugin"
            description = "Applies shared POM metadata from Gradle settings to every Maven publication"
            tags.set(tagList)
        }
    }
}

dependencies {
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.snakeyaml.engine)
}

val functionalTest = sourceSets.create("functionalTest")
val consumerTest = sourceSets.create("consumerTest")
gradlePlugin.testSourceSets(functionalTest)

listOf(sourceSets.test.get(), functionalTest, consumerTest).forEach { suite ->
    suite.kotlin.srcDir("src/testSupport/kotlin")
    dependencies {
        add(suite.implementationConfigurationName, libs.kotest.assertions.core)
        add(suite.implementationConfigurationName, libs.kotest.runner.junit5)
    }
}
dependencies {
    add(consumerTest.implementationConfigurationName, gradleTestKit())
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    failOnNoDiscoveredTests.set(true)
}

tasks.named<ProcessResources>(functionalTest.processResourcesTaskName) {
    from("sample") {
        into("sample")
        include("settings.gradle.kts", "build.gradle.kts", "*/build.gradle.kts", "**/src/main/java/**/*.java")
    }
}

fun Test.configureTestKit(suite: SourceSet) {
    group = "verification"
    testClassesDirs = suite.output.classesDirs
    classpath = suite.runtimeClasspath
    // Run TestKit on the build JVM while compiling the plugin for Java 17.
    javaLauncher.set(javaToolchains.launcherFor {
        languageVersion.set(JavaLanguageVersion.of(JavaVersion.current().majorVersion))
    })
    providers.gradleProperty("testGradleVersion").orNull?.let {
        systemProperty("testGradleVersion", it)
    }
}

val functionalTestTask = tasks.register<Test>("functionalTest") {
    description = "Run TestKit with the wrapper or -PtestGradleVersion."
    configureTestKit(functionalTest)
}

tasks.check { dependsOn(functionalTestTask) }

val pluginRepository = layout.buildDirectory.dir("test-plugin-repository")
publishing.repositories.maven {
    name = "testPlugin"
    url = pluginRepository.get().asFile.toURI()
}

val cleanPluginRepository = tasks.register<Delete>("cleanPluginRepository") {
    delete(pluginRepository)
}
tasks.withType<PublishToMavenRepository>().configureEach {
    if (name.endsWith("ToTestPluginRepository")) dependsOn(cleanPluginRepository)
}

tasks.named<ProcessResources>(consumerTest.processResourcesTaskName) {
    from("sample") {
        into("kotlin")
        include("build.gradle.kts", "subproject2/build.gradle.kts", "**/src/main/java/**/*.java")
    }
    from("sample/src") { into("groovy/src") }
}

tasks.register<Test>("consumerTest") {
    configureTestKit(consumerTest)
    description = "Resolve the locally published plugin from standalone Kotlin and Groovy builds."
    dependsOn("publishAllPublicationsToTestPluginRepository")
    inputs.dir(pluginRepository)
    systemProperty("pluginRepository", pluginRepository.get().asFile.absolutePath)
    systemProperty("pluginVersion", project.version.toString())
}

jacoco {
    toolVersion = libs.versions.jacoco.get()
}

// TestKit records coverage in the functional suite's execution data.
tasks.withType<JacocoAgentPropertiesTask>().configureEach {
    jacocoExecFile.set(layout.buildDirectory.file("jacoco/functionalTest.exec"))
}

tasks.jacocoTestReport {
    dependsOn(tasks.test, functionalTestTask)
    executionData(functionalTestTask.get())
    reports {
        xml.required.set(true)
    }
}

sonar {
    properties {
        property("sonar.projectKey", "hndrs_gradle-publishing-info-plugin")
        property("sonar.organization", "hndrs")
        property("sonar.host.url", "https://sonarcloud.io")
        property("sonar.exclusions", "**/sample/**")
    }
}
