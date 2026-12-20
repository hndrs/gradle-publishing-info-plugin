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
