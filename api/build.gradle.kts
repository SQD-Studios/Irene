plugins {
    id("shared")
    id("maven-publish")
}

dependencies {
    compileOnly(libs.sqdlib.paper)
}

java {
    withJavadocJar()
    withSourcesJar()
}

publishing {
    publications {
        create<MavenPublication>("maven") {
            from(components["java"])
            pom {
                name.set("Irene")
                url.set("https://github.com/SQD-Studios/Irene")
                scm {
                    url.set("https://github.com/SQD-Studios/Irene")
                    connection.set("scm:git:https://github.com/SQD-Studios/Irene.git")
                    developerConnection.set("scm:git:ssh://git@github.com/SQD-Studios/Irene.git")
                }
            }
        }
    }
    repositories {
        maven {
            name = "ChamoSMP-Releases"
            url = uri("https://maven.chamosmp.net/releases")
            credentials {
                username = System.getenv("REPOSILITE_USER")
                password = System.getenv("REPOSILITE_TOKEN")
            }
        }
        maven {
            name = "ChamoSMP-Snapshots"
            url = uri("https://maven.chamosmp.net/snapshots")
            credentials {
                username = System.getenv("REPOSILITE_USER")
                password = System.getenv("REPOSILITE_TOKEN")
            }
        }
    }
}