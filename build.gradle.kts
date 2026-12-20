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

    testImplementation(libs.kotest.assertions.core)
    testImplementation(libs.kotest.runner.junit5)
}

tasks.processTestResources {
    from("sample") {
        into("sample")
        include("settings.gradle.kts", "build.gradle.kts", "*/build.gradle.kts", "**/src/main/java/**/*.java")
    }
}

tasks.test {
    useJUnitPlatform()
    providers.gradleProperty("testGradleVersion").orNull?.let {
        systemProperty("testGradleVersion", it)
    }
}

val compatibilityVersions = listOf("8.14.9", "9.0.0")

val compatibilityTest = tasks.register("compatibilityTest") {
    group = "verification"
    description = "Run TestKit against the supported Gradle baselines."
}

compatibilityVersions.forEach { target ->
    val verify = tasks.register<Test>("functionalTestGradle$target") {
        testClassesDirs = sourceSets.test.get().output.classesDirs
        classpath = sourceSets.test.get().runtimeClasspath
        useJUnitPlatform()
        filter.includeTestsMatching("*FunctionalTest")
        systemProperty("testGradleVersion", target)
    }
    compatibilityTest.configure { dependsOn(verify) }
}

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

val consumerTest = sourceSets.create("consumerTest")
dependencies {
    add(consumerTest.implementationConfigurationName, gradleTestKit())
    add(consumerTest.implementationConfigurationName, libs.kotest.assertions.core)
    add(consumerTest.implementationConfigurationName, libs.kotest.runner.junit5)
}

tasks.named<ProcessResources>(consumerTest.processResourcesTaskName) {
    from("sample") {
        into("kotlin")
        include("build.gradle.kts", "subproject2/build.gradle.kts", "**/src/main/java/**/*.java")
    }
    from("sample/src") { into("groovy/src") }
}

tasks.register<Test>("consumerTest") {
    group = "verification"
    description = "Resolve the locally published plugin from standalone Kotlin and Groovy builds."
    dependsOn("publishAllPublicationsToTestPluginRepository")
    inputs.dir(pluginRepository)
    testClassesDirs = consumerTest.output.classesDirs
    classpath = consumerTest.runtimeClasspath
    useJUnitPlatform()
    systemProperty("pluginRepository", pluginRepository.get().asFile.absolutePath)
    systemProperty("pluginVersion", project.version.toString())
    systemProperty("consumerVersions", (compatibilityVersions + gradle.gradleVersion).joinToString(","))
}

jacoco {
    toolVersion = libs.versions.jacoco.get()
}

tasks.jacocoTestReport {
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
