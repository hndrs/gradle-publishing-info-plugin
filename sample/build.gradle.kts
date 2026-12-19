plugins {
    id("java")
    id("maven-publish")
}

group = "io.hndrs.gradle.sample"
version = "1.0.0"
description = "Sample module: $name"

java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
    withSourcesJar()
}

publishing {
    publications {
        create<MavenPublication>(project.name) {
            from(components["java"])

            version = "${project.version}${project.findProperty("version.appendix") ?: ""}"
        }
    }
}
