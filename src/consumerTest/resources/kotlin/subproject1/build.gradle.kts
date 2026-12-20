plugins {
    java
    `maven-publish`
}

group = "io.hndrs.gradle.sample"
version = "1.0.0"

publishingInfo {
    organization { name = "Module team" }
}

publishing.publications.create<MavenPublication>("library") {
    from(components["java"])
}
