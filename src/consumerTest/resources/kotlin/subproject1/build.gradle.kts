plugins {
    java
    `maven-publish`
}

group = "io.hndrs.gradle.sample"
version = "1.0.0"

publishingInfo {
    organization { name.convention(providers.provider { "Module team" }) }
    scm { tag.convention("module-tag") }
    issueManagement { system.convention("Module tracker") }
    ciManagement { url.convention("https://example.org/module/ci") }
}

publishing.publications.create<MavenPublication>("library") {
    from(components["java"])
}
