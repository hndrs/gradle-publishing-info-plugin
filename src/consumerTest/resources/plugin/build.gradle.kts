plugins {
    `java-gradle-plugin`
    `maven-publish`
}

group = "org.example"
version = "1.0.0"

publishingInfo {
    organization("Example team")
}

gradlePlugin {
    plugins {
        create("first") {
            id = "org.example.first"
            displayName = "First plugin"
            description = "First marker"
            implementationClass = "org.example.FirstPlugin"
        }
        create("second") {
            id = "org.example.second"
            displayName = "Second plugin"
            description = "Second marker"
            implementationClass = "org.example.SecondPlugin"
        }
    }
}
