plugins {
    id("java")
    id("maven-publish")
}

group = "io.hndrs.gradle.sample"
version = "1.0.0"
description = "Sample module: $name"

tasks.withType<JavaCompile>().configureEach {
    options.release.set(17)
}

java {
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
