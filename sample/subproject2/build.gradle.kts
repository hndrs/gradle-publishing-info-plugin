plugins {
    id("java")
    id("maven-publish")
}

group = "io.hndrs.gradle.sample"
version = "1.0.0"
java {
    withJavadocJar()
    withSourcesJar()
}

publishing {
    publications {
        create<MavenPublication>(project.name) {
            from(components["java"])
        }
    }
}

publishingInfo {
    applyFromRoot = true
    name = "SubProject2"
}
